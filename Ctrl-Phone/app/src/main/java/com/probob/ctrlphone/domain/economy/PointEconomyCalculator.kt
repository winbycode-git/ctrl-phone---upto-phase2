package com.probob.ctrlphone.domain.economy

import com.probob.ctrlphone.domain.exercise.ExerciseType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure, deterministic calculations for the REPLOCK point economy.
 * All UI and repository layers must use these helpers instead of inline math.
 */
object PointEconomyCalculator {

    fun pointsRequiredForMinutes(minutes: Int): Long {
        require(minutes in EconomyConfig.MIN_EXCHANGE_MINUTES..EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES) {
            "Minutes must be between ${EconomyConfig.MIN_EXCHANGE_MINUTES} and ${EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES}"
        }
        return minutes.toLong() * EconomyConfig.POINTS_PER_MINUTE
    }

    fun minutesForPoints(points: Long): Int {
        if (points <= 0L) return 0
        return (points / EconomyConfig.POINTS_PER_MINUTE).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun pointsPerRep(exerciseType: ExerciseType): Long {
        return when (exerciseType) {
            ExerciseType.SQUAT -> EconomyConfig.POINTS_PER_SQUAT_REP
            ExerciseType.PUSH_UP -> EconomyConfig.POINTS_PER_PUSH_UP_REP
            ExerciseType.PLANK -> EconomyConfig.POINTS_PER_PLANK_SECOND
            ExerciseType.JUMPING_JACK -> EconomyConfig.POINTS_PER_JUMPING_JACK_REP
        }
    }

    fun pointsForSquats(validReps: Int): Long = pointsForExercise(ExerciseType.SQUAT, validReps)

    fun pointsForPushUps(validReps: Int): Long = pointsForExercise(ExerciseType.PUSH_UP, validReps)

    fun pointsForPlank(validSeconds: Int): Long = pointsForExercise(ExerciseType.PLANK, validSeconds)

    fun pointsForJumpingJacks(validReps: Int): Long =
        pointsForExercise(ExerciseType.JUMPING_JACK, validReps)

    fun pointsForExercise(exerciseType: ExerciseType, validUnits: Int): Long {
        if (validUnits <= 0) return 0L
        val rate = pointsPerRep(exerciseType)
        if (rate <= 0L) return 0L
        return validUnits.toLong() * rate
    }

    fun squatProgressRatio(
        validReps: Int,
        targetReps: Int = EconomyConfig.SQUAT_SESSION_TARGET_REPS,
    ): Float = exerciseProgressRatio(validReps, targetReps)

    fun pushUpProgressRatio(
        validReps: Int,
        targetReps: Int = EconomyConfig.PUSH_UP_SESSION_TARGET_REPS,
    ): Float = exerciseProgressRatio(validReps, targetReps)

    fun plankProgressRatio(
        validSeconds: Int,
        targetSeconds: Int = EconomyConfig.PLANK_SESSION_TARGET_SECONDS,
    ): Float = exerciseProgressRatio(validSeconds, targetSeconds)

    fun jumpingJackProgressRatio(
        validReps: Int,
        targetReps: Int = EconomyConfig.JUMPING_JACK_SESSION_TARGET_REPS,
    ): Float = exerciseProgressRatio(validReps, targetReps)

    fun exerciseProgressRatio(
        validUnits: Int,
        targetUnits: Int,
    ): Float {
        if (validUnits <= 0 || targetUnits <= 0) return 0f
        return (validUnits.toFloat() / targetUnits.toFloat()).coerceIn(0f, 1f)
    }

    fun calculateDailyProgress(
        dailyEarnedPoints: Long,
        dailyGoal: Long = EconomyConfig.DAILY_POINT_GOAL
    ): Float {
        if (dailyGoal <= 0L || dailyEarnedPoints <= 0L) return 0f
        return (dailyEarnedPoints.toFloat() / dailyGoal.toFloat()).coerceIn(0f, 1f)
    }

    fun totalUnlockCapacityMinutes(
        availableScreenTimeMinutes: Int,
        availablePoints: Long
    ): Int {
        val safeWallet = availableScreenTimeMinutes.coerceAtLeast(0)
        val convertible = minutesForPoints(availablePoints)
        return (safeWallet.toLong() + convertible.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun isValidTimestamp(timestampMs: Long, nowMs: Long): Boolean {
        return timestampMs > 0L && nowMs > 0L && timestampMs <= nowMs + EconomyConfig.MAX_CLOCK_SKEW_MS
    }

    fun isSessionValidAt(startedAtMs: Long, expiresAtMs: Long, nowMs: Long): Boolean {
        if (startedAtMs <= 0L || expiresAtMs <= 0L || nowMs <= 0L) return false
        if (expiresAtMs <= startedAtMs) return false
        if (startedAtMs > nowMs + EconomyConfig.MAX_CLOCK_SKEW_MS) return false
        val maxDurationMs = EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES * 60_000L + 60_000L
        if (expiresAtMs - startedAtMs > maxDurationMs) return false
        return nowMs < expiresAtMs
    }

    fun dayKeyForEpochMs(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val safeEpoch = epochMs.coerceAtLeast(0L)
        return Instant.ofEpochMilli(safeEpoch).atZone(zoneId).toLocalDate().toString()
    }

    fun todayDayKey(zoneId: ZoneId = ZoneId.systemDefault()): String {
        return LocalDate.now(zoneId).toString()
    }
}
