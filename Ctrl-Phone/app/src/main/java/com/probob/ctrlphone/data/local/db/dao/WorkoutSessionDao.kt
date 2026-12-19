package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlinx.coroutines.flow.Flow

data class WorkoutGlobalAggregateRow(
    val totalWorkouts: Int,
    val totalReps: Long,
    val totalPlankSeconds: Long,
    val totalPoints: Long,
    val totalDurationSeconds: Long,
)

data class ExerciseAggregateRow(
    val exerciseType: ExerciseType,
    val sessionCount: Int,
    val totalUnits: Long,
    val totalPoints: Long,
    val bestSingleSession: Int,
)

@Dao
interface WorkoutSessionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(session: WorkoutSessionEntity): Long

    @Query("SELECT * FROM workout_sessions WHERE sessionKey = :sessionKey LIMIT 1")
    suspend fun findBySessionKey(sessionKey: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY completedAtEpochMs DESC, id DESC LIMIT :limit")
    fun observeRecentWorkouts(limit: Int): Flow<List<WorkoutSessionEntity>>

    /**
     * Efficient SQLite global summary over validated workouts (`validReps > 0`).
     * Never loads the full workout history table into memory.
     */
    @Query(
        """
        SELECT
            COUNT(*) AS totalWorkouts,
            COALESCE(SUM(CASE WHEN exerciseType != 'PLANK' THEN validReps ELSE 0 END), 0) AS totalReps,
            COALESCE(SUM(CASE WHEN exerciseType = 'PLANK' THEN validReps ELSE 0 END), 0) AS totalPlankSeconds,
            COALESCE(SUM(pointsEarned), 0) AS totalPoints,
            COALESCE(SUM(durationSeconds), 0) AS totalDurationSeconds
        FROM workout_sessions
        WHERE validReps > 0
        """
    )
    fun observeGlobalStats(): Flow<WorkoutGlobalAggregateRow>

    /**
     * Efficient SQLite per-exercise rollup including validated personal records (`MAX(validReps)`).
     */
    @Query(
        """
        SELECT
            exerciseType,
            COUNT(*) AS sessionCount,
            COALESCE(SUM(validReps), 0) AS totalUnits,
            COALESCE(SUM(pointsEarned), 0) AS totalPoints,
            COALESCE(MAX(validReps), 0) AS bestSingleSession
        FROM workout_sessions
        WHERE validReps > 0
        GROUP BY exerciseType
        """
    )
    fun observeExerciseBreakdown(): Flow<List<ExerciseAggregateRow>>

    /**
     * Indexed SQL filtering by optional exercise type and date range with bounded page size.
     */
    @Query(
        """
        SELECT * FROM workout_sessions
        WHERE validReps > 0
          AND (:exerciseType IS NULL OR exerciseType = :exerciseType)
          AND completedAtEpochMs >= :startEpochMs
          AND completedAtEpochMs <= :endEpochMs
        ORDER BY completedAtEpochMs DESC, id DESC
        LIMIT :limit
        """
    )
    fun observeFilteredWorkouts(
        exerciseType: ExerciseType?,
        startEpochMs: Long,
        endEpochMs: Long,
        limit: Int = 100,
    ): Flow<List<WorkoutSessionEntity>>
}
