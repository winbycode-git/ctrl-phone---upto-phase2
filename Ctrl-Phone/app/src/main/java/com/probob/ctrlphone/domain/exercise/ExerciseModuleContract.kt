package com.probob.ctrlphone.domain.exercise

import com.probob.ctrlphone.domain.economy.EconomyResult

/**
 * Verified workout summary passed from future Phase 2+ exercise verification pipelines
 * into the centralized PointEconomyRepository.
 */
data class WorkoutRewardRequest(
    val idempotencyKey: String,
    val exerciseType: ExerciseType,
    val verifiedUnits: Int,
    val pointsEarned: Long,
    val completedAtEpochMs: Long
)

/**
 * Contract implemented by the economy repository so future camera/pose modules
 * submit rewards without modifying UI or app-blocking logic.
 */
interface WorkoutRewardGateway {
    suspend fun submitVerifiedWorkoutReward(request: WorkoutRewardRequest): EconomyResult<Long>
}

/**
 * Interface reserved for future Phase 2+ exercise detector modules.
 */
interface ExerciseModuleDescriptor {
    val exerciseType: ExerciseType
    val isAvailableInCurrentPhase: Boolean
}
