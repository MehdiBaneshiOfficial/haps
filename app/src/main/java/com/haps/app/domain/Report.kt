package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import java.time.LocalDate

/** One stretch of a category on a day. [real] = timer-logged; otherwise a planned block the user marked done. */
data class SpanItem(val start: Int, val end: Int, val title: String, val real: Boolean) {
    val minutes: Int get() = end - start
}

data class DayReport(val date: LocalDate, val minutes: Int, val plannedMinutes: Int, val spans: List<SpanItem>)

data class CategorySummary(
    val totalMinutes: Int,
    val avgPerDay: Int,
    val activeDays: Int,
    val best: DayReport?,
    val plannedMinutes: Int,
    val avgBedtime: Int?,   // sleep only: average start of the span that runs up to midnight
    val avgWake: Int?,      // sleep only: average end of the span that starts at midnight
)

object CategoryReport {
    /** One entry per date in [from]..[to], oldest first. Counts real timer time plus done planned blocks that have no timer log. */
    fun days(cat: ActivityCategory, from: LocalDate, to: LocalDate, acts: List<ActivityEntity>, entries: List<TimeEntryEntity>): List<DayReport> {
        val out = ArrayList<DayReport>()
        var d = from
        while (!d.isAfter(to)) {
            val ep = d.toEpochDay()
            val dayActs = acts.filter { it.dateEpochDay == ep && it.category == cat }
            val dayEntries = entries.filter { it.dateEpochDay == ep }
            val linked = dayEntries.mapNotNull { it.activityId }.toSet()
            val real = dayEntries.filter { it.category == cat }.map { SpanItem(it.startMinute, it.endMinute, it.title, true) }
            val doneOnly = dayActs.filter { it.status == ActivityStatus.COMPLETED && it.id !in linked }
                .map { SpanItem(it.startMinute, it.endMinute, it.title, false) }
            val spans = (real + doneOnly).sortedBy { it.start }
            out += DayReport(d, spans.sumOf { it.minutes }, dayActs.sumOf { it.endMinute - it.startMinute }, spans)
            d = d.plusDays(1)
        }
        return out
    }

    fun summary(cat: ActivityCategory, days: List<DayReport>): CategorySummary {
        val total = days.sumOf { it.minutes }
        val bed = if (cat == ActivityCategory.SLEEP) days.flatMap { it.spans }.filter { it.end == MINUTES_PER_DAY }.map { it.start } else emptyList()
        val wake = if (cat == ActivityCategory.SLEEP) days.flatMap { it.spans }.filter { it.start == 0 }.map { it.end } else emptyList()
        return CategorySummary(
            totalMinutes = total,
            avgPerDay = if (days.isEmpty()) 0 else total / days.size,
            activeDays = days.count { it.minutes > 0 },
            best = days.filter { it.minutes > 0 }.maxByOrNull { it.minutes },
            plannedMinutes = days.sumOf { it.plannedMinutes },
            avgBedtime = if (bed.isEmpty()) null else bed.sum() / bed.size,
            avgWake = if (wake.isEmpty()) null else wake.sum() / wake.size,
        )
    }
}
