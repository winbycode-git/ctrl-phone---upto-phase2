package com.probob.ctrlphone.domain.security

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.exercise.ExerciseType
import java.time.ZoneId
import kotlin.math.abs

/**
 * Abstract clock boundary separating calendar wall time (economy day keys & expiry)
 * from monotonic elapsed time (frame ordering, session durations, unlock checks).
 */
interface ClockSource {
    /** Wall-clock UTC epoch milliseconds (subject to user/NTP adjustment). */
    fun currentEpochMs(): Long

    /** Monotonic milliseconds since boot/reference (never jumps when the user edits the clock). */
    fun monotonicElapsedMs(): Long

    /** Active local timezone for calendar-day economy boundaries. */
    fun zoneId(): ZoneId = ZoneId.systemDefault()
}

/**
 * Pure JVM fallback [ClockSource] backed by `System.currentTimeMillis()` and `System.nanoTime()`.
 * Android runtime uses [com.probob.ctrlphone.data.security.AndroidClockSource] (`SystemClock.elapsedRealtime()`).
 */
object DefaultJvmClockSource : ClockSource {
    override fun currentEpochMs(): Long = System.currentTimeMillis()
    override fun monotonicElapsedMs(): Long = System.nanoTime() / 1_000_000L
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}

enum class IntegrityErrorCode {
    INVALID_SESSION_ID,
    INVALID_TIMESTAMP,
    CLOCK_ROLLBACK_DETECTED,
    DURATION_MISMATCH,
    IMPLAUSIBLE_EXERCISE_RATE,
    EXCESSIVE_SESSION_DURATION,
    EXCESSIVE_UNITS,
    REWARD_AMOUNT_MISMATCH,
    BALANCE_INCONSISTENCY,
    DUPLICATE_SUBMISSION,
    DUPLICATE_FRAME,
}

sealed interface TimeValidationResult {
    data object Valid : TimeValidationResult
    data class Invalid(
        val code: IntegrityErrorCode,
        val userMessage: String,
        val retryable: Boolean = false,
    ) : TimeValidationResult
}

data class WorkoutTimingCheck(
    val exerciseType: ExerciseType,
    val validUnits: Int,
    val durationSeconds: Int,
    val startedAtEpochMs: Long,
    val completedAtEpochMs: Long,
    val nowEpochMs: Long,
    /**
     * Optional active monotonic duration measured during the session.
     * Null when unavailable (e.g., recovered after a device reboot or legacy call path).
     */
    val monotonicActiveDurationMs: Long? = null,
    /**
     * Last persisted wall-clock timestamp known to be trusted, used to detect backward clock jumps.
     */
    val lastTrustedEpochMs: Long = 0L,
    /**
     * True when this workout is being recovered after interruption or process death.
     * Allows wider wall-clock drift tolerance so legitimate interrupted workouts aren't lost.
     */
    val isRecoveredSession: Boolean = false,
)

/**
 * Centralized time and physiological rate validation guarding workout durations,
 * unlock-session expiry, and reward submission against device-clock manipulation.
 */
object TimeIntegrityValidator {

    /** Maximum allowed single workout duration (4 hours). */
    const val MAX_WORKOUT_SESSION_SECONDS: Int = 4 * 60 * 60

    /** Maximum acceptable drift between reported session duration and monotonic active timer. */
    const val MAX_DURATION_DRIFT_SECONDS: Int = 120

    /** Maximum allowed forward skew beyond current wall time when validating timestamps. */
    const val MAX_FUTURE_SKEW_MS: Long = EconomyConfig.MAX_CLOCK_SKEW_MS

    /** Allowed backward wall-clock drift before flagging rollback (accounts for small NTP tweaks). */
    const val CLOCK_ROLLBACK_TOLERANCE_MS: Long = 5 * 60 * 1_000L

    /** Generous grace count where rapid startup reps are never rejected as implausible. */
    const val RATE_CHECK_GRACE_UNITS: Int = 3

    /**
     * Returns true when [currentEpochMs] moved significantly earlier than [lastTrustedEpochMs],
     * indicating manual clock rollback or extreme clock skew.
     */
    fun isSuspiciousClockRollback(
        lastTrustedEpochMs: Long,
        currentEpochMs: Long,
        toleranceMs: Long = CLOCK_ROLLBACK_TOLERANCE_MS,
    ): Boolean {
        if (lastTrustedEpochMs <= 0L || currentEpochMs <= 0L) return false
        return currentEpochMs < (lastTrustedEpochMs - toleranceMs)
    }

    /**
     * Computes a safe monotonic-first effective duration in seconds.
     * Never trusts wall-clock jumps over an active monotonic measurement.
     */
    fun resolveEffectiveDurationSeconds(
        elapsedTickerSeconds: Int,
        monotonicActiveDurationMs: Long?,
        validUnits: Int,
        exerciseType: ExerciseType,
    ): Int {
        val tickerSec = elapsedTickerSeconds.coerceAtLeast(0)
        val monoSec = monotonicActiveDurationMs
            ?.takeIf { it >= 0L }
            ?.let { (it / 1_000L).toInt() }
        val base = if (monoSec != null) {
            maxOf(tickerSec, monoSec)
        } else {
            tickerSec
        }
        return if (exerciseType == ExerciseType.PLANK) {
            maxOf(base, validUnits.coerceAtLeast(0))
        } else {
            base
        }
    }

