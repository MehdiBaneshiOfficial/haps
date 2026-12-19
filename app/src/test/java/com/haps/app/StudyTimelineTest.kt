package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.StudyInterval
import com.haps.app.domain.StudyTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyTimelineTest {
    @Test fun fiveSessionsUseOnePlanRegardlessOfStatus() {
        val starts = listOf(360, 385, 410, 435, 460)
        val entries = starts.map { entry(it, it + 10, planId = 1) }
        for (status in ActivityStatus.entries) {
            val result = StudyTimeline.build(listOf(plan().copy(status = status)), entries)
            assertTrue(result.standalone.isEmpty())
            assertEquals(starts.map { StudyInterval(it, it + 10) }, result.recorded.getValue(1).intervals)
            assertEquals(50 * 60_000L, result.recorded.getValue(1).millis)
        }
    }

    @Test fun explicitLinkSurvivesReschedulingAndBeatsTheMatchingTitle() {
        val moved = plan().copy(title = "renamed", startMinute = 500, endMinute = 600)
        val sameTime = plan(2)
        val result = StudyTimeline.build(listOf(moved, sameTime), listOf(entry(370, 390, planId = 1)))
        assertTrue(result.standalone.isEmpty())
        assertEquals(setOf(1L), result.recorded.keys)
    }

    @Test fun legacyEntryAttachesOnlyWhenItsMatchIsUnambiguous() {
        val plans = listOf(plan(), plan(2).copy(title = "another chemistry block"))
        val legacy = entry(370, 390)
        val unambiguous = StudyTimeline.build(plans, listOf(legacy))
        assertEquals(setOf(1L), unambiguous.recorded.keys)
        val ambiguous = StudyTimeline.build(plans, listOf(legacy.copy(title = "free study")))
        assertEquals(1, ambiguous.standalone.size)
        assertFalse(ambiguous.recorded.containsKey(1))
        assertFalse(ambiguous.recorded.containsKey(2))
    }

    @Test fun freeStudyWithoutSubjectUsesTheSinglePlanThatContainsItsTime() {
        val free = entry(365, 375).copy(title = "مطالعهٔ آزاد", subject = null)
        val result = StudyTimeline.build(listOf(plan(), plan(2).copy(startMinute = 375)), listOf(free))
        assertTrue(result.standalone.isEmpty())
        assertEquals(setOf(1L), result.recorded.keys)
        assertEquals(listOf(StudyInterval(365, 375)), result.recorded.getValue(1).intervals)
    }

    @Test fun freeStudyCanCrossOneBoundaryButDoesNotGuessBetweenTiedPlans() {
        val free = entry(365, 375).copy(title = "مطالعهٔ آزاد", subject = null)
        val ambiguous = StudyTimeline.build(listOf(plan(), plan(2)), listOf(free))
        assertEquals(1, ambiguous.standalone.size)
        val crossing = StudyTimeline.build(listOf(plan()), listOf(free.copy(startMinute = 350)))
        assertTrue(crossing.standalone.isEmpty())
        assertEquals(listOf(StudyInterval(350, 375)), crossing.recorded.getValue(1).intervals)
        val conflicting = StudyTimeline.build(listOf(plan()), listOf(free.copy(subject = "physics")))
        assertEquals(1, conflicting.standalone.size)
    }

    @Test fun mathStartedJustAfterItsPlannedBlockUsesTheSameCard() {
        val math = plan().copy(title = "مطالعه ریاضی", subject = "math")
        val free = entry(484, 499).copy(title = "مطالعهٔ آزاد", subject = null)
        val result = StudyTimeline.build(listOf(math), listOf(free))
        assertTrue(result.standalone.isEmpty())
        assertEquals(15 * 60_000L, result.recorded.getValue(1).millis)
        assertEquals(math, StudyTimeline.findPlan(free, listOf(math)))
    }

    @Test fun strongestOverlapWinsUnlessThereIsAConflictingSubject() {
        val first = plan().copy(startMinute = 360, endMinute = 400)
        val second = plan(2).copy(startMinute = 400, endMinute = 460)
        val free = entry(395, 430).copy(title = "مطالعهٔ آزاد", subject = null)
        assertEquals(second, StudyTimeline.findPlan(free, listOf(first, second)))
        assertEquals(null, StudyTimeline.findPlan(free.copy(subject = "physics"), listOf(first, second)))
    }

    @Test fun shortRunsWithBriefBreaksUseOneCardWithoutCountingTheBreaks() {
        val result = StudyTimeline.build(emptyList(), listOf(entry(360, 362), entry(365, 366), entry(370, 371)))
        val card = result.standalone.single()
        val recorded = result.recorded.getValue(card.id)
        assertEquals(4 * 60_000L, recorded.millis)
        assertEquals(listOf(StudyInterval(360, 362), StudyInterval(365, 366), StudyInterval(370, 371)), recorded.intervals)
    }

    @Test fun overlappingAndAdjacentFreeStudyMergeButGapsAndOtherSubjectsRemainSeparate() {
        val entries = listOf(entry(360, 370), entry(365, 375), entry(375, 380), entry(400, 420),
            entry(365, 375).copy(subject = "physics", title = "physics"))
        val result = StudyTimeline.build(emptyList(), entries)
        val chemistry = result.standalone.filter { it.subject == "chemistry" }
        assertEquals(listOf(360 to 380, 400 to 420), chemistry.map { it.startMinute to it.endMinute })
        assertEquals(listOf(StudyInterval(360, 380)), result.recorded.getValue(chemistry.first().id).intervals)
        assertEquals(3, result.standalone.size)
    }

    @Test fun missingPlanGroupsItsSessionsWithinEachDayAndPreservesBreaks() {
        val entries = listOf(entry(0, 5, planId = 99), entry(20, 30, planId = 99),
            entry(0, 1, planId = 99).copy(dateEpochDay = 2))
        val result = StudyTimeline.build(listOf(plan(99).copy(dateEpochDay = 0)), entries)
        assertEquals(listOf(1L, 2L), result.standalone.map { it.dateEpochDay })
        val firstDay = result.recorded.getValue(result.standalone.first().id)
        assertEquals(listOf(StudyInterval(0, 5), StudyInterval(20, 30)), firstDay.intervals)
        assertEquals(15 * 60_000L, firstDay.millis)
    }

    @Test fun keepsShortStudyAndIgnoresNonStudyAndInvalidRows() {
        val valid = entry(1439, 1440).copy(recordedMillis = 5_000)
        val entries = listOf(valid, entry(1439, 1441), entry(20, 20),
            entry(360, 400).copy(category = ActivityCategory.REST))
        val result = StudyTimeline.build(emptyList(), entries)
        assertEquals(1, result.standalone.size)
        assertEquals(5_000L, result.recorded.values.single().millis)
    }

    private fun plan(id: Long = 1) = ActivityEntity(id = id, title = "chemistry", dateEpochDay = 1,
        startMinute = 360, endMinute = 480, category = ActivityCategory.STUDY, subject = "chemistry")

    private fun entry(start: Int, end: Int, planId: Long? = null) =
        TimeEntryEntity(activityId = planId, title = "chemistry", dateEpochDay = 1,
            startMinute = start, endMinute = end, category = ActivityCategory.STUDY, subject = "chemistry")
}