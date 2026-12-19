package com.probob.ctrlphone.domain.analytics

import com.probob.ctrlphone.domain.exercise.ExerciseType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class HistoryDateFilter(val label: String, val daysBack: Int?) {
    ALL_TIME("All Time", null),
    TODAY("Today", 0),
    LAST_7_DAYS("7 Days", 6),
    LAST_30_DAYS("30 Days", 29),
}

data class StreakSummary(
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val isActiveToday: Boolean = false,
    val totalActiveDays: Int = 0,
)

data class ChartBarPoint(
    val dayKey: String,
    val label: String,
    val value: Long,
)

data class ExerciseDistributionSlice(
    val exerciseType: ExerciseType,
    val sessionCount: Int,
    val totalUnits: Long,
    val totalPoints: Long,
    val shareRatio: Float,
)

data class MonthlyHeatmapCell(
    val dayKey: String,
    val dayOfMonthLabel: String,
    val pointsEarned: Long,
    val intensityLevel: Int, // 0 = none, 1 = low, 2 = medium, 3 = high
)

data class PersonalRecords(
    val highestDailyPoints: Long = 0L,
    val mostSquatsInSession: Int = 0,
    val mostPushUpsInSession: Int = 0,
    val longestPlankSeconds: Int = 0,
    val mostJumpingJacksInSession: Int = 0,
)

data class AnalyticsDashboardSnapshot(
    val totalWorkouts: Int = 0,
    val totalRepetitions: Long = 0L,
    val totalPlankSeconds: Long = 0L,
    val totalPointsEarned: Long = 0L,
    val totalWorkoutDurationSeconds: Long = 0L,
    val totalScreenTimeUnlockedMinutes: Int = 0,
    val todayPointsEarned: Long = 0L,
    val weeklyPointsEarned: Long = 0L,
    val monthlyPointsEarned: Long = 0L,
    val mostFrequentExercise: ExerciseType? = null,
    val streaks: StreakSummary = StreakSummary(),
    val weeklyActivitySeries: List<ChartBarPoint> = emptyList(),
    val pointsOverTimeSeries: List<ChartBarPoint> = emptyList(),
    val screenTimeEarnedSeries: List<ChartBarPoint> = emptyList(),
    val exerciseDistribution: List<ExerciseDistributionSlice> = emptyList(),
    val monthlyConsistency: List<MonthlyHeatmapCell> = emptyList(),
    val personalRecords: PersonalRecords = PersonalRecords(),
)

/**
 * Pure, deterministic calculations for streaks, charts, and date-range filters.
 */
object AnalyticsCalculator {

    private val shortDayFormatter = DateTimeFormatter.ofPattern("EEE", Locale.US)
    private val monthDayFormatter = DateTimeFormatter.ofPattern("M/d", Locale.US)

    /**
     * Computes current and best streaks from qualifying local day keys (`yyyy-MM-dd`).
     *
     * Qualification rule: a day counts ONLY when at least one validated workout earned > 0 points.
     * Continuation rule: current streak remains alive if the user was active today OR yesterday;
     * missing yesterday breaks the current streak to 0.
     */
    fun computeStreaks(
        activeDayKeys: Collection<String>,
        today: LocalDate,
    ): StreakSummary {
        val uniqueDates = activeDayKeys
            .asSequence()
            .mapNotNull { key -> runCatching { LocalDate.parse(key) }.getOrNull() }
            .filter { !it.isAfter(today) }
            .toSortedSet()

        if (uniqueDates.isEmpty()) {
            return StreakSummary()
        }

        val isActiveToday = today in uniqueDates

        // Compute best streak across all sorted unique dates
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (date in uniqueDates) {
            run = if (prev != null && prev.plusDays(1) == date) run + 1 else 1
            if (run > best) best = run
            prev = date
        }

        // Compute current streak ending at today (if active today) or yesterday (grace before midnight)
        val anchor = when {
            today in uniqueDates -> today
            today.minusDays(1) in uniqueDates -> today.minusDays(1)
            else -> null
        }

        var current = 0
        if (anchor != null) {
            var cursor: LocalDate = anchor
            while (cursor in uniqueDates) {
                current += 1
                cursor = cursor.minusDays(1)
            }
        }

        return StreakSummary(
            currentStreakDays = current,
            bestStreakDays = maxOf(best, current),
            isActiveToday = isActiveToday,
            totalActiveDays = uniqueDates.size,
        )
    }

    fun buildDailySeries(
        today: LocalDate,
        daysCount: Int,
        valuesByDayKey: Map<String, Long>,
        useShortWeekdayLabel: Boolean,
    ): List<ChartBarPoint> {
        val safeDays = daysCount.coerceAtLeast(1)
        val start = today.minusDays((safeDays - 1).toLong())
        return (0 until safeDays).map { offset ->
            val date = start.plusDays(offset.toLong())
            val key = date.toString()
            val label = if (useShortWeekdayLabel) {
                date.format(shortDayFormatter).take(2).uppercase(Locale.US)
            } else {
                date.format(monthDayFormatter)
            }
            ChartBarPoint(
                dayKey = key,
                label = label,
                value = (valuesByDayKey[key] ?: 0L).coerceAtLeast(0L),
            )
        }
    }

    fun buildMonthlyHeatmap(
        today: LocalDate,
        pointsByDayKey: Map<String, Long>,
        daysCount: Int = 30,
    ): List<MonthlyHeatmapCell> {
        val safeDays = daysCount.coerceAtLeast(1)
        val start = today.minusDays((safeDays - 1).toLong())
        val values = (0 until safeDays).map { offset ->
            val date = start.plusDays(offset.toLong())
            val key = date.toString()
            date to (pointsByDayKey[key] ?: 0L).coerceAtLeast(0L)
        }
        val maxPts = values.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
        return values.map { (date, pts) ->
            val intensity = when {
                pts <= 0L -> 0
                pts.toFloat() / maxPts.toFloat() < 0.34f -> 1
                pts.toFloat() / maxPts.toFloat() < 0.70f -> 2
                else -> 3
            }
            MonthlyHeatmapCell(
                dayKey = date.toString(),
                dayOfMonthLabel = date.dayOfMonth.toString(),
                pointsEarned = pts,
                intensityLevel = intensity,
            )
        }
    }

    fun computeStartEpochMsForFilter(
        filter: HistoryDateFilter,
        today: LocalDate,
        zoneId: ZoneId,
    ): Long {
        val daysBack = filter.daysBack ?: return 0L
        return today.minusDays(daysBack.toLong())
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
    }

    fun computeEndEpochMsForToday(
        today: LocalDate,
        zoneId: ZoneId,
    ): Long {
        return today.plusDays(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli() - 1L
    }

    fun formatEpochDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm")
        return Instant.ofEpochMilli(epochMs.coerceAtLeast(0L)).atZone(zoneId).format(formatter)
    }

    fun buildExerciseDistribution(
        countsByExercise: Map<ExerciseType, Triple<Int, Long, Long>>,
    ): List<ExerciseDistributionSlice> {
        val totalSessions = countsByExercise.values.sumOf { it.first }.coerceAtLeast(1)
        return ExerciseType.entries.map { type ->
            val (count, units, pts) = countsByExercise[type] ?: Triple(0, 0L, 0L)
            ExerciseDistributionSlice(
                exerciseType = type,
                sessionCount = count,
                totalUnits = units,
                totalPoints = pts,
                shareRatio = if (count <= 0) 0f else (count.toFloat() / totalSessions.toFloat()).coerceIn(0f, 1f),
            )
        }.sortedByDescending { it.sessionCount }
    }
}
