package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.RecurrenceRuleEntity
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.DaySlice
import com.haps.app.domain.RecurrenceEngine
import com.haps.app.domain.SessionSplitter
import com.haps.app.domain.Weekdays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

// 2026-03-02 is a Monday.
private val MON = LocalDate.of(2026, 3, 2)

private fun rule(
    days: Set<DayOfWeek>, from: LocalDate = MON, until: LocalDate? = null, skip: String = "",
) = RecurrenceRuleEntity(
    id = 5, title = "زبان", startMinute = 480, endMinute = 540, category = ActivityCategory.STUDY,
    weekdayMask = Weekdays.mask(days), fromEpochDay = from.toEpochDay(), untilEpochDay = until?.toEpochDay(), skipDays = skip,
)

class WeekdaysTest {
    @Test fun `mask round trips and toggles`() {
        val m = Weekdays.mask(listOf(DayOfWeek.SATURDAY, DayOfWeek.MONDAY))
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), Weekdays.days(m))
        assertTrue(Weekdays.contains(m, DayOfWeek.SATURDAY))
        assertFalse(Weekdays.contains(m, DayOfWeek.FRIDAY))
        assertEquals(Weekdays.bit(DayOfWeek.MONDAY), Weekdays.toggle(m, DayOfWeek.SATURDAY))
        assertEquals(Weekdays.ALL, Weekdays.mask(DayOfWeek.entries))
    }

    @Test fun `persian order starts on Saturday and has seven distinct days`() {
        assertEquals(DayOfWeek.SATURDAY, Weekdays.persianOrder.first())
        assertEquals(DayOfWeek.FRIDAY, Weekdays.persianOrder.last())
        assertEquals(7, Weekdays.persianOrder.toSet().size)
    }
}

class RecurrenceTest {
    @Test fun `weekly rule yields only the chosen weekdays`() {
        val r = rule(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val days = RecurrenceEngine.occurrences(r, MON.toEpochDay(), MON.plusDays(13).toEpochDay()).map { LocalDate.ofEpochDay(it) }
        assertEquals(listOf(MON, MON.plusDays(2), MON.plusDays(7), MON.plusDays(9)), days)
    }

    @Test fun `occurrences never start before the rule and stop at until`() {
        val r = rule(DayOfWeek.entries.toSet(), from = MON.plusDays(3), until = MON.plusDays(5))
        val days = RecurrenceEngine.occurrences(r, MON.toEpochDay(), MON.plusDays(30).toEpochDay())
        assertEquals(listOf(MON.plusDays(3), MON.plusDays(4), MON.plusDays(5)).map { it.toEpochDay() }, days)
        assertTrue(RecurrenceEngine.occurrences(r, MON.plusDays(10).toEpochDay(), MON.plusDays(20).toEpochDay()).isEmpty())
    }

    @Test fun `skipped days are removed from the series`() {
        val r = RecurrenceEngine.withSkip(rule(setOf(DayOfWeek.MONDAY)), MON.plusDays(7).toEpochDay())
        val days = RecurrenceEngine.occurrences(r, MON.toEpochDay(), MON.plusDays(21).toEpochDay())
        assertEquals(listOf(MON, MON.plusDays(14), MON.plusDays(21)).map { it.toEpochDay() }, days)
        assertFalse(RecurrenceEngine.occursOn(r, MON.plusDays(7).toEpochDay()))
        assertTrue(RecurrenceEngine.occursOn(r, MON.plusDays(14).toEpochDay()))
    }

    @Test fun `withSkip keeps a sorted unique list and tolerates junk`() {
        var r = rule(setOf(DayOfWeek.MONDAY), skip = "30, x,10")
        r = RecurrenceEngine.withSkip(r, 20)
        r = RecurrenceEngine.withSkip(r, 20)
        assertEquals("10,20,30", r.skipDays)
        assertEquals(setOf(10L, 20L, 30L), RecurrenceEngine.skips(r))
    }

    @Test fun `generated activity copies the rule and links back to it`() {
        val a = RecurrenceEngine.toActivity(rule(setOf(DayOfWeek.MONDAY)), MON.toEpochDay())
        assertEquals(5L, a.ruleId)
        assertEquals(480, a.startMinute); assertEquals(540, a.endMinute)
        assertEquals(ActivityStatus.PENDING, a.status)
        assertFalse(a.ruleOverride)
        assertEquals(MON, a.date)
    }

    @Test fun `applying a changed rule updates content but keeps status and day`() {
        val a = RecurrenceEngine.toActivity(rule(setOf(DayOfWeek.MONDAY)), MON.toEpochDay()).copy(id = 9, status = ActivityStatus.COMPLETED)
        val changed = rule(setOf(DayOfWeek.MONDAY)).copy(title = "فرانسه", startMinute = 600, endMinute = 660)
        val b = RecurrenceEngine.applyRule(a, changed)
        assertEquals("فرانسه", b.title); assertEquals(600, b.startMinute); assertEquals(660, b.endMinute)
        assertEquals(ActivityStatus.COMPLETED, b.status); assertEquals(9L, b.id); assertEquals(a.dateEpochDay, b.dateEpochDay)
    }

    @Test fun `no weekdays means no occurrences`() {
        assertTrue(RecurrenceEngine.occurrences(rule(emptySet()), MON.toEpochDay(), MON.plusDays(30).toEpochDay()).isEmpty())
    }
}

class SessionSplitterTest {
    private fun t(d: Int, h: Int, m: Int, s: Int = 0) = LocalDateTime.of(2026, 3, d, h, m, s)

    @Test fun `same day session is one slice`() {
        assertEquals(listOf(DaySlice(LocalDate.of(2026, 3, 2).toEpochDay(), 540, 615)), SessionSplitter.split(t(2, 9, 0), t(2, 10, 15)))
    }

    @Test fun `session crossing midnight is split in two`() {
        val d = LocalDate.of(2026, 3, 2).toEpochDay()
        assertEquals(listOf(DaySlice(d, 1410, 1440), DaySlice(d + 1, 0, 45)), SessionSplitter.split(t(2, 23, 30), t(3, 0, 45)))
    }

    @Test fun `session ending exactly at midnight does not create an empty next day`() {
        val d = LocalDate.of(2026, 3, 2).toEpochDay()
        assertEquals(listOf(DaySlice(d, 1380, 1440)), SessionSplitter.split(t(2, 23, 0), t(3, 0, 0)))
    }

    @Test fun `multi-day session covers whole middle days`() {
        val d = LocalDate.of(2026, 3, 2).toEpochDay()
        assertEquals(
            listOf(DaySlice(d, 1320, 1440), DaySlice(d + 1, 0, 1440), DaySlice(d + 2, 0, 60)),
            SessionSplitter.split(t(2, 22, 0), t(4, 1, 0)),
        )
    }

    @Test fun `sessions under a minute and reversed ranges produce nothing`() {
        assertTrue(SessionSplitter.split(t(2, 9, 0, 0), t(2, 9, 0, 40)).isEmpty())
        assertTrue(SessionSplitter.split(t(2, 10, 0), t(2, 9, 0)).isEmpty())
    }

    @Test fun `time entry reports its length`() {
        assertEquals(75, TimeEntryEntity(title = "x", dateEpochDay = 1, startMinute = 540, endMinute = 615).minutes)
        assertNull(TimeEntryEntity(title = "x", dateEpochDay = 1, startMinute = 0, endMinute = 1).activityId)
    }
}
