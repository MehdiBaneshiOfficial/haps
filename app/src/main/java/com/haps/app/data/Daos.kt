package com.haps.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activities WHERE dateEpochDay = :day ORDER BY startMinute, endMinute, id")
    fun observeByDate(day: Long): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE dateEpochDay BETWEEN :from AND :to")
    fun observeRange(from: Long, to: Long): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE dateEpochDay BETWEEN :from AND :to")
    suspend fun getRange(from: Long, to: Long): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun getById(id: Long): ActivityEntity?

    @Query(
        "SELECT * FROM activities WHERE dateEpochDay = :day AND id != :excludeId " +
            "AND startMinute < :end AND endMinute > :start ORDER BY startMinute"
    )
    suspend fun findOverlapping(day: Long, start: Int, end: Int, excludeId: Long): List<ActivityEntity>

    @Insert suspend fun insert(activity: ActivityEntity): Long
    @Update suspend fun update(activity: ActivityEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(activities: List<ActivityEntity>)

    @Query("SELECT dateEpochDay FROM activities WHERE ruleId = :ruleId AND dateEpochDay BETWEEN :from AND :to")
    suspend fun daysForRule(ruleId: Long, from: Long, to: Long): List<Long>

    @Query("SELECT * FROM activities WHERE ruleId = :ruleId AND dateEpochDay >= :fromDay")
    suspend fun futureForRule(ruleId: Long, fromDay: Long): List<ActivityEntity>

    @Query("DELETE FROM activities WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE activities SET ruleId = NULL, ruleOverride = 0 WHERE ruleId = :ruleId")
    suspend fun detachRule(ruleId: Long)

    @Query("DELETE FROM activities WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM activities WHERE dateEpochDay BETWEEN :from AND :to AND status = 'PENDING'")
    suspend fun pendingInRange(from: Long, to: Long): List<ActivityEntity>

    @Query("SELECT DISTINCT dateEpochDay FROM activities WHERE dateEpochDay BETWEEN :from AND :to")
    fun observeDaysWithActivities(from: Long, to: Long): Flow<List<Long>>

    /** Drag-move / resize. A series occurrence becomes an override so rule-wide edits leave it alone. */
    @Query("UPDATE activities SET startMinute = :start, endMinute = :end, ruleOverride = CASE WHEN ruleId IS NULL THEN 0 ELSE 1 END WHERE id = :id")
    suspend fun updateTimes(id: Long, start: Int, end: Int)

    @Query("UPDATE activities SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    /** Everything before [day]; the recommendation engine learns from past blocks only. */
    @Query("SELECT * FROM activities WHERE dateEpochDay < :day")
    suspend fun before(day: Long): List<ActivityEntity>
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM daily_goals WHERE dateEpochDay = :day ORDER BY id")
    fun observeByDate(day: Long): Flow<List<DailyGoalEntity>>

    @Query("SELECT * FROM daily_goals WHERE dateEpochDay BETWEEN :from AND :to")
    fun observeRange(from: Long, to: Long): Flow<List<DailyGoalEntity>>

    @Insert suspend fun insert(goal: DailyGoalEntity): Long
    @Update suspend fun update(goal: DailyGoalEntity)

    @Query("DELETE FROM daily_goals WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE daily_goals SET isCompleted = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)
}

@Dao
interface PreferenceDao {
    @Query("SELECT prefValue FROM user_preferences WHERE prefKey GLOB 'study.result.*' ORDER BY prefKey")
    fun observeStudyNotes(): Flow<List<String>>

    @Query("SELECT prefValue FROM user_preferences WHERE prefKey = :key")
    fun observe(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: UserPreferenceEntity)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM recurrence_rules ORDER BY startMinute, id")
    fun observeAll(): Flow<List<RecurrenceRuleEntity>>

    @Query("SELECT * FROM recurrence_rules")
    suspend fun getAll(): List<RecurrenceRuleEntity>

    @Query("SELECT * FROM recurrence_rules WHERE id = :id")
    suspend fun getById(id: Long): RecurrenceRuleEntity?

    @Insert suspend fun insert(rule: RecurrenceRuleEntity): Long
    @Update suspend fun update(rule: RecurrenceRuleEntity)

    @Query("DELETE FROM recurrence_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

data class BlockMinutes(val activityId: Long, val minutes: Int)

@Dao
interface TimeEntryDao {
    @Query("SELECT * FROM time_entries WHERE dateEpochDay = :day ORDER BY startMinute, id")
    fun observeByDate(day: Long): Flow<List<TimeEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReceipt(receipt: TimerReceipt): Long

    @Query("SELECT COALESCE(SUM(COALESCE(recordedMillis, MAX(0, endMinute - startMinute) * 60000)), 0) / 60000 FROM time_entries WHERE activityId = :id")
    suspend fun minutesForActivity(id: Long): Int

    @Query("SELECT t.activityId AS activityId, SUM(COALESCE(t.recordedMillis, MAX(0, t.endMinute - t.startMinute) * 60000)) / 60000 AS minutes " +
        "FROM time_entries t JOIN activities a ON a.id = t.activityId WHERE a.dateEpochDay BETWEEN :from AND :to GROUP BY t.activityId")
    fun observeBlockMinutes(from: Long, to: Long): Flow<List<BlockMinutes>>

    @Query("SELECT COALESCE(SUM(COALESCE(recordedMillis, MAX(0, endMinute - startMinute) * 60000)), 0) / 60000 " +
        "FROM time_entries WHERE activityId = :id")
    fun observeMinutesForActivity(id: Long): Flow<Int>

    @Query("UPDATE time_entries SET subject = :subject WHERE activityId = :id")
    suspend fun updateLinkedSubject(id: Long, subject: String?)


    @Query("SELECT * FROM time_entries WHERE dateEpochDay BETWEEN :from AND :to ORDER BY dateEpochDay, startMinute")
    fun observeRange(from: Long, to: Long): Flow<List<TimeEntryEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM time_entries WHERE activityId = :id AND " +
        "(dateEpochDay > :day OR (dateEpochDay = :day AND endMinute > :start)))")
    suspend fun hasWorkAfter(id: Long, day: Long, start: Int): Boolean

    @Insert suspend fun insertAll(entries: List<TimeEntryEntity>)

    /** Learning samples: structured study blocks with their real timer minutes (non-timer blocks excluded). */
    @Query(
        "SELECT a.subject AS subject, a.taskType AS taskType, a.quantity AS quantity, " +
            "a.dateEpochDay AS dateEpochDay, SUM(t.endMinute - t.startMinute) AS actualMinutes " +
            "FROM activities a JOIN time_entries t ON t.activityId = a.id " +
            "WHERE a.subject IS NOT NULL AND a.taskType IS NOT NULL AND a.quantity > 0 " +
            "GROUP BY a.id ORDER BY a.dateEpochDay"
    )
    suspend fun learningSamples(): List<SpeedSample>

    /** Timer minutes that belong to a planned block, before [day]. */
    @Query("SELECT * FROM time_entries WHERE activityId IS NOT NULL AND dateEpochDay < :day")
    suspend fun linkedBefore(day: Long): List<TimeEntryEntity>

    @Query("DELETE FROM time_entries WHERE id = :id")
    suspend fun deleteById(id: Long)
}

data class SpeedSample(
    val subject: String,
    val taskType: String,
    val quantity: Int,
    val dateEpochDay: Long,
    val actualMinutes: Int,
)

@Dao
interface BehaviorDao {
    @Insert suspend fun insert(e: BehaviorEventEntity)

    @Query("SELECT * FROM behavior_events WHERE atMillis >= :since ORDER BY atMillis")
    suspend fun since(since: Long): List<BehaviorEventEntity>

    /** Keeps the log bounded on-device. */
    @Query("DELETE FROM behavior_events WHERE atMillis < :before")
    suspend fun prune(before: Long)
}

@Dao
interface SubjectDao {
    @Query("SELECT * FROM subjects ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<SubjectEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM subjects")
    suspend fun maxOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(subject: SubjectEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(subject: SubjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(subjects: List<SubjectEntity>)

    @Query("DELETE FROM subjects")
    suspend fun clear()

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
abstract class ExamDao {
    @Query("SELECT * FROM exams ORDER BY dateEpochDay DESC, id DESC")
    abstract fun observeExams(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exam_scores")
    abstract fun observeScores(): Flow<List<ExamScoreEntity>>

    @Insert abstract suspend fun insertExam(exam: ExamEntity): Long
    @Insert abstract suspend fun insertScores(scores: List<ExamScoreEntity>)

    @Query("DELETE FROM exam_scores WHERE examId = :id")
    abstract suspend fun deleteScores(id: Long)

    @Query("DELETE FROM exams WHERE id = :id")
    abstract suspend fun deleteExamRow(id: Long)

    @androidx.room.Transaction
    open suspend fun save(exam: ExamEntity, scores: List<ExamScoreEntity>) {
        val id = insertExam(exam)
        insertScores(scores.map { it.copy(examId = id) })
    }

    /** Scores are removed explicitly too, so this works whether or not SQLite enforces the foreign key. */
    @androidx.room.Transaction
    open suspend fun deleteExam(id: Long) {
        deleteScores(id); deleteExamRow(id)
    }
}

/** Whole-database read / replace for the cloud backup. */
@Dao
abstract class BackupDao {
    @Query("SELECT * FROM subjects") abstract suspend fun subjects(): List<SubjectEntity>
    @Query("SELECT * FROM activities") abstract suspend fun activities(): List<ActivityEntity>
    @Query("SELECT * FROM recurrence_rules") abstract suspend fun rules(): List<RecurrenceRuleEntity>
    @Query("SELECT * FROM time_entries") abstract suspend fun entries(): List<TimeEntryEntity>
    @Query("SELECT * FROM daily_goals") abstract suspend fun goals(): List<DailyGoalEntity>
    @Query("SELECT * FROM exams") abstract suspend fun exams(): List<ExamEntity>
    @Query("SELECT * FROM exam_scores") abstract suspend fun scores(): List<ExamScoreEntity>
    @Query("SELECT * FROM user_preferences") abstract suspend fun prefs(): List<UserPreferenceEntity>

    @Query("SELECT (SELECT COUNT(*) FROM activities) + (SELECT COUNT(*) FROM time_entries) + (SELECT COUNT(*) FROM exams) + (SELECT COUNT(*) FROM recurrence_rules) + (SELECT COUNT(*) FROM daily_goals)")
    abstract suspend fun contentCount(): Int

    @Query("DELETE FROM exam_scores") abstract suspend fun clearScores()
    @Query("DELETE FROM exams") abstract suspend fun clearExams()
    @Query("DELETE FROM time_entries") abstract suspend fun clearEntries()
    @Query("DELETE FROM activities") abstract suspend fun clearActivities()
    @Query("DELETE FROM recurrence_rules") abstract suspend fun clearRules()
    @Query("DELETE FROM daily_goals") abstract suspend fun clearGoals()
    @Query("DELETE FROM subjects") abstract suspend fun clearSubjects()
    @Query("DELETE FROM user_preferences") abstract suspend fun clearPrefs()

    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putSubjects(l: List<SubjectEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putActivities(l: List<ActivityEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putRules(l: List<RecurrenceRuleEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putEntries(l: List<TimeEntryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putGoals(l: List<DailyGoalEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putExams(l: List<ExamEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putScores(l: List<ExamScoreEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putPrefs(l: List<UserPreferenceEntity>)

    /** Replaces everything in one transaction (children cleared first, parents inserted first). */
    @androidx.room.Transaction
    open suspend fun replaceAll(s: BackupSnapshot) {
        clearScores(); clearExams(); clearEntries(); clearActivities(); clearRules(); clearGoals(); clearSubjects(); clearPrefs()
        putSubjects(s.subjects); putRules(s.rules); putActivities(s.activities); putEntries(s.entries)
        putGoals(s.goals); putExams(s.exams); putScores(s.scores); putPrefs(s.prefs)
    }
}
