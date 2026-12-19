package com.probob.ctrlphone

import com.probob.ctrlphone.domain.analytics.AnalyticsCalculator
import com.probob.ctrlphone.domain.analytics.HistoryDateFilter
import com.probob.ctrlphone.domain.exercise.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class Phase8AnalyticsRulesTest {

    @Test
    fun computeStreaks_handlesEmptyActiveTodayYesterdayGraceAndBrokenRuns() {
        val today = LocalDate.of(2026, 6, 15)

        val empty = AnalyticsCalculator.computeStreaks(emptyList(), today)
        assertEquals(0, empty.currentStreakDays)
        assertEquals(0, empty.bestStreakDays)
        assertFalse(empty.isActiveToday)

        // Older 4-day run (June 1..4) + active yesterday & today (June 14..15)
        val withCurrent = AnalyticsCalculator.computeStreaks(
            activeDayKeys = listOf("2026-06-01", "2026-06-02", "2026-06-03", "2026-06-04", "2026-06-14", "2026-06-15", "2026-06-15"),
            today = today,
        )
        assertEquals(2, withCurrent.currentStreakDays)
        assertEquals(4, withCurrent.bestStreakDays)
        assertTrue(withCurrent.isActiveToday)
        assertEquals(6, withCurrent.totalActiveDays)

        // Yesterday active, today pending -> streak stays alive
        val grace = AnalyticsCalculator.computeStreaks(
            activeDayKeys = listOf("2026-06-12", "2026-06-13", "2026-06-14"),
            today = today,
        )
        assertEquals(3, grace.currentStreakDays)
        assertEquals(3, grace.bestStreakDays)
        assertFalse(grace.isActiveToday)

        // Missed yesterday -> current streak resets to 0, best preserved
        val broken = AnalyticsCalculator.computeStreaks(
            activeDayKeys = listOf("2026-06-10", "2026-06-11", "2026-06-12"),
            today = today,
        )
        assertEquals(0, broken.currentStreakDays)
        assertEquals(3, broken.bestStreakDays)
    }

    @Test
    fun buildDailySeriesAndHeatmap_zeroFillMissingDaysAndComputeIntensity() {
        val today = LocalDate.of(2026, 6, 10)
        val values = mapOf(
            "2026-06-08" to 50L,
            "2026-06-09" to 150L,
            "2026-06-10" to 300L,
        )
        val weekly = AnalyticsCalculator.buildDailySeries(
            today = today,
            daysCount = 7,
            valuesByDayKey = values,
            useShortWeekdayLabel = true,
        )
        assertEquals(7, weekly.size)
        assertEquals(0L, weekly[0].value)
        assertEquals(300L, weekly.last().value)

        val heatmap = AnalyticsCalculator.buildMonthlyHeatmap(
            today = today,
            pointsByDayKey = values,
            daysCount = 30,
        )
        assertEquals(30, heatmap.size)
        assertEquals(0, heatmap[0].intensityLevel)
        assertEquals(1, heatmap.first { it.dayKey == "2026-06-08" }.intensityLevel)
        assertEquals(2, heatmap.first { it.dayKey == "2026-06-09" }.intensityLevel)
        assertEquals(3, heatmap.first { it.dayKey == "2026-06-10" }.intensityLevel)
    }

    @Test
    fun buildExerciseDistribution_computesSharesAndSortsDescending() {
        val dist = AnalyticsCalculator.buildExerciseDistribution(
            mapOf(
                ExerciseType.SQUAT to Triple(1, 10L, 50L),
                ExerciseType.PUSH_UP to Triple(3, 30L, 300L),
            )
        )
        assertEquals(ExerciseType.PUSH_UP, dist.first().exerciseType)
        assertEquals(0.75f, dist.first().shareRatio, 0.001f)
        assertEquals(0.25f, dist[1].shareRatio, 0.001f)
        assertEquals(0f, dist[2].shareRatio, 0.001f)
    }

    @Test
    fun dateFilterBounds_computeTimezoneAwareStartAndEndTimestamps() {
        val nyZone = ZoneId.of("America/New_York")
        val today = LocalDate.of(2026, 3, 9) // right after DST spring-forward

        assertEquals(0L, AnalyticsCalculator.computeStartEpochMsForFilter(HistoryDateFilter.ALL_TIME, today, nyZone))
        val todayStart = AnalyticsCalculator.computeStartEpochMsForFilter(HistoryDateFilter.TODAY, today, nyZone)
        val todayEnd = AnalyticsCalculator.computeEndEpochMsForToday(today, nyZone)
        assertTrue(todayEnd > todayStart)
        val sevenStart = AnalyticsCalculator.computeStartEpochMsForFilter(HistoryDateFilter.LAST_7_DAYS, today, nyZone)
        assertTrue(sevenStart < todayStart)
        val thirtyStart = AnalyticsCalculator.computeStartEpochMsForFilter(HistoryDateFilter.LAST_30_DAYS, today, nyZone)
        assertTrue(thirtyStart < sevenStart)
    }
}
