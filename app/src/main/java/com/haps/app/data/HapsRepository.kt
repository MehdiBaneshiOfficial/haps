package com.haps.app.data

import com.haps.app.domain.DailyProgress
import com.haps.app.domain.DaySummary
import com.haps.app.domain.GoalProgress
import com.haps.app.domain.ProgressCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

data class DayData(
    val date: LocalDate,
    val activities: List<ActivityEntity>,
    val goals: List<DailyGoalEntity>,
    val progress: DailyProgress,
    val goalProgress: GoalProgress,
)

class HapsRepository(db: HapsDatabase) {
    private val activityDao = db.activityDao()
    private val goalDao = db.goalDao()
    private val prefDao = db.preferenceDao()

    fun observeDay(date: LocalDate): Flow<DayData> =
        combine(
            activityDao.observeByDate(date.toEpochDay()),
            goalDao.observeByDate(date.toEpochDay()),
        ) { activities, goals ->
            DayData(
                date, activities, goals,
                ProgressCalculator.activities(activities),
                ProgressCalculator.goals(goals),
            )
        }

    /** Per-day summaries (only days that have data), newest first. */
    fun observeSummaries(from: LocalDate, to: LocalDate): Flow<List<DaySummary>> =
        combine(
            activityDao.observeRange(from.toEpochDay(), to.toEpochDay()),
            goalDao.observeRange(from.toEpochDay(), to.toEpochDay()),
        ) { activities, goals ->
            val byDayA = activities.groupBy { it.dateEpochDay }
            val byDayG = goals.groupBy { it.dateEpochDay }
            (byDayA.keys + byDayG.keys).sortedDescending().map { day ->
                DaySummary(
                    day,
                    ProgressCalculator.activities(byDayA[day].orEmpty()),
                    ProgressCalculator.goals(byDayG[day].orEmpty()),
                )
            }
        }

    suspend fun getActivity(id: Long) = activityDao.getById(id)

    suspend fun findOverlaps(date: LocalDate, start: Int, end: Int, excludeId: Long) =
        activityDao.findOverlapping(date.toEpochDay(), start, end, excludeId)

    suspend fun saveActivity(activity: ActivityEntity) {
        if (activity.id == 0L) activityDao.insert(activity) else activityDao.update(activity)
    }

    suspend fun deleteActivity(id: Long) = activityDao.deleteById(id)
    suspend fun setActivityStatus(id: Long, status: ActivityStatus) = activityDao.updateStatus(id, status.name)

    suspend fun saveGoal(goal: DailyGoalEntity) {
        if (goal.id == 0L) goalDao.insert(goal) else goalDao.update(goal)
    }

    suspend fun deleteGoal(id: Long) = goalDao.deleteById(id)
    suspend fun setGoalCompleted(id: Long, completed: Boolean) = goalDao.setCompleted(id, completed)

    fun observePreference(key: String): Flow<String?> = prefDao.observe(key)
    suspend fun setPreference(key: String, value: String) = prefDao.upsert(UserPreferenceEntity(key, value))
}
