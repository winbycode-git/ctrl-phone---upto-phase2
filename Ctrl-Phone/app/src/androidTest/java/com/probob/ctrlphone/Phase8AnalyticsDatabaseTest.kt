package com.probob.ctrlphone

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.data.repository.AnalyticsRepository
import com.probob.ctrlphone.domain.analytics.HistoryDateFilter
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class Phase8AnalyticsDatabaseTest {

    private lateinit var context: Context
    private lateinit var database: ReplockDatabase
    private lateinit var analyticsRepo: AnalyticsRepository
    private val zone = ZoneId.of("UTC")
    private var nowMs: Long = 0L

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        nowMs = ZonedDateTime.of(2026, 6, 15, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        database = Room.inMemoryDatabaseBuilder(context, ReplockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        analyticsRepo = AnalyticsRepository(
            database = database,
            clock = { nowMs },
            zoneIdProvider = { zone },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun aggregatesPersonalRecordsStreaksAndFilters_ignoreZeroRepSessions() = runBlocking {
        val wDao = database.workoutSessionDao()
        val dDao = database.dailyProgressDao()

        // Valid sessions across exercises
        wDao.insert(WorkoutSessionEntity(sessionKey = "s1", exerciseType = ExerciseType.SQUAT, validReps = 20, pointsEarned = 100, durationSeconds = 40, startedAtEpochMs = nowMs - 40_000, completedAtEpochMs = nowMs))
        wDao.insert(WorkoutSessionEntity(sessionKey = "p1", exerciseType = ExerciseType.PUSH_UP, validReps = 12, pointsEarned = 120, durationSeconds = 35, startedAtEpochMs = nowMs - 35_000, completedAtEpochMs = nowMs))
        wDao.insert(WorkoutSessionEntity(sessionKey = "p2", exerciseType = ExerciseType.PUSH_UP, validReps = 8, pointsEarned = 80, durationSeconds = 25, startedAtEpochMs = nowMs - 86_400_000L - 25_000, completedAtEpochMs = nowMs - 86_400_000L))
        wDao.insert(WorkoutSessionEntity(sessionKey = "pl1", exerciseType = ExerciseType.PLANK, validReps = 45, pointsEarned = 45, durationSeconds = 45, startedAtEpochMs = nowMs - 45_000, completedAtEpochMs = nowMs))
        wDao.insert(WorkoutSessionEntity(sessionKey = "jj1", exerciseType = ExerciseType.JUMPING_JACK, validReps = 30, pointsEarned = 60, durationSeconds = 30, startedAtEpochMs = nowMs - 10 * 86_400_000L, completedAtEpochMs = nowMs - 10 * 86_400_000L))
        // Zero-rep incomplete session must be ignored
        wDao.insert(WorkoutSessionEntity(sessionKey = "zero1", exerciseType = ExerciseType.SQUAT, validReps = 0, pointsEarned = 0, durationSeconds = 5, startedAtEpochMs = nowMs - 5_000, completedAtEpochMs = nowMs))

        dDao.upsert(DailyProgressEntity(dayKey = "2026-06-14", earnedPoints = 80L, earnedMinutes = 8))
        dDao.upsert(DailyProgressEntity(dayKey = "2026-06-15", earnedPoints = 265L, earnedMinutes = 26))

        val dashboard = analyticsRepo.observeDashboard().first()
        assertEquals(5, dashboard.totalWorkouts)
        assertEquals(70L, dashboard.totalRepetitions) // 20 + 12 + 8 + 30
        assertEquals(45L, dashboard.totalPlankSeconds)
        assertEquals(405L, dashboard.totalPointsEarned)
        assertEquals(ExerciseType.PUSH_UP, dashboard.mostFrequentExercise)
        assertEquals(2, dashboard.streaks.currentStreakDays)
        assertEquals(2, dashboard.streaks.bestStreakDays)
        assertEquals(265L, dashboard.personalRecords.highestDailyPoints)
        assertEquals(20, dashboard.personalRecords.mostSquatsInSession)
        assertEquals(12, dashboard.personalRecords.mostPushUpsInSession)
        assertEquals(45, dashboard.personalRecords.longestPlankSeconds)
        assertEquals(30, dashboard.personalRecords.mostJumpingJacksInSession)

        // Filtered queries
        val pushUps7d = analyticsRepo.observeFilteredWorkouts(ExerciseType.PUSH_UP, HistoryDateFilter.LAST_7_DAYS).first()
        assertEquals(2, pushUps7d.size)
        val jacks7d = analyticsRepo.observeFilteredWorkouts(ExerciseType.JUMPING_JACK, HistoryDateFilter.LAST_7_DAYS).first()
        assertEquals(0, jacks7d.size)
        val jacksAll = analyticsRepo.observeFilteredWorkouts(ExerciseType.JUMPING_JACK, HistoryDateFilter.ALL_TIME).first()
        assertEquals(1, jacksAll.size)
    }

    @Test
    fun analyticsData_persistsAcrossAppRestart() = runBlocking {
        val dbName = "phase8_restart_test.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val db1 = Room.databaseBuilder(context, ReplockDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            db1.workoutSessionDao().insert(
                WorkoutSessionEntity(sessionKey = "persist_1", exerciseType = ExerciseType.SQUAT, validReps = 15, pointsEarned = 75, durationSeconds = 30, startedAtEpochMs = nowMs - 30_000, completedAtEpochMs = nowMs)
            )
        } finally {
            db1.close()
        }

        val db2 = Room.databaseBuilder(context, ReplockDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val repo2 = AnalyticsRepository(db2, clock = { nowMs }, zoneIdProvider = { zone })
            val snap = repo2.observeDashboard().first()
            assertEquals(1, snap.totalWorkouts)
            assertEquals(15, snap.personalRecords.mostSquatsInSession)
        } finally {
            db2.close()
            dbFile.delete()
        }
    }
}
