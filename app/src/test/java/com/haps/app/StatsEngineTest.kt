package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.StatsEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StatsEngineTest {
    private val d0 = LocalDate.of(2026, 12, 5) // a Saturday
    private fun e(day: LocalDate, s: Int, e: Int, cat: ActivityCategory = ActivityCategory.STUDY, act: Long? = null) =
        TimeEntryEntity(activityId = act, title = "x", category = cat, dateEpochDay = day.toEpochDay(), startMinute = s, endMinute = e)

    @Test fun doneBlockWithLogIsNotCountedTwice() {
        val a = ActivityEntity(id = 7, title = "t", dateEpochDay = d0.toEpochDay(), startMinute = 600, endMinute = 660, status = ActivityStatus.COMPLETED)
        val spans = StatsEngine.spans(listOf(a), listOf(e(d0, 600, 650, act = 7)))
        assertEquals(50, StatsEngine.total(spans))
    }

    @Test fun hourlySplitsAcrossHours() {
        val h = StatsEngine.hourly(StatsEngine.spans(emptyList(), listOf(e(d0, 590, 670))))
        assertEquals(10, h[9]); assertEquals(60, h[10]); assertEquals(10, h[11])
    }

    @Test fun weekStartsOnSaturday() {
        assertEquals(0, StatsEngine.weekIndex(d0))
        assertEquals(6, StatsEngine.weekIndex(d0.plusDays(6)))
    }

    @Test fun streaksCountBackFromToday() {
        val entries = listOf(0, 1, 2, 4, 5).map { e(d0.plusDays(it.toLong()), 0, 30) }
        val s = StatsEngine.streaks(StatsEngine.spans(emptyList(), entries), d0.plusDays(6))
        assertEquals(2, s.current); assertEquals(3, s.longest)
    }

    @Test fun futurePendingIsNotMissed() {
        val acts = listOf(
            ActivityEntity(title = "a", dateEpochDay = d0.toEpochDay(), startMinute = 0, endMinute = 60, status = ActivityStatus.COMPLETED),
            ActivityEntity(title = "b", dateEpochDay = d0.toEpochDay(), startMinute = 900, endMinute = 960),
        )
        val p = StatsEngine.plan(acts, d0, d0, d0, nowMinute = 600)
        assertEquals(1, p.total); assertEquals(1f, p.rate)
    }

    @Test fun sessionBuckets() {
        val b = StatsEngine.sessionBuckets(StatsEngine.spans(emptyList(), listOf(e(d0, 0, 10), e(d0, 60, 100), e(d0, 200, 320))))
        assertEquals(listOf(1, 0, 1, 0, 1), b.toList())
    }
}