    fun validateWorkoutTiming(check: WorkoutTimingCheck): TimeValidationResult {
        if (check.nowEpochMs <= 0L || check.startedAtEpochMs <= 0L || check.completedAtEpochMs <= 0L) {
            return TimeValidationResult.Invalid(
                code = IntegrityErrorCode.INVALID_TIMESTAMP,
                userMessage = "Workout timing could not be verified. Please check your device date and time.",
                retryable = false,
            )
        }

        if (check.completedAtEpochMs < check.startedAtEpochMs) {
            return TimeValidationResult.Invalid(
                code = IntegrityErrorCode.CLOCK_ROLLBACK_DETECTED,
                userMessage = "Your device clock moved backward during the workout. Restore automatic time and try again.",
                retryable = true,
            )
        }

        if (check.completedAtEpochMs > check.nowEpochMs + MAX_FUTURE_SKEW_MS ||
            check.startedAtEpochMs > check.nowEpochMs + MAX_FUTURE_SKEW_MS
        ) {
            return TimeValidationResult.Invalid(
                code = IntegrityErrorCode.INVALID_TIMESTAMP,
                userMessage = "Workout timestamps appear to be in the future. Enable automatic date & time to continue.",
                retryable = true,
            )
        }

        if (!check.isRecoveredSession &&
            isSuspiciousClockRollback(check.lastTrustedEpochMs, check.nowEpochMs)
        ) {
            return TimeValidationResult.Invalid(
                code = IntegrityErrorCode.CLOCK_ROLLBACK_DETECTED,
                userMessage = "Your device clock appears to have moved backward. Enable automatic time before claiming rewards.",
                retryable = true,
            )
        }

        if (check.durationSeconds < 0 || check.durationSeconds > MAX_WORKOUT_SESSION_SECONDS) {
            return TimeValidationResult.Invalid(
                code = IntegrityErrorCode.EXCESSIVE_SESSION_DURATION,
                userMessage = "Workout duration is outside valid limits (max 4 hours per session).",
                retryable = false,
            )
        }

        val monoMs = check.monotonicActiveDurationMs
        if (monoMs != null && monoMs >= 0L) {
            val monoSec = (monoMs / 1_000L).toInt()
            if (check.durationSeconds > monoSec + MAX_DURATION_DRIFT_SECONDS) {
                return TimeValidationResult.Invalid(
                    code = IntegrityErrorCode.DURATION_MISMATCH,
                    userMessage = "Reported workout duration did not match the session timer.",
                    retryable = false,
                )
            }
        }

        if (!isUnitCountPlausibleForDuration(check.exerciseType, check.validUnits, check.durationSeconds, monoMs)) {
            return TimeValidationResult.Invalid(
                code = IntegrityErrorCode.IMPLAUSIBLE_EXERCISE_RATE,
                userMessage = "This session's ${check.exerciseType.displayName.lowercase()} pace looks inconsistent with the elapsed time.",
                retryable = false,
            )
        }

        return TimeValidationResult.Valid
    }

    /**
     * Checks generous physiological upper bounds so genuine intense workouts are never rejected,
     * while blatantly impossible bursts (e.g., 50 squats in 1 second or 60s plank in 5s) are caught.
     */
    fun isUnitCountPlausibleForDuration(
        exerciseType: ExerciseType,
        validUnits: Int,
        durationSeconds: Int,
        monotonicActiveDurationMs: Long? = null,
    ): Boolean {
        if (validUnits <= 0) return false
        val effectiveSeconds = when {
            monotonicActiveDurationMs != null && monotonicActiveDurationMs > 0L ->
                maxOf(durationSeconds.coerceAtLeast(0), (monotonicActiveDurationMs / 1_000L).toInt())
            else -> durationSeconds.coerceAtLeast(0)
        }

        // For Plank, valid hold seconds cannot exceed elapsed session time (with small rounding grace).
        if (exerciseType == ExerciseType.PLANK) {
            return validUnits <= effectiveSeconds + 2
        }

        // Allow quick short bursts without false positives on genuine short sets.
        if (validUnits <= RATE_CHECK_GRACE_UNITS) return true

        val minMsPerUnit = when (exerciseType) {
            ExerciseType.SQUAT -> 500L          // max ~2.0/s sustained (very fast air squats)
            ExerciseType.PUSH_UP -> 500L        // max ~2.0/s sustained (explosive push-ups)
            ExerciseType.JUMPING_JACK -> 300L   // max ~3.3/s sustained (fast cardio jacks)
            ExerciseType.PLANK -> 1_000L
        }
        val minRequiredMs = (validUnits - 1).toLong() * minMsPerUnit
        // Give 2 seconds of grace to avoid boundary flakiness on short intense sets.
        val availableMs = (effectiveSeconds.toLong() * 1_000L) + 2_000L
        return availableMs >= minRequiredMs
    }

    /**
     * Verifies whether an unlock session is still strictly valid at [nowEpochMs],
     * factoring in suspicious backward wall-clock shifts.
     */
    fun isUnlockSessionValid(
        startedAtMs: Long,
        expiresAtMs: Long,
        nowEpochMs: Long,
        lastTrustedEpochMs: Long,
    ): Boolean {
        if (startedAtMs <= 0L || expiresAtMs <= startedAtMs || nowEpochMs <= 0L) return false
        if (isSuspiciousClockRollback(lastTrustedEpochMs, nowEpochMs)) return false
        val maxDurationMs = EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES * 60_000L + 60_000L
        if (expiresAtMs - startedAtMs > maxDurationMs) return false
        return nowEpochMs < expiresAtMs
    }

    /**
     * Utility for computing non-negative elapsed drift when comparing monotonic and wall times.
     */
    fun wallMonotonicDriftMs(wallDurationMs: Long, monotonicDurationMs: Long): Long {
        return abs(wallDurationMs - monotonicDurationMs)
    }
}
