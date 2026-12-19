package com.probob.ctrlphone.domain.economy

import com.probob.ctrlphone.domain.exercise.ExerciseType

/**
 * Immutable snapshot of user-configurable Phase 5 economy rules.
 * Persisted atomically in Room (`economy_settings`) so every earning/spending transaction
 * evaluates consistent rules inside a single database transaction.
 */
data class EconomySettings(
    val dailyPointCap: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val squatDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val pushUpDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val plankDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val jumpingJackDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val pointsPerMinute: Long = EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
    val pointExpiryDays: Int = EconomyConfig.DEFAULT_POINT_EXPIRY_DAYS,
    val updatedAtEpochMs: Long = 0L
) {
    /** Returns the configured daily cap for [exerciseType], or 0L if uncapped beyond the global cap. */
    fun dailyCapFor(exerciseType: ExerciseType): Long {
        return when (exerciseType) {
            ExerciseType.SQUAT -> squatDailyCap
            ExerciseType.PUSH_UP -> pushUpDailyCap
            ExerciseType.PLANK -> plankDailyCap
            ExerciseType.JUMPING_JACK -> jumpingJackDailyCap
        }
    }

    fun withExerciseCap(exerciseType: ExerciseType, cap: Long): EconomySettings {
        val safe = cap.coerceAtLeast(0L)
        return when (exerciseType) {
            ExerciseType.SQUAT -> copy(squatDailyCap = safe)
            ExerciseType.PUSH_UP -> copy(pushUpDailyCap = safe)
            ExerciseType.PLANK -> copy(plankDailyCap = safe)
            ExerciseType.JUMPING_JACK -> copy(jumpingJackDailyCap = safe)
        }
    }

    companion object {
        fun defaults(updatedAtEpochMs: Long = 0L): EconomySettings = EconomySettings(
            dailyPointCap = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
            squatDailyCap = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
            pushUpDailyCap = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
            plankDailyCap = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
            jumpingJackDailyCap = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
            pointsPerMinute = EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
            pointExpiryDays = EconomyConfig.DEFAULT_POINT_EXPIRY_DAYS,
            updatedAtEpochMs = updatedAtEpochMs
        )
    }
}

/**
 * Pure outcome of clamping a workout reward against the global daily cap
 * and the optional per-exercise daily cap.
 */
data class WorkoutAwardOutcome(
    val pointsRequested: Long,
    val pointsAwarded: Long,
    val pointsCapped: Long,
    val capReached: Boolean,
    val capScope: String? = null,
    val remainingDailyCapacity: Long
)

/**
 * Dashboard-ready snapshot combining today's progress, cap limits,
 * active balance, and soon-to-expire points.
 */
data class DailyEconomySummary(
    val dayKey: String = PointEconomyCalculator.todayDayKey(),
    val earnedToday: Long = 0L,
    val dailyPointCap: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val remainingDailyCapacity: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val availablePoints: Long = 0L,
    val expiringSoonPoints: Long = 0L,
    val expiredTodayPoints: Long = 0L,
    val nextExpiryEpochMs: Long? = null,
    val dailyProgressRatio: Float = 0f,
    val pointsPerMinute: Long = EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
    val pointExpiryDays: Int = EconomyConfig.DEFAULT_POINT_EXPIRY_DAYS,
    val exerciseEarnedToday: Map<ExerciseType, Long> = emptyMap()
)
