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
        RecurrenceRuleEntity::class, TimeEntryEntity::class, BehaviorEventEntity::class, SubjectEntity::class,
        ExamEntity::class, ExamScoreEntity::class, TimerReceipt::class,
    ],
    version = 9,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class HapsDatabase : RoomDatabase() {
    abstract fun activityDao(): ActivityDao
    abstract fun goalDao(): GoalDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun ruleDao(): RuleDao
    abstract fun timeEntryDao(): TimeEntryDao
    abstract fun behaviorDao(): BehaviorDao
    abstract fun subjectDao(): SubjectDao
    abstract fun examDao(): ExamDao
    abstract fun backupDao(): BackupDao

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

        /** v2 -> v3: structured study fields (subject, taskType, quantity) for the learning planner. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `subject` TEXT")
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `taskType` TEXT")
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `quantity` INTEGER")
            }
        }

        /** v3 -> v4: behaviour log. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `behavior_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `activityId` INTEGER, " +
                        "`dateEpochDay` INTEGER NOT NULL, `atMillis` INTEGER NOT NULL, `subject` TEXT, `taskType` TEXT, " +
                        "`a` INTEGER NOT NULL, `b` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_behavior_events_atMillis` ON `behavior_events` (`atMillis`)")
            }
        }

        /** v4 -> v5: the user's own subjects. Activities keep their `subject` key; nothing is rewritten. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subjects` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        /** v5 -> v6: weekly rules remember subject / task type / quantity, so repeated study blocks keep them. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `recurrence_rules` ADD COLUMN `subject` TEXT")
                db.execSQL("ALTER TABLE `recurrence_rules` ADD COLUMN `taskType` TEXT")
                db.execSQL("ALTER TABLE `recurrence_rules` ADD COLUMN `quantity` INTEGER")
            }
        }

        /** v6 -> v7: mock exams and per-subject percents. Nothing existing is touched. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exams` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `dateEpochDay` INTEGER NOT NULL, " +
                        "`taraz` INTEGER, `note` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exams_dateEpochDay` ON `exams` (`dateEpochDay`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exam_scores` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `examId` INTEGER NOT NULL, `subjectId` TEXT NOT NULL, " +
                        "`percent` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                        "FOREIGN KEY(`examId`) REFERENCES `exams`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exam_scores_examId` ON `exam_scores` (`examId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exam_scores_subjectId` ON `exam_scores` (`subjectId`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE activities ADD COLUMN studyTargetMinutes INTEGER")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN subject TEXT")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN recordedMillis INTEGER")
                db.execSQL("UPDATE time_entries SET subject = (SELECT subject FROM activities WHERE activities.id = time_entries.activityId) WHERE activityId IS NOT NULL")
                db.execSQL("CREATE TABLE IF NOT EXISTS timer_receipts (sessionKey TEXT NOT NULL PRIMARY KEY)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE activities ADD COLUMN curriculum TEXT")
                db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN curriculum TEXT")
            }
        }

        fun create(context: Context): HapsDatabase =
            Room.databaseBuilder(context.applicationContext, HapsDatabase::class.java, "haps.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .build()
    }
}
