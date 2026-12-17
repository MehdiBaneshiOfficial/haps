package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.Coach
import com.haps.app.domain.CoachAction
import com.haps.app.domain.CoachInput
import com.haps.app.domain.RunningTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun at(hour: Int, minute: Int, goal: Int = 240, acts: List<ActivityEntity> = emptyList()) =
        CoachInput(
            LocalDateTime.of(2026, 12, 11, hour, minute),
            acts, emptyList(), subs, emptyList(), goal, null, null,
        )

    private fun block(id: Long, start: Int, end: Int, title: String = "فیزیک") =
        ActivityEntity(id, title, dateEpochDay = LocalDateTime.of(2026, 12, 11, 0, 0).toLocalDate().toEpochDay(),
            startMinute = start, endMinute = end, category = ActivityCategory.STUDY, subject = "math")

    @Test fun unreachableGoalDoesNotPromiseIt() {
        // 19:00, nothing planned, 4 hours until 23:00, 6-hour goal still untouched.
        val pace = Coach.analyze(at(19, 0, goal = 360)).first { it.key == "goal_pace" }
        assertFalse(pace.text.contains("می‌رسی"))
        assertTrue(pace.text.contains("جا نمی‌شه"))
        val plan = pace.actions.first() as CoachAction.Plan
        assertTrue(plan.minutes <= 60)
        assertTrue(plan.start + plan.minutes <= 23 * 60)
    }

    @Test fun reachableGoalStillSaysSo() {
        val pace = Coach.analyze(at(19, 0, goal = 180)).first { it.key == "goal_pace" }
        assertTrue(pace.text.contains("می‌رسی"))
        assertEquals(60, (pace.actions.first() as CoachAction.Plan).minutes)
    }

    @Test fun suggestedPartStopsBeforeTheNextBlock() {
        val pace = Coach.analyze(at(19, 0, goal = 360, acts = listOf(block(3, 19 * 60 + 20, 20 * 60 + 20)))).first { it.key == "goal_pace" }
        val plan = pace.actions.first() as CoachAction.Plan
        assertEquals(20, plan.minutes)
        assertFalse(plan.start < 19 * 60 + 20 && plan.start + plan.minutes > 19 * 60 + 20)
    }

    @Test fun imminentBlockBeatsAnImpossibleGoal() {
        val msgs = Coach.analyze(at(19, 0, goal = 360, acts = listOf(block(3, 19 * 60 + 10, 21 * 60))))
        assertTrue(msgs.none { it.key == "goal_pace" })
        assertEquals("soon_3", msgs.first().key)
        assertTrue(msgs.none { it.actions.any { a -> a is CoachAction.Plan } })
    }

    @Test fun nextPartMovesOffAnOccupiedSlot() {
        val today = LocalDateTime.of(2026, 12, 11, 15, 50).toLocalDate().toEpochDay()
        val past = ActivityEntity(1, "شیمی", dateEpochDay = today - 1, startMinute = 0, endMinute = 300,
            category = ActivityCategory.STUDY, status = ActivityStatus.COMPLETED, subject = "chemistry")
        val busy = block(2, 16 * 60, 18 * 60)
        val msg = Coach.analyze(at(15, 50, acts = listOf(past, busy)).copy(entries = listOf(
            TimeEntryEntity(activityId = past.id, title = past.title, category = ActivityCategory.STUDY,
                dateEpochDay = past.dateEpochDay, startMinute = past.startMinute, endMinute = past.endMinute),
        ))).first { it.key == "neglect_math" }
        val plan = msg.actions.first() as CoachAction.Plan
        assertEquals(18 * 60, plan.start)
        assertEquals(45, plan.minutes)
    }

    @Test fun nextPartIsOmittedWhenTheDayIsFull() {
        val today = LocalDateTime.of(2026, 12, 11, 15, 50).toLocalDate().toEpochDay()
        val past = ActivityEntity(1, "شیمی", dateEpochDay = today - 1, startMinute = 0, endMinute = 300,
            category = ActivityCategory.STUDY, status = ActivityStatus.COMPLETED, subject = "chemistry")
        val busy = block(2, 16 * 60, 24 * 60)
        val msg = Coach.analyze(at(15, 50, acts = listOf(past, busy)).copy(entries = listOf(
            TimeEntryEntity(activityId = past.id, title = past.title, category = ActivityCategory.STUDY,
                dateEpochDay = past.dateEpochDay, startMinute = past.startMinute, endMinute = past.endMinute),
        ))).first { it.key == "neglect_math" }
        assertTrue(msg.actions.isEmpty())
        assertFalse(msg.text.contains("بذارم"))
    }

    @Test fun blockStartingThisMinuteIsNotCalledOneMinuteAway() {
        val now = LocalDateTime.of(2026, 12, 11, 16, 0)
        val today = now.toLocalDate().toEpochDay()
        val a = ActivityEntity(9, "شیمی", dateEpochDay = today, startMinute = 16 * 60, endMinute = 17 * 60,
            category = ActivityCategory.STUDY, subject = "chemistry")
        val top = Coach.analyze(CoachInput(now, listOf(a), emptyList(), subs, emptyList(), 0, null, null)).first()
        assertEquals("soon_9", top.key)
        assertTrue(top.text.contains("الان"))
        assertFalse(top.text.contains("دقیقه دیگه"))
    }
    @Test fun checkingOffAPlanDoesNotInventStudyTime() {
        val done = block(3, 10 * 60, 14 * 60).copy(status = ActivityStatus.COMPLETED)
        assertFalse(Coach.analyze(input(listOf(done))).any { it.key == "goal_done" })
    }

}
