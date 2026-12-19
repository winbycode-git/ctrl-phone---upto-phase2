package com.probob.ctrlphone

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomySettings
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class Phase5EconomyRulesTest {

    @Test
    fun dynamicExchangeRate_computesRequiredPointsAndCapacity() {
        assertEquals(75L, PointEconomyCalculator.pointsRequiredForMinutes(minutes = 5, pointsPerMinute = 15L))
        assertEquals(3, PointEconomyCalculator.minutesForPoints(points = 50L, pointsPerMinute = 15L))
        assertEquals(
            8,
            PointEconomyCalculator.totalUnlockCapacityMinutes(
                availableScreenTimeMinutes = 5,
                availablePoints = 50L,
                pointsPerMinute = 15L
            )
        )
    }

    @Test
    fun calculateAwardWithinCaps_awardsFullPartialAndZeroCorrectly() {
        val full = PointEconomyCalculator.calculateAwardWithinCaps(
            rawPoints = 50L,
            dailyPointCap = 300L,
            totalEarnedToday = 100L,
            exerciseDailyCap = 0L,
            exerciseEarnedToday = 0L,
            exerciseDisplayName = "Push-ups"
        )
        assertEquals(50L, full.pointsAwarded)
        assertEquals(0L, full.pointsCapped)
        assertFalse(full.capReached)
        assertNull(full.capScope)
        assertEquals(150L, full.remainingDailyCapacity)

        val partial = PointEconomyCalculator.calculateAwardWithinCaps(
            rawPoints = 80L,
            dailyPointCap = 300L,
            totalEarnedToday = 260L,
            exerciseDailyCap = 0L,
            exerciseEarnedToday = 0L,
            exerciseDisplayName = "Push-ups"
        )
        assertEquals(40L, partial.pointsAwarded)
        assertEquals(40L, partial.pointsCapped)
        assertTrue(partial.capReached)
        assertEquals("Daily", partial.capScope)
        assertEquals(0L, partial.remainingDailyCapacity)

        val zero = PointEconomyCalculator.calculateAwardWithinCaps(
            rawPoints = 30L,
            dailyPointCap = 300L,
            totalEarnedToday = 300L,
            exerciseDailyCap = 0L,
            exerciseEarnedToday = 0L,
            exerciseDisplayName = "Squats"
        )
        assertEquals(0L, zero.pointsAwarded)
        assertEquals(30L, zero.pointsCapped)
        assertTrue(zero.capReached)
        assertEquals("Daily", zero.capScope)
        assertEquals(0L, zero.remainingDailyCapacity)
    }

    @Test
    fun calculateAwardWithinCaps_enforcesPerExerciseCapBeforeGlobalCap() {
        val outcome = PointEconomyCalculator.calculateAwardWithinCaps(
            rawPoints = 50L,
            dailyPointCap = 300L,
            totalEarnedToday = 80L,
            exerciseDailyCap = 100L,
            exerciseEarnedToday = 70L,
            exerciseDisplayName = "Push-ups"
        )
        assertEquals(30L, outcome.pointsAwarded)
        assertEquals(20L, outcome.pointsCapped)
        assertTrue(outcome.capReached)
        assertEquals("Push-ups", outcome.capScope)
        assertEquals(190L, outcome.remainingDailyCapacity)
    }

    @Test
    fun calculateExpiryEpochMs_usesEndOfDayLocalTimezoneAndHandlesDst() {
        val nyZone = ZoneId.of("America/New_York")
        // Spring forward in 2026: March 8
        val earnedMs = ZonedDateTime.of(2026, 3, 7, 23, 30, 0, 0, nyZone).toInstant().toEpochMilli()
        val expiresMs = PointEconomyCalculator.calculateExpiryEpochMs(
            createdAtMs = earnedMs,
            expiryDays = 2,
            zoneId = nyZone
        )
        val expectedExpiry = LocalDate.of(2026, 3, 9).atStartOfDay(nyZone).toInstant().toEpochMilli()
        assertEquals(expectedExpiry, expiresMs)

        // Switching zone later does not change the UTC expiry instant
        val tokyoZone = ZoneId.of("Asia/Tokyo")
        val dayInTokyo = Instant.ofEpochMilli(expiresMs).atZone(tokyoZone).toLocalDateTime()
        assertTrue(dayInTokyo.isAfter(LocalDateTime.of(2026, 3, 9, 0, 0)))

        // 0 expiryDays disables expiration
        val neverExpires = PointEconomyCalculator.calculateExpiryEpochMs(
            createdAtMs = earnedMs,
            expiryDays = 0,
            zoneId = nyZone
        )
        assertEquals(EconomyConfig.NEVER_EXPIRE_EPOCH_MS, neverExpires)
    }

    @Test
    fun isExpiringSoon_respects24HourWindowAndNeverExpireSentinel() {
        val nowMs = 1_750_000_000_000L
        val sixHoursLater = nowMs + 6L * 60 * 60 * 1000
        val twoDaysLater = nowMs + 48L * 60 * 60 * 1000

        assertTrue(PointEconomyCalculator.isExpiringSoon(sixHoursLater, nowMs))
        assertFalse(PointEconomyCalculator.isExpiringSoon(twoDaysLater, nowMs))
        assertFalse(PointEconomyCalculator.isExpiringSoon(nowMs - 1_000L, nowMs))
        assertFalse(PointEconomyCalculator.isExpiringSoon(EconomyConfig.NEVER_EXPIRE_EPOCH_MS, nowMs))
    }

    @Test
    fun isLaterCalendarDay_protectsAgainstBackwardClockAndTimezoneShifts() {
        assertTrue(PointEconomyCalculator.isLaterCalendarDay("2026-06-10", "2026-06-11"))
        assertFalse(PointEconomyCalculator.isLaterCalendarDay("2026-06-11", "2026-06-11"))
        assertFalse(PointEconomyCalculator.isLaterCalendarDay("2026-06-11", "2026-06-10"))
        assertTrue(PointEconomyCalculator.isLaterCalendarDay("", "2026-06-10"))
    }

    @Test
    fun validateSettings_rejectsInvalidBoundsAndAcceptsValidRules() {
        assertNull(PointEconomyCalculator.validateSettings(EconomySettings.defaults()))

        assertNotNull(
            PointEconomyCalculator.validateSettings(
                EconomySettings.defaults().copy(dailyPointCap = EconomyConfig.MIN_DAILY_POINT_CAP - 1L)
            )
        )
        assertNotNull(
            PointEconomyCalculator.validateSettings(
                EconomySettings.defaults().copy(dailyPointCap = EconomyConfig.MAX_DAILY_POINT_CAP + 1L)
            )
        )
        assertNotNull(
            PointEconomyCalculator.validateSettings(
                EconomySettings.defaults().copy(pointsPerMinute = 0L)
            )
        )
        assertNotNull(
            PointEconomyCalculator.validateSettings(
                EconomySettings.defaults().copy(pointExpiryDays = EconomyConfig.MAX_POINT_EXPIRY_DAYS + 1)
            )
        )
        assertNotNull(
            PointEconomyCalculator.validateSettings(
                EconomySettings.defaults()
                    .copy(dailyPointCap = 200L)
                    .withExerciseCap(ExerciseType.PUSH_UP, 250L)
            )
        )
    }
}
