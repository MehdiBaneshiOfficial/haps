package com.haps.app

import com.haps.app.domain.*
import org.junit.Assert.*
import org.junit.Test

class AdaptiveCoachTest {
    @Test fun urgentMessageRetainsPriorityAndNoHistoryRetainsBaseline() {
        val messages = listOf(
            CoachMessage("urgent", 95, CoachMood.FOCUSED, "", ""),
            CoachMessage("a", 61, CoachMood.HAPPY, "", ""),
            CoachMessage("b", 42, CoachMood.HAPPY, "", ""),
        )
        assertEquals(messages, AdaptiveCoach.order(messages, emptyList(), 70, 2))
        val feedback = (62L..69L).map { CoachExperience(it, "b", 2, CoachFeedback.HELPFUL) }
        val result = AdaptiveCoach.order(messages, feedback, 70, 2)
        assertEquals("urgent", result.first().key)
        assertEquals(result, AdaptiveCoach.order(messages, feedback, 70, 2))
        assertEquals(messages, AdaptiveCoach.order(messages, feedback, 70, 1))
    }

    @Test fun masteryRespondsToEvidence() {
        val educated = TopicMastery.update(null, true)
        val afterMistake = TopicMastery.update(educated, false)
        assertTrue(educated > 0.25)
        assertTrue(afterMistake < educated)
    }

    @Test fun recallEasySchedulesLaterAndLapseReducesStability() {
        val easy = AdaptiveReview.rate(null, RecallGrade.EASY, 100)
        val again = AdaptiveReview.rate(null, RecallGrade.AGAIN, 100)
        assertTrue(easy.due > again.due)
        val lapse = AdaptiveReview.rate(easy, RecallGrade.AGAIN, easy.due)
        assertTrue(lapse.stability < easy.stability)
        assertTrue(lapse.due > easy.due)
    }

    @Test fun adaptiveReviewsSkipFullDayAndKeepLegacyOffsets() {
        val next = ReviewPlanner.next(100) { day ->
            ReviewPlanner.Day(emptyList(), if (day == 100L) 3 else 0)
        }
        assertEquals(101L, next?.day)
        assertEquals(listOf(101L, 103L, 107L, 130L),
            ReviewPlanner.plan(100, 900, 45) { ReviewPlanner.Day(emptyList(), 0) }.map { it.day })
    }

    @Test fun completionModelLearnsFromResolvedBlocksAndAbstainsWithSparseData() {
        val morning = StudyBlockFeatures(480, 25, "math")
        val night = StudyBlockFeatures(1320, 60, "math")
        val examples = List(12) { StudyOutcome(morning, true) } + List(12) { StudyOutcome(night, false) }
        assertNull(BlockCompletionModel.estimate(examples.take(3), morning))
        assertTrue(BlockCompletionModel.estimate(examples, morning)!! > BlockCompletionModel.estimate(examples, night)!!)
    }

    @Test fun changeDetectionRequiresAnObservedBaseline() {
        assertFalse(AdaptiveCoach.slowing(List(7) { 0 }, List(7) { 0 }))
        assertTrue(AdaptiveCoach.slowing(List(7) { 45 }, List(7) { 15 }))
    }
    @Test fun routineFilterNeedsBaselineAndRecoversAfterStudyResumes() {
        val baseline = List(7) { 50 }
        assertNull(StudyRoutineFilter.belowRoutine(List(7) { 0 }, listOf(0)))
        val drop = StudyRoutineFilter.belowRoutine(baseline, List(4) { 10 })!!
        val recovered = StudyRoutineFilter.belowRoutine(baseline, listOf(10, 10, 50, 50, 50))!!
        assertTrue(drop > 0.65)
        assertTrue(recovered < drop)
    }

    @Test fun rescueLengthUsesObservedOutcomesAndHasABaseline() {
        val short = StudyBlockFeatures(480, 15, "math")
        val long = StudyBlockFeatures(480, 45, "math")
        val examples = List(8) { StudyOutcome(short, true) } + List(8) { StudyOutcome(long, false) }
        assertEquals(20, StudyBlockPreference.rescueMinutes(emptyList()))
        assertEquals(15, StudyBlockPreference.rescueMinutes(examples))
    }
}
