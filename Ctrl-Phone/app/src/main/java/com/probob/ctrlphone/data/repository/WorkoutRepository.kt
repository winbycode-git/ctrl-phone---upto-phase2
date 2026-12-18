package com.probob.ctrlphone.data.repository

import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.workout.WorkoutSessionFinalSnapshot
import kotlinx.coroutines.flow.Flow

data class BalanceAndCapacity(
    val availablePoints: Long,
    val unlockCapacityMinutes: Int,
)

/**
 * Unified repository boundary for persisting completed workouts and observing workout history.
 * Delegates all point mutations through [PointEconomyRepository] to maintain transaction consistency.
 */
class WorkoutRepository(
    private val pointEconomyRepository: PointEconomyRepository,
) {
    fun observeRecentWorkouts(limit: Int = 20): Flow<List<WorkoutSessionEntity>> {
        return pointEconomyRepository.observeRecentWorkouts(limit)
    }

    fun observeBalance(): Flow<PointsBalanceEntity> {
        return pointEconomyRepository.observeBalance()
    }

    suspend fun saveCompletedWorkout(
        snapshot: WorkoutSessionFinalSnapshot,
    ): EconomyResult<PointEconomyRepository.CompletedWorkoutSummary> {
        return saveCompletedWorkout(
            exerciseType = snapshot.exerciseType,
            sessionKey = snapshot.sessionKey,
            validReps = snapshot.validReps,
            durationSeconds = snapshot.durationSeconds,
            startedAtEpochMs = snapshot.startedAtEpochMs,
            completedAtEpochMs = snapshot.completedAtEpochMs,
        )
    }

    suspend fun saveCompletedWorkout(
        exerciseType: ExerciseType,
        sessionKey: String,
        validReps: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        completedAtEpochMs: Long,
    ): EconomyResult<PointEconomyRepository.CompletedWorkoutSummary> {
        return pointEconomyRepository.recordCompletedWorkout(
            exerciseType = exerciseType,
            sessionKey = sessionKey,
            validReps = validReps,
            durationSeconds = durationSeconds,
            startedAtEpochMs = startedAtEpochMs,
            completedAtEpochMs = completedAtEpochMs,
        )
    }

    suspend fun getBalanceAndCapacity(): BalanceAndCapacity {
        val snapshot = pointEconomyRepository.getBalanceSnapshot()
        val capacity = PointEconomyCalculator.totalUnlockCapacityMinutes(
            availableScreenTimeMinutes = snapshot.availableScreenTimeMinutes,
            availablePoints = snapshot.availablePoints,
        )
        return BalanceAndCapacity(
            availablePoints = snapshot.availablePoints,
            unlockCapacityMinutes = capacity,
        )
    }
}
