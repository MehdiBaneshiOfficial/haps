package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.util.toPersianDigits
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs

/** Saturday-first week and month grid math (pure; the Jalali month bounds come from PersianDate). */
object CalendarGrid {
    /** Column of [day] in a Saturday-first week: Saturday = 0 ... Friday = 6. */
    fun column(day: DayOfWeek): Int = (day.value + 1) % 7

    fun weekStart(date: LocalDate): LocalDate = date.minusDays(column(date.dayOfWeek).toLong())

    fun week(date: LocalDate): List<LocalDate> {
        val start = weekStart(date)
        return (0..6).map { start.plusDays(it.toLong()) }
    }

    /** Month grid cells: leading nulls up to the first weekday, the days, then nulls to complete the last week. */
    fun monthCells(firstDay: LocalDate, length: Int): List<LocalDate?> {
        val cells = MutableList<LocalDate?>(column(firstDay.dayOfWeek)) { null }
        for (i in 0 until length) cells += firstDay.plusDays(i.toLong())
        while (cells.size % 7 != 0) cells += null
        return cells
    }
}

/** Planned vs. real time of one category. Planned keeps skipped activities (same rule as progress: completed ÷ total). */
data class CategoryStat(
    val category: ActivityCategory,
    val plannedMinutes: Int,
    val completedMinutes: Int,
    val actualMinutes: Int,
) {
    /** Completed ÷ planned, like the daily progress rule but measured in minutes. */
    val completedFraction: Float get() = if (plannedMinutes == 0) 0f else completedMinutes.toFloat() / plannedMinutes

    /** Real (timer) time ÷ planned, capped at 1 for bars. */
    val actualFraction: Float get() = if (plannedMinutes == 0) 0f else (actualMinutes.toFloat() / plannedMinutes).coerceAtMost(1f)
}

object CategoryStats {
    /** One row per category that has planned or real time, in enum order. */
    fun compute(activities: List<ActivityEntity>, entries: List<TimeEntryEntity>): List<CategoryStat> =
        ActivityCategory.entries.map { c ->
            val acts = activities.filter { it.category == c }
            CategoryStat(
                category = c,
                plannedMinutes = acts.sumOf { it.endMinute - it.startMinute },
                completedMinutes = acts.filter { it.status == ActivityStatus.COMPLETED }.sumOf { it.endMinute - it.startMinute },
                actualMinutes = entries.filter { it.category == c }.sumOf { it.minutes },
            )
        }.filter { it.plannedMinutes > 0 || it.actualMinutes > 0 }

    /** Actual minutes per activity id (only entries linked to an activity). */
    fun actualByActivity(entries: List<TimeEntryEntity>): Map<Long, Int> =
        entries.filter { it.activityId != null }.groupBy { it.activityId!! }.mapValues { (_, v) -> v.sumOf { it.minutes } }
}

data class Span(val start: Int, val end: Int) {
    val length: Int get() = end - start
}

object DayAnalysis {
    /** Sorts spans and joins overlapping or touching ones. */
    fun merge(spans: List<Span>): List<Span> {
        val sorted = spans.filter { it.end > it.start }.sortedBy { it.start }
        val out = mutableListOf<Span>()
        for (s in sorted) {
            val last = out.lastOrNull()
            if (last != null && s.start <= last.end) out[out.lastIndex] = Span(last.start, maxOf(last.end, s.end))
            else out += s
        }
        return out
    }

    /** Minutes covered by at least one span (overlaps counted once). */
    fun trackedMinutes(spans: List<Span>): Int = merge(spans).sumOf { it.length }

    /** Untracked spans between 00:00 and [until] (use "now" for today so the future is not counted as missing). */
    fun gaps(spans: List<Span>, until: Int = MINUTES_PER_DAY): List<Span> {
        val limit = until.coerceIn(0, MINUTES_PER_DAY)
        val out = mutableListOf<Span>()
        var cursor = 0
        for (s in merge(spans)) {
            if (cursor >= limit) break
            if (s.start > cursor) out += Span(cursor, minOf(s.start, limit))
            cursor = maxOf(cursor, s.end)
        }
        if (cursor < limit) out += Span(cursor, limit)
        return out
    }
}

object TimerMath {
    /** Seconds left of the plan; negative once the planned time is exceeded. */
    fun remainingSeconds(plannedMinutes: Int, elapsedSeconds: Long): Long = plannedMinutes * 60L - elapsedSeconds

    fun progress(plannedMinutes: Int, elapsedSeconds: Long): Float =
        if (plannedMinutes <= 0) 0f else (elapsedSeconds / (plannedMinutes * 60f)).coerceIn(0f, 1f)

    /** How long before the end the "almost done" sound plays; 0 = no warning for very short timers. */
    fun warnLeadSeconds(plannedMinutes: Int): Int = when {
        plannedMinutes >= 15 -> 300
        plannedMinutes >= 5 -> 60
        else -> 0
    }

    /** mm:ss, or h:mm:ss from one hour on, in Persian digits. The sign is dropped; callers show "+" for overtime. */
    fun formatClock(totalSeconds: Long): String {
        val t = abs(totalSeconds)
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        val raw = if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%02d:%02d", m, s)
        return raw.toPersianDigits()
    }
}

data class Reminder(val activityId: Long, val title: String, val startMinute: Int, val triggerAt: LocalDateTime)

object ReminderPlanner {
    fun triggerAt(a: ActivityEntity, leadMinutes: Int): LocalDateTime =
        a.date.atStartOfDay().plusMinutes((a.startMinute - leadMinutes).toLong())

    private fun all(list: List<ActivityEntity>, leadMinutes: Int) =
        list.filter { it.status == ActivityStatus.PENDING }
            .map { Reminder(it.id, it.title, it.startMinute, triggerAt(it, leadMinutes)) }

    /** The earliest reminder strictly after [after]. */
    fun next(list: List<ActivityEntity>, leadMinutes: Int, after: LocalDateTime): Reminder? =
        all(list, leadMinutes).filter { it.triggerAt > after }.minByOrNull { it.triggerAt }

    /** Reminders whose time fell in ([after], [upTo]], earliest first. */
    fun due(list: List<ActivityEntity>, leadMinutes: Int, after: LocalDateTime, upTo: LocalDateTime): List<Reminder> =
        all(list, leadMinutes).filter { it.triggerAt > after && it.triggerAt <= upTo }.sortedBy { it.triggerAt }
}
