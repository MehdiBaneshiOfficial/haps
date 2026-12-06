package com.haps.app.util

import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale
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
        return synchronized(fmt) { fmt.format(Date.from(instant)) }
    }

    fun full(date: LocalDate) = format(date, "EEEE d MMMM yyyy")
    fun dayMonth(date: LocalDate) = format(date, "d MMMM")
    fun monthYear(date: LocalDate) = format(date, "MMMM yyyy")
    fun dayNumber(date: LocalDate) = format(date, "d")
}
