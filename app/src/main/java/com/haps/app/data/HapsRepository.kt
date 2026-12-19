package com.haps.app.data

import androidx.room.withTransaction
import com.haps.app.domain.DailyProgress
import com.haps.app.domain.RecordedSlice
import com.haps.app.domain.StudyTimeline
import com.haps.app.domain.SubjectDef
import com.haps.app.domain.RecurrenceEngine
import com.haps.app.domain.RecoveryMove
import com.haps.app.domain.RecoveryPlanner
import com.haps.app.domain.DaySummary
import com.haps.app.domain.DayPlan
import com.haps.app.domain.PlanTask
import com.haps.app.domain.Recommendation
import com.haps.app.domain.RecommendationEngine
import com.haps.app.domain.TaskSpec
import com.haps.app.domain.GoalProgress
import com.haps.app.domain.History
import com.haps.app.domain.ProgressCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime

data class DayData(
    val date: LocalDate,
    val activities: List<ActivityEntity>,
    val goals: List<DailyGoalEntity>,
    val progress: DailyProgress,
    val goalProgress: GoalProgress,
)

/** One day, planned (activities) next to what really happened (time entries). */
data class PlanActual(val date: LocalDate, val activities: List<ActivityEntity>, val entries: List<TimeEntryEntity>)

/** Activities and time entries over a date range (used for daily / weekly statistics). */
data class RangeData(val from: LocalDate, val to: LocalDate, val activities: List<ActivityEntity>, val entries: List<TimeEntryEntity>)

class HapsRepository(val db: HapsDatabase) {
    private val activityDao = db.activityDao()
    private val ruleDao = db.ruleDao()
    private val entryDao = db.timeEntryDao()
    private val behaviorDao = db.behaviorDao()
    private val goalDao = db.goalDao()
    private val prefDao = db.preferenceDao()
    private val subjectDao = db.subjectDao()
    private val examDao = db.examDao()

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

    fun observePlanActual(date: LocalDate): Flow<PlanActual> =
        combine(
            activityDao.observeByDate(date.toEpochDay()),
            entryDao.observeByDate(date.toEpochDay()),
        ) { activities, entries -> PlanActual(date, activities, entries) }

    fun observeRange(from: LocalDate, to: LocalDate): Flow<RangeData> =
        combine(
            activityDao.observeRange(from.toEpochDay(), to.toEpochDay()),
            entryDao.observeRange(from.toEpochDay(), to.toEpochDay()),
        ) { activities, entries -> RangeData(from, to, activities, entries) }

    fun observeActivitiesRange(from: LocalDate, to: LocalDate): Flow<List<ActivityEntity>> =
        activityDao.observeRange(from.toEpochDay(), to.toEpochDay())

    /** Epoch days that have at least one activity (calendar dots). */
    fun observeActivityDays(from: LocalDate, to: LocalDate): Flow<Set<Long>> =
        activityDao.observeDaysWithActivities(from.toEpochDay(), to.toEpochDay()).map { it.toSet() }

    suspend fun pendingActivities(from: LocalDate, to: LocalDate) =
        activityDao.pendingInRange(from.toEpochDay(), to.toEpochDay())

    suspend fun getActivity(id: Long) = activityDao.getById(id)
    suspend fun minutesForActivity(id: Long) = entryDao.minutesForActivity(id)
    fun observeMinutesForActivity(id: Long) = entryDao.observeMinutesForActivity(id)
    fun observeBlockMinutes(from: LocalDate, to: LocalDate = from): Flow<Map<Long, Int>> =
        entryDao.observeBlockMinutes(from.toEpochDay(), to.toEpochDay()).map { rows -> rows.associate { it.activityId to it.minutes } }


    suspend fun moveActivity(id: Long, startMinute: Int, endMinute: Int) {
        val old = activityDao.getById(id)
        activityDao.updateTimes(id, startMinute, endMinute)
        if (old != null && old.startMinute != startMinute) log("MOVE", old, old.startMinute, startMinute)
    }

