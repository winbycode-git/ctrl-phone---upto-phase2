package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.DailyExerciseProgressEntity
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyExerciseProgressDao {

    @Query("SELECT * FROM daily_exercise_progress WHERE dayKey = :dayKey")
    fun observeForDay(dayKey: String): Flow<List<DailyExerciseProgressEntity>>

    @Query("SELECT * FROM daily_exercise_progress WHERE dayKey = :dayKey AND exerciseType = :exerciseType LIMIT 1")
    suspend fun getForDayAndExercise(
        dayKey: String,
        exerciseType: ExerciseType
    ): DailyExerciseProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DailyExerciseProgressEntity)
}
