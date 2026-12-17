package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus

data class RecoverySlot(val day: Long, val start: Int, val end: Int) {
    fun overlaps(other: RecoverySlot) = day == other.day && start < other.end && end > other.start

    companion object {
        fun of(activity: ActivityEntity) =
            RecoverySlot(activity.dateEpochDay, activity.startMinute, activity.endMinute)
    }
}

enum class RecoveryReason { REVIEW, EXAM_PRACTICE, STUDY }

data class RecoveryMove(
    val original: ActivityEntity,
    val slot: RecoverySlot,
    val reason: RecoveryReason,
    val loggedMinutes: Int = 0,
) {
    fun updated() = original.copy(dateEpochDay = slot.day, startMinute = slot.start, endMinute = slot.end,
        studyTargetMinutes = if (original.endMinute - original.startMinute != slot.end - slot.start)
            StudyProgress.target(original) else original.studyTargetMinutes)
}

data class RecoveryPlan(val moves: List<RecoveryMove>, val unplaced: List<ActivityEntity>)

object RecoveryPlanner {
    private const val REST_MINUTES = 5
    private const val LAST_MINUTE = 22 * 60

    fun canMove(activity: ActivityEntity) =
        activity.category == ActivityCategory.STUDY && activity.status == ActivityStatus.PENDING &&
            activity.ruleId == null && activity.taskType != "routine" &&
            activity.startMinute >= 0 && activity.endMinute in (activity.startMinute + 1)..1440

    fun plan(
        schedule: List<ActivityEntity>,
        today: Long,
        minute: Int,
        profile: UserProfile,
        examDay: Long?,
        runningId: Long?,
        logged: Map<Long, Int> = emptyMap(),
    ): RecoveryPlan {
        val examClose = examDay != null && examDay in today..today + 3
        fun reason(activity: ActivityEntity) = when {
            activity.taskType == "review" -> RecoveryReason.REVIEW
            examClose && activity.taskType == "test" -> RecoveryReason.EXAM_PRACTICE
            else -> RecoveryReason.STUDY
        }
        val candidates = schedule.filter {
            it.dateEpochDay == today && it.endMinute <= minute && it.id != runningId && canMove(it)
        }.sortedWith(compareBy({ reason(it) }, { it.startMinute }, { it.id }))
        val busy = schedule.filter { it.status != ActivityStatus.SKIPPED && it.dateEpochDay in today..today + 1 }
            .map(RecoverySlot::of).groupBy { it.day }
        val wake = (profile.wakeMinute ?: 8 * 60).coerceIn(0, 1440)
        val bed = profile.bedMinute?.takeIf { it >= 4 * 60 } ?: LAST_MINUTE
        val limit = minOf(bed, LAST_MINUTE)
        val moves = mutableListOf<RecoveryMove>()
        val unplaced = mutableListOf<ActivityEntity>()
        for (activity in candidates) {
            val measured = logged[activity.id] ?: 0
            val duration = StudyProgress.remaining(activity, measured)
            val chosen = (today..today + 1).firstNotNullOfOrNull { day ->
                val lower = if (day == today) maxOf(minute + 1, wake) else wake
                val first = (lower + 4) / 5 * 5
                val valid = (first..limit - duration step 5).asSequence()
                    .map { RecoverySlot(day, it, it + duration) }
                    .filter { slot ->
                        busy[day].orEmpty().none(slot::overlaps) && moves.none { move ->
                            val other = move.slot
                            slot.overlaps(other.copy(start = other.start - REST_MINUTES, end = other.end + REST_MINUTES))
                        }
                    }
                // Use the historically successful day part for ordinary study. Urgent work takes the first gap.
                if (reason(activity) == RecoveryReason.STUDY && profile.bestPart != null) {
                    valid.minByOrNull { if (UserProfile.partOf(it.start) == profile.bestPart) 0 else 1 }
                } else valid.firstOrNull()
            }
            if (chosen == null) unplaced += activity else moves += RecoveryMove(activity, chosen, reason(activity), measured)
        }
        return RecoveryPlan(moves, unplaced)
    }

    /** Reject the entire selection if anything changed since the preview. */
    fun validate(
        moves: List<RecoveryMove>,
        current: List<ActivityEntity>,
        today: Long,
        minute: Int,
        runningId: Long?,
        undo: Boolean,
        logged: Map<Long, Int> = emptyMap(),
    ): Boolean {
        val ids = moves.map { it.original.id }.toSet()
        if (moves.isEmpty() || ids.size != moves.size || runningId in ids) return false
        val byId = current.associateBy { it.id }
        val targets = mutableListOf<RecoverySlot>()
        for (move in moves) {
            val expected = if (undo) move.updated() else move.original
            if (!canMove(move.original) || byId[expected.id] != expected) return false
            if (undo) continue // Restore the original, already past slot, including pre-existing overlaps.
            val slot = move.slot
            if (move.original.dateEpochDay != today || move.original.endMinute > minute ||
                slot.day !in today..today + 1 || slot.start !in 0 until slot.end || slot.end > LAST_MINUTE ||
                (slot.day == today && slot.start <= minute) ||
                (logged[move.original.id] ?: 0) != move.loggedMinutes ||
                slot.end - slot.start != StudyProgress.remaining(move.original, move.loggedMinutes)
            ) return false
            if (targets.any(slot::overlaps) || current.any {
                    it.id !in ids && it.status != ActivityStatus.SKIPPED && slot.overlaps(RecoverySlot.of(it))
                }
            ) return false
            targets += slot
        }
        return true
    }
}
