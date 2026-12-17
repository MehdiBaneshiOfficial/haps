package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import java.time.DayOfWeek
import java.time.LocalDate

/** One stretch of real time on one day. [real] = timer/log entry; false = a planned block marked done without a log. */
data class StatSpan(val day: Long, val start: Int, val end: Int, val cat: ActivityCategory, val title: String, val real: Boolean, val recordedMillis: Long? = null) {
    val durationMillis: Long get() = recordedMillis?.coerceAtLeast(0) ?: (end - start).coerceAtLeast(0) * 60_000L
    val minutes: Int get() = (durationMillis / 60_000L).toInt()
}

data class PlanCounts(val done: Int, val skipped: Int, val pending: Int, val plannedMinutes: Int) {
    val total: Int get() = done + skipped + pending
    /** Share of planned blocks that were done, among blocks whose time has come (done + skipped + overdue pending). */
    val rate: Float get() = if (total == 0) 0f else done.toFloat() / total
}

data class Streaks(val current: Int, val longest: Int)

/** Pure aggregations behind the Stats screen. No Android types, so it is unit-testable. */
object StatsEngine {

    /** Same counting rule as [CategoryReport]: timer entries, plus done planned blocks that have no linked entry. */
    fun spans(acts: List<ActivityEntity>, entries: List<TimeEntryEntity>): List<StatSpan> {
        val linked = entries.mapNotNull { it.activityId }.toSet()
        val real = entries.map { StatSpan(it.dateEpochDay, it.startMinute, it.endMinute, it.category, it.title, true, it.recordedMillis) }
        val doneOnly = acts.filter { it.status == ActivityStatus.COMPLETED && it.id !in linked }
            .map { StatSpan(it.dateEpochDay, it.startMinute, it.endMinute, it.category, it.title, false) }
        return (real + doneOnly).filter { it.durationMillis > 0 }.sortedWith(compareBy({ it.day }, { it.start }))
    }

    fun inRange(spans: List<StatSpan>, from: LocalDate, to: LocalDate): List<StatSpan> {
        val a = from.toEpochDay(); val b = to.toEpochDay()
        return spans.filter { it.day in a..b }
    }

    fun total(spans: List<StatSpan>): Int = (spans.sumOf { it.durationMillis } / 60_000L).toInt()

    fun byCategory(spans: List<StatSpan>): Map<ActivityCategory, Int> =
        ActivityCategory.entries.associateWith { c -> total(spans.filter { it.cat == c }) }

    /** Minutes per day for every date in [from]..[to] (oldest first), split by category. */
    fun daily(spans: List<StatSpan>, from: LocalDate, to: LocalDate): List<Pair<LocalDate, Map<ActivityCategory, Int>>> {
        val byDay = spans.groupBy { it.day }
        val out = ArrayList<Pair<LocalDate, Map<ActivityCategory, Int>>>()
        var d = from
        while (!d.isAfter(to)) {
            val list = byDay[d.toEpochDay()].orEmpty()
            out += d to byCategory(list).filterValues { it > 0 }
            d = d.plusDays(1)
        }
        return out
    }

    /** Minutes in each clock hour (24 slots), spans split across hour borders. */
    fun hourly(spans: List<StatSpan>): IntArray {
        val h = IntArray(24)
        spans.forEach { s ->
            var m = s.start
            while (m < s.end) {
                val hour = (m / 60).coerceIn(0, 23)
                val next = minOf(s.end, (hour + 1) * 60)
                h[hour] += next - m
                m = next
            }
        }
        return h
    }

    /** Iranian week order: Saturday first. */
    val WEEK: List<DayOfWeek> = listOf(
        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )

    fun weekIndex(d: LocalDate): Int = WEEK.indexOf(d.dayOfWeek)

    /** 7 × 24 grid (row = weekday in [WEEK] order, column = hour) of minutes. */
    fun weekHourGrid(spans: List<StatSpan>): Array<IntArray> {
        val g = Array(7) { IntArray(24) }
        spans.groupBy { weekIndex(LocalDate.ofEpochDay(it.day)) }.forEach { (w, list) ->
            val h = hourly(list)
            for (i in 0 until 24) g[w][i] += h[i]
        }
        return g
    }

