package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.EstimateBias
import com.haps.app.domain.PlanTask
import com.haps.app.domain.RecommendationEngine
import com.haps.app.domain.History
import com.haps.app.domain.TaskSpec
import com.haps.app.domain.Trend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {
    private val today = 100L

    private fun block(
        day: Long, planned: Int = 60, actual: Int? = 60, status: ActivityStatus = ActivityStatus.COMPLETED,
        category: ActivityCategory = ActivityCategory.WORK, subject: String? = null, taskType: String? = null, quantity: Int? = null,
    ): Pair<ActivityEntity, List<TimeEntryEntity>> {
        val a = ActivityEntity(id = day + 1, title = "t", dateEpochDay = day, startMinute = 600, endMinute = 600 + planned,
            category = category, status = status, subject = subject, taskType = taskType, quantity = quantity)
        val entries = if (actual == null) emptyList() else listOf(
            TimeEntryEntity(activityId = a.id, title = "t", category = category, dateEpochDay = day, startMinute = 600, endMinute = 600 + actual),
        )
        return a to entries
    }

    /** [samples]: day to (planned, actual, status). */
    private fun history(vararg samples: Pair<Long, Triple<Int, Int, ActivityStatus>>, extra: List<Pair<ActivityEntity, List<TimeEntryEntity>>> = emptyList()): History {
        val rows = samples.map { (day, s) -> block(day, s.first, s.second, s.third) } + extra
        return History(rows.map { it.first }, rows.flatMap { it.second }, today)
    }

    private fun spec(planned: Int = 60, category: ActivityCategory = ActivityCategory.WORK) = TaskSpec(category, plannedMinutes = planned)

    @Test fun newUser_fallsBackToPlannedLength() {
        val r = RecommendationEngine.recommend(spec(45), History(emptyList(), emptyList(), today))
        assertEquals(45, r.minutes)
        assertEquals(1.0, r.factor, 1e-9)
        assertEquals(0, r.samples)
        assertEquals(EstimateBias.INSUFFICIENT, r.bias)
        assertTrue(!r.personal)
        assertNull(r.completionRate)
    }

    @Test fun noPlannedLength_usesCategoryDefault() {
        assertEquals(480, RecommendationEngine.recommend(TaskSpec(ActivityCategory.SLEEP), History(emptyList(), emptyList(), today)).minutes)
        assertEquals(60, RecommendationEngine.recommend(TaskSpec(ActivityCategory.WORK), History(emptyList(), emptyList(), today)).minutes)
    }

    @Test fun newUser_structuredBlockUsesSpeedPrior() {
        val r = RecommendationEngine.recommend(TaskSpec(ActivityCategory.STUDY, "chemistry", "test", 20, 30), History(emptyList(), emptyList(), today))
        assertEquals(55, r.minutes)
    }

    @Test fun consistentlyUnderestimatedTasks_getLonger() {
        val h = history(*(1L..8L).map { it to Triple(60, 90, ActivityStatus.COMPLETED) }.toTypedArray())
        val r = RecommendationEngine.recommend(spec(), h)
        assertTrue("minutes ${r.minutes}", r.minutes in 80..95)
        assertEquals(EstimateBias.UNDER_PLANNED, r.bias)
        assertTrue(r.personal)
        assertTrue(r.trend == Trend.STABLE || r.trend == Trend.UNKNOWN)
    }

    @Test fun consistentlyOverestimatedTasks_getShorter() {
        val h = history(*(1L..8L).map { it to Triple(60, 30, ActivityStatus.COMPLETED) }.toTypedArray())
        val r = RecommendationEngine.recommend(spec(), h)
        assertTrue("minutes ${r.minutes}", r.minutes in 33..40)
        assertEquals(EstimateBias.OVER_PLANNED, r.bias)
    }

    @Test fun accurateUser_keepsPlannedLength() {
        val h = history(*(1L..8L).map { it to Triple(60, 60, ActivityStatus.COMPLETED) }.toTypedArray())
        val r = RecommendationEngine.recommend(spec(), h)
        assertEquals(60, r.minutes)
        assertEquals(EstimateBias.ACCURATE, r.bias)
    }

    @Test fun outlier_isClipped() {
        val normal = (1L..8L).map { it to Triple(60, 60, ActivityStatus.COMPLETED) }
        val r = RecommendationEngine.recommend(spec(), history(*normal.toTypedArray(), 9L to Triple(60, 400, ActivityStatus.COMPLETED)))
        // Without clipping this history would read as 12 / 9 = 1.33.
        assertTrue("factor ${r.factor}", r.factor < 1.15)
    }

    @Test fun singleObservation_doesNotSwingTheEstimate() {
        val r = RecommendationEngine.recommend(spec(), history(1L to Triple(60, 240, ActivityStatus.COMPLETED)))
        assertTrue("factor ${r.factor}", r.factor in 1.3..1.7)
        assertEquals(EstimateBias.INSUFFICIENT, r.bias)
    }

    @Test fun incompleteSessions_areIgnored() {
        val r = RecommendationEngine.recommend(
            spec(), history(1L to Triple(60, 10, ActivityStatus.PENDING), 2L to Triple(60, 45, ActivityStatus.PENDING)),
        )
        assertEquals(1.0, r.factor, 1e-9)
        assertEquals(0, r.samples)
    }

    @Test fun fragmentTimerOnCompletedBlock_isIgnored() {
        val r = RecommendationEngine.recommend(spec(), history(1L to Triple(120, 10, ActivityStatus.COMPLETED)))
        assertEquals(0, r.samples)
    }

    @Test fun workedThroughSlotWithoutFinishing_countsAsOverrun() {
        val r = RecommendationEngine.recommend(spec(), history(*(1L..4L).map { it to Triple(60, 95, ActivityStatus.PENDING) }.toTypedArray()))
        assertTrue(r.factor > 1.3)
    }

    @Test fun skippedBlocksAndFutureAndToday_areNotLearnedFrom() {
        val r = RecommendationEngine.recommend(
            spec(), history(1L to Triple(60, 120, ActivityStatus.SKIPPED), 100L to Triple(60, 120, ActivityStatus.COMPLETED),
                101L to Triple(60, 120, ActivityStatus.COMPLETED)),
        )
        assertEquals(0, r.samples)
    }

    @Test fun newTaskType_inheritsFromSameSubject() {
        val rows = (1L..8L).map { block(it, 60, 120, subject = "math", taskType = "test", quantity = 20, category = ActivityCategory.STUDY) }
        val target = TaskSpec(ActivityCategory.STUDY, "math", "lesson", 60)
        val r = RecommendationEngine.recommend(target, History(rows.map { it.first }, rows.flatMap { it.second }, today))
        assertTrue("factor ${r.factor}", r.factor in 1.2..1.8)
    }

    @Test fun unrelatedCategory_getsOnlyAGlobalNudge() {
        val rows = (1L..8L).map { block(it, 60, 120, category = ActivityCategory.WORK) }
        val r = RecommendationEngine.recommend(TaskSpec(ActivityCategory.EXERCISE, plannedMinutes = 45), History(rows.map { it.first }, rows.flatMap { it.second }, today))
        assertTrue("factor ${r.factor}", r.factor in 1.2..1.5)
    }

    @Test fun structuredBlock_learnsMinutesPerUnit() {
        val rows = (1L..6L).map { block(it, 50, 90, subject = "chemistry", taskType = "test", quantity = 20, category = ActivityCategory.STUDY) }
        val h = History(rows.map { it.first }, rows.flatMap { it.second }, today)
        val r = RecommendationEngine.recommend(TaskSpec(ActivityCategory.STUDY, "chemistry", "test", 20, 50), h)
        assertTrue("minutes ${r.minutes}", r.minutes in 80..100)
        // Twice the work, twice the time.
        assertTrue(RecommendationEngine.recommend(TaskSpec(ActivityCategory.STUDY, "chemistry", "test", 40, 50), h).minutes in 160..200)
    }

    @Test fun adaptsWhenPerformanceChanges() {
        val older = (1L..6L).map { it to Triple(60, 120, ActivityStatus.COMPLETED) }
        val newer = (30L..35L).map { it to Triple(60, 60, ActivityStatus.COMPLETED) }
        val r = RecommendationEngine.recommend(spec(), history(*older.toTypedArray(), *newer.toTypedArray()))
        assertTrue("factor ${r.factor}", r.factor < 1.3)
        assertEquals(Trend.FASTER, r.trend)
    }

    @Test fun inconsistentHistory_isTrustedLess() {
        val steady = (1L..6L).map { it to Triple(60, 90, ActivityStatus.COMPLETED) }
        val mixed = listOf(30, 60, 90, 120, 150, 0 + 90).mapIndexed { i, m -> (i + 1L) to Triple(60, m, ActivityStatus.COMPLETED) }
        val steadyR = RecommendationEngine.recommend(spec(), history(*steady.toTypedArray()))
        val mixedR = RecommendationEngine.recommend(spec(), history(*mixed.toTypedArray()))
        assertTrue("steady ${steadyR.factor} mixed ${mixedR.factor}", mixedR.factor < steadyR.factor - 0.03)
    }

    @Test fun completionRate_usesTheMostSpecificGroupWithEnoughData() {
        val rows = (1L..4L).map { block(it, 60, null, if (it < 3L) ActivityStatus.COMPLETED else ActivityStatus.SKIPPED, subject = "math") } +
            (1L..8L).map { block(it, 60, null, ActivityStatus.COMPLETED, category = ActivityCategory.EXERCISE) }
        val r = RecommendationEngine.recommend(TaskSpec(ActivityCategory.WORK, "math", null), History(rows.map { it.first }, emptyList(), today))
        assertEquals(0.5f, r.completionRate!!, 1e-6f)
    }

    @Test fun planDay_respectsDeadlinePriorityAndAvailableTime() {
        val h = History(emptyList(), emptyList(), today)
        val a = PlanTask(TaskSpec(plannedMinutes = 60, priority = 1))
        val urgent = PlanTask(TaskSpec(plannedMinutes = 60, priority = 0, deadlineEpochDay = today))
        val important = PlanTask(TaskSpec(plannedMinutes = 60, priority = 5))
        val plan = RecommendationEngine.planDay(listOf(a, urgent, important), 180, h)
        assertEquals(listOf(urgent, important, a), plan.scheduled.map { it.task })
        assertEquals(180, plan.budgetMinutes)

        val small = RecommendationEngine.planDay(listOf(a, urgent, important), 130, h)
        assertEquals(listOf(urgent, important), small.scheduled.map { it.task })
        assertEquals(listOf(a), small.deferred)
        // Nothing due was left out; a task without a deadline is never reported as missed.
        assertTrue(small.missedDeadlines(today).isEmpty())
    }

    @Test fun planDay_usesPersonalizedLengths() {
        val rows = (1L..6L).map { block(it, 60, 90) }
        val h = History(rows.map { it.first }, rows.flatMap { it.second }, today)
        val plan = RecommendationEngine.planDay((1..2).map { PlanTask(TaskSpec(plannedMinutes = 60)) }, 180, h)
        // Two 60-minute blocks are planned at about 72 minutes each.
        assertTrue("used ${plan.usedMinutes}", plan.usedMinutes in 140..180)
    }

    @Test fun history_isNeverModified() {
        val (a, e) = block(1L, 60, 90)
        val acts = listOf(a); val entries = e.toList()
        RecommendationEngine.recommend(spec(), History(acts, entries, today))
        RecommendationEngine.planDay(listOf(PlanTask(spec())), 120, History(acts, entries, today))
        assertEquals(listOf(a), acts)
        assertEquals(e, entries)
    }

    @Test fun planDay_keepsFixedBlocks_evenWhenTheyExceedTheBudget() {
        val h = History(emptyList(), emptyList(), today)
        val sleep = PlanTask(TaskSpec(ActivityCategory.SLEEP, plannedMinutes = 480), fixed = true)
        val task = PlanTask(TaskSpec(plannedMinutes = 60))
        val plan = RecommendationEngine.planDay(listOf(task, sleep), 300, h)
        assertEquals(listOf(sleep), plan.scheduled.map { it.task })
        assertEquals(listOf(task), plan.deferred)
    }

    @Test fun planDay_lightensTheLoadForLowCompletion() {
        val acts = (90L..99L).map { block(it, 60, null, if (it <= 94L) ActivityStatus.COMPLETED else ActivityStatus.SKIPPED).first }
        val h = History(acts, emptyList(), today)
        val tasks = (1..4).map { PlanTask(TaskSpec(plannedMinutes = 60)) }
        val plan = RecommendationEngine.planDay(tasks, 240, h)
        assertEquals(192, plan.budgetMinutes)
        assertEquals(3, plan.scheduled.size)
    }
}
