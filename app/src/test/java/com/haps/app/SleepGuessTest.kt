package com.haps.app

import com.haps.app.domain.SleepGuess
import com.haps.app.domain.SleepWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SleepGuessTest {
    private val z = ZoneId.of("Asia/Tehran")
    private fun t(day: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, day, h, m).atZone(z).toInstant().toEpochMilli()

    @Test fun lastUsePlus15ToFirstUse() {
        val ev = listOf(t(10, 22, 0), t(10, 23, 30), t(10, 23, 40), t(11, 7, 5), t(11, 7, 8))
        val w = SleepGuess.guess(ev, t(11, 7, 10), z)!!
        assertEquals(t(10, 23, 55), w.sleepMs)
        assertEquals(t(11, 7, 5), w.wakeMs)
    }

    @Test fun nightGlanceIgnored() {
        val ev = listOf(t(10, 23, 40), t(11, 3, 0), t(11, 3, 1), t(11, 7, 0))
        val w = SleepGuess.guess(ev, t(11, 7, 5), z)!!
        assertEquals(t(10, 23, 55), w.sleepMs)
        assertEquals(t(11, 7, 0), w.wakeMs)
    }

    @Test fun afternoonNapIsNotTheNight() {
        val ev = listOf(t(11, 13, 0), t(11, 17, 0), t(11, 17, 5))
        assertNull(SleepGuess.guess(ev, t(11, 17, 10), z))
    }

    @Test fun splitAtMidnight() {
        val p = SleepGuess.pieces(SleepWindow(t(10, 23, 55), t(11, 7, 5)), z)
        assertEquals(2, p.size)
        assertEquals(23 * 60 + 55, p[0].second); assertEquals(1440, p[0].third)
        assertEquals(0, p[1].second); assertEquals(7 * 60 + 5, p[1].third)
    }
}
