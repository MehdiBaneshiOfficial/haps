package com.haps.app.domain

import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.DailyGoalEntity
import kotlin.math.roundToInt

const val MINUTES_PER_DAY = 1440

/** Progress = completed / total. Skipped activities stay in the total. A day with no activities is 0%. */
data class DailyProgress(val total: Int, val completed: Int, val skipped: Int, val pending: Int) {
    val fraction: Float get() = if (total == 0) 0f else completed.toFloat() / total
    val percent: Int get() = (fraction * 100f).roundToInt()
}

data class GoalProgress(val total: Int, val completed: Int) {
    val fraction: Float get() = if (total == 0) 0f else completed.toFloat() / total
    val percent: Int get() = (fraction * 100f).roundToInt()
}

object ProgressCalculator {
    fun activities(list: List<ActivityEntity>): DailyProgress {
        val completed = list.count { it.status == ActivityStatus.COMPLETED }
        val skipped = list.count { it.status == ActivityStatus.SKIPPED }
        return DailyProgress(list.size, completed, skipped, list.size - completed - skipped)
    }

    fun goals(list: List<DailyGoalEntity>) = GoalProgress(list.size, list.count { it.isCompleted })
}

enum class ActivityError { EMPTY_TITLE, TIME_OUT_OF_RANGE, END_NOT_AFTER_START }

object ActivityValidator {
    fun validate(title: String, startMinute: Int, endMinute: Int): ActivityError? = when {
        title.isBlank() -> ActivityError.EMPTY_TITLE
        startMinute !in 0 until MINUTES_PER_DAY || endMinute !in 1..MINUTES_PER_DAY -> ActivityError.TIME_OUT_OF_RANGE
        endMinute <= startMinute -> ActivityError.END_NOT_AFTER_START
        else -> null
    }
}

object OverlapDetector {
    fun overlaps(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int) = aStart < bEnd && bStart < aEnd

    fun conflicts(start: Int, end: Int, others: List<ActivityEntity>, excludeId: Long = 0) =
        others.filter { it.id != excludeId && overlaps(start, end, it.startMinute, it.endMinute) }
}

fun ActivityEntity.withStatus(status: ActivityStatus) = copy(status = status)

object Upcoming {
    /** Pending activities not yet finished at [nowMinute], earliest first. */
    fun pick(list: List<ActivityEntity>, nowMinute: Int, limit: Int = 3) =
        list.filter { it.status == ActivityStatus.PENDING && it.endMinute > nowMinute }
            .sortedBy { it.startMinute }
            .take(limit)
}

data class PositionedActivity(val activity: ActivityEntity, val lane: Int, val laneCount: Int)

/** Places overlapping activities side by side; nothing is hidden or overwritten. */
object TimelineLayout {
    fun lanes(list: List<ActivityEntity>): List<PositionedActivity> {
        val sorted = list.sortedWith(compareBy({ it.startMinute }, { it.endMinute }, { it.id }))
        val result = mutableListOf<PositionedActivity>()
        val cluster = mutableListOf<Pair<ActivityEntity, Int>>()
        val laneEnds = mutableListOf<Int>()
        var clusterEnd = 0

        fun flush() {
            val n = laneEnds.size
            cluster.forEach { result += PositionedActivity(it.first, it.second, n) }
            cluster.clear(); laneEnds.clear(); clusterEnd = 0
        }

        for (a in sorted) {
            if (cluster.isNotEmpty() && a.startMinute >= clusterEnd) flush()
            var lane = laneEnds.indexOfFirst { it <= a.startMinute }
            if (lane == -1) { lane = laneEnds.size; laneEnds.add(a.endMinute) } else laneEnds[lane] = a.endMinute
            cluster += a to lane
            clusterEnd = maxOf(clusterEnd, a.endMinute)
        }
        flush()
        return result
    }
}

data class DaySummary(val epochDay: Long, val progress: DailyProgress, val goals: GoalProgress)
