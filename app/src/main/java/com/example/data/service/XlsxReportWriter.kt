package com.example.data.service

import com.example.data.model.AppSettings
import com.example.data.model.ReportSummary
import com.example.data.util.FormatUtils
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a real OOXML Excel workbook (.xlsx) using only JDK ZipOutputStream — zero extra dependencies.
 * Sheet 1: Summary & Payments (styled KPI summary, category totals, daily summary, chronological ledger with SUM formulas)
 * Sheet 2: Vehicle Arrivals (chronological vehicle arrival log)
 */
object XlsxReportWriter {

    private const val STYLE_DEFAULT = 0
    private const val STYLE_TITLE = 1
    private const val STYLE_SUBTITLE = 2
    private const val STYLE_SECTION = 3
    private const val STYLE_HEADER = 4
    private const val STYLE_TEXT_EVEN = 5
    private const val STYLE_TEXT_ODD = 6
    private const val STYLE_INT_EVEN = 7
    private const val STYLE_INT_ODD = 8
    private const val STYLE_CURRENCY_EVEN = 9
    private const val STYLE_CURRENCY_ODD = 10
    private const val STYLE_TOTAL_LABEL = 11
    private const val STYLE_TOTAL_INT = 12
    private const val STYLE_TOTAL_CURRENCY = 13
    private const val STYLE_BOLD_LABEL = 14
    private const val STYLE_CENTER_EVEN = 15
    private const val STYLE_CENTER_ODD = 16

    fun writeReportWorkbook(
        outputFile: File,
        report: ReportSummary,
        settings: AppSettings,
    ) {
        val sheet1Xml = buildSummaryAndPaymentsSheet(report, settings)
        val sheet2Xml = buildArrivalsSheet(report, settings)

        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            zip.addXml("[Content_Types].xml", CONTENT_TYPES_XML)
            zip.addXml("_rels/.rels", ROOT_RELS_XML)
            zip.addXml("xl/workbook.xml", WORKBOOK_XML)
            zip.addXml("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            zip.addXml("xl/styles.xml", STYLES_XML)
            zip.addXml("xl/worksheets/sheet1.xml", sheet1Xml)
            zip.addXml("xl/worksheets/sheet2.xml", sheet2Xml)
        }
    }

