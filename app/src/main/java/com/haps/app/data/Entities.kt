package com.haps.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.time.LocalDate

enum class ActivityCategory { STUDY, WORK, EXERCISE, REST, PERSONAL, OTHER }

enum class ActivityStatus { PENDING, COMPLETED, SKIPPED }

/** Minutes are measured from 00:00; [endMinute] may be 1440 (= 24:00). */
@Entity(tableName = "activities", indices = [Index("dateEpochDay")])
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val dateEpochDay: Long,
    val startMinute: Int,
    val endMinute: Int,
    val category: ActivityCategory = ActivityCategory.OTHER,
    val status: ActivityStatus = ActivityStatus.PENDING,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(dateEpochDay)
}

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
