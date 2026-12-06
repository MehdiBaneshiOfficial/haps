package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.util.datesEndingAt
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import com.haps.app.util.persianDayInitial
import com.haps.app.util.persianDayName
import com.haps.app.util.strip
import com.haps.app.util.toPersianDigits
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DateUtilsTest {
    @Test fun `digits are converted to Persian`() {
        assertEquals("۱۴۰۵/۰۹/۱۵", "1405/09/15".toPersianDigits())
        assertEquals("۴۲", 42.fa())
    }

    @Test fun `minutes format as HH-mm including end of day`() {
        assertEquals("۰۹:۰۵", formatMinutes(545))
        assertEquals("۲۴:۰۰", formatMinutes(1440))
        assertEquals("۰۰:۰۰", formatMinutes(0))
    }

    @Test fun `week starts on Saturday in Persian naming`() {
        assertEquals("شنبه", persianDayName(DayOfWeek.SATURDAY))
        assertEquals("جمعه", persianDayName(DayOfWeek.FRIDAY))
        assertEquals("ش", persianDayInitial(DayOfWeek.SATURDAY))
        assertEquals(7, DayOfWeek.entries.map { persianDayName(it) }.toSet().size)
    }

    @Test fun `date ranges cross month boundaries`() {
        assertEquals(
            listOf(LocalDate.of(2026, 2, 27), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 2)),
            datesEndingAt(LocalDate.of(2026, 3, 2), 4),
        )
    }

    @Test fun `date ranges cross year boundaries`() {
        assertEquals(
            listOf(LocalDate.of(2026, 12, 30), LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 2)),
            datesEndingAt(LocalDate.of(2027, 1, 2), 4),
        )
    }

    @Test fun `date strip is centered on the selected day`() {
        val s = strip(LocalDate.of(2026, 12, 31))
        assertEquals(7, s.size)
        assertEquals(LocalDate.of(2026, 12, 31), s[3])
        assertEquals(LocalDate.of(2027, 1, 3), s.last())
    }

    @Test fun `stored epoch day maps back to the same calendar date`() {
        val d = LocalDate.of(2024, 2, 29)
        val a = ActivityEntity(title = "t", dateEpochDay = d.toEpochDay(), startMinute = 0, endMinute = 60, category = ActivityCategory.STUDY)
        assertEquals(d, a.date)
        assertEquals(d.plusDays(1), LocalDate.ofEpochDay(a.dateEpochDay + 1))
    }
}
