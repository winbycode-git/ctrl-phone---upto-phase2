package com.probob.ctrlphone.data.repository

import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.local.db.dao.ExerciseAggregateRow
import com.probob.ctrlphone.data.local.db.dao.WorkoutGlobalAggregateRow
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.analytics.AnalyticsCalculator
import com.probob.ctrlphone.domain.analytics.AnalyticsDashboardSnapshot
import com.probob.ctrlphone.domain.analytics.HistoryDateFilter
import com.probob.ctrlphone.domain.analytics.PersonalRecords
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Read-only analytics repository backed by SQLite aggregate and indexed range queries.
 * Leaves the underlying point economy completely unmodified.
 */
class AnalyticsRepository(
    database: ReplockDatabase,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val workoutSessionDao = database.workoutSessionDao()
    private val dailyProgressDao = database.dailyProgressDao()
    private val unlockSessionDao = database.unlockSessionDao()

    private fun currentLocalDate(): LocalDate {
        return Instant.ofEpochMilli(clock().coerceAtLeast(0L))
            .atZone(zoneIdProvider())
            .toLocalDate()
    }

    fun observeDashboard(): Flow<AnalyticsDashboardSnapshot> {
        val today = currentLocalDate()
        val thirtyDaysAgoKey = today.minusDays(29L).toString()
        val todayKey = today.toString()

        val aggregatesFlow = combine(
            workoutSessionDao.observeGlobalStats().catch {
                emit(WorkoutGlobalAggregateRow(0, 0L, 0L, 0L, 0L))
            },
            workoutSessionDao.observeExerciseBreakdown().catch { emit(emptyList()) },
            unlockSessionDao.observeTotalUnlockedMinutes().catch { emit(0) },
        ) { global, breakdown, unlockedMinutes ->
            Triple(global, breakdown, unlockedMinutes)
        }

        val daysFlow = combine(
            dailyProgressDao.observeDaysInRange(thirtyDaysAgoKey, todayKey).catch { emit(emptyList()) },
            dailyProgressDao.observeActiveDayKeys().catch { emit(emptyList()) },
            dailyProgressDao.observeHighestDailyPoints().catch { emit(0L) },
        ) { recentDays, activeDayKeys, highestDailyPts ->
            Triple(recentDays, activeDayKeys, highestDailyPts)
        }

        return combine(aggregatesFlow, daysFlow) { (global, breakdown, unlockedMinutes), (recentDays, activeDayKeys, highestDailyPts) ->
            val resolvedToday = currentLocalDate()
            buildDashboardSnapshot(
                today = resolvedToday,
                global = global,
                breakdown = breakdown,
                unlockedMinutes = unlockedMinutes,
                recentDays = recentDays,
                activeDayKeys = activeDayKeys,
                highestDailyPts = highestDailyPts,
            )
        }.catch {
            emit(AnalyticsDashboardSnapshot())
        }
    }

    fun observeFilteredWorkouts(
        exerciseType: ExerciseType?,
        dateFilter: HistoryDateFilter,
        limit: Int = 100,
    ): Flow<List<WorkoutSessionEntity>> {
        val zone = zoneIdProvider()
        val today = currentLocalDate()
        val startMs = AnalyticsCalculator.computeStartEpochMsForFilter(dateFilter, today, zone)
        val endMs = AnalyticsCalculator.computeEndEpochMsForToday(today, zone)
        return workoutSessionDao.observeFilteredWorkouts(
            exerciseType = exerciseType,
            startEpochMs = startMs,
            endEpochMs = endMs,
            limit = limit,
        ).catch { emit(emptyList()) }
    }

    private fun buildDashboardSnapshot(
        today: LocalDate,
        global: WorkoutGlobalAggregateRow,
        breakdown: List<ExerciseAggregateRow>,
        unlockedMinutes: Int,
        recentDays: List<DailyProgressEntity>,
        activeDayKeys: List<String>,
        highestDailyPts: Long,
    ): AnalyticsDashboardSnapshot {
        val pointsByDay = recentDays.associateBy({ it.dayKey }, { it.earnedPoints })
        val minutesByDay = recentDays.associateBy({ it.dayKey }, { it.earnedMinutes.toLong() })

        val weeklyActivity = AnalyticsCalculator.buildDailySeries(
            today = today,
            daysCount = 7,
            valuesByDayKey = pointsByDay,
            useShortWeekdayLabel = true,
        )
        val pointsOverTime = AnalyticsCalculator.buildDailySeries(
            today = today,
            daysCount = 14,
            valuesByDayKey = pointsByDay,
            useShortWeekdayLabel = false,
        )
        val screenTimeEarned = AnalyticsCalculator.buildDailySeries(
            today = today,
            daysCount = 7,
            valuesByDayKey = minutesByDay,
            useShortWeekdayLabel = true,
        )
        val heatmap = AnalyticsCalculator.buildMonthlyHeatmap(
            today = today,
            pointsByDayKey = pointsByDay,
            daysCount = 30,
        )

        val breakdownMap = breakdown.associateBy { it.exerciseType }
        val distribution = AnalyticsCalculator.buildExerciseDistribution(
            breakdownMap.mapValues { (_, row) ->
                Triple(row.sessionCount, row.totalUnits, row.totalPoints)
            }
        )
        val mostFrequent = breakdown.maxByOrNull { it.sessionCount }?.exerciseType

        val personalRecords = PersonalRecords(
            highestDailyPoints = highestDailyPts,
            mostSquatsInSession = breakdownMap[ExerciseType.SQUAT]?.bestSingleSession ?: 0,
            mostPushUpsInSession = breakdownMap[ExerciseType.PUSH_UP]?.bestSingleSession ?: 0,
            longestPlankSeconds = breakdownMap[ExerciseType.PLANK]?.bestSingleSession ?: 0,
            mostJumpingJacksInSession = breakdownMap[ExerciseType.JUMPING_JACK]?.bestSingleSession ?: 0,
        )

        val streaks = AnalyticsCalculator.computeStreaks(
            activeDayKeys = activeDayKeys,
            today = today,
        )

        return AnalyticsDashboardSnapshot(
            totalWorkouts = global.totalWorkouts,
            totalRepetitions = global.totalReps,
            totalPlankSeconds = global.totalPlankSeconds,
            totalPointsEarned = global.totalPoints,
            totalWorkoutDurationSeconds = global.totalDurationSeconds,
            totalScreenTimeUnlockedMinutes = unlockedMinutes,
            todayPointsEarned = pointsByDay[today.toString()] ?: 0L,
            weeklyPointsEarned = weeklyActivity.sumOf { it.value },
            monthlyPointsEarned = heatmap.sumOf { it.pointsEarned },
            mostFrequentExercise = mostFrequent,
            streaks = streaks,
            weeklyActivitySeries = weeklyActivity,
            pointsOverTimeSeries = pointsOverTime,
            screenTimeEarnedSeries = screenTimeEarned,
            exerciseDistribution = distribution,
            monthlyConsistency = heatmap,
            personalRecords = personalRecords,
        )
    }
}
