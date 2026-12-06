package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.DailyGoalEntity
import com.haps.app.domain.ActivityError
import com.haps.app.domain.ActivityValidator
import com.haps.app.domain.OverlapDetector
import com.haps.app.domain.ProgressCalculator
import com.haps.app.domain.TimelineLayout
import com.haps.app.domain.Upcoming
import com.haps.app.domain.withStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun act(
    id: Long, start: Int, end: Int,
    status: ActivityStatus = ActivityStatus.PENDING,
) = ActivityEntity(id = id, title = "a$id", dateEpochDay = 20_000, startMinute = start, endMinute = end, category = ActivityCategory.WORK, status = status)

class ProgressTest {
    @Test fun `empty day has zero progress and no errors`() {
        val p = ProgressCalculator.activities(emptyList())
        assertEquals(0, p.total); assertEquals(0, p.percent); assertEquals(0f, p.fraction, 0f)
    }

    @Test fun `counts every status and rounds percent`() {
        val list = listOf(
            act(1, 0, 60, ActivityStatus.COMPLETED),
            act(2, 60, 120, ActivityStatus.PENDING),
            act(3, 120, 180, ActivityStatus.SKIPPED),
        )
        val p = ProgressCalculator.activities(list)
        assertEquals(3, p.total); assertEquals(1, p.completed); assertEquals(1, p.skipped); assertEquals(1, p.pending)
        assertEquals(33, p.percent)
    }

    @Test fun `two of three is 67 percent and all done is 100`() {
        val two = listOf(act(1, 0, 60, ActivityStatus.COMPLETED), act(2, 60, 120, ActivityStatus.COMPLETED), act(3, 120, 180))
        assertEquals(67, ProgressCalculator.activities(two).percent)
        assertEquals(100, ProgressCalculator.activities(two.take(2)).percent)
    }

    @Test fun `skipped activities stay in the denominator`() {
        val list = listOf(act(1, 0, 60, ActivityStatus.COMPLETED), act(2, 60, 120, ActivityStatus.SKIPPED))
        assertEquals(50, ProgressCalculator.activities(list).percent)
    }

    @Test fun `goal progress handles empty and mixed lists`() {
        assertEquals(0, ProgressCalculator.goals(emptyList()).percent)
        val goals = listOf(
            DailyGoalEntity(id = 1, title = "g1", dateEpochDay = 1, isCompleted = true),
            DailyGoalEntity(id = 2, title = "g2", dateEpochDay = 1),
        )
        assertEquals(50, ProgressCalculator.goals(goals).percent)
    }
}

class ValidationTest {
    @Test fun `valid range passes`() = assertNull(ActivityValidator.validate("مطالعه", 540, 600))

    @Test fun `end of day 24-00 is allowed`() = assertNull(ActivityValidator.validate("x", 1380, 1440))

    @Test fun `blank title rejected`() = assertEquals(ActivityError.EMPTY_TITLE, ActivityValidator.validate("  ", 0, 60))

    @Test fun `end before start rejected`() = assertEquals(ActivityError.END_NOT_AFTER_START, ActivityValidator.validate("x", 600, 540))

    @Test fun `zero length rejected`() = assertEquals(ActivityError.END_NOT_AFTER_START, ActivityValidator.validate("x", 600, 600))

    @Test fun `out of range rejected`() {
        assertEquals(ActivityError.TIME_OUT_OF_RANGE, ActivityValidator.validate("x", -1, 60))
        assertEquals(ActivityError.TIME_OUT_OF_RANGE, ActivityValidator.validate("x", 1440, 1441))
        assertEquals(ActivityError.TIME_OUT_OF_RANGE, ActivityValidator.validate("x", 60, 1500))
    }
}

class OverlapTest {
    @Test fun `adjacent ranges do not overlap`() = assertTrue(!OverlapDetector.overlaps(0, 60, 60, 120))

    @Test fun `partial and contained ranges overlap`() {
        assertTrue(OverlapDetector.overlaps(0, 90, 60, 120))
        assertTrue(OverlapDetector.overlaps(0, 240, 60, 120))
    }

    @Test fun `conflicts ignore the activity being edited`() {
        val others = listOf(act(1, 60, 120), act(2, 200, 260))
        assertEquals(listOf(1L), OverlapDetector.conflicts(90, 150, others).map { it.id })
        assertTrue(OverlapDetector.conflicts(90, 150, others, excludeId = 1).isEmpty())
    }
}

class StatusTest {
    @Test fun `status changes keep every other field and can return to pending`() {
        val a = act(7, 60, 120)
        val done = a.withStatus(ActivityStatus.COMPLETED)
        assertEquals(ActivityStatus.COMPLETED, done.status)
        assertEquals(a.copy(status = ActivityStatus.COMPLETED), done)
        assertEquals(ActivityStatus.SKIPPED, done.withStatus(ActivityStatus.SKIPPED).status)
        assertEquals(a, done.withStatus(ActivityStatus.PENDING))
    }

    @Test fun `upcoming lists only pending unfinished activities in order`() {
        val list = listOf(
            act(1, 60, 120, ActivityStatus.COMPLETED),
            act(2, 600, 660),
            act(3, 480, 540),
            act(4, 0, 30),
            act(5, 700, 760, ActivityStatus.SKIPPED),
        )
        assertEquals(listOf(3L, 2L), Upcoming.pick(list, nowMinute = 300).map { it.id })
        assertEquals(listOf(2L), Upcoming.pick(list, nowMinute = 540).map { it.id })
    }
}

class TimelineLayoutTest {
    @Test fun `separate activities each use a single lane`() {
        val r = TimelineLayout.lanes(listOf(act(1, 0, 60), act(2, 60, 120)))
        assertTrue(r.all { it.lane == 0 && it.laneCount == 1 })
    }

    @Test fun `overlapping activities share the width and none is dropped`() {
        val r = TimelineLayout.lanes(listOf(act(1, 0, 60), act(2, 30, 90), act(3, 60, 120), act(4, 600, 660)))
        assertEquals(4, r.size)
        val byId = r.associateBy { it.activity.id }
        assertEquals(2, byId.getValue(1).laneCount)
        assertEquals(0, byId.getValue(1).lane); assertEquals(1, byId.getValue(2).lane); assertEquals(0, byId.getValue(3).lane)
        assertEquals(1, byId.getValue(4).laneCount)
    }
}
