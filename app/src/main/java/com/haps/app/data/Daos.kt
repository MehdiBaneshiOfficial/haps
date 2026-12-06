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

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun getById(id: Long): ActivityEntity?

    @Query(
        "SELECT * FROM activities WHERE dateEpochDay = :day AND id != :excludeId " +
            "AND startMinute < :end AND endMinute > :start ORDER BY startMinute"
    )
    suspend fun findOverlapping(day: Long, start: Int, end: Int, excludeId: Long): List<ActivityEntity>

    @Insert suspend fun insert(activity: ActivityEntity): Long
    @Update suspend fun update(activity: ActivityEntity)

    @Query("DELETE FROM activities WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE activities SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)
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
    @Query("SELECT prefValue FROM user_preferences WHERE prefKey = :key")
    fun observe(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: UserPreferenceEntity)
}
