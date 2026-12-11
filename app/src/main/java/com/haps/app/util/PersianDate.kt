package com.haps.app.util

import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/**
 * Jalali formatting via the platform ICU Persian calendar (API 24+), so no hand-written
 * conversion algorithm. Dates are stored as Gregorian epoch days and converted only for display.
 */
object PersianDate {
    private val locale = ULocale("fa_IR@calendar=persian")
    private val cache = HashMap<String, SimpleDateFormat>()

    fun format(date: LocalDate, pattern: String): String {
        val fmt = synchronized(cache) { cache.getOrPut(pattern) { SimpleDateFormat(pattern, locale) } }
        val instant = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        // The formatter is cached, so it must follow the phone's current zone (travel, automatic time zone).
        val tz = icuZone()
        return synchronized(fmt) { fmt.timeZone = tz; fmt.format(Date.from(instant)) }
    }

    private fun icuZone(): android.icu.util.TimeZone = android.icu.util.TimeZone.getTimeZone(java.util.TimeZone.getDefault().id)

    private fun calendar(date: LocalDate): android.icu.util.Calendar =
        android.icu.util.Calendar.getInstance(icuZone(), locale).apply {
            timeInMillis = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }

    fun daysInMonth(date: LocalDate): Int = calendar(date).getActualMaximum(android.icu.util.Calendar.DAY_OF_MONTH)

    /** First day of the Jalali month containing [date]. */
    fun monthStart(date: LocalDate): LocalDate =
        date.minusDays((calendar(date).get(android.icu.util.Calendar.DAY_OF_MONTH) - 1).toLong())

    /** [date] moved by [months] Jalali months; the day is clamped to the target month's length. */
    fun addMonths(date: LocalDate, months: Int): LocalDate {
        val c = calendar(date)
        c.add(android.icu.util.Calendar.MONTH, months)
        return Instant.ofEpochMilli(c.timeInMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    /** Jalali month number 1..12. */
    fun monthOfYear(date: LocalDate): Int = calendar(date).get(android.icu.util.Calendar.MONTH) + 1

    /** 1 Farvardin of the Jalali year containing [date]. */
    fun yearStart(date: LocalDate): LocalDate = addMonths(monthStart(date), -(monthOfYear(date) - 1))

    fun full(date: LocalDate) = format(date, "EEEE d MMMM yyyy")
    fun dayMonth(date: LocalDate) = format(date, "d MMMM")
    fun monthYear(date: LocalDate) = format(date, "MMMM yyyy")
    fun dayNumber(date: LocalDate) = format(date, "d")
    fun year(date: LocalDate) = format(date, "yyyy")
    fun monthName(date: LocalDate) = format(date, "MMMM")
}
