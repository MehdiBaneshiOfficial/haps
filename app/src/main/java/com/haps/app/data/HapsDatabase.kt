package com.haps.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ActivityEntity::class, DailyGoalEntity::class, UserPreferenceEntity::class,
        RecurrenceRuleEntity::class, TimeEntryEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class HapsDatabase : RoomDatabase() {
    abstract fun activityDao(): ActivityDao
    abstract fun goalDao(): GoalDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun ruleDao(): RuleDao
    abstract fun timeEntryDao(): TimeEntryDao

    companion object {
        /** v1 -> v2: recurrence rules + actual time entries. Existing activities are kept untouched. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `ruleId` INTEGER")
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `ruleOverride` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_activities_ruleId_dateEpochDay` ON `activities` (`ruleId`, `dateEpochDay`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recurrence_rules` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                        "`startMinute` INTEGER NOT NULL, `endMinute` INTEGER NOT NULL, `category` TEXT NOT NULL, " +
                        "`weekdayMask` INTEGER NOT NULL, `fromEpochDay` INTEGER NOT NULL, `untilEpochDay` INTEGER, `skipDays` TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `time_entries` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `activityId` INTEGER, `title` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, `dateEpochDay` INTEGER NOT NULL, `startMinute` INTEGER NOT NULL, `endMinute` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_entries_dateEpochDay` ON `time_entries` (`dateEpochDay`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_entries_activityId` ON `time_entries` (`activityId`)")
            }
        }

        fun create(context: Context): HapsDatabase =
            Room.databaseBuilder(context.applicationContext, HapsDatabase::class.java, "haps.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
