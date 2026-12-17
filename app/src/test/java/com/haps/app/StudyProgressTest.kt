package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.RecoveryPlanner
import com.haps.app.domain.SessionSplitter
import com.haps.app.domain.StudyProgress
import com.haps.app.domain.StudyWeek
import com.haps.app.domain.SubjectStats
import com.haps.app.domain.UserProfile
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class StudyProgressTest {
    private val day = 20_000L
    private fun block(id: Long, start: Int, end: Int, status: ActivityStatus = ActivityStatus.PENDING) =
        ActivityEntity(id = id, title = "Study", dateEpochDay = day, startMinute = start, endMinute = end,
            category = ActivityCategory.STUDY, status = status, subject = "math")

    @Test fun continuingUsesTheSameGoalAndDoesNotAssumeCompletion() {
        val part = block(1, 600, 645)
        assertEquals(25, StudyProgress.remaining(part, 20))
        assertEquals(10, StudyProgress.remaining(part, 45))
        val moved = part.copy(startMinute = 800, endMinute = 825, studyTargetMinutes = 45)
        assertEquals(20, StudyProgress.remaining(moved, 25))
        assertEquals(ActivityStatus.PENDING, moved.status)
    }

    @Test fun recoveryMovesOnlyTheRemainingTimeAndRejectsAnOutdatedPreview() {
        val part = block(1, 540, 585)
        val profile = UserProfile(0, null, null, null, null, null, null, null, null)
        val plan = RecoveryPlanner.plan(listOf(part), day, 720, profile, null, null, mapOf(1L to 20))
        val move = plan.moves.single()
        assertEquals(25, move.slot.end - move.slot.start)
        assertEquals(45, move.updated().studyTargetMinutes)
        assertEquals(1L, move.updated().id)
        assertTrue(RecoveryPlanner.validate(plan.moves, listOf(part), day, 720, null, false, mapOf(1L to 20)))
        assertFalse(RecoveryPlanner.validate(plan.moves, listOf(part), day, 720, null, false, mapOf(1L to 25)))
    }

    @Test fun freeStudyOffersOnlyMatchingCurrentOrPreviouslyStartedParts() {
        val paused = block(1, 540, 585)
        val active = block(2, 700, 740)
        val untouched = block(3, 500, 530)
        assertEquals(listOf(2L, 1L), StudyProgress.candidates(listOf(paused, active, untouched),
            "math", 720, mapOf(1L to 10)).map { it.id })
    }

    @Test fun trackedTimeIsIndependentFromTheCheckmarkAndUpcomingPlans() {
        val done = block(1, 540, 585, ActivityStatus.COMPLETED)
        val partial = block(2, 600, 645)
        val upcoming = block(3, 900, 945)
        val tracked = TimeEntryEntity(activityId = 2L, title = "Study", dateEpochDay = day,
            startMinute = 610, endMinute = 630, category = ActivityCategory.STUDY)
        val week = StudyWeek.build(listOf(done, partial, upcoming), listOf(tracked), day, day, 720, mapOf(2L to 20))
        assertEquals(135, week.scheduled)
        assertEquals(20, week.recorded)
        assertEquals(1, week.completed)
        assertEquals(2, week.due)
        assertEquals(1, week.completedWithoutTime)
        assertEquals(setOf(2L), week.partial)
    }

    @Test fun twoShortSessionsRollUpToOneMinuteAndFreeStudyAppearsUnderItsSubject() {
        val free = TimeEntryEntity(title = "Study", dateEpochDay = day, startMinute = 600, endMinute = 601,
            category = ActivityCategory.STUDY, subject = "math", recordedMillis = 31_000)
        val entries = listOf(free, free.copy(startMinute = 605, endMinute = 606))
        assertEquals(1, StudyWeek.build(emptyList(), entries, day, day, 720, emptyMap()).recorded)
        val row = SubjectStats.rows(emptyList(), entries, day, day, includeUntrackedCompletion = false).single()
        assertEquals("math", row.subjectId)
        assertEquals(1, row.actualMinutes)
        assertEquals(0, row.plannedMinutes)
    }

    @Test fun exactElapsedTimeSurvivesMidnightWithoutInventingMinutes() {
        val start = Instant.parse("2026-03-01T23:59:50Z")
        val end = Instant.parse("2026-03-02T00:00:25Z")
        val slices = SessionSplitter.recorded(start, end, ZoneOffset.UTC)
        assertEquals(listOf(10_000L, 25_000L), slices.map { it.millis })
        assertEquals(listOf(1439, 0), slices.map { it.startMinute })
    }
}
