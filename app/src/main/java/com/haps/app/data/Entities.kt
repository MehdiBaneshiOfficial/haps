package com.haps.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.time.LocalDate

enum class ActivityCategory { STUDY, WORK, EXERCISE, SLEEP, REST, PERSONAL, OTHER }

enum class ActivityStatus { PENDING, COMPLETED, SKIPPED }

/** Minutes are measured from 00:00; [endMinute] may be 1440 (= 24:00). */
@Entity(
    tableName = "activities",
    indices = [Index("dateEpochDay"), Index(value = ["ruleId", "dateEpochDay"], unique = true)],
)
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val dateEpochDay: Long,
    val startMinute: Int,
    val endMinute: Int,
    val category: ActivityCategory = ActivityCategory.OTHER,
    val status: ActivityStatus = ActivityStatus.PENDING,
    /** Set when this row was generated from a [RecurrenceRuleEntity]. */
    val ruleId: Long? = null,
    /** True when the user edited this single occurrence, so rule-wide edits must not overwrite it. */
    @ColumnInfo(defaultValue = "0") val ruleOverride: Boolean = false,
    /** Structured study data for the planner (v3). Null for non-study or legacy rows. e.g. "chemistry" */
    val subject: String? = null,
    /** e.g. "test", "review", "lesson" */
    val taskType: String? = null,
    /** e.g. 20 (tests). */
    val quantity: Int? = null,
    val studyTargetMinutes: Int? = null,
    val curriculum: String? = null,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(dateEpochDay)
}

/**
 * Weekly repeat rule. Occurrences are materialized into [ActivityEntity] rows (see HapsRepository.materialize)
 * so status, progress and statistics work on real rows.
 * [weekdayMask]: bit (DayOfWeek.value - 1) per weekday. [skipDays]: comma-separated epoch days removed from the series.
 */
@Entity(tableName = "recurrence_rules")
data class RecurrenceRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val startMinute: Int,
    val endMinute: Int,
    val category: ActivityCategory = ActivityCategory.OTHER,
    val weekdayMask: Int,
    val fromEpochDay: Long,
    /** Inclusive last day of the series; null = open-ended. */
    val untilEpochDay: Long? = null,
    val skipDays: String = "",
    /** Study data carried onto every occurrence (v6). */
    val subject: String? = null,
    val taskType: String? = null,
    val quantity: Int? = null,
    val curriculum: String? = null,
)

/** What actually happened (timer sessions or manual logs). Split at midnight, so one row never crosses a day. */
@Entity(tableName = "time_entries", indices = [Index("dateEpochDay"), Index("activityId")])
data class TimeEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityId: Long? = null,
    val title: String,
    val category: ActivityCategory = ActivityCategory.OTHER,
    val dateEpochDay: Long,
    val startMinute: Int,
    val endMinute: Int,
    val subject: String? = null,
    val recordedMillis: Long? = null,
) {
    val durationMillis: Long get() = recordedMillis?.coerceAtLeast(0) ?: (endMinute - startMinute).coerceAtLeast(0) * 60_000L
    val minutes: Int get() = (durationMillis / 60_000).toInt()
}

@Entity(tableName = "timer_receipts")
data class TimerReceipt(@PrimaryKey val sessionKey: String)

@Entity(tableName = "daily_goals", indices = [Index("dateEpochDay")])
data class DailyGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val dateEpochDay: Long,
    val isCompleted: Boolean = false,
)

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val prefKey: String,
    val prefValue: String,
)

class Converters {
    @TypeConverter fun categoryToString(v: ActivityCategory): String = v.name
    @TypeConverter fun stringToCategory(v: String): ActivityCategory =
        runCatching { ActivityCategory.valueOf(v) }.getOrDefault(ActivityCategory.OTHER)

    @TypeConverter fun statusToString(v: ActivityStatus): String = v.name
    @TypeConverter fun stringToStatus(v: String): ActivityStatus =
        runCatching { ActivityStatus.valueOf(v) }.getOrDefault(ActivityStatus.PENDING)
}

/**
 * Lightweight behaviour log for the planner (v4). One row per user action on a block.
 * [type]: MOVE (a=old start, b=new start), STATUS (a=ActivityStatus.ordinal: 0 pending, 1 completed, 2 skipped),
 * DELETE, TIMER (a=planned minutes, b=actual minutes).
 * Subject/taskType are copied so the log stays useful after the block is deleted.
 */
@Entity(tableName = "behavior_events", indices = [Index("atMillis")])
data class BehaviorEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val activityId: Long?,
    val dateEpochDay: Long,
    val atMillis: Long = System.currentTimeMillis(),
    val subject: String? = null,
    val taskType: String? = null,
    val a: Int = 0,
    val b: Int = 0,
)

/**
 * A subject (درس) the user studies. [id] is the key stored in `activities.subject` (built-in ids such as "math"
 * keep working for data written before this table existed). [color] is ARGB.
 */
@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int,
    val sortOrder: Int = 0,
)

/** One mock exam (آزمون) the user took (v7). [taraz] is the overall tarāz, if the user typed one. */
@Entity(tableName = "exams", indices = [Index("dateEpochDay")])
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val dateEpochDay: Long,
    val taraz: Int? = null,
    val note: String = "",
)

/** Percent of one subject in one exam; [note] is the "why did I get it wrong" line. Konkoor percents may be negative. */
@Entity(
    tableName = "exam_scores",
    indices = [Index("examId"), Index("subjectId")],
    foreignKeys = [androidx.room.ForeignKey(
        entity = ExamEntity::class, parentColumns = ["id"], childColumns = ["examId"], onDelete = androidx.room.ForeignKey.CASCADE,
    )],
)
data class ExamScoreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long,
    val subjectId: String,
    val percent: Int,
    val note: String = "",
)
