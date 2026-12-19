package com.haps.app

import com.haps.app.domain.PhoneBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneBudgetTest {
    @Test fun highBaselineGetsAModerateFirstReduction() {
        val plan = PhoneBudget.next(10, mapOf(8L to 720, 9L to 720), null)
        assertEquals(720, plan.baseline)
        assertEquals(645, plan.budget)
    }

    @Test fun twoObservedDaysAdvanceOneStepAndTodayCannotAdvanceItAgain() {
        val initial = PhoneBudget.Plan(10, 720, 645)
        assertEquals(initial, PhoneBudget.next(11, mapOf(10L to 620, 11L to 580), initial))
        val next = PhoneBudget.next(12, mapOf(10L to 620, 11L to 580), initial)
        assertEquals(585, next.budget)
        assertEquals(next, PhoneBudget.next(12, mapOf(10L to 620, 11L to 580, 12L to 500), next))
    }

    @Test fun overshootingHoldsTheTargetAndHighUsageStopsAtTwoHours() {
        val initial = PhoneBudget.Plan(10, 720, 150)
        assertEquals(initial, PhoneBudget.next(12, mapOf(10L to 330, 11L to 330), initial))
        val nearFloor = initial.copy(budget = 124)
        assertEquals(120, PhoneBudget.next(12, mapOf(10L to 123, 11L to 115), nearFloor).budget)
    }

    @Test fun learningWaitsForTwoPastDaysAndThenUsesLowUsage() {
        val early = PhoneBudget.next(10, mapOf(9L to 45, 10L to 50), null)
        assertEquals(0, early.baseline)
        val learned = PhoneBudget.next(11, mapOf(9L to 45, 10L to 50), early)
        assertTrue(learned.budget in 15 until 47)
    }

    @Test fun visitOptionsRespectRemainingQuotaAndSessionLimit() {
        assertEquals(emptyList<Int>(), PhoneBudget.visitOptions(0, 20))
        assertEquals(listOf(3), PhoneBudget.visitOptions(3, 10))
        assertEquals(listOf(5, 10, 15), PhoneBudget.visitOptions(120, 15))
    }
}