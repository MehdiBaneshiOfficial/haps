package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity

object StudyProgress {
    fun recordedByDay(entries: List<TimeEntryEntity>): Map<Long, Int> =
        entries.filter { it.category == ActivityCategory.STUDY }.groupBy { it.dateEpochDay }
            .mapValues { (_, rows) -> (rows.sumOf { it.durationMillis } / 60_000L).toInt() }


    fun target(activity: ActivityEntity): Int =
        (activity.studyTargetMinutes ?: (activity.endMinute - activity.startMinute)).coerceAtLeast(1)

    /** Once the planned time is spent, allow a short follow-up without marking the task done. */
    fun remaining(activity: ActivityEntity, logged: Int): Int =
        (target(activity) - logged.coerceAtLeast(0)).takeIf { it > 0 } ?: minOf(target(activity), 10)

    fun candidates(
        activities: List<ActivityEntity>,
        subject: String,
        nowMinute: Int,
        logged: Map<Long, Int>,
    ): List<ActivityEntity> = activities.filter {
        it.category == ActivityCategory.STUDY && it.subject == subject && it.status == ActivityStatus.PENDING &&
            (nowMinute in (it.startMinute - 10) until it.endMinute ||
                (it.endMinute <= nowMinute && (logged[it.id] ?: 0) > 0))
    }.sortedWith(compareBy<ActivityEntity> { it.endMinute <= nowMinute }.thenBy { it.startMinute })
}
