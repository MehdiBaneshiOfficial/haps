package com.haps.app.util

import java.time.DayOfWeek
import java.time.LocalDate

fun String.toPersianDigits(): String = map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

fun Int.fa(): String = toString().toPersianDigits()

/** "HH:mm" in Persian digits; 1440 renders as 24:00. */
fun formatMinutes(minute: Int): String =
    String.format(java.util.Locale.US, "%02d:%02d", minute / 60, minute % 60).toPersianDigits()

fun persianDayName(day: DayOfWeek): String = when (day) {
    DayOfWeek.SATURDAY -> "شنبه"
    DayOfWeek.SUNDAY -> "یکشنبه"
    DayOfWeek.MONDAY -> "دوشنبه"
    DayOfWeek.TUESDAY -> "سه‌شنبه"
    DayOfWeek.WEDNESDAY -> "چهارشنبه"
    DayOfWeek.THURSDAY -> "پنجشنبه"
    DayOfWeek.FRIDAY -> "جمعه"
}

fun persianDayInitial(day: DayOfWeek): String = when (day) {
    DayOfWeek.SATURDAY -> "ش"
    DayOfWeek.SUNDAY -> "ی"
    DayOfWeek.MONDAY -> "د"
    DayOfWeek.TUESDAY -> "س"
    DayOfWeek.WEDNESDAY -> "چ"
    DayOfWeek.THURSDAY -> "پ"
    DayOfWeek.FRIDAY -> "ج"
}

/** [count] days ending at [end], oldest first. */
fun datesEndingAt(end: LocalDate, count: Int): List<LocalDate> =
    (count - 1 downTo 0).map { end.minusDays(it.toLong()) }

fun strip(center: LocalDate, radius: Int = 3): List<LocalDate> =
    (-radius..radius).map { center.plusDays(it.toLong()) }

/** "۲ ساعت و ۱۵ دقیقه", "۴۵ دقیقه", "۱ ساعت". */
fun formatDuration(minutes: Int): String {
    val m = minutes.coerceAtLeast(0)
    val h = m / 60
    val r = m % 60
    return when {
        h == 0 -> "${r.fa()} دقیقه"
        r == 0 -> "${h.fa()} ساعت"
        else -> "${h.fa()} ساعت و ${r.fa()} دقیقه"
    }
}