    private fun ZipOutputStream.addXml(entryPath: String, xml: String) {
        putNextEntry(ZipEntry(entryPath))
        write(xml.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun buildSummaryAndPaymentsSheet(
        report: ReportSummary,
        settings: AppSettings,
    ): String {
        val rows = StringBuilder()
        var r = 1

        // Title block
        rows.append(rowXml(r++, listOf(strCell("A${r - 1}", settings.shopName, STYLE_TITLE)), height = 26.0))
        rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "${report.title}  |  Period: ${report.periodLabel}", STYLE_SUBTITLE)), height = 18.0))
        rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "Generated: ${FormatUtils.formatDisplayDate(FormatUtils.todayIso())} ${FormatUtils.nowTime()}", STYLE_SUBTITLE)), height = 16.0))
        r++ // Blank spacer

        // KPI Summary Table
        rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "SUMMARY OVERVIEW", STYLE_SECTION)), height = 20.0))
        rows.append(
            rowXml(
                r++,
                listOf(
                    strCell("A${r - 1}", "Metric", STYLE_HEADER),
                    strCell("B${r - 1}", "Value", STYLE_HEADER),
                ),
                height = 20.0,
            )
        )
        val kpis = listOf(
            Triple("Total Arrivals", report.totalArrivals.toDouble(), false),
            Triple("Unique Vehicles", report.uniqueVehicles.toDouble(), false),
            Triple("Buses", report.busCount.toDouble(), false),
            Triple("Vans", report.vanCount.toDouble(), false),
            Triple("Other Vehicles", report.otherCount.toDouble(), false),
            Triple("Total Food Parcels", report.totalParcels.toDouble(), false),
            Triple("Total Cash Paid (LKR)", report.totalCashLkr, true),
        )
        kpis.forEachIndexed { idx, (label, value, isCurrency) ->
            val alt = idx % 2 == 1
            val labelStyle = if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN
            val valStyle = when {
                isCurrency && alt -> STYLE_CURRENCY_ODD
                isCurrency -> STYLE_CURRENCY_EVEN
                alt -> STYLE_INT_ODD
                else -> STYLE_INT_EVEN
            }
            rows.append(
                rowXml(
                    r++,
                    listOf(
                        strCell("A${r - 1}", label, labelStyle),
                        numCell("B${r - 1}", value, valStyle, isCurrency),
                    ),
                )
            )
        }
        r++

        // Category Breakdown Table
        if (report.categoryBreakdown.isNotEmpty()) {
            rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "VEHICLE CATEGORY BREAKDOWN", STYLE_SECTION)), height = 20.0))
            rows.append(
                rowXml(
                    r++,
                    listOf(
                        strCell("A${r - 1}", "Category", STYLE_HEADER),
                        strCell("B${r - 1}", "Arrivals", STYLE_HEADER),
                        strCell("C${r - 1}", "Unique Vehicles", STYLE_HEADER),
                        strCell("D${r - 1}", "Parcels", STYLE_HEADER),
                        strCell("E${r - 1}", "Cash Paid (LKR)", STYLE_HEADER),
                    ),
                    height = 20.0,
                )
            )
            val catStartRow = r
            report.categoryBreakdown.forEachIndexed { idx, item ->
                val alt = idx % 2 == 1
                rows.append(
                    rowXml(
                        r++,
                        listOf(
                            strCell("A${r - 1}", item.category.label, if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN),
                            numCell("B${r - 1}", item.visitCount.toDouble(), if (alt) STYLE_INT_ODD else STYLE_INT_EVEN, false),
                            numCell("C${r - 1}", item.vehicleCount.toDouble(), if (alt) STYLE_INT_ODD else STYLE_INT_EVEN, false),
                            numCell("D${r - 1}", item.parcels.toDouble(), if (alt) STYLE_INT_ODD else STYLE_INT_EVEN, false),
                            numCell("E${r - 1}", item.cashLkr, if (alt) STYLE_CURRENCY_ODD else STYLE_CURRENCY_EVEN, true),
                        ),
                    )
                )
            }
            val catEndRow = r - 1
            rows.append(
                rowXml(
                    r++,
                    listOf(
                        strCell("A${r - 1}", "TOTAL", STYLE_TOTAL_LABEL),
                        formulaCell("B${r - 1}", "SUM(B$catStartRow:B$catEndRow)", report.categoryBreakdown.sumOf { it.visitCount }.toDouble(), STYLE_TOTAL_INT, false),
                        numCell("C${r - 1}", report.uniqueVehicles.toDouble(), STYLE_TOTAL_INT, false),
                        formulaCell("D${r - 1}", "SUM(D$catStartRow:D$catEndRow)", report.categoryBreakdown.sumOf { it.parcels }.toDouble(), STYLE_TOTAL_INT, false),
                        formulaCell("E${r - 1}", "SUM(E$catStartRow:E$catEndRow)", report.categoryBreakdown.sumOf { it.cashLkr }, STYLE_TOTAL_CURRENCY, true),
                    ),
                    height = 20.0,
                )
            )
            r++
        }

        // Daily Breakdown Table (chronological, shown for multi-day reports)
        val activeDays = report.dailyBreakdown
            .filter { it.visitCount > 0 || it.parcels > 0 || it.cashLkr > 0.0 }
            .sortedBy { it.date }
        if (activeDays.size > 1) {
            rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "DAILY SUMMARY (DATE ORDER)", STYLE_SECTION)), height = 20.0))
            rows.append(
                rowXml(
                    r++,
                    listOf(
                        strCell("A${r - 1}", "Date", STYLE_HEADER),
                        strCell("B${r - 1}", "Arrivals", STYLE_HEADER),
                        strCell("C${r - 1}", "Parcels", STYLE_HEADER),
                        strCell("D${r - 1}", "Cash Paid (LKR)", STYLE_HEADER),
                    ),
                    height = 20.0,
                )
            )
            val dayStart = r
            activeDays.forEachIndexed { idx, day ->
                val alt = idx % 2 == 1
                rows.append(
                    rowXml(
                        r++,
                        listOf(
                            strCell("A${r - 1}", day.date, if (alt) STYLE_CENTER_ODD else STYLE_CENTER_EVEN),
                            numCell("B${r - 1}", day.visitCount.toDouble(), if (alt) STYLE_INT_ODD else STYLE_INT_EVEN, false),
                            numCell("C${r - 1}", day.parcels.toDouble(), if (alt) STYLE_INT_ODD else STYLE_INT_EVEN, false),
                            numCell("D${r - 1}", day.cashLkr, if (alt) STYLE_CURRENCY_ODD else STYLE_CURRENCY_EVEN, true),
                        ),
                    )
                )
            }
            val dayEnd = r - 1
            rows.append(
                rowXml(
                    r++,
                    listOf(
                        strCell("A${r - 1}", "TOTAL", STYLE_TOTAL_LABEL),
                        formulaCell("B${r - 1}", "SUM(B$dayStart:B$dayEnd)", activeDays.sumOf { it.visitCount }.toDouble(), STYLE_TOTAL_INT, false),
                        formulaCell("C${r - 1}", "SUM(C$dayStart:C$dayEnd)", activeDays.sumOf { it.parcels }.toDouble(), STYLE_TOTAL_INT, false),
                        formulaCell("D${r - 1}", "SUM(D$dayStart:D$dayEnd)", activeDays.sumOf { it.cashLkr }, STYLE_TOTAL_CURRENCY, true),
                    ),
                    height = 20.0,
                )
            )
            r++
        }

        // Chronological Payment & Parcel Ledger
        val sortedPayments = report.payments.sortedWith(compareBy({ it.paymentDate }, { it.paymentTime }, { it.registrationNumber }))
        rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "PAYMENT & PARCEL RECORDS (${sortedPayments.size})", STYLE_SECTION)), height = 20.0))
        rows.append(
            rowXml(
                r++,
                listOf(
                    strCell("A${r - 1}", "No.", STYLE_HEADER),
                    strCell("B${r - 1}", "Date", STYLE_HEADER),
                    strCell("C${r - 1}", "Time", STYLE_HEADER),
                    strCell("D${r - 1}", "Vehicle Number", STYLE_HEADER),
                    strCell("E${r - 1}", "Category", STYLE_HEADER),
                    strCell("F${r - 1}", "Parcels Given", STYLE_HEADER),
                    strCell("G${r - 1}", "Cash Paid (LKR)", STYLE_HEADER),
                    strCell("H${r - 1}", "Notes", STYLE_HEADER),
                ),
                height = 22.0,
            )
        )
        if (sortedPayments.isEmpty()) {
            rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "No payment records found for this period.", STYLE_SUBTITLE))))
        } else {
            val payStart = r
            sortedPayments.forEachIndexed { idx, p ->
                val alt = idx % 2 == 1
                rows.append(
                    rowXml(
                        r++,
                        listOf(
                            numCell("A${r - 1}", (idx + 1).toDouble(), if (alt) STYLE_CENTER_ODD else STYLE_CENTER_EVEN, false),
                            strCell("B${r - 1}", p.paymentDate, if (alt) STYLE_CENTER_ODD else STYLE_CENTER_EVEN),
                            strCell("C${r - 1}", p.paymentTime, if (alt) STYLE_CENTER_ODD else STYLE_CENTER_EVEN),
                            strCell("D${r - 1}", p.registrationNumber, if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN),
                            strCell("E${r - 1}", p.category.label, if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN),
                            numCell("F${r - 1}", p.parcelsGiven.toDouble(), if (alt) STYLE_INT_ODD else STYLE_INT_EVEN, false),
                            numCell("G${r - 1}", p.cashPaidLkr, if (alt) STYLE_CURRENCY_ODD else STYLE_CURRENCY_EVEN, true),
                            strCell("H${r - 1}", p.notes, if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN),
                        ),
                    )
                )
            }
            val payEnd = r - 1
            rows.append(
                rowXml(
                    r++,
                    listOf(
                        strCell("A${r - 1}", "", STYLE_TOTAL_LABEL),
                        strCell("B${r - 1}", "GRAND TOTAL", STYLE_TOTAL_LABEL),
                        strCell("C${r - 1}", "", STYLE_TOTAL_LABEL),
                        strCell("D${r - 1}", "${sortedPayments.size} entries", STYLE_TOTAL_LABEL),
                        strCell("E${r - 1}", "", STYLE_TOTAL_LABEL),
                        formulaCell("F${r - 1}", "SUM(F$payStart:F$payEnd)", sortedPayments.sumOf { it.parcelsGiven }.toDouble(), STYLE_TOTAL_INT, false),
                        formulaCell("G${r - 1}", "SUM(G$payStart:G$payEnd)", sortedPayments.sumOf { it.cashPaidLkr }, STYLE_TOTAL_CURRENCY, true),
                        strCell("H${r - 1}", "", STYLE_TOTAL_LABEL),
                    ),
                    height = 22.0,
                )
            )
        }

        val cols = """
            <cols>
              <col min="1" max="1" width="18" customWidth="1"/>
              <col min="2" max="2" width="16" customWidth="1"/>
              <col min="3" max="3" width="12" customWidth="1"/>
              <col min="4" max="4" width="20" customWidth="1"/>
              <col min="5" max="5" width="17" customWidth="1"/>
              <col min="6" max="6" width="15" customWidth="1"/>
              <col min="7" max="7" width="18" customWidth="1"/>
              <col min="8" max="8" width="30" customWidth="1"/>
            </cols>
        """.trimIndent()

        val merges = """
            <mergeCells count="3">
              <mergeCell ref="A1:H1"/>
              <mergeCell ref="A2:H2"/>
              <mergeCell ref="A3:H3"/>
            </mergeCells>
        """.trimIndent()

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetViews><sheetView workbookViewId="0" showGridLines="1"/></sheetViews>
              $cols
              <sheetData>
                $rows
              </sheetData>
              $merges
            </worksheet>
        """.trimIndent()
    }

    private fun buildArrivalsSheet(
        report: ReportSummary,
        settings: AppSettings,
    ): String {
        val rows = StringBuilder()
        var r = 1
        rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "${settings.shopName} — Vehicle Arrival Log", STYLE_TITLE)), height = 26.0))
        rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "Period: ${report.periodLabel}", STYLE_SUBTITLE)), height = 18.0))
        r++

        val sortedVisits = report.visits.sortedWith(compareBy({ it.visitDate }, { it.arrivalTime }, { it.registrationNumber }))
        rows.append(
            rowXml(
                r++,
                listOf(
                    strCell("A${r - 1}", "No.", STYLE_HEADER),
                    strCell("B${r - 1}", "Date", STYLE_HEADER),
                    strCell("C${r - 1}", "Arrival Time", STYLE_HEADER),
                    strCell("D${r - 1}", "Vehicle Number", STYLE_HEADER),
                    strCell("E${r - 1}", "Category", STYLE_HEADER),
                    strCell("F${r - 1}", "Notes", STYLE_HEADER),
                ),
                height = 22.0,
            )
        )
        if (sortedVisits.isEmpty()) {
            rows.append(rowXml(r++, listOf(strCell("A${r - 1}", "No vehicle arrivals recorded for this period.", STYLE_SUBTITLE))))
        } else {
            sortedVisits.forEachIndexed { idx, v ->
                val alt = idx % 2 == 1
                rows.append(
                    rowXml(
                        r++,
                        listOf(
                            numCell("A${r - 1}", (idx + 1).toDouble(), if (alt) STYLE_CENTER_ODD else STYLE_CENTER_EVEN, false),
                            strCell("B${r - 1}", v.visitDate, if (alt) STYLE_CENTER_ODD else STYLE_CENTER_EVEN),
                            strCell("C${r - 1}", v.arrivalTime, if (alt) STYLE_CENTER_ODD else STYLE_CENTER_EVEN),
                            strCell("D${r - 1}", v.registrationNumber, if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN),
                            strCell("E${r - 1}", v.category.label, if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN),
                            strCell("F${r - 1}", v.notes, if (alt) STYLE_TEXT_ODD else STYLE_TEXT_EVEN),
                        ),
                    )
                )
            }
            rows.append(
                rowXml(
                    r++,
                    listOf(
                        strCell("A${r - 1}", "", STYLE_TOTAL_LABEL),
                        strCell("B${r - 1}", "TOTAL ARRIVALS", STYLE_TOTAL_LABEL),
                        strCell("C${r - 1}", "", STYLE_TOTAL_LABEL),
                        numCell("D${r - 1}", sortedVisits.size.toDouble(), STYLE_TOTAL_INT, false),
                        strCell("E${r - 1}", "", STYLE_TOTAL_LABEL),
                        strCell("F${r - 1}", "", STYLE_TOTAL_LABEL),
                    ),
                    height = 20.0,
                )
            )
        }

        val cols = """
            <cols>
              <col min="1" max="1" width="8" customWidth="1"/>
              <col min="2" max="2" width="14" customWidth="1"/>
              <col min="3" max="3" width="14" customWidth="1"/>
              <col min="4" max="4" width="22" customWidth="1"/>
              <col min="5" max="5" width="18" customWidth="1"/>
              <col min="6" max="6" width="34" customWidth="1"/>
            </cols>
        """.trimIndent()

        val merges = """
            <mergeCells count="2">
              <mergeCell ref="A1:F1"/>
              <mergeCell ref="A2:F2"/>
            </mergeCells>
        """.trimIndent()

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetViews><sheetView workbookViewId="0" showGridLines="1"/></sheetViews>
              $cols
              <sheetData>
                $rows
              </sheetData>
              $merges
            </worksheet>
        """.trimIndent()
    }

    private fun rowXml(index: Int, cells: List<String>, height: Double? = null): String {
        val ht = height?.let { " ht=\"$it\" customHeight=\"1\"" }.orEmpty()
        return "<row r=\"$index\"$ht>${cells.joinToString("")}</row>"
    }

    private fun strCell(ref: String, text: String, style: Int): String {
        val safe = escapeXml(text)
        return "<c r=\"$ref\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">$safe</t></is></c>"
    }

    private fun numCell(ref: String, value: Double, style: Int, isDecimal: Boolean): String {
        val formatted = if (isDecimal) String.format(Locale.US, "%.2f", value) else value.toLong().toString()
        return "<c r=\"$ref\" s=\"$style\"><v>$formatted</v></c>"
    }

    private fun formulaCell(ref: String, formula: String, cachedValue: Double, style: Int, isDecimal: Boolean): String {
        val formatted = if (isDecimal) String.format(Locale.US, "%.2f", cachedValue) else cachedValue.toLong().toString()
        return "<c r=\"$ref\" s=\"$style\"><f>$formula</f><v>$formatted</v></c>"
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Summary &amp; Payments" sheetId="1" r:id="rId1"/>
    <sheet name="Vehicle Arrivals" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="2">
    <numFmt numFmtId="164" formatCode="#,##0"/>
    <numFmt numFmtId="165" formatCode="#,##0.00"/>
  </numFmts>
  <fonts count="5">
    <font><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="15"/><color rgb="FF1D4ED8"/><name val="Calibri"/></font>
    <font><sz val="10"/><color rgb="FF475569"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1D4ED8"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDBEAFE"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="17">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="164" fontId="4" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="4" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""
}
