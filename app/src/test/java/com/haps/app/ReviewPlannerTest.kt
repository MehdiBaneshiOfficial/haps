package com.haps.app

import com.haps.app.domain.ReviewPlanner
import com.haps.app.domain.ReviewPlanner.Day
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewPlannerTest {
    @Test fun spacedAndAvoidsBusyAndFullDays() {
        val slots = ReviewPlanner.plan(100, 600, 60) { d ->
            when (d) {
                101L -> Day(listOf(600 to 660), 0)
                103L -> Day(emptyList(), ReviewPlanner.MAX_PER_DAY)
                else -> Day(emptyList(), 0)
            }
        }
        assertEquals(listOf(101L, 104L, 107L, 130L), slots.map { it.day })
        assertEquals(660, slots[0].start)
        assertEquals(20, slots[0].end - slots[0].start)
    }
}
