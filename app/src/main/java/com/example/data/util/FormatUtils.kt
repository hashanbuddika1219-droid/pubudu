package com.example.data.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FormatUtils {
    private const val ISO_DATE_PATTERN = "yyyy-MM-dd"
    private const val TIME_PATTERN = "HH:mm"
    private const val DISPLAY_DATE_PATTERN = "dd MMM yyyy"
    private const val DISPLAY_SHORT_DATE_PATTERN = "dd MMM"
    private const val MONTH_YEAR_PATTERN = "MMMM yyyy"
    private const val MONTH_SHORT_PATTERN = "MMM"

    private val numberFormatSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }
    private val integerCurrencyFormat = DecimalFormat("#,##0", numberFormatSymbols)
    private val decimalCurrencyFormat = DecimalFormat("#,##0.00", numberFormatSymbols)

    fun formatLkr(amount: Double, prefix: String = "Rs. "): String {
        val formatted = if (amount % 1.0 == 0.0) {
            integerCurrencyFormat.format(amount)
        } else {
            decimalCurrencyFormat.format(amount)
        }
        return "$prefix$formatted"
    }

    fun formatLkrCompact(amount: Double): String {
        return when {
            amount >= 1_000_000 -> "Rs. ${DecimalFormat("0.#", numberFormatSymbols).format(amount / 1_000_000)}M"
            amount >= 1_000 -> "Rs. ${DecimalFormat("0.#", numberFormatSymbols).format(amount / 1_000)}K"
            else -> formatLkr(amount)
        }
    }

    fun formatInt(value: Int): String = integerCurrencyFormat.format(value)

    fun normalizePlate(raw: String): String {
        return raw
            .uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9\\- ]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun todayIso(): String = SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).format(Date())

    fun nowTime(): String = SimpleDateFormat(TIME_PATTERN, Locale.US).format(Date())

    fun currentMonthPrefix(): String = todayIso().substring(0, 7) // yyyy-MM

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun currentMonthIndex(): Int = Calendar.getInstance().get(Calendar.MONTH) // 0..11

    fun dateToIso(year: Int, monthZeroBased: Int, dayOfMonth: Int): String {
        val cal = Calendar.getInstance().apply {
            set(year, monthZeroBased, dayOfMonth, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).format(cal.time)
    }

    fun millisToIsoDate(millis: Long): String {
        val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = millis
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun isoDateToUtcMillis(isoDate: String): Long? {
        return try {
            val sdf = SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            sdf.parse(isoDate)?.time
        } catch (_: ParseException) {
            null
        }
    }

    fun formatDisplayDate(isoDate: String): String {
        return try {
            val parser = SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).apply { isLenient = false }
            val date = parser.parse(isoDate) ?: return isoDate
            SimpleDateFormat(DISPLAY_DATE_PATTERN, Locale.US).format(date)
        } catch (_: ParseException) {
            isoDate
        }
    }

    fun formatShortDate(isoDate: String): String {
        return try {
            val parser = SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).apply { isLenient = false }
            val date = parser.parse(isoDate) ?: return isoDate
            SimpleDateFormat(DISPLAY_SHORT_DATE_PATTERN, Locale.US).format(date)
        } catch (_: ParseException) {
            isoDate
        }
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply { set(year, monthZeroBased, 1, 12, 0, 0) }
        return SimpleDateFormat(MONTH_YEAR_PATTERN, Locale.US).format(cal.time)
    }

    fun formatMonthShort(monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply { set(2026, monthZeroBased, 1, 12, 0, 0) }
        return SimpleDateFormat(MONTH_SHORT_PATTERN, Locale.US).format(cal.time)
    }

    fun monthPrefix(year: Int, monthZeroBased: Int): String {
        return String.format(Locale.US, "%04d-%02d", year, monthZeroBased + 1)
    }

    fun lastNDates(n: Int, endingIso: String = todayIso()): List<String> {
        val parser = SimpleDateFormat(ISO_DATE_PATTERN, Locale.US)
        val end = try {
            parser.parse(endingIso) ?: Date()
        } catch (_: ParseException) {
            Date()
        }
        val cal = Calendar.getInstance().apply {
            time = end
            add(Calendar.DAY_OF_YEAR, -(n - 1))
        }
        return (0 until n).map {
            val d = parser.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            d
        }
    }

    fun datesInRange(startIso: String, endIso: String, maxDays: Int = 62): List<String> {
        val parser = SimpleDateFormat(ISO_DATE_PATTERN, Locale.US)
        val start = try { parser.parse(startIso) } catch (_: ParseException) { null } ?: return emptyList()
        val end = try { parser.parse(endIso) } catch (_: ParseException) { null } ?: return emptyList()
        if (start.after(end)) return emptyList()
        val cal = Calendar.getInstance().apply { time = start }
        val result = mutableListOf<String>()
        while (!cal.time.after(end) && result.size < maxDays) {
            result.add(parser.format(cal.time))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }

    fun isValidIsoDate(isoDate: String): Boolean {
        if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(isoDate)) return false
        return try {
            val parser = SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).apply { isLenient = false }
            parser.parse(isoDate) != null
        } catch (_: ParseException) {
            false
        }
    }

    fun isValidTime(time: String): Boolean {
        return Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(time.trim())
    }

    fun formatDisplayTime(time24: String): String {
        return try {
            val parser = SimpleDateFormat(TIME_PATTERN, Locale.US)
            val date = parser.parse(time24) ?: return time24
            SimpleDateFormat("h:mm a", Locale.US).format(date)
        } catch (_: ParseException) {
            time24
        }
    }

    fun fileStampNow(): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    }

    fun monthBounds(year: Int, monthZeroBased: Int): Pair<String, String> {
        val cal = Calendar.getInstance().apply {
            set(year, monthZeroBased, 1, 12, 0, 0)
        }
        val first = dateToIso(year, monthZeroBased, 1)
        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val last = dateToIso(year, monthZeroBased, lastDay)
        return first to last
    }
}
