package com.haps.app

import com.haps.app.domain.SleepPlanner
import com.haps.app.domain.SleepPlanner.Night
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepPlannerTest {
    private fun n(vararg beds: Int) = beds.mapIndexed { i, b -> Night(100L + i, b) }
    private val goal = 23 * 60

    @Test fun startsOneStepBeforeHabit() {
        assertNull(SleepPlanner.start(n(60, 60, 60), goal))
        assertEquals(45, SleepPlanner.start(n(60, 60, 60, 60), goal)?.target)
        assertNull(SleepPlanner.start(n(1350, 1350, 1350, 1350), goal))
    }

    @Test fun movesOnlyWhenReached() {
        assertNull(SleepPlanner.adjust(45, goal, 100, n(45, 45)))
        assertEquals(30, SleepPlanner.adjust(45, goal, 100, n(45, 50, 180))?.target)
        assertNull(SleepPlanner.adjust(45, goal, 100, n(75, 80, 75)))
        assertEquals(60, SleepPlanner.adjust(45, goal, 100, n(150, 160, 150))?.target)
        assertNull(SleepPlanner.adjust(goal, goal, 100, n(1370, 1380, 1375)))
    }
}