    /** Average minutes per weekday, over the days of that weekday that have passed in [from]..[to]. */
    fun weekdayAverage(spans: List<StatSpan>, from: LocalDate, to: LocalDate): IntArray {
        val sums = IntArray(7); val counts = IntArray(7)
        var d = from
        while (!d.isAfter(to)) { counts[weekIndex(d)]++; d = d.plusDays(1) }
        spans.forEach { sums[weekIndex(LocalDate.ofEpochDay(it.day))] += it.minutes }
        return IntArray(7) { if (counts[it] == 0) 0 else sums[it] / counts[it] }
    }

    /** Streak of days with at least [minMinutes] logged, counted back from [today] (today may still be empty). */
    fun streaks(spans: List<StatSpan>, today: LocalDate, minMinutes: Int = 1): Streaks {
        val active = spans.groupBy { it.day }.filterValues { l -> l.sumOf { it.minutes } >= minMinutes }.keys
        if (active.isEmpty()) return Streaks(0, 0)
        var longest = 0; var run = 0; var prev: Long? = null
        active.sorted().forEach { d ->
            run = if (prev != null && d == prev!! + 1) run + 1 else 1
            longest = maxOf(longest, run); prev = d
        }
        var cur = 0
        var d = today.toEpochDay()
        if (d !in active) d -= 1
        while (d in active) { cur++; d-- }
        return Streaks(cur, longest)
    }

    /** Planned blocks in range. Pending blocks that are still in the future are not counted as missed. */
    fun plan(acts: List<ActivityEntity>, from: LocalDate, to: LocalDate, today: LocalDate, nowMinute: Int): PlanCounts {
        val a = from.toEpochDay(); val b = to.toEpochDay(); val t = today.toEpochDay()
        val list = acts.filter { it.dateEpochDay in a..b }
        val due = list.filter { it.dateEpochDay < t || (it.dateEpochDay == t && it.endMinute <= nowMinute) || it.status != ActivityStatus.PENDING }
        return PlanCounts(
            done = due.count { it.status == ActivityStatus.COMPLETED },
            skipped = due.count { it.status == ActivityStatus.SKIPPED },
            pending = due.count { it.status == ActivityStatus.PENDING },
            plannedMinutes = list.sumOf { it.endMinute - it.startMinute },
        )
    }

    fun plannedByCategory(acts: List<ActivityEntity>, from: LocalDate, to: LocalDate): Map<ActivityCategory, Int> {
        val a = from.toEpochDay(); val b = to.toEpochDay()
        val list = acts.filter { it.dateEpochDay in a..b }
        return ActivityCategory.entries.associateWith { c -> list.filter { it.category == c }.sumOf { it.endMinute - it.startMinute } }
    }

    /** Session-length histogram of real timer entries: <15, 15–30, 30–60, 60–90, 90+ minutes. */
    fun sessionBuckets(spans: List<StatSpan>): IntArray {
        val b = IntArray(5)
        spans.filter { it.real }.forEach {
            val m = it.minutes
            b[when { m < 15 -> 0; m < 30 -> 1; m < 60 -> 2; m < 90 -> 3; else -> 4 }]++
        }
        return b
    }

    /** Most time-consuming activity titles. */
    fun topTitles(spans: List<StatSpan>, n: Int = 6): List<Triple<String, ActivityCategory, Int>> =
        spans.groupBy { it.title.trim().ifEmpty { "بی‌نام" } to it.cat }
            .map { (k, l) -> Triple(k.first, k.second, l.sumOf { it.minutes }) }
            .sortedByDescending { it.third }.take(n)

    /** Percent change; null when there is nothing to compare with. */
    fun delta(now: Int, before: Int): Int? = if (before <= 0) null else ((now - before) * 100f / before).toInt()
}
