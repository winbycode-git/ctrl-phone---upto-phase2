package com.probob.ctrlphone.data.repository

import com.probob.ctrlphone.data.local.db.entity.PendingWorkoutEntity
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.economy.DailyEconomySummary
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.EconomySettings
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus
import com.probob.ctrlphone.domain.security.BalanceIntegrityReport
import com.probob.ctrlphone.domain.workout.WorkoutSessionFinalSnapshot
import kotlinx.coroutines.flow.Flow

data class BalanceAndCapacity(
    val availablePoints: Long,
    val unlockCapacityMinutes: Int,
    val pointsPerMinute: Long = EconomyConfig.POINTS_PER_MINUTE,
    val remainingDailyCapacity: Long = 0L,
    val dailyPointCap: Long = 0L,
)

/**
 * Unified repository boundary for persisting completed workouts, checkpointing interrupted
 * sessions, auditing balance integrity, and observing workout history.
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

    fun observeEconomySettings(): Flow<EconomySettings> {
        return pointEconomyRepository.observeEconomySettings()
    }

    fun observeDailyEconomySummary(): Flow<DailyEconomySummary> {
        return pointEconomyRepository.observeDailyEconomySummary()
    }

    fun observeRecoverableWorkout(): Flow<PendingWorkoutEntity?> {
        return pointEconomyRepository.observeRecoverableWorkout()
    }

    suspend fun reconcileNow(): Long {
        return pointEconomyRepository.reconcileNow()
    }

    suspend fun auditBalanceIntegrity(): BalanceIntegrityReport {
        return pointEconomyRepository.auditBalanceIntegrity()
    }

    suspend fun checkpointPendingWorkout(
        sessionKey: String,
        exerciseType: ExerciseType,
        validReps: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        monotonicActiveDurationMs: Long,
        status: PendingWorkoutStatus = PendingWorkoutStatus.IN_PROGRESS,
    ) {
        pointEconomyRepository.checkpointPendingWorkout(
            sessionKey = sessionKey,
            exerciseType = exerciseType,
            validReps = validReps,
            durationSeconds = durationSeconds,
            startedAtEpochMs = startedAtEpochMs,
            monotonicActiveDurationMs = monotonicActiveDurationMs,
            status = status,
        )
    }

    suspend fun claimRecoverableWorkout(
        sessionKey: String,
    ): EconomyResult<PointEconomyRepository.CompletedWorkoutSummary> {
        return pointEconomyRepository.claimRecoverableWorkout(sessionKey)
    }

    suspend fun dismissRecoverableWorkout(sessionKey: String) {
        pointEconomyRepository.dismissRecoverableWorkout(sessionKey)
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
            monotonicActiveDurationMs = snapshot.monotonicActiveDurationMs,
        )
    }

    suspend fun saveCompletedWorkout(
        exerciseType: ExerciseType,
        sessionKey: String,
        validReps: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        completedAtEpochMs: Long,
        monotonicActiveDurationMs: Long? = null,
    ): EconomyResult<PointEconomyRepository.CompletedWorkoutSummary> {
        return pointEconomyRepository.recordCompletedWorkout(
            exerciseType = exerciseType,
            sessionKey = sessionKey,
            validReps = validReps,
            durationSeconds = durationSeconds,
            startedAtEpochMs = startedAtEpochMs,
            completedAtEpochMs = completedAtEpochMs,
            monotonicActiveDurationMs = monotonicActiveDurationMs,
        )
    }

    suspend fun getBalanceAndCapacity(): BalanceAndCapacity {
        val summary = pointEconomyRepository.getDailyEconomySummarySnapshot()
        val snapshot = pointEconomyRepository.getBalanceSnapshot()
        val capacity = PointEconomyCalculator.totalUnlockCapacityMinutes(
            availableScreenTimeMinutes = snapshot.availableScreenTimeMinutes,
            availablePoints = summary.availablePoints,
            pointsPerMinute = summary.pointsPerMinute,
        )
        return BalanceAndCapacity(
            availablePoints = summary.availablePoints,
            unlockCapacityMinutes = capacity,
            pointsPerMinute = summary.pointsPerMinute,
            remainingDailyCapacity = summary.remainingDailyCapacity,
            dailyPointCap = summary.dailyPointCap,
        )
    }
}
