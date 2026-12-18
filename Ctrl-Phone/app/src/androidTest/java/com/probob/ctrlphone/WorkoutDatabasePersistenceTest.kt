package com.probob.ctrlphone

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.repository.PointEconomyRepository
import com.probob.ctrlphone.data.repository.WorkoutRepository
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutDatabasePersistenceTest {

    private lateinit var database: ReplockDatabase
    private lateinit var economyRepository: PointEconomyRepository
    private lateinit var workoutRepository: WorkoutRepository
    private var fakeNowMs: Long = 1_750_000_000_000L

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, ReplockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        economyRepository = PointEconomyRepository(
            database = database,
            clock = { fakeNowMs },
        )
        workoutRepository = WorkoutRepository(economyRepository)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun pushUpAndSquatWorkouts_persistAtomicallyAndPreventDuplicates() = runBlocking {
        economyRepository.ensureInitialized()

        val squatResult = economyRepository.recordCompletedSquatWorkout(
            sessionKey = "squat_1",
            validReps = 6,
            durationSeconds = 30,
            startedAtEpochMs = fakeNowMs - 30_000L,
            completedAtEpochMs = fakeNowMs,
        )
        assertTrue(squatResult is EconomyResult.Success)

        val pushUpResult = workoutRepository.saveCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "pushup_1",
            validReps = 5,
            durationSeconds = 40,
            startedAtEpochMs = fakeNowMs - 40_000L,
            completedAtEpochMs = fakeNowMs,
        )
        assertTrue(pushUpResult is EconomyResult.Success)

        val duplicateResult = workoutRepository.saveCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "pushup_1",
            validReps = 5,
            durationSeconds = 40,
            startedAtEpochMs = fakeNowMs - 40_000L,
            completedAtEpochMs = fakeNowMs,
        )
        assertTrue(duplicateResult is EconomyResult.DuplicateTransaction)

        val plankResult = workoutRepository.saveCompletedWorkout(
            exerciseType = ExerciseType.PLANK,
            sessionKey = "plank_1",
            validReps = 35,
            durationSeconds = 42,
            startedAtEpochMs = fakeNowMs - 42_000L,
            completedAtEpochMs = fakeNowMs,
        )
        assertTrue(plankResult is EconomyResult.Success)

        val jackResult = workoutRepository.saveCompletedWorkout(
            exerciseType = ExerciseType.JUMPING_JACK,
            sessionKey = "jack_1",
            validReps = 20,
            durationSeconds = 25,
            startedAtEpochMs = fakeNowMs - 25_000L,
            completedAtEpochMs = fakeNowMs,
        )
        assertTrue(jackResult is EconomyResult.Success)

        val duplicatePlank = workoutRepository.saveCompletedWorkout(
            exerciseType = ExerciseType.PLANK,
            sessionKey = "plank_1",
            validReps = 35,
            durationSeconds = 42,
            startedAtEpochMs = fakeNowMs - 42_000L,
            completedAtEpochMs = fakeNowMs,
        )
        assertTrue(duplicatePlank is EconomyResult.DuplicateTransaction)

        val expectedTotalPoints =
            6L * EconomyConfig.POINTS_PER_SQUAT_REP +
                5L * EconomyConfig.POINTS_PER_PUSH_UP_REP +
                35L * EconomyConfig.POINTS_PER_PLANK_SECOND +
                20L * EconomyConfig.POINTS_PER_JUMPING_JACK_REP
        val balance = economyRepository.getBalanceSnapshot()
        assertEquals(expectedTotalPoints, balance.availablePoints)

        val workouts = workoutRepository.observeRecentWorkouts(10).first()
        assertEquals(4, workouts.size)
        assertTrue(workouts.any { it.exerciseType == ExerciseType.SQUAT && it.validReps == 6 })
        assertTrue(workouts.any { it.exerciseType == ExerciseType.PUSH_UP && it.validReps == 5 })
        assertTrue(workouts.any { it.exerciseType == ExerciseType.PLANK && it.validReps == 35 })
        assertTrue(workouts.any { it.exerciseType == ExerciseType.JUMPING_JACK && it.validReps == 20 })
    }
}
