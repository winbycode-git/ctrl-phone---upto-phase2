package com.probob.ctrlphone

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PointEconomyCalculatorTest {

    @Test
    fun pointsRequiredForMinutes_usesCentralizedRate() {
        assertEquals(
            10L * EconomyConfig.POINTS_PER_MINUTE,
            PointEconomyCalculator.pointsRequiredForMinutes(10)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun pointsRequiredForMinutes_rejectsZero() {
        PointEconomyCalculator.pointsRequiredForMinutes(0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun pointsRequiredForMinutes_rejectsAboveMax() {
        PointEconomyCalculator.pointsRequiredForMinutes(EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES + 1)
    }

    @Test
    fun minutesForPoints_floorsAndHandlesNegativeSafely() {
        assertEquals(0, PointEconomyCalculator.minutesForPoints(-50L))
        assertEquals(0, PointEconomyCalculator.minutesForPoints(EconomyConfig.POINTS_PER_MINUTE - 1))
        assertEquals(5, PointEconomyCalculator.minutesForPoints(EconomyConfig.POINTS_PER_MINUTE * 5L + 3L))
    }

    @Test
    fun calculateDailyProgress_clampsBetweenZeroAndOne() {
        assertEquals(0f, PointEconomyCalculator.calculateDailyProgress(-10L), 0.0001f)
        assertEquals(0.5f, PointEconomyCalculator.calculateDailyProgress(EconomyConfig.DAILY_POINT_GOAL / 2L), 0.0001f)
        assertEquals(1f, PointEconomyCalculator.calculateDailyProgress(EconomyConfig.DAILY_POINT_GOAL * 3L), 0.0001f)
    }

    @Test
    fun totalUnlockCapacityMinutes_combinesWalletAndConvertiblePoints() {
        val total = PointEconomyCalculator.totalUnlockCapacityMinutes(
            availableScreenTimeMinutes = 4,
            availablePoints = EconomyConfig.POINTS_PER_MINUTE * 6L
        )
        assertEquals(10, total)
    }

    @Test
    fun pointsForSquats_usesCentralizedSquatRate() {
        assertEquals(0L, PointEconomyCalculator.pointsForSquats(0))
        assertEquals(0L, PointEconomyCalculator.pointsForSquats(-3))
        assertEquals(
            12L * EconomyConfig.POINTS_PER_SQUAT_REP,
            PointEconomyCalculator.pointsForSquats(12)
        )
    }

    @Test
    fun pointsForPushUps_usesCentralizedPushUpRate() {
        assertEquals(0L, PointEconomyCalculator.pointsForPushUps(0))
        assertEquals(0L, PointEconomyCalculator.pointsForPushUps(-2))
        assertEquals(
            8L * EconomyConfig.POINTS_PER_PUSH_UP_REP,
            PointEconomyCalculator.pointsForPushUps(8),
        )
    }

    @Test
    fun squatProgressRatio_clampsBetweenZeroAndOne() {
        assertEquals(0f, PointEconomyCalculator.squatProgressRatio(0), 0.0001f)
        assertEquals(
            0.5f,
            PointEconomyCalculator.squatProgressRatio(EconomyConfig.SQUAT_SESSION_TARGET_REPS / 2),
            0.0001f
        )
        assertEquals(
            1f,
            PointEconomyCalculator.squatProgressRatio(EconomyConfig.SQUAT_SESSION_TARGET_REPS * 2),
            0.0001f
        )
    }

    @Test
    fun pushUpProgressRatio_clampsBetweenZeroAndOne() {
        assertEquals(0f, PointEconomyCalculator.pushUpProgressRatio(0), 0.0001f)
        assertEquals(
            0.5f,
            PointEconomyCalculator.pushUpProgressRatio(EconomyConfig.PUSH_UP_SESSION_TARGET_REPS / 2),
            0.0001f,
        )
        assertEquals(
            1f,
            PointEconomyCalculator.pushUpProgressRatio(EconomyConfig.PUSH_UP_SESSION_TARGET_REPS * 2),
            0.0001f,
        )
    }

    @Test
    fun pointsForPlankAndJumpingJacks_useCentralizedRates() {
        assertEquals(0L, PointEconomyCalculator.pointsForPlank(0))
        assertEquals(0L, PointEconomyCalculator.pointsForPlank(-5))
        assertEquals(
            30L * EconomyConfig.POINTS_PER_PLANK_SECOND,
            PointEconomyCalculator.pointsForPlank(30),
        )

        assertEquals(0L, PointEconomyCalculator.pointsForJumpingJacks(0))
        assertEquals(0L, PointEconomyCalculator.pointsForJumpingJacks(-4))
        assertEquals(
            15L * EconomyConfig.POINTS_PER_JUMPING_JACK_REP,
            PointEconomyCalculator.pointsForJumpingJacks(15),
        )
    }

    @Test
    fun plankAndJumpingJackProgressRatios_clampBetweenZeroAndOne() {
        assertEquals(0f, PointEconomyCalculator.plankProgressRatio(0), 0.0001f)
        assertEquals(
            0.5f,
            PointEconomyCalculator.plankProgressRatio(EconomyConfig.PLANK_SESSION_TARGET_SECONDS / 2),
            0.0001f,
        )
        assertEquals(
            1f,
            PointEconomyCalculator.plankProgressRatio(EconomyConfig.PLANK_SESSION_TARGET_SECONDS * 2),
            0.0001f,
        )

        assertEquals(0f, PointEconomyCalculator.jumpingJackProgressRatio(0), 0.0001f)
        assertEquals(
            0.5f,
            PointEconomyCalculator.jumpingJackProgressRatio(EconomyConfig.JUMPING_JACK_SESSION_TARGET_REPS / 2),
            0.0001f,
        )
        assertEquals(
            1f,
            PointEconomyCalculator.jumpingJackProgressRatio(EconomyConfig.JUMPING_JACK_SESSION_TARGET_REPS * 2),
            0.0001f,
        )
    }

    @Test
    fun isSessionValidAt_validatesActiveExpiredAndCorruptTimestamps() {
        val now = 1_700_000_000_000L
        assertTrue(
            PointEconomyCalculator.isSessionValidAt(
                startedAtMs = now - 60_000L,
                expiresAtMs = now + 240_000L,
                nowMs = now
            )
        )
        assertFalse(
            PointEconomyCalculator.isSessionValidAt(
                startedAtMs = now - 300_000L,
                expiresAtMs = now,
                nowMs = now
            )
        )
        assertFalse(
            PointEconomyCalculator.isSessionValidAt(
                startedAtMs = now + 60_000L,
                expiresAtMs = now + 30_000L,
                nowMs = now
            )
        )
        assertFalse(
            PointEconomyCalculator.isSessionValidAt(
                startedAtMs = -100L,
                expiresAtMs = now + 60_000L,
                nowMs = now
            )
        )
        assertFalse(
            PointEconomyCalculator.isSessionValidAt(
                startedAtMs = now,
                expiresAtMs = now + (EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES + 10) * 60_000L,
                nowMs = now
            )
        )
    }
}