    suspend fun applyRecovery(
        moves: List<RecoveryMove>,
        undo: Boolean,
        runningId: () -> Long?,
    ): Boolean {
        if (moves.isEmpty()) return false
        val first = moves.minOf { minOf(it.original.dateEpochDay, it.slot.day) }
        val last = moves.maxOf { maxOf(it.original.dateEpochDay, it.slot.day) }
        return db.withTransaction {
            val current = activityDao.getRange(first, last)
            if (undo && moves.any { entryDao.hasWorkAfter(it.original.id, it.slot.day, it.slot.start) }) {
                return@withTransaction false
            }
            val logged = if (undo) emptyMap() else moves.associate { it.original.id to entryDao.minutesForActivity(it.original.id) }
            val now = LocalDateTime.now()
            if (!RecoveryPlanner.validate(moves, current, now.toLocalDate().toEpochDay(),
                    now.hour * 60 + now.minute, runningId(), undo, logged)
            ) return@withTransaction false
            moves.forEach { move ->
                val before = if (undo) move.updated() else move.original
                val after = if (undo) move.original else move.updated()
                activityDao.update(after)
                log(if (undo) "REPLAN_UNDO" else "REPLAN", after, before.startMinute, after.startMinute)
            }
            true
        }
    }

    suspend fun findOverlaps(date: LocalDate, start: Int, end: Int, excludeId: Long) =
        activityDao.findOverlapping(date.toEpochDay(), start, end, excludeId)

    /**
     * Saves an activity. Moving a rule occurrence to another day detaches it from the series
     * (the old day is skipped), so the series can never re-create it or collide with it.
     */
    suspend fun saveActivity(activity: ActivityEntity, book: SubjectDef? = null) = db.withTransaction {
        if (book != null) ensureSubject(book)
        if (activity.id == 0L) {
            activityDao.insert(activity)
        } else {
            val old = activityDao.getById(activity.id)
            var toSave = activity
            if (old?.ruleId != null && old.dateEpochDay != activity.dateEpochDay) {
                ruleDao.getById(old.ruleId)?.let { ruleDao.update(RecurrenceEngine.withSkip(it, old.dateEpochDay)) }
                toSave = activity.copy(ruleId = null, ruleOverride = false)
            }
            activityDao.update(toSave)
            if (old != null && old.subject != toSave.subject) entryDao.updateLinkedSubject(old.id, toSave.subject)
        }
        Unit
    }

    /** Deleting one occurrence of a series skips that day so it is not generated again. */
    /** Inserts a new block and returns its id (used to start a timer on a block made on the spot). */
    suspend fun addActivity(activity: ActivityEntity): Long = activityDao.insert(activity)

    suspend fun deleteActivity(id: Long) = db.withTransaction {
        val a = activityDao.getById(id)
        if (a != null) log("DELETE", a)
        if (a?.ruleId != null) {
            ruleDao.getById(a.ruleId)?.let { ruleDao.update(RecurrenceEngine.withSkip(it, a.dateEpochDay)) }
        }
        activityDao.deleteById(id)
    }

    suspend fun setActivityStatus(id: Long, status: ActivityStatus) {
        activityDao.updateStatus(id, status.name)
        activityDao.getById(id)?.let { log("STATUS", it, status.ordinal) }
    }

    /** Behaviour log: never allowed to break the user action it describes. */
    private suspend fun log(type: String, act: ActivityEntity, a: Int = 0, b: Int = 0) {
        try {
            behaviorDao.insert(BehaviorEventEntity(type = type, activityId = act.id, dateEpochDay = act.dateEpochDay,
                subject = act.subject, taskType = act.taskType, a = a, b = b))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) { /* the log is best-effort */ }
    }

    suspend fun behaviorSince(millis: Long) = behaviorDao.since(millis)
    suspend fun pruneBehavior(olderThanDays: Int = 180) =
        behaviorDao.prune(System.currentTimeMillis() - olderThanDays * 86_400_000L)

    // ----- Recurrence -----

    fun observeRules(): Flow<List<RecurrenceRuleEntity>> = ruleDao.observeAll()

    suspend fun getRule(id: Long) = ruleDao.getById(id)

    /** Creates the missing occurrences of every rule in [from]..[to]. Safe to call repeatedly. */
    suspend fun materialize(from: LocalDate, to: LocalDate) {
        val rules = ruleDao.getAll()
        if (rules.isEmpty()) return
        // Swiping through future years in the planner must not fill the database with occurrences years ahead.
        val limit = LocalDate.now().plusDays(MATERIALIZE_AHEAD_DAYS).toEpochDay()
        val end = minOf(to.toEpochDay(), limit)
        if (end < from.toEpochDay()) return
        db.withTransaction { rules.forEach { materializeRule(it, from.toEpochDay(), end) } }
    }

