package com.haps.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class RankPeriod(val label: String) { DAY("روزانه"), WEEK("هفتگی"), MONTH("ماهانه") }

/** The Jalali month math comes from the caller (PersianDate), so this file stays plain Kotlin and unit-testable. */
class MonthCalendar(
    val monthStart: (LocalDate) -> LocalDate,
    val addMonths: (LocalDate, Int) -> LocalDate,
    val daysInMonth: (LocalDate) -> Int,
)

/** Which days a ranking covers. The server only ever receives the first and last epoch day. */
object RankRange {
    /** Persian weeks start on Saturday. */
    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))

    /** First and last epoch day (inclusive) of the period that contains [anchor]. */
    fun bounds(period: RankPeriod, anchor: LocalDate, cal: MonthCalendar): Pair<Long, Long> = when (period) {
        RankPeriod.DAY -> anchor.toEpochDay() to anchor.toEpochDay()
        RankPeriod.WEEK -> weekStart(anchor).let { it.toEpochDay() to it.plusDays(6).toEpochDay() }
        RankPeriod.MONTH -> cal.monthStart(anchor).let { it.toEpochDay() to it.toEpochDay() + cal.daysInMonth(anchor) - 1 }
    }

    /** Moves by whole periods; negative = earlier. Any day, past or future, can be reached. */
    fun shift(period: RankPeriod, anchor: LocalDate, delta: Int, cal: MonthCalendar): LocalDate = when (period) {
        RankPeriod.DAY -> anchor.plusDays(delta.toLong())
        RankPeriod.WEEK -> anchor.plusWeeks(delta.toLong())
        RankPeriod.MONTH -> cal.addMonths(anchor, delta)
    }

    fun containsToday(period: RankPeriod, anchor: LocalDate, today: LocalDate, cal: MonthCalendar): Boolean {
        val (a, b) = bounds(period, anchor, cal)
        return today.toEpochDay() in a..b
    }
}
