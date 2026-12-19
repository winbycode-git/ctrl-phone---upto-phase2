package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyProgressDao {

    @Query("SELECT * FROM daily_progress WHERE dayKey = :dayKey LIMIT 1")
    fun observeDay(dayKey: String): Flow<DailyProgressEntity?>

    @Query("SELECT * FROM daily_progress WHERE dayKey = :dayKey LIMIT 1")
    suspend fun getDay(dayKey: String): DailyProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: DailyProgressEntity)

    @Query("SELECT * FROM daily_progress ORDER BY dayKey DESC LIMIT :limit")
    fun observeRecentDays(limit: Int): Flow<List<DailyProgressEntity>>

    @Query("SELECT * FROM daily_progress WHERE dayKey >= :startDayKey AND dayKey <= :endDayKey ORDER BY dayKey ASC")
    fun observeDaysInRange(startDayKey: String, endDayKey: String): Flow<List<DailyProgressEntity>>

    @Query("SELECT dayKey FROM daily_progress WHERE earnedPoints > 0 ORDER BY dayKey ASC")
    fun observeActiveDayKeys(): Flow<List<String>>

    @Query("SELECT COALESCE(MAX(earnedPoints), 0) FROM daily_progress WHERE earnedPoints > 0")
    fun observeHighestDailyPoints(): Flow<Long>
}
