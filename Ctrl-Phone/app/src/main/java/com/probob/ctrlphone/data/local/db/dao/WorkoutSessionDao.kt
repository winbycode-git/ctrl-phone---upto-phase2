package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSessionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(session: WorkoutSessionEntity): Long

    @Query("SELECT * FROM workout_sessions WHERE sessionKey = :sessionKey LIMIT 1")
    suspend fun findBySessionKey(sessionKey: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY completedAtEpochMs DESC, id DESC LIMIT :limit")
    fun observeRecentWorkouts(limit: Int): Flow<List<WorkoutSessionEntity>>
}
