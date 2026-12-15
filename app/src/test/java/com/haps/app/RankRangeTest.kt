package com.haps.app

import com.haps.app.domain.MonthCalendar
import com.haps.app.domain.RankPeriod
import com.haps.app.domain.RankRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RankRangeTest {
    // Gregorian stand-in for the Jalali calendar: the file under test only needs *a* month calendar.
    private val cal = MonthCalendar(
        monthStart = { it.withDayOfMonth(1) },
        addMonths = { d, n -> d.plusMonths(n.toLong()) },
        daysInMonth = { it.lengthOfMonth() },
    )

    @Test fun `day is one day`() {
        val d = LocalDate.of(2026, 12, 15)
        assertEquals(d.toEpochDay() to d.toEpochDay(), RankRange.bounds(RankPeriod.DAY, d, cal))
    }

    @Test fun `week runs Saturday to Friday`() {
        val tue = LocalDate.of(2026, 12, 15)
        val (a, b) = RankRange.bounds(RankPeriod.WEEK, tue, cal)
        assertEquals(DayOfWeek.SATURDAY, LocalDate.ofEpochDay(a).dayOfWeek)
        assertEquals(DayOfWeek.FRIDAY, LocalDate.ofEpochDay(b).dayOfWeek)
        assertEquals(LocalDate.of(2026, 12, 12), LocalDate.ofEpochDay(a))
        assertEquals(6L, b - a)
    }

    @Test fun `saturday starts its own week and friday ends it`() {
        val sat = LocalDate.of(2026, 12, 12)
        assertEquals(sat, RankRange.weekStart(sat))
        assertEquals(sat, RankRange.weekStart(LocalDate.of(2026, 12, 18)))
        assertEquals(LocalDate.of(2026, 12, 19), RankRange.weekStart(LocalDate.of(2026, 12, 19)))
    }

    @Test fun `month bounds come from the calendar`() {
        val (a, b) = RankRange.bounds(RankPeriod.MONTH, LocalDate.of(2026, 2, 10), cal)
        assertEquals(LocalDate.of(2026, 2, 1).toEpochDay(), a)
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), b)
    }

    @Test fun `shift moves whole periods both ways and past today`() {
        val d = LocalDate.of(2026, 12, 15)
        assertEquals(LocalDate.of(2026, 12, 14), RankRange.shift(RankPeriod.DAY, d, -1, cal))
        assertEquals(LocalDate.of(2026, 12, 22), RankRange.shift(RankPeriod.WEEK, d, 1, cal))
        assertEquals(LocalDate.of(2027, 1, 15), RankRange.shift(RankPeriod.MONTH, d, 1, cal))
    }

    @Test fun `window never exceeds what the server accepts`() {
        val d = LocalDate.of(2026, 1, 31)
        for (p in RankPeriod.values()) {
            val (a, b) = RankRange.bounds(p, d, cal)
            assertTrue(b >= a && b - a <= 40)
        }
    }

    @Test fun `containsToday`() {
        val today = LocalDate.of(2026, 12, 15)
        assertTrue(RankRange.containsToday(RankPeriod.WEEK, LocalDate.of(2026, 12, 12), today, cal))
        assertFalse(RankRange.containsToday(RankPeriod.DAY, LocalDate.of(2026, 12, 14), today, cal))
        assertTrue(RankRange.containsToday(RankPeriod.MONTH, LocalDate.of(2026, 12, 1), today, cal))
    }
}
