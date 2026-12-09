package com.example.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Utilitas tanggal lokal ISO (YYYY-MM-DD) menggunakan zona waktu Asia/Jakarta.
 */
object DateUtils {
    private val jakartaTz: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val indonesiaLocale: Locale = Locale("id", "ID")
    private val isoRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun todayIso(): String = millisToIsoDate(System.currentTimeMillis())

    fun yesterdayIso(): String {
        val cal = Calendar.getInstance(jakartaTz)
        cal.add(Calendar.DAY_OF_MONTH, -1)
        return calendarToIso(cal)
    }

    fun currentPeriodMonthKey(): String = todayIso().substring(0, 7) // YYYY-MM

    fun currentYear(): Int {
        val cal = Calendar.getInstance(jakartaTz)
        return cal.get(Calendar.YEAR)
    }

    fun currentMonthIndex(): Int {
        val cal = Calendar.getInstance(jakartaTz)
        return cal.get(Calendar.MONTH) // 0..11
    }

    fun millisToIsoDate(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = jakartaTz
        }
        return sdf.format(Date(millis))
    }

    fun isoDateToMillis(isoDate: String): Long {
        if (!isValidIsoDate(isoDate)) return System.currentTimeMillis()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = jakartaTz
            isLenient = false
        }
        return try {
            sdf.parse(isoDate)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun isValidIsoDate(isoDate: String): Boolean {
        if (!isoRegex.matches(isoDate)) return false
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = jakartaTz
            isLenient = false
        }
        return try {
            sdf.parse(isoDate) != null
        } catch (_: Exception) {
            false
        }
    }

    fun formatDisplayDate(isoDate: String): String {
        if (!isValidIsoDate(isoDate)) return isoDate
        val millis = isoDateToMillis(isoDate)
        val sdf = SimpleDateFormat("dd MMM yyyy", indonesiaLocale).apply {
            timeZone = jakartaTz
        }
        return sdf.format(Date(millis))
    }

    fun formatFullDisplayDate(isoDate: String): String {
        if (!isValidIsoDate(isoDate)) return isoDate
        val millis = isoDateToMillis(isoDate)
        val sdf = SimpleDateFormat("dd MMMM yyyy", indonesiaLocale).apply {
            timeZone = jakartaTz
        }
        return sdf.format(Date(millis))
    }

    fun formatTimestamp(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy HH:mm", indonesiaLocale).apply {
            timeZone = jakartaTz
        }
        return sdf.format(Date(epochMillis))
    }

    fun monthRangeIso(year: Int, monthIndex: Int): Pair<String, String> {
        val startCal = Calendar.getInstance(jakartaTz).apply {
            clear()
            set(year, monthIndex, 1)
        }
        val endCal = Calendar.getInstance(jakartaTz).apply {
            clear()
            set(year, monthIndex, startCal.getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        return calendarToIso(startCal) to calendarToIso(endCal)
    }

    fun yearRangeIso(year: Int): Pair<String, String> {
        return String.format(Locale.US, "%04d-01-01", year) to String.format(Locale.US, "%04d-12-31", year)
    }

    fun monthDisplayName(year: Int, monthIndex: Int): String {
        val cal = Calendar.getInstance(jakartaTz).apply {
            clear()
            set(year, monthIndex, 1)
        }
        val sdf = SimpleDateFormat("MMMM yyyy", indonesiaLocale).apply {
            timeZone = jakartaTz
        }
        val formatted = sdf.format(cal.time)
        return formatted.replaceFirstChar { if (it.isLowerCase()) it.titlecase(indonesiaLocale) else it.toString() }
    }

    fun daysAgoIso(days: Int): String {
        val cal = Calendar.getInstance(jakartaTz)
        cal.add(Calendar.DAY_OF_MONTH, -days)
        return calendarToIso(cal)
    }

    private fun calendarToIso(cal: Calendar): String {
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}
