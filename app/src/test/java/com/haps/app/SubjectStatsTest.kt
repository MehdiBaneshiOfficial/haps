package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.ExamEntity
import com.haps.app.data.ExamScoreEntity
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.ExamRecord
import com.haps.app.domain.SubjectStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectStatsTest {
    private fun act(id: Long, s: String, start: Int, end: Int, st: ActivityStatus, type: String? = null, q: Int? = null, day: Long = 10) =
        ActivityEntity(id, "x", dateEpochDay = day, startMinute = start, endMinute = end, category = ActivityCategory.STUDY,
            status = st, subject = s, taskType = type, quantity = q)

    @Test fun timerBeatsPlanAndUnlinkedDoneCounts() {
        val acts = listOf(
            act(1, "math", 0, 60, ActivityStatus.COMPLETED, "test", 20),
            act(2, "chemistry", 60, 120, ActivityStatus.COMPLETED),
            act(3, "physics", 120, 180, ActivityStatus.SKIPPED),
        )
        val entries = listOf(TimeEntryEntity(1, 1, "x", ActivityCategory.STUDY, 10, 0, 45))
        val r = SubjectStats.rows(acts, entries, 10, 10).associateBy { it.subjectId }
        assertEquals(45, r["math"]!!.actualMinutes)
        assertEquals(20, r["math"]!!.tests)
        assertEquals(60, r["chemistry"]!!.actualMinutes)
        assertEquals(0, r["physics"]!!.actualMinutes)
        assertEquals(60, r["physics"]!!.plannedMinutes)
    }

    @Test fun outOfRangeIgnored() {
        val r = SubjectStats.rows(listOf(act(1, "math", 0, 60, ActivityStatus.COMPLETED, day = 3)), emptyList(), 10, 12)
        assertTrue(r.isEmpty())
    }

    @Test fun neglectedFindsUntouchedFirst() {
        val acts = listOf(act(1, "math", 0, 300, ActivityStatus.COMPLETED), act(2, "chemistry", 300, 310, ActivityStatus.COMPLETED))
        val rows = SubjectStats.rows(acts, emptyList(), 10, 10)
        assertEquals(listOf("physics", "chemistry"), SubjectStats.neglected(rows, listOf("math", "chemistry", "physics")))
        assertTrue(SubjectStats.neglected(emptyList(), listOf("math")).isEmpty())
    }

    @Test fun trendAndChange() {
        val ex = listOf(
            ExamRecord(ExamEntity(2, "b", 20), listOf(ExamScoreEntity(0, 2, "math", 55))),
            ExamRecord(ExamEntity(1, "a", 5), listOf(ExamScoreEntity(0, 1, "math", 40), ExamScoreEntity(0, 1, "physics", 10))),
        )
        val t = SubjectStats.trend(ex, "math")
        assertEquals(listOf(40, 55), t.map { it.percent })
        assertEquals(15, SubjectStats.change(t))
        assertNull(SubjectStats.change(SubjectStats.trend(ex, "physics")))
    }

    @Test fun parsePercent() {
        assertEquals(45, SubjectStats.parsePercent("۴۵٪"))
        assertEquals(-12, SubjectStats.parsePercent("-۱۲"))
        assertNull(SubjectStats.parsePercent("120"))
        assertNull(SubjectStats.parsePercent("-34"))
        assertEquals(-33, SubjectStats.parsePercent("-۳۳"))
        assertNull(SubjectStats.parsePercent("abc"))
    }
}
