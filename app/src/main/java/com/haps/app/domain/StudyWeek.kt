package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity

data class StudyDay(val day: Long, val scheduled: Int, val recordedMillis: Long) {
    val recorded: Int get() = (recordedMillis / 60_000L).toInt()
}
data class StudyWeek(
    val days: List<StudyDay>,
    val completed: Int,
    val due: Int,
    val completedWithoutTime: Int,
    val overdue: List<ActivityEntity>,
    val partial: Set<Long>,
) {
    val scheduled by lazy { days.sumOf { it.scheduled } }
    val recorded: Int get() = (days.sumOf { it.recordedMillis } / 60_000L).toInt()

    companion object {
        fun build(
            activities: List<ActivityEntity>, entries: List<TimeEntryEntity>, weekStart: Long,
            today: Long, minute: Int, linkedMinutes: Map<Long, Int>,
        ): StudyWeek {
            val window = weekStart..minOf(weekStart + 6, today)
            val study = activities.filter { it.category == ActivityCategory.STUDY && it.dateEpochDay in window }
            val due = study.filter { it.dateEpochDay < today || it.endMinute <= minute }
            val overdue = due.filter { it.status == ActivityStatus.PENDING }.sortedWith(
                compareBy<ActivityEntity> { it.taskType != "review" }.thenByDescending { it.dateEpochDay }.thenBy { it.startMinute },
            )
            val completed = due.filter { it.status == ActivityStatus.COMPLETED }
            val scheduled = study.groupBy { it.dateEpochDay }
            val recorded = entries.filter { it.category == ActivityCategory.STUDY && it.dateEpochDay in window }
                .groupBy { it.dateEpochDay }
            val days = (weekStart..weekStart + 6).map { day ->
                StudyDay(day, scheduled[day].orEmpty().sumOf { (it.endMinute - it.startMinute).coerceAtLeast(0) },
                    recorded[day].orEmpty().sumOf { it.durationMillis })
            }
            return StudyWeek(days, completed.size, due.size,
                completed.count { it.id !in linkedMinutes },
                overdue, overdue.filter { it.id in linkedMinutes }.map { it.id }.toSet())
        }
    }
}
