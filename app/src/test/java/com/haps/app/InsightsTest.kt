package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.CalendarGrid
import com.haps.app.domain.CategoryStats
import com.haps.app.domain.DayAnalysis
import com.haps.app.domain.ReminderPlanner
import com.haps.app.domain.Span
import com.haps.app.domain.TimerMath
import com.haps.app.util.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

// 2026-03-02 is a Monday.
private val D = LocalDate.of(2026, 3, 2)

private fun act(
    id: Long, start: Int, end: Int, cat: ActivityCategory = ActivityCategory.STUDY,
    status: ActivityStatus = ActivityStatus.PENDING, day: LocalDate = D,
) = ActivityEntity(id = id, title = "a$id", dateEpochDay = day.toEpochDay(), startMinute = start, endMinute = end, category = cat, status = status)

private fun entry(start: Int, end: Int, cat: ActivityCategory = ActivityCategory.STUDY, activityId: Long? = null) =
    TimeEntryEntity(activityId = activityId, title = "t", category = cat, dateEpochDay = D.toEpochDay(), startMinute = start, endMinute = end)

class CalendarGridTest {
    @Test fun `week is saturday first`() {
        assertEquals(0, CalendarGrid.column(DayOfWeek.SATURDAY))
        assertEquals(1, CalendarGrid.column(DayOfWeek.SUNDAY))
        assertEquals(6, CalendarGrid.column(DayOfWeek.FRIDAY))
        assertEquals(LocalDate.of(2026, 2, 28), CalendarGrid.weekStart(D))
        val w = CalendarGrid.week(D)
        assertEquals(7, w.size)
        assertEquals(DayOfWeek.SATURDAY, w.first().dayOfWeek)
        assertEquals(DayOfWeek.FRIDAY, w.last().dayOfWeek)
        assertTrue(D in w)
    }

    @Test fun `saturday is its own week start`() {
        val sat = LocalDate.of(2026, 2, 28)
        assertEquals(sat, CalendarGrid.weekStart(sat))
    }

    @Test fun `month grid pads to full weeks`() {
        val cells = CalendarGrid.monthCells(D, 5) // starts on Monday -> two leading blanks
        assertEquals(7, cells.size)
        assertNull(cells[0]); assertNull(cells[1])
        assertEquals(D, cells[2]); assertEquals(D.plusDays(4), cells[6])
        val sat = LocalDate.of(2026, 2, 28)
        val full = CalendarGrid.monthCells(sat, 30)
        assertEquals(35, full.size)
        assertEquals(sat, full[0])
        assertEquals(5, full.count { it == null })
    }
}

class CategoryStatsTest {
    @Test fun `planned keeps skipped, completed counts only done, actual comes from entries`() {
        val acts = listOf(
            act(1, 480, 540, status = ActivityStatus.COMPLETED),
            act(2, 600, 630),
            act(3, 700, 760, ActivityCategory.WORK, ActivityStatus.SKIPPED),
        )
        val entries = listOf(entry(480, 525), entry(900, 920, ActivityCategory.REST))
        val s = CategoryStats.compute(acts, entries)
        assertEquals(listOf(ActivityCategory.STUDY, ActivityCategory.WORK, ActivityCategory.REST), s.map { it.category })
        val study = s[0]
        assertEquals(90, study.plannedMinutes); assertEquals(60, study.completedMinutes); assertEquals(45, study.actualMinutes)
        assertEquals(60f / 90f, study.completedFraction, 0.0001f)
        assertEquals(0.5f, study.actualFraction, 0.0001f)
        assertEquals(60, s[1].plannedMinutes); assertEquals(0, s[1].completedMinutes)
        assertEquals(0f, s[2].completedFraction, 0f)
        assertEquals(20, s[2].actualMinutes)
    }

    @Test fun `actual fraction is capped and categories without data are dropped`() {
        val s = CategoryStats.compute(listOf(act(1, 0, 30)), listOf(entry(0, 90)))
        assertEquals(1, s.size)
        assertEquals(1f, s[0].actualFraction, 0f)
    }

