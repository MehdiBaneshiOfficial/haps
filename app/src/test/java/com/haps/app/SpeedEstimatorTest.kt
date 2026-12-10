package com.haps.app

import com.haps.app.data.SpeedSample
import com.haps.app.domain.SpeedEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedEstimatorTest {
    private fun s(min: Int, day: Long, q: Int = 20) = SpeedSample("chemistry", "test", q, day, min)

    @Test fun noData_usesPrior() {
        val e = SpeedEstimator.estimate("chemistry", "test", emptyList())
        assertEquals(SpeedEstimator.prior("chemistry", "test"), e.minutesPerUnit, 1e-9)
        assertEquals(0, e.samples)
    }

    @Test fun slowUser_movesTowardRealSpeed() {
        val e = SpeedEstimator.estimate("chemistry", "test", (1L..6L).map { s(90, it) })
        assertTrue(e.minutesPerUnit > 3.5 && e.minutesPerUnit < 4.5)
        assertTrue(e.personal)
    }

    @Test fun outlierIsClipped() {
        val normal = (1L..5L).map { s(60, it) }
        val e = SpeedEstimator.estimate("chemistry", "test", normal + s(900, 6))
        assertTrue(e.minutesPerUnit < 5.0)
    }
}