    private suspend fun materializeRule(rule: RecurrenceRuleEntity, fromDay: Long, toDay: Long) {
        val wanted = RecurrenceEngine.occurrences(rule, fromDay, toDay)
        if (wanted.isEmpty()) return
        val have = activityDao.daysForRule(rule.id, fromDay, toDay).toSet()
        val missing = wanted.filter { it !in have }.map { RecurrenceEngine.toActivity(rule, it) }
        if (missing.isNotEmpty()) activityDao.insertIgnore(missing)
    }

    /** Creates a series and its first occurrences up to [horizon]. Returns the rule id. */
    suspend fun createRule(rule: RecurrenceRuleEntity, horizon: LocalDate, book: SubjectDef? = null): Long = db.withTransaction {
        if (book != null) ensureSubject(book)
        val id = ruleDao.insert(rule.copy(id = 0))
        materializeRule(rule.copy(id = id), rule.fromEpochDay, horizon.toEpochDay())
        id
    }

    /**
     * "All days": applies [rule] to its not-yet-customized pending occurrences from [fromDay] on, removes those
     * that no longer match the weekdays, and creates new ones up to [horizon]. Past days and edited days stay.
     */
    suspend fun updateRuleFrom(rule: RecurrenceRuleEntity, fromDay: Long, horizon: LocalDate) = db.withTransaction {
        ruleDao.update(rule)
        val editable = activityDao.futureForRule(rule.id, fromDay)
            .filter { !it.ruleOverride && it.status == ActivityStatus.PENDING }
        val (keep, drop) = editable.partition { RecurrenceEngine.occursOn(rule, it.dateEpochDay) }
        if (drop.isNotEmpty()) activityDao.deleteByIds(drop.map { it.id })
        keep.forEach { activityDao.update(RecurrenceEngine.applyRule(it, rule)) }
        materializeRule(rule, fromDay, horizon.toEpochDay())
    }

    /**
     * "All days" edit from an occurrence: saves this occurrence as a normal (non-override) one and applies [rule]
     * to every later untouched occurrence.
     */
    suspend fun saveSeriesEdit(activity: ActivityEntity, rule: RecurrenceRuleEntity, horizon: LocalDate, book: SubjectDef? = null) = db.withTransaction {
        if (book != null) ensureSubject(book)
        activityDao.update(activity.copy(ruleOverride = false))
        updateRuleFrom(rule, activity.dateEpochDay, horizon)
    }

    /** "This and following days": ends the series at this occurrence and deletes the occurrence itself. */
    suspend fun deleteSeriesFrom(id: Long) = db.withTransaction {
        val a = activityDao.getById(id) ?: return@withTransaction
        val ruleId = a.ruleId
        if (ruleId != null) stopRuleFrom(ruleId, a.dateEpochDay)
        activityDao.deleteById(id)
    }

    /** Ends the series before [fromDay]; pending, untouched future occurrences are removed. */
    suspend fun stopRuleFrom(ruleId: Long, fromDay: Long) = db.withTransaction {
        val rule = ruleDao.getById(ruleId) ?: return@withTransaction
        ruleDao.update(rule.copy(untilEpochDay = fromDay - 1))
        val drop = activityDao.futureForRule(ruleId, fromDay).filter { !it.ruleOverride && it.status == ActivityStatus.PENDING }
        if (drop.isNotEmpty()) activityDao.deleteByIds(drop.map { it.id })
    }

    /** Deletes the series definition. Already generated activities stay as ordinary one-off activities. */
    suspend fun deleteRuleKeepingActivities(ruleId: Long) = db.withTransaction {
        activityDao.detachRule(ruleId)
        ruleDao.deleteById(ruleId)
    }

    // ----- Actual time (what really happened) -----

    fun observeEntries(from: LocalDate, to: LocalDate): Flow<List<TimeEntryEntity>> =
        entryDao.observeRange(from.toEpochDay(), to.toEpochDay())

    fun observeEntriesForDay(date: LocalDate): Flow<List<TimeEntryEntity>> = entryDao.observeByDate(date.toEpochDay())

