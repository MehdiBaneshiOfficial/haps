package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.DayPart
import com.haps.app.domain.RecoveryPlanner
import com.haps.app.domain.RecoverySlot
import com.haps.app.domain.UserProfile
import org.junit.Assert.*
import org.junit.Test

class RecoveryPlannerTest {
    private val today = 20_000L
    private val now = 12 * 60
    private val profile = UserProfile(0, 22 * 60, 8 * 60, null, null, null, null, null, null)

    private fun block(id: Long, start: Int, end: Int, day: Long = today) =
        ActivityEntity(id = id, title = "Block $id", dateEpochDay = day, startMinute = start,
            endMinute = end, category = ActivityCategory.STUDY)

    @Test fun preservesDurationAndMovesOverflowToTomorrowWithoutOverwritingBookings() {
        val missed = block(1, 540, 570)
        val missedReview = block(2, 600, 645).copy(taskType = "review")
        val work = block(3, 780, 1320).copy(category = ActivityCategory.WORK)
        val appointment = block(4, 480, 540, today + 1).copy(category = ActivityCategory.PERSONAL)
        val schedule = listOf(missed, missedReview, work, appointment)
        val plan = RecoveryPlanner.plan(schedule, today, now, profile, null, null)
        assertEquals(listOf(2L, 1L), plan.moves.map { it.original.id })
        assertEquals(listOf(RecoverySlot(today, 725, 770), RecoverySlot(today + 1, 540, 570)),
            plan.moves.map { it.slot })
        assertTrue(RecoveryPlanner.validate(plan.moves.takeLast(1), schedule, today, now, null, undo = false))
    }

    @Test fun leavesSkippedCompletedRecurringRoutineAndRunningBlocksAlone() {
        val schedule = listOf(
            block(1, 480, 510).copy(status = ActivityStatus.SKIPPED),
            block(2, 510, 540).copy(status = ActivityStatus.COMPLETED),
            block(3, 540, 570).copy(ruleId = 1),
            block(4, 570, 600).copy(taskType = "routine"),
            block(5, 600, 630),
            block(6, 630, 660),
        )
        val plan = RecoveryPlanner.plan(schedule, today, now, profile, null, runningId = 5L)
        assertEquals(listOf(6L), plan.moves.map { it.original.id })
    }

    @Test fun unplacedBlocksStayInTheirOriginalSlots() {
        val missed = block(1, 600, 645)
        val busyToday = block(2, 720, 1320).copy(category = ActivityCategory.WORK)
        val busyTomorrow = block(3, 480, 1320, today + 1).copy(category = ActivityCategory.WORK)
        val plan = RecoveryPlanner.plan(listOf(missed, busyToday, busyTomorrow), today, now, profile, null, null)
        assertTrue(plan.moves.isEmpty())
        assertEquals(listOf(missed), plan.unplaced)
    }

    @Test fun staleSelectionIsRejectedAndUndoRequiresExactAppliedState() {
        val missed = block(1, 600, 645)
        val moves = RecoveryPlanner.plan(listOf(missed), today, now, profile, null, null).moves
        val updated = moves.single().updated()
        val conflict = block(2, updated.startMinute, updated.endMinute)
        assertFalse(RecoveryPlanner.validate(moves, listOf(missed, conflict), today, now, null, undo = false))
        assertFalse(RecoveryPlanner.validate(moves, listOf(missed), today, updated.startMinute, null, undo = false))
        assertFalse(RecoveryPlanner.validate(moves, listOf(missed), today, now, 1L, undo = false))
        assertTrue(RecoveryPlanner.validate(moves, listOf(updated), today, now, null, undo = true))
        assertFalse(RecoveryPlanner.validate(moves, listOf(updated.copy(title = "Edited")), today, now, null, undo = true))
    }

    @Test fun usesEstablishedStudyTimeAndProtectsEarlierBedtime() {
        val missed = block(1, 600, 645)
        val personal = profile.copy(bestPart = DayPart.EVENING, bedMinute = 18 * 60)
        val move = RecoveryPlanner.plan(listOf(missed), today, now, personal, null, null).moves.single()
        assertEquals(RecoverySlot(today, 17 * 60, 17 * 60 + 45), move.slot)
    }
}
