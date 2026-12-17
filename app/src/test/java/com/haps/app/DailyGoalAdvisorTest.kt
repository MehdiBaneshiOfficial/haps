package com.haps.app

import com.haps.app.domain.DailyGoalAdvisor
import com.haps.app.domain.DailyGoalAdvisor.Record
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyGoalAdvisorTest {
    private fun s(h: List<Record>) = DailyGoalAdvisor.suggest(h, 1, 120, 480).minutes

    @Test fun learnsFromChoiceAndRealStudy() {
        assertEquals(120, s(emptyList()))
        assertEquals(135, s(List(5) { Record(2, 240, 90) }))   // آرمان بالا، اجرا پایین
        assertEquals(195, s(List(5) { Record(2, 180, 180) }))  // به قولش عمل کرده
        assertEquals(75, s(List(3) { Record(1, 120, 60) }))
    }
}
