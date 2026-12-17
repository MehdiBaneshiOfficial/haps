package com.haps.app

import com.haps.app.domain.StudyPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudyPlannerTest {
    @Test fun startsFromHabitAndMovesOnlyWhenReached() {
        assertNull(StudyPlanner.start(listOf(60, 60), 240))
        assertEquals(75, StudyPlanner.start(List(7) { 65 }, 240)?.target)
        assertNull(StudyPlanner.adjust(75, 240, List(6) { 80 }))
        assertEquals(90, StudyPlanner.adjust(75, 240, List(7) { 80 })?.target)
        assertEquals(60, StudyPlanner.adjust(75, 240, List(7) { 0 })?.target)
        assertNull(StudyPlanner.adjust(75, 240, listOf(80, 80, 80, 0, 0, 0, 0)))
        assertEquals(60, StudyPlanner.adjust(75, 60, emptyList())?.target)
    }
}
