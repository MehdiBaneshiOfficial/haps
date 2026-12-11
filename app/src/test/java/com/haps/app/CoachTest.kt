package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.Coach
import com.haps.app.domain.CoachAction
import com.haps.app.domain.CoachInput
import com.haps.app.domain.RunningTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CoachTest {
    private val now = LocalDateTime.of(2026, 12, 11, 16, 30)
    private val today = now.toLocalDate().toEpochDay()
    private val subs = listOf("math" to "ریاضی", "chemistry" to "شیمی")
    private fun input(acts: List<ActivityEntity> = emptyList(), timer: RunningTimer? = null) =
        CoachInput(now, acts, emptyList(), subs, emptyList(), 240, null, timer)

    @Test fun missedBlockComesFirstWithStart() {
        val a = ActivityEntity(7, "شیمی · ۲۰ تست", dateEpochDay = today, startMinute = 16 * 60, endMinute = 17 * 60,
            category = ActivityCategory.STUDY, subject = "chemistry")
        val top = Coach.analyze(input(listOf(a))).first()
        assertEquals("late_7", top.key)
        assertTrue(top.actions.first() is CoachAction.StartBlock)
    }

    @Test fun longSessionSuggestsBreak() {
        val ms = 1_000_000_000L
        val t = RunningTimer(null, "ریاضی", ActivityCategory.STUDY, ms, 60, ms + 110 * 60_000L)
        assertEquals("long_session", Coach.analyze(input(timer = t)).first().key)
    }

    @Test fun skippedSubjectGetsShorterBlock() {
        val skips = (1..3).map {
            ActivityEntity(it.toLong(), "x", dateEpochDay = today - it, startMinute = 600, endMinute = 690,
                category = ActivityCategory.STUDY, status = ActivityStatus.SKIPPED, subject = "math")
        }
        val m = Coach.analyze(input(skips)).first { it.key == "skip_math" }
        val plan = m.actions.first() as CoachAction.Plan
        assertTrue(plan.minutes < 90)
    }

    @Test fun alwaysSaysSomething() {
        assertTrue(Coach.analyze(input()).isNotEmpty())
    }
}