    /** Idempotent across retries of the durable stop queue. Time and completion commit together. */
    suspend fun saveTimerResult(
        key: String, activityId: Long?, title: String, category: ActivityCategory,
        subject: String?, slices: List<RecordedSlice>, complete: Boolean,
    ): ActivityEntity? = db.withTransaction {
        if (entryDao.insertReceipt(TimerReceipt(key)) == -1L) return@withTransaction null
        val activity = activityId?.let { activityDao.getById(it) }
        if (slices.isNotEmpty()) {
            val entries = slices.map { slice ->
                val entry = TimeEntryEntity(activityId = activity?.id, title = title, category = category,
                    dateEpochDay = slice.epochDay, startMinute = slice.startMinute, endMinute = slice.endMinute,
                    subject = if (activity != null) activity.subject else subject, recordedMillis = slice.millis)
                if (activityId == null && category == ActivityCategory.STUDY) {
                    val overlapping = activityDao.findOverlapping(slice.epochDay, slice.startMinute, slice.endMinute, 0)
                    val plan = StudyTimeline.findPlan(entry, overlapping)
                    if (plan != null) entry.copy(activityId = plan.id, title = plan.title,
                        subject = plan.subject ?: entry.subject) else entry
                } else entry
            }
            entryDao.insertAll(entries)
            if (activity != null) log("TIMER", activity, activity.endMinute - activity.startMinute,
                (slices.sumOf { it.millis } / 60_000L).toInt())
        }
        if (complete && activity?.status == ActivityStatus.PENDING) {
            setActivityStatus(activity.id, ActivityStatus.COMPLETED)
            activity.copy(status = ActivityStatus.COMPLETED)
        } else null
    }

    suspend fun deleteEntry(id: Long) = entryDao.deleteById(id)

    suspend fun saveGoal(goal: DailyGoalEntity) {
        if (goal.id == 0L) goalDao.insert(goal) else goalDao.update(goal)
    }

    suspend fun deleteGoal(id: Long) = goalDao.deleteById(id)
    suspend fun setGoalCompleted(id: Long, completed: Boolean) = goalDao.setCompleted(id, completed)

    // Subjects (the user's own دروس)
    fun observeSubjects(): Flow<List<SubjectEntity>> = subjectDao.observeAll()

    /** Replaces the whole list (first-run setup). Existing activities keep their subject keys. */
    suspend fun replaceSubjects(list: List<SubjectEntity>) = db.withTransaction {
        subjectDao.clear(); subjectDao.insertAll(list)
    }

    suspend fun ensureSubject(book: SubjectDef) = db.withTransaction {
        subjectDao.insertIfMissing(SubjectEntity(book.id, book.name, book.color, subjectDao.maxOrder() + 1))
    }

    suspend fun addSubject(id: String, name: String, color: Int) {
        subjectDao.upsert(SubjectEntity(id, name, color, subjectDao.maxOrder() + 1))
    }

    suspend fun deleteSubject(id: String) = subjectDao.deleteById(id)

    /** Exams, newest first, each with its subject percents. */
    fun observeExams(): Flow<List<com.haps.app.domain.ExamRecord>> =
        combine(examDao.observeExams(), examDao.observeScores()) { exams, scores ->
            val byExam = scores.groupBy { it.examId }
            exams.map { com.haps.app.domain.ExamRecord(it, byExam[it.id].orEmpty()) }
        }

    suspend fun saveExam(exam: ExamEntity, scores: List<ExamScoreEntity>) = examDao.save(exam, scores)
    suspend fun deleteExam(id: Long) = examDao.deleteExam(id)

    fun observeStudyNotes() = prefDao.observeStudyNotes().map { rows ->
        rows.mapNotNull { runCatching { org.json.JSONObject(it) }.getOrNull() }
    }

    fun observePreference(key: String): Flow<String?> = prefDao.observe(key)
    suspend fun setPreference(key: String, value: String) = prefDao.upsert(UserPreferenceEntity(key, value))

    /** Past blocks and their timer minutes: everything the recommendation engine may learn from. */
    private suspend fun history() = History(
        activityDao.before(today()), entryDao.linkedBefore(today()), today(),
    )

    /**
     * Personalized duration for a block the user is planning, learned from their planned-vs-actual history.
     * Personal to this device's database; nothing is written.
     */
    suspend fun recommend(spec: TaskSpec): Recommendation = RecommendationEngine.recommend(spec, history())

    /** Fits a day's tasks into the time the user really gets through (see RecommendationEngine.planDay). */
    suspend fun planDay(tasks: List<PlanTask>, availableMinutes: Int): DayPlan =
        RecommendationEngine.planDay(tasks, availableMinutes, history())

    private fun today() = LocalDate.now().toEpochDay()

    private companion object {
        const val MATERIALIZE_AHEAD_DAYS = 800L
    }
}
