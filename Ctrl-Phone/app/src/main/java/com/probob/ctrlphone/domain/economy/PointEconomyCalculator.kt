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

    fun pointsRequiredForMinutes(
        minutes: Int,
        pointsPerMinute: Long = EconomyConfig.POINTS_PER_MINUTE
    ): Long {
        require(minutes in EconomyConfig.MIN_EXCHANGE_MINUTES..EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES) {
            "Minutes must be between ${EconomyConfig.MIN_EXCHANGE_MINUTES} and ${EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES}"
        }
        val safeRate = pointsPerMinute.coerceIn(
            EconomyConfig.MIN_POINTS_PER_MINUTE,
            EconomyConfig.MAX_POINTS_PER_MINUTE
        )
        return minutes.toLong() * safeRate
    }

    fun minutesForPoints(
        points: Long,
        pointsPerMinute: Long = EconomyConfig.POINTS_PER_MINUTE
    ): Int {
        if (points <= 0L) return 0
        val safeRate = pointsPerMinute.coerceIn(
            EconomyConfig.MIN_POINTS_PER_MINUTE,
            EconomyConfig.MAX_POINTS_PER_MINUTE
        )
        return (points / safeRate).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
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
        availablePoints: Long,
        pointsPerMinute: Long = EconomyConfig.POINTS_PER_MINUTE
    ): Int {
        val safeWallet = availableScreenTimeMinutes.coerceAtLeast(0)
        val convertible = minutesForPoints(availablePoints, pointsPerMinute)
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

    /**
     * Parses an ISO-8601 day key safely, returning null if malformed.
     */
    fun parseDayKey(dayKey: String): LocalDate? {
        if (dayKey.isBlank()) return null
        return runCatching { LocalDate.parse(dayKey) }.getOrNull()
    }

    /**
     * Returns true strictly when [currentDayKey] is a later calendar date than [previousDayKey].
     * Protects daily resets from clock-backward or timezone-westward shifts.
     */
    fun isLaterCalendarDay(previousDayKey: String, currentDayKey: String): Boolean {
        val previous = parseDayKey(previousDayKey) ?: return true
        val current = parseDayKey(currentDayKey) ?: return false
        return current.isAfter(previous)
    }

    /**
     * Computes the exact UTC epoch millisecond when points earned at [createdAtMs] expire.
     *
     * Policy: End-of-day expiry in [zoneId].
     * Points earned on local date D with [expiryDays] > 0 expire at 00:00 (start of day)
     * on local date (D + expiryDays) in [zoneId].
     * Stored as an immutable UTC instant so later timezone changes cannot extend or shorten
     * already-minted lots.
     * When [expiryDays] <= 0, returns [EconomyConfig.NEVER_EXPIRE_EPOCH_MS].
     */
    fun calculateExpiryEpochMs(
        createdAtMs: Long,
        expiryDays: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        if (expiryDays <= 0) return EconomyConfig.NEVER_EXPIRE_EPOCH_MS
        val safeDays = expiryDays.coerceAtMost(EconomyConfig.MAX_POINT_EXPIRY_DAYS)
        val earnedDate = Instant.ofEpochMilli(createdAtMs.coerceAtLeast(0L))
            .atZone(zoneId)
            .toLocalDate()
        return earnedDate.plusDays(safeDays.toLong())
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
    }

    fun isExpiringSoon(
        expiresAtEpochMs: Long,
        nowMs: Long,
        windowMs: Long = EconomyConfig.EXPIRING_SOON_WINDOW_MS
    ): Boolean {
        if (expiresAtEpochMs >= EconomyConfig.NEVER_EXPIRE_EPOCH_MS) return false
        return expiresAtEpochMs > nowMs && expiresAtEpochMs <= nowMs + windowMs.coerceAtLeast(0L)
    }

    fun remainingCapacity(cap: Long, earnedToday: Long): Long {
        if (cap <= 0L) return Long.MAX_VALUE
        return (cap - earnedToday.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    /**
     * Clamps [rawPoints] against both the global daily cap and the optional per-exercise cap.
     * Supports partial credit when a workout crosses a cap midway.
     */
    fun calculateAwardWithinCaps(
        rawPoints: Long,
        dailyPointCap: Long,
        totalEarnedToday: Long,
        exerciseDailyCap: Long,
        exerciseEarnedToday: Long,
        exerciseDisplayName: String
    ): WorkoutAwardOutcome {
        val safeRaw = rawPoints.coerceAtLeast(0L)
        val remainingGlobal = remainingCapacity(dailyPointCap, totalEarnedToday)
        val remainingExercise = if (exerciseDailyCap > 0L) {
            remainingCapacity(exerciseDailyCap, exerciseEarnedToday)
        } else {
            Long.MAX_VALUE
        }

        val effectiveAllowance = minOf(remainingGlobal, remainingExercise)
        val awarded = minOf(safeRaw, effectiveAllowance).coerceAtLeast(0L)
        val capped = (safeRaw - awarded).coerceAtLeast(0L)
        val capReached = capped > 0L || effectiveAllowance == 0L
        val scope = when {
            !capReached -> null
            remainingExercise < remainingGlobal -> exerciseDisplayName
            else -> "Daily"
        }
        val remainingAfter = if (dailyPointCap > 0L) {
            (remainingGlobal - awarded).coerceAtLeast(0L)
        } else {
            0L
        }

        return WorkoutAwardOutcome(
            pointsRequested = safeRaw,
            pointsAwarded = awarded,
            pointsCapped = capped,
            capReached = capReached,
            capScope = scope,
            remainingDailyCapacity = remainingAfter
        )
    }

    /**
     * Validates user-editable economy rules. Returns null when valid, or an error message.
     */
    fun validateSettings(settings: EconomySettings): String? {
        if (settings.dailyPointCap !in EconomyConfig.MIN_DAILY_POINT_CAP..EconomyConfig.MAX_DAILY_POINT_CAP) {
            return "Daily cap must be between ${EconomyConfig.MIN_DAILY_POINT_CAP} and ${EconomyConfig.MAX_DAILY_POINT_CAP} pts."
        }
        if (settings.pointsPerMinute !in EconomyConfig.MIN_POINTS_PER_MINUTE..EconomyConfig.MAX_POINTS_PER_MINUTE) {
            return "Exchange rate must be between ${EconomyConfig.MIN_POINTS_PER_MINUTE} and ${EconomyConfig.MAX_POINTS_PER_MINUTE} pts/min."
        }
        if (settings.pointExpiryDays !in EconomyConfig.MIN_POINT_EXPIRY_DAYS..EconomyConfig.MAX_POINT_EXPIRY_DAYS) {
            return "Expiry must be between ${EconomyConfig.MIN_POINT_EXPIRY_DAYS} (never) and ${EconomyConfig.MAX_POINT_EXPIRY_DAYS} days."
        }
        for (exercise in ExerciseType.entries) {
            val exCap = settings.dailyCapFor(exercise)
            if (exCap < 0L || exCap > EconomyConfig.MAX_EXERCISE_DAILY_CAP) {
                return "${exercise.displayName} cap must be 0 (no limit) or up to ${EconomyConfig.MAX_EXERCISE_DAILY_CAP} pts."
            }
            if (exCap > settings.dailyPointCap) {
                return "${exercise.displayName} cap cannot exceed the daily cap (${settings.dailyPointCap} pts)."
            }
        }
        return null
    }
}
