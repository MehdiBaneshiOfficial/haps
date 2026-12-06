package com.haps.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [ActivityEntity::class, DailyGoalEntity::class, UserPreferenceEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class HapsDatabase : RoomDatabase() {
    abstract fun activityDao(): ActivityDao
    abstract fun goalDao(): GoalDao
    abstract fun preferenceDao(): PreferenceDao

    companion object {
        fun create(context: Context): HapsDatabase =
            Room.databaseBuilder(context.applicationContext, HapsDatabase::class.java, "haps.db").build()
    }
}
