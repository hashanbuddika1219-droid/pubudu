package com.example.data.service

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.model.AppSettings
import com.example.data.model.BackupStats
import com.example.data.model.PaymentRecord
import com.example.data.model.ReportSummary
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleVisitRecord
import com.example.data.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class ExportBackupService(private val context: Context) {

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    suspend fun generateReportPdf(
        report: ReportSummary,
        settings: AppSettings,
    ): File = withContext(Dispatchers.IO) {
        val pageWidth = 595 // A4 points
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val pdf = PdfDocument()
        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4ED8")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        val fillPaint = Paint().apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val blueBarPaint = Paint().apply {
            color = Color.parseColor("#1D4ED8")
            style = Paint.Style.FILL
        }

        fun drawFooter() {
            val footerY = pageHeight - 24f
            canvas.drawLine(margin, footerY - 12f, pageWidth - margin, footerY - 12f, linePaint)
            canvas.drawText(
                "${settings.shopName}  •  Generated ${FormatUtils.formatDisplayDate(FormatUtils.todayIso())} ${FormatUtils.nowTime()}",
                margin,
                footerY,
                subtitlePaint
            )
            canvas.drawText("Page $pageNumber", pageWidth - margin - 42f, footerY, subtitlePaint)
        }

        fun nextPage() {
            drawFooter()
            pdf.finishPage(page)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = margin
            canvas.drawText("${settings.shopName} — ${report.title} (${report.periodLabel})", margin, y + 10f, accentPaint)
            y += 22f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 14f
        }

        // Header bar
        canvas.drawRect(margin, y, pageWidth - margin, y + 4f, blueBarPaint)
        y += 22f
        canvas.drawText(settings.shopName, margin, y, titlePaint)
        y += 15f
        canvas.drawText(settings.shopSubtitle, margin, y, subtitlePaint)
        y += 13f
        val contactLine = listOfNotNull(
            settings.shopAddress.takeIf { it.isNotBlank() },
            settings.shopPhone.takeIf { it.isNotBlank() },
        ).joinToString("  •  ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine, margin, y, subtitlePaint)
            y += 14f
        }
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 18f

        // Report Title
        canvas.drawText(report.title.uppercase(), margin, y, accentPaint)
        y += 16f
        canvas.drawText("Period: ${report.periodLabel}", margin, y, sectionPaint)
        y += 18f

        // KPI Summary Strip (2 rows of 3 boxes)
        val boxGap = 10f
        val boxWidth = (contentWidth - boxGap * 2) / 3f
        val boxHeight = 46f
        val kpis = listOf(
            "TOTAL ARRIVALS" to "${report.totalArrivals}",
            "BUSES / VANS / OTHER" to "${report.busCount} / ${report.vanCount} / ${report.otherCount}",
            "UNIQUE VEHICLES" to "${report.uniqueVehicles}",
            "TOTAL PARCELS" to FormatUtils.formatInt(report.totalParcels),
            "TOTAL CASH PAID" to FormatUtils.formatLkr(report.totalCashLkr),
            "PAYMENT ENTRIES" to "${report.payments.size}",
        )
        kpis.forEachIndexed { idx, (label, value) ->
            val col = idx % 3
            val row = idx / 3
            val left = margin + col * (boxWidth + boxGap)
            val top = y + row * (boxHeight + 8f)
            val rect = RectF(left, top, left + boxWidth, top + boxHeight)
            canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
            canvas.drawRoundRect(rect, 6f, 6f, Paint(linePaint).apply { style = Paint.Style.STROKE })
            canvas.drawText(label, left + 10f, top + 16f, Paint(subtitlePaint).apply { textSize = 7.5f })
            canvas.drawText(value, left + 10f, top + 35f, Paint(bodyBoldPaint).apply { textSize = 12f })
        }
        y += (boxHeight * 2) + 28f

        // Category breakdown
        if (report.categoryBreakdown.isNotEmpty()) {
            canvas.drawText("Vehicle Category Breakdown", margin, y, sectionPaint)
            y += 14f
            canvas.drawRect(margin, y - 10f, pageWidth - margin, y + 6f, fillPaint)
            canvas.drawText("Category", margin + 6f, y, bodyBoldPaint)
            canvas.drawText("Arrivals", margin + 170f, y, bodyBoldPaint)
            canvas.drawText("Parcels", margin + 270f, y, bodyBoldPaint)
            canvas.drawText("Cash Paid (LKR)", margin + 370f, y, bodyBoldPaint)
            y += 16f
            for (row in report.categoryBreakdown) {
                if (y > pageHeight - 60f) nextPage()
                canvas.drawText(row.category.label, margin + 6f, y, bodyPaint)
                canvas.drawText("${row.visitCount}", margin + 170f, y, bodyPaint)
                canvas.drawText("${row.parcels}", margin + 270f, y, bodyPaint)
                canvas.drawText(FormatUtils.formatLkr(row.cashLkr), margin + 370f, y, bodyPaint)
                y += 14f
            }
            y += 12f
        }

        // Payment Transactions Table
        if (y > pageHeight - 90f) nextPage()
        canvas.drawText("Payment & Parcel Records (${report.payments.size})", margin, y, sectionPaint)
        y += 14f
        canvas.drawRect(margin, y - 10f, pageWidth - margin, y + 6f, fillPaint)
        canvas.drawText("Date", margin + 6f, y, bodyBoldPaint)
        canvas.drawText("Time", margin + 76f, y, bodyBoldPaint)
        canvas.drawText("Vehicle No.", margin + 122f, y, bodyBoldPaint)
        canvas.drawText("Category", margin + 216f, y, bodyBoldPaint)
        canvas.drawText("Parcels", margin + 292f, y, bodyBoldPaint)
        canvas.drawText("Cash (LKR)", margin + 346f, y, bodyBoldPaint)
        canvas.drawText("Notes", margin + 432f, y, bodyBoldPaint)
        y += 16f

        if (report.payments.isEmpty()) {
            canvas.drawText("No payment records found for this period.", margin + 6f, y, subtitlePaint)
            y += 18f
        } else {
            for (p in report.payments) {
                if (y > pageHeight - 54f) nextPage()
                canvas.drawText(p.paymentDate, margin + 6f, y, bodyPaint)
                canvas.drawText(p.paymentTime, margin + 76f, y, bodyPaint)
                canvas.drawText(p.registrationNumber.take(14), margin + 122f, y, bodyBoldPaint)
                canvas.drawText(p.category.shortLabel, margin + 216f, y, bodyPaint)
                canvas.drawText("${p.parcelsGiven}", margin + 292f, y, bodyPaint)
                canvas.drawText(FormatUtils.formatLkr(p.cashPaidLkr, ""), margin + 346f, y, bodyPaint)
                canvas.drawText(p.notes.take(18), margin + 432f, y, subtitlePaint)
                y += 13.5f
                canvas.drawLine(margin, y - 9f, pageWidth - margin, y - 9f, Paint(linePaint).apply { alpha = 80 })
            }
        }

        drawFooter()
        pdf.finishPage(page)

        val slug = report.fileSlug.ifBlank { FormatUtils.fileStampNow() }
        val file = File(exportsDir, "Pubudu_Sweets_${slug}.pdf")
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        file
    }

    suspend fun generateExcelReport(
        report: ReportSummary,
        settings: AppSettings,
    ): File = withContext(Dispatchers.IO) {
        val rawSlug = report.fileSlug.ifBlank { FormatUtils.fileStampNow() }
        val safeSlug = rawSlug.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        val file = File(exportsDir, "Pubudu_Sweets_${safeSlug}.xlsx")
        XlsxReportWriter.writeReportWorkbook(file, report, settings)
        file
    }

    /**
     * Saves a generated report directly into Downloads/Pubudu Sweets/ on Android 10+ (zero permissions).
     * Returns a user-friendly saved path label, or null on older Android versions.
     */
    suspend fun saveFileToDownloads(file: File, mimeType: String): String? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
        try {
            val resolver = context.contentResolver
            val subFolder = "${Environment.DIRECTORY_DOWNLOADS}/Pubudu Sweets"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, subFolder)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: return@withContext null
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/Pubudu Sweets/${file.name}"
        } catch (_: Exception) {
            null
        }
    }

    suspend fun generateCsvReport(
        report: ReportSummary,
        settings: AppSettings,
    ): File = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel opens UTF-8 properly
        sb.append('\uFEFF')
        sb.appendLine(csvRow(listOf(settings.shopName)))
        sb.appendLine(csvRow(listOf(report.title, report.periodLabel)))
        sb.appendLine(csvRow(listOf("Generated", "${FormatUtils.todayIso()} ${FormatUtils.nowTime()}")))
        sb.appendLine()
        sb.appendLine(csvRow(listOf("Summary Metric", "Value")))
        sb.appendLine(csvRow(listOf("Total Arrivals", report.totalArrivals.toString())))
        sb.appendLine(csvRow(listOf("Buses", report.busCount.toString())))
        sb.appendLine(csvRow(listOf("Vans", report.vanCount.toString())))
        sb.appendLine(csvRow(listOf("Other Vehicles", report.otherCount.toString())))
        sb.appendLine(csvRow(listOf("Total Parcels", report.totalParcels.toString())))
        sb.appendLine(csvRow(listOf("Total Cash Paid (LKR)", String.format(java.util.Locale.US, "%.2f", report.totalCashLkr))))
        sb.appendLine()
        sb.appendLine(csvRow(listOf("Date", "Time", "Vehicle Number", "Category", "Parcels Given", "Cash Paid (LKR)", "Notes")))
        report.payments.forEach { p ->
            sb.appendLine(
                csvRow(
                    listOf(
                        p.paymentDate,
                        p.paymentTime,
                        p.registrationNumber,
                        p.category.label,
                        p.parcelsGiven.toString(),
                        String.format(java.util.Locale.US, "%.2f", p.cashPaidLkr),
                        p.notes,
                    )
                )
            )
        }
        if (report.visits.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine(csvRow(listOf("Vehicle Arrival Log")))
            sb.appendLine(csvRow(listOf("Date", "Arrival Time", "Vehicle Number", "Category", "Notes")))
            report.visits.forEach { v ->
                sb.appendLine(csvRow(listOf(v.visitDate, v.arrivalTime, v.registrationNumber, v.category.label, v.notes)))
            }
        }

        val file = File(exportsDir, "pubudu_sweets_${FormatUtils.fileStampNow()}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        file
    }

    fun printPdfFile(activityContext: Context, pdfFile: File, jobName: String) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun shareFile(file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun buildBackupJson(
        settings: AppSettings,
        vehicles: List<VehicleRecord>,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject().apply {
            put("app", "Galewela Pubudu Sweets House")
            put("schemaVersion", 1)
            put("exportedAt", System.currentTimeMillis())
            put("shopName", settings.shopName)
            put("vehicles", JSONArray().apply {
                vehicles.forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
                        put("registrationNumber", v.registrationNumber)
                        put("category", v.category.name)
                        put("photoPath", v.photoPath ?: JSONObject.NULL)
                        put("firstVisitDate", v.firstVisitDate)
                        put("firstArrivalTime", v.firstArrivalTime)
                        put("notes", v.notes)
                        put("createdAt", v.createdAt)
                        put("updatedAt", v.updatedAt)
                    })
                }
            })
            put("visits", JSONArray().apply {
                visits.forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
                        put("vehicleId", v.vehicleId)
                        put("registrationNumber", v.registrationNumber)
                        put("category", v.category.name)
                        put("photoPath", v.photoPath ?: JSONObject.NULL)
                        put("visitDate", v.visitDate)
                        put("arrivalTime", v.arrivalTime)
                        put("notes", v.notes)
                        put("createdAt", v.createdAt)
                    })
                }
            })
            put("payments", JSONArray().apply {
                payments.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("vehicleId", p.vehicleId)
                        put("visitId", p.visitId ?: JSONObject.NULL)
                        put("registrationNumber", p.registrationNumber)
                        put("category", p.category.name)
                        put("photoPath", p.photoPath ?: JSONObject.NULL)
                        put("parcelsGiven", p.parcelsGiven)
                        put("cashPaidLkr", p.cashPaidLkr)
                        put("paymentDate", p.paymentDate)
                        put("paymentTime", p.paymentTime)
                        put("notes", p.notes)
                        put("createdAt", p.createdAt)
                        put("updatedAt", p.updatedAt)
                    })
                }
            })
        }
        root.toString(2)
    }

    suspend fun parseBackupJson(jsonText: String): Triple<List<VehicleRecord>, List<VehicleVisitRecord>, List<PaymentRecord>> =
        withContext(Dispatchers.IO) {
            val root = JSONObject(jsonText)
            val vehicles = mutableListOf<VehicleRecord>()
            val visits = mutableListOf<VehicleVisitRecord>()
            val payments = mutableListOf<PaymentRecord>()

            root.optJSONArray("vehicles")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    vehicles.add(
                        VehicleRecord(
                            id = o.getString("id"),
                            registrationNumber = FormatUtils.normalizePlate(o.getString("registrationNumber")),
                            category = VehicleCategory.fromName(o.getString("category")),
                            photoPath = o.optString("photoPath").takeIf { it.isNotBlank() && it != "null" },
                            firstVisitDate = o.optString("firstVisitDate", FormatUtils.todayIso()),
                            firstArrivalTime = o.optString("firstArrivalTime", "00:00"),
                            notes = o.optString("notes", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                        )
                    )
                }
            }

            root.optJSONArray("visits")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    visits.add(
                        VehicleVisitRecord(
                            id = o.getString("id"),
                            vehicleId = o.getString("vehicleId"),
                            registrationNumber = FormatUtils.normalizePlate(o.getString("registrationNumber")),
                            category = VehicleCategory.fromName(o.getString("category")),
                            photoPath = o.optString("photoPath").takeIf { it.isNotBlank() && it != "null" },
                            visitDate = o.optString("visitDate", FormatUtils.todayIso()),
                            arrivalTime = o.optString("arrivalTime", "00:00"),
                            notes = o.optString("notes", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }

            root.optJSONArray("payments")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    payments.add(
                        PaymentRecord(
                            id = o.getString("id"),
                            vehicleId = o.getString("vehicleId"),
                            visitId = o.optString("visitId").takeIf { it.isNotBlank() && it != "null" },
                            registrationNumber = FormatUtils.normalizePlate(o.getString("registrationNumber")),
                            category = VehicleCategory.fromName(o.getString("category")),
                            photoPath = o.optString("photoPath").takeIf { it.isNotBlank() && it != "null" },
                            parcelsGiven = o.optInt("parcelsGiven", 0),
                            cashPaidLkr = o.optDouble("cashPaidLkr", 0.0),
                            paymentDate = o.optString("paymentDate", FormatUtils.todayIso()),
                            paymentTime = o.optString("paymentTime", "00:00"),
                            notes = o.optString("notes", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                        )
                    )
                }
            }

            Triple(vehicles, visits, payments)
        }

    suspend fun writeUriText(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        }
    }

    suspend fun readUriText(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: ""
    }

    fun backupFileName(): String = "pubudu_sweets_backup_${FormatUtils.fileStampNow()}.json"

    private fun csvRow(cells: List<String>): String {
        return cells.joinToString(",") { cell ->
            val escaped = cell.replace("\"", "\"\"")
            "\"$escaped\""
        }
    }
}
