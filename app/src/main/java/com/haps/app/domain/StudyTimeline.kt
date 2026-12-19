package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity

internal data class StudyInterval(val start: Int, val end: Int)

internal data class RecordedStudy(val millis: Long, val intervals: List<StudyInterval>) {
    constructor(entries: List<TimeEntryEntity>) : this(
        entries.sumOf { it.durationMillis },
        mergeIntervals(entries),
    )
}

internal data class StudyTimeline(
    val standalone: List<ActivityEntity>,
    val recorded: Map<Long, RecordedStudy>,
) {
    companion object {
        fun build(activities: List<ActivityEntity>, entries: List<TimeEntryEntity>): StudyTimeline {
            val plans = activities.filter { it.category == ActivityCategory.STUDY }
            val byId = plans.associateBy { it.id }
            val byDay = plans.groupBy { it.dateEpochDay }
            val attached = mutableMapOf<Long, MutableList<TimeEntryEntity>>()
            val standalone = mutableListOf<TimeEntryEntity>()
            for (entry in entries) {
                if (entry.category != ActivityCategory.STUDY || entry.durationMillis <= 0 ||
                    entry.startMinute !in 0 until MINUTES_PER_DAY ||
                    entry.endMinute !in (entry.startMinute + 1)..MINUTES_PER_DAY) continue
                val plan = if (entry.activityId != null) {
                    byId[entry.activityId]?.takeIf { it.dateEpochDay == entry.dateEpochDay }
                } else {
                    findPlan(entry, byDay[entry.dateEpochDay].orEmpty())
                }
                if (plan != null) attached.getOrPut(plan.id) { mutableListOf() }.add(entry)
                else standalone.add(entry)
            }

            val recorded = attached.mapValuesTo(mutableMapOf()) { (_, entries) -> RecordedStudy(entries) }
            val blocks = mutableListOf<ActivityEntity>()
            // An orphaned link still identifies a single part on this day.
            val groups = standalone.groupBy {
                StandaloneKey(it.dateEpochDay, it.activityId,
                    if (it.activityId == null) it.subject else null,
                    if (it.activityId == null && it.subject == null) it.title.trim() else "")
            }
            for ((key, group) in groups) {
                val chronological = group.sortedWith(compareBy({ it.startMinute }, { it.endMinute }, { it.id }))
                var part = mutableListOf<TimeEntryEntity>()
                var end = 0

                fun addPart() {
                    if (part.isEmpty()) return
                    val first = part.first()
                    val id = Long.MIN_VALUE + blocks.size
                    blocks += ActivityEntity(id = id, title = first.title, dateEpochDay = first.dateEpochDay,
                        startMinute = first.startMinute, endMinute = end, category = ActivityCategory.STUDY,
                        status = ActivityStatus.COMPLETED, subject = first.subject)
                    recorded[id] = RecordedStudy(part)
                    part = mutableListOf()
                }

                for (entry in chronological) {
                    // Keep tiny interruptions in one card while preserving each real interval.
                    if (key.activityId == null && entry.startMinute > end + 5) {
                        addPart()
                        end = 0
                    }
                    part.add(entry)
                    end = maxOf(end, entry.endMinute)
                }
                addPart()
            }
            return StudyTimeline(blocks, recorded)
        }

        fun findPlan(entry: TimeEntryEntity, plans: List<ActivityEntity>): ActivityEntity? {
            val length = entry.endMinute - entry.startMinute
            if (length <= 0 || entry.activityId != null || entry.category != ActivityCategory.STUDY) return null
            val title = entry.title.trim()
            val candidates = plans.mapNotNull { plan ->
                if (plan.category != ActivityCategory.STUDY || plan.dateEpochDay != entry.dateEpochDay ||
                    plan.status == ActivityStatus.SKIPPED ||
                    (entry.subject != null && plan.subject != null && entry.subject != plan.subject)) return@mapNotNull null

                val identity = when {
                    title.isNotEmpty() && title == plan.title.trim() -> 2
                    entry.subject != null && entry.subject == plan.subject -> 1
                    else -> 0
                }
                val overlap = minOf(entry.endMinute, plan.endMinute) - maxOf(entry.startMinute, plan.startMinute)
                val eligible = when {
                    overlap > 0 -> overlap >= (length + 1) / 2 || (identity > 0 && overlap >= 5)
                    else -> -overlap <= 10 && length <= plan.endMinute - plan.startMinute + 20
                }
                if (eligible) Match(plan, identity, overlap) else null
            }

            val overlapping = candidates.filter { it.overlap > 0 }
            val ranked = (overlapping.ifEmpty { candidates }).sortedWith(
                compareByDescending<Match> { it.identity }.thenByDescending { it.overlap },
            )
            val best = ranked.firstOrNull() ?: return null
            val runnerUp = ranked.getOrNull(1)
            if (runnerUp != null && runnerUp.identity == best.identity && runnerUp.overlap == best.overlap) return null
            return best.plan
        }
    }
}

private data class Match(val plan: ActivityEntity, val identity: Int, val overlap: Int)

private data class StandaloneKey(val day: Long, val activityId: Long?, val subject: String?, val title: String)

private fun mergeIntervals(entries: List<TimeEntryEntity>): List<StudyInterval> {
    val intervals = mutableListOf<StudyInterval>()
    for (entry in entries.sortedBy { it.startMinute }) {
        val last = intervals.lastOrNull()
        if (last != null && entry.startMinute <= last.end) {
            intervals[intervals.lastIndex] = last.copy(end = maxOf(last.end, entry.endMinute))
        } else {
            intervals += StudyInterval(entry.startMinute, entry.endMinute)
        }
    }
    return intervals
}