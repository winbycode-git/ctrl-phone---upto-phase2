package com.probob.ctrlphone.domain.security

import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType

/**
 * Snapshot auditing the stored `points_balance.availablePoints` against the authoritative
 * sum of active, non-expired `point_lots.remainingPoints`.
 */
data class BalanceIntegrityReport(
    val isConsistent: Boolean,
    val recordedBalance: Long,
    val ledgerBalance: Long,
    val discrepancy: Long,
    val checkedAtEpochMs: Long,
)

data class ValidatedReward(
    val sessionKey: String,
    val exerciseType: ExerciseType,
    val validUnits: Int,
    val canonicalPoints: Long,
    val durationSeconds: Int,
)

sealed interface RewardValidationResult {
    data class Valid(val reward: ValidatedReward) : RewardValidationResult
    data class Rejected(
        val code: IntegrityErrorCode,
        val userMessage: String,
        val retryable: Boolean = false,
    ) : RewardValidationResult
}

/**
 * Centralized anti-cheat validator for all workout reward submissions.
 * Ensures points are ALWAYS derived from canonical economy rates, keys are well-formed,
 * units are within realistic bounds, and timestamps pass monotonic/wall-clock checks.
 */
object RewardSecurityValidator {

    const val MAX_SESSION_KEY_LENGTH: Int = 128
    const val MIN_SESSION_KEY_LENGTH: Int = 3

    /** Absolute upper sanity limit per single workout session. */
    fun maxUnitsPerSession(exerciseType: ExerciseType): Int = when (exerciseType) {
        ExerciseType.SQUAT -> 1_000
        ExerciseType.PUSH_UP -> 1_000
        ExerciseType.JUMPING_JACK -> 2_000
        ExerciseType.PLANK -> TimeIntegrityValidator.MAX_WORKOUT_SESSION_SECONDS
    }

    fun isValidIdempotencyKey(key: String): Boolean {
        val trimmed = key.trim()
        if (trimmed.length !in MIN_SESSION_KEY_LENGTH..MAX_SESSION_KEY_LENGTH) return false
        return trimmed.all { ch ->
            ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == ':' || ch == '.'
        }
    }

    fun validateCompletedWorkout(
        sessionKey: String,
        exerciseType: ExerciseType,
        validUnits: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        completedAtEpochMs: Long,
        nowEpochMs: Long,
        monotonicActiveDurationMs: Long? = null,
        lastTrustedEpochMs: Long = 0L,
        isRecoveredSession: Boolean = false,
        claimedPoints: Long? = null,
    ): RewardValidationResult {
        if (!isValidIdempotencyKey(sessionKey)) {
            return RewardValidationResult.Rejected(
                code = IntegrityErrorCode.INVALID_SESSION_ID,
                userMessage = "This workout session ID is invalid and cannot be credited.",
                retryable = false,
            )
        }

        if (validUnits <= 0) {
            return RewardValidationResult.Rejected(
                code = IntegrityErrorCode.EXCESSIVE_UNITS,
                userMessage = "No verified ${exerciseType.unitLabel} were recorded in this session.",
                retryable = false,
            )
        }

        val maxUnits = maxUnitsPerSession(exerciseType)
        if (validUnits > maxUnits) {
            return RewardValidationResult.Rejected(
                code = IntegrityErrorCode.EXCESSIVE_UNITS,
                userMessage = "Recorded ${exerciseType.unitLabel} ($validUnits) exceed the single-session limit ($maxUnits).",
                retryable = false,
            )
        }

        val timingResult = TimeIntegrityValidator.validateWorkoutTiming(
            WorkoutTimingCheck(
                exerciseType = exerciseType,
                validUnits = validUnits,
                durationSeconds = durationSeconds,
                startedAtEpochMs = startedAtEpochMs,
                completedAtEpochMs = completedAtEpochMs,
                nowEpochMs = nowEpochMs,
                monotonicActiveDurationMs = monotonicActiveDurationMs,
                lastTrustedEpochMs = lastTrustedEpochMs,
                isRecoveredSession = isRecoveredSession,
            )
        )
        if (timingResult is TimeValidationResult.Invalid) {
            return RewardValidationResult.Rejected(
                code = timingResult.code,
                userMessage = timingResult.userMessage,
                retryable = timingResult.retryable,
            )
        }

        val canonicalPoints = PointEconomyCalculator.pointsForExercise(exerciseType, validUnits)
        if (canonicalPoints <= 0L) {
            return RewardValidationResult.Rejected(
                code = IntegrityErrorCode.REWARD_AMOUNT_MISMATCH,
                userMessage = "Computed reward amount was invalid.",
                retryable = false,
            )
        }

        if (claimedPoints != null && claimedPoints != canonicalPoints) {
            return RewardValidationResult.Rejected(
                code = IntegrityErrorCode.REWARD_AMOUNT_MISMATCH,
                userMessage = "Submitted reward points did not match the official exercise rate.",
                retryable = false,
            )
        }

        return RewardValidationResult.Valid(
            ValidatedReward(
                sessionKey = sessionKey.trim(),
                exerciseType = exerciseType,
                validUnits = validUnits,
                canonicalPoints = canonicalPoints,
                durationSeconds = durationSeconds,
            )
        )
    }

    /**
     * Evaluates consistency between stored balance and active non-expired point lots.
     */
    fun auditBalance(
        recordedBalance: Long,
        ledgerLotsBalance: Long,
        checkedAtEpochMs: Long,
    ): BalanceIntegrityReport {
        val discrepancy = recordedBalance - ledgerLotsBalance
        return BalanceIntegrityReport(
            isConsistent = discrepancy == 0L && recordedBalance >= 0L && ledgerLotsBalance >= 0L,
            recordedBalance = recordedBalance,
            ledgerBalance = ledgerLotsBalance,
            discrepancy = discrepancy,
            checkedAtEpochMs = checkedAtEpochMs,
        )
    }
}
