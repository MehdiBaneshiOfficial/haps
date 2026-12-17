package com.haps.app

import com.haps.app.domain.RoutineAdvisor
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutineAdvisorTest {
    @Test fun avoidsBusyTimeAndExistingRoutines() {
        val all = RoutineAdvisor.suggest(emptyList(), listOf(1140 to 1200), 420, 1380)
        assertEquals(listOf(1120, 1020).size, all.size)
        assertEquals(true, all.first().start + 20 <= 1140 || all.first().start >= 1200)
        assertEquals(listOf("exercise"), RoutineAdvisor.suggest(listOf("زبان روزانه"), emptyList(), null, null).map { it.idea.id })
        assertEquals(0, RoutineAdvisor.suggest(emptyList(), listOf(0 to 1440), null, null).size)
    }
}