    @Test fun `actual per activity only counts linked entries`() {
        val m = CategoryStats.actualByActivity(listOf(entry(0, 30, activityId = 7), entry(40, 50, activityId = 7), entry(60, 70)))
        assertEquals(mapOf(7L to 40), m)
    }
}

class DayAnalysisTest {
    private val spans = listOf(Span(60, 120), Span(100, 200), Span(300, 360))

    @Test fun `overlapping and touching spans merge`() {
        assertEquals(listOf(Span(60, 200), Span(300, 360)), DayAnalysis.merge(spans))
        assertEquals(listOf(Span(0, 90)), DayAnalysis.merge(listOf(Span(0, 60), Span(60, 90))))
        assertEquals(200, DayAnalysis.trackedMinutes(spans))
    }

    @Test fun `gaps cover the untracked time up to the limit`() {
        assertEquals(listOf(Span(0, 60), Span(200, 300), Span(360, 1440)), DayAnalysis.gaps(spans))
        assertEquals(listOf(Span(0, 60), Span(200, 300), Span(360, 400)), DayAnalysis.gaps(spans, 400))
        assertEquals(listOf(Span(0, 30)), DayAnalysis.gaps(spans, 30))
        assertTrue(DayAnalysis.gaps(spans, 0).isEmpty())
        assertEquals(listOf(Span(0, 1440)), DayAnalysis.gaps(emptyList()))
    }
}

class TimerMathTest {
    @Test fun `remaining goes negative after the plan`() {
        assertEquals(900L, TimerMath.remainingSeconds(25, 600))
        assertEquals(-100L, TimerMath.remainingSeconds(25, 1600))
    }

    @Test fun `progress is clamped`() {
        assertEquals(0.5f, TimerMath.progress(10, 300), 0.0001f)
        assertEquals(1f, TimerMath.progress(10, 9999), 0f)
        assertEquals(0f, TimerMath.progress(0, 10), 0f)
    }

    @Test fun `warning lead depends on the length`() {
        assertEquals(300, TimerMath.warnLeadSeconds(30))
        assertEquals(60, TimerMath.warnLeadSeconds(10))
        assertEquals(0, TimerMath.warnLeadSeconds(3))
    }

    @Test fun `clock format`() {
        assertEquals("۰۱:۰۵", TimerMath.formatClock(65))
        assertEquals("۱:۰۲:۰۵", TimerMath.formatClock(3725))
        assertEquals("۰۰:۱۰", TimerMath.formatClock(-10))
    }

    @Test fun `duration format`() {
        assertEquals("۰ دقیقه", formatDuration(0))
        assertEquals("۴۵ دقیقه", formatDuration(45))
        assertEquals("۱ ساعت", formatDuration(60))
        assertEquals("۲ ساعت و ۱۵ دقیقه", formatDuration(135))
    }
}

class ReminderPlannerTest {
    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 3, 2, h, m)
    private val list = listOf(
        act(1, 480, 540),
        act(2, 480, 540, status = ActivityStatus.COMPLETED),
        act(3, 600, 660),
    )

    @Test fun `trigger is start minus lead, even across midnight`() {
        assertEquals(at(7, 55), ReminderPlanner.triggerAt(list[0], 5))
        assertEquals(LocalDateTime.of(2026, 3, 1, 23, 50), ReminderPlanner.triggerAt(act(9, 0, 30), 10))
    }

    @Test fun `next is strictly after now and ignores finished activities`() {
        assertEquals(1L, ReminderPlanner.next(list, 5, at(7, 0))?.activityId)
        assertEquals(3L, ReminderPlanner.next(list, 5, at(7, 55))?.activityId)
        assertNull(ReminderPlanner.next(list, 5, at(9, 55)))
    }

    @Test fun `due covers the half-open window`() {
        assertEquals(listOf(1L), ReminderPlanner.due(list, 5, at(7, 50), at(8, 0)).map { it.activityId })
        assertTrue(ReminderPlanner.due(list, 5, at(7, 55), at(8, 0)).isEmpty())
        assertEquals(listOf(1L, 3L), ReminderPlanner.due(list, 5, at(7, 0), at(10, 0)).map { it.activityId })
        assertEquals(listOf(1L), ReminderPlanner.due(list, 0, at(7, 59), at(8, 0)).map { it.activityId })
    }
}
