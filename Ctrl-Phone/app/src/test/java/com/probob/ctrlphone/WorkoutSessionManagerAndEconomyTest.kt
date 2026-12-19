package com.probob.ctrlphone

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseCatalog
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.workout.BodyPoint2D
import com.probob.ctrlphone.domain.workout.JumpingJackRepStateMachine
import com.probob.ctrlphone.domain.workout.PlankHoldStateMachine
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PushUpRepStateMachine
import com.probob.ctrlphone.domain.workout.SquatExerciseDetector
import com.probob.ctrlphone.domain.workout.WorkoutSessionManager
import com.probob.ctrlphone.domain.workout.WorkoutSessionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSessionManagerAndEconomyTest {

    private fun pushUpReadyFrame(t: Long) = PoseFrame(
        timestampMs = t,
        imageWidth = 1280,
        imageHeight = 720,
        leftShoulder = BodyPoint2D(340f, 310f, likelihood = 0.95f),
        leftElbow = BodyPoint2D(350f, 435f, likelihood = 0.95f),
        leftWrist = BodyPoint2D(340f, 560f, likelihood = 0.95f),
        leftHip = BodyPoint2D(660f, 435f, likelihood = 0.95f),
        leftAnkle = BodyPoint2D(980f, 560f, likelihood = 0.95f),
    )

    private fun pushUpDescFrame(t: Long) = PoseFrame(
        timestampMs = t,
        imageWidth = 1280,
        imageHeight = 720,
        leftShoulder = BodyPoint2D(338f, 395f, likelihood = 0.95f),
        leftElbow = BodyPoint2D(395f, 468f, likelihood = 0.95f),
        leftWrist = BodyPoint2D(370f, 560f, likelihood = 0.95f),
        leftHip = BodyPoint2D(660f, 478f, likelihood = 0.95f),
        leftAnkle = BodyPoint2D(980f, 560f, likelihood = 0.95f),
    )

    private fun pushUpBottomFrame(t: Long) = PoseFrame(
        timestampMs = t,
        imageWidth = 1280,
        imageHeight = 720,
        leftShoulder = BodyPoint2D(335f, 475f, likelihood = 0.95f),
        leftElbow = BodyPoint2D(420f, 475f, likelihood = 0.95f),
        leftWrist = BodyPoint2D(410f, 560f, likelihood = 0.95f),
        leftHip = BodyPoint2D(660f, 518f, likelihood = 0.95f),
        leftAnkle = BodyPoint2D(980f, 560f, likelihood = 0.95f),
    )

    @Test
    fun workoutSessionManager_tracksPushUpSessionAndPreventsDuplicateClaim() {
        var fakeClockMs = 10_000L
        val manager = WorkoutSessionManager(
            detector = PushUpRepStateMachine(),
            clock = { fakeClockMs },
            sessionKeyGenerator = { "test_pushup_key_1" },
            monotonicClock = { fakeClockMs },
        )

        val started = manager.start()
        assertEquals(WorkoutSessionStage.ACTIVE, started.stage)
        assertEquals(ExerciseType.PUSH_UP, started.exerciseType)
        assertEquals("test_pushup_key_1", started.sessionKey)

        var t = 10_100L
        repeat(4) { manager.processFrame(pushUpReadyFrame(t)); t += 80L }
        repeat(4) { manager.processFrame(pushUpDescFrame(t)); t += 80L }
        repeat(5) { manager.processFrame(pushUpBottomFrame(t)); t += 80L }
        repeat(4) { manager.processFrame(pushUpDescFrame(t)); t += 80L }
        repeat(5) { manager.processFrame(pushUpReadyFrame(t)); t += 80L }

        manager.tickSecond()
        manager.tickSecond()
        fakeClockMs = 13_000L

        val stateBeforeClaim = manager.currentState()
        assertEquals(1, stateBeforeClaim.detection.repCount)
        assertEquals(EconomyConfig.POINTS_PER_PUSH_UP_REP, stateBeforeClaim.detection.pointsEarned)
        assertEquals(1, stateBeforeClaim.repPulseCounter)

        val claim = manager.claimForCompletion()
        assertNotNull(claim)
        assertEquals("test_pushup_key_1", claim!!.sessionKey)
        assertEquals(ExerciseType.PUSH_UP, claim.exerciseType)
        assertEquals(1, claim.validReps)
        assertEquals(3, claim.durationSeconds)

        // Duplicate claim attempt must return null
        assertNull(manager.claimForCompletion())

        val completed = manager.markCompleted()
        assertEquals(WorkoutSessionStage.COMPLETED, completed.stage)
        assertTrue(completed.isAnalysisPaused)
    }

    @Test
    fun workoutSessionManager_pausedStateIgnoresFramesAndTicks() {
        val manager = WorkoutSessionManager(detector = PushUpRepStateMachine())
        manager.start()
        manager.pause()
        assertEquals(WorkoutSessionStage.PAUSED, manager.currentState().stage)
        assertTrue(manager.currentState().isAnalysisPaused)

        manager.tickSecond()
        assertEquals(0, manager.currentState().elapsedSeconds)

        var t = 1_000L
        repeat(4) { manager.processFrame(pushUpReadyFrame(t)); t += 80L }
        repeat(5) { manager.processFrame(pushUpBottomFrame(t)); t += 80L }
        repeat(5) { manager.processFrame(pushUpReadyFrame(t)); t += 80L }
        assertEquals(0, manager.currentState().detection.repCount)

        manager.resume()
        assertEquals(WorkoutSessionStage.ACTIVE, manager.currentState().stage)
        manager.tickSecond()
        assertEquals(1, manager.currentState().elapsedSeconds)
    }

    @Test
    fun squatExerciseDetector_integratesThroughUnifiedSessionManager() {
        val manager = WorkoutSessionManager(detector = SquatExerciseDetector())
        val state = manager.start()
        assertEquals(ExerciseType.SQUAT, state.exerciseType)
        assertEquals(WorkoutSessionStage.ACTIVE, state.stage)
    }

    @Test
    fun plankAndJumpingJackDetectors_integrateThroughUnifiedSessionManager() {
        val plankManager = WorkoutSessionManager(
            detector = PlankHoldStateMachine(),
            clock = { 5_000L },
            sessionKeyGenerator = { "test_plank_1" },
        )
        val startedPlank = plankManager.start()
        assertEquals(ExerciseType.PLANK, startedPlank.exerciseType)

        var t = 1_000L
        val plankFrame = { time: Long ->
            PoseFrame(
                timestampMs = time,
                imageWidth = 1280,
                imageHeight = 720,
                leftShoulder = BodyPoint2D(320f, 400f, likelihood = 0.95f),
                leftHip = BodyPoint2D(560f, 450f, likelihood = 0.95f),
                leftKnee = BodyPoint2D(800f, 500f, likelihood = 0.95f),
                leftAnkle = BodyPoint2D(1040f, 550f, likelihood = 0.95f),
            )
        }
        repeat(3) { plankManager.processFrame(plankFrame(t)); t += 250L }
        repeat(9) { plankManager.processFrame(plankFrame(t)); t += 250L }

        val plankClaim = plankManager.claimForCompletion()
        assertNotNull(plankClaim)
        assertEquals(ExerciseType.PLANK, plankClaim!!.exerciseType)
        assertEquals(2, plankClaim.validReps)
        assertTrue(plankClaim.durationSeconds >= plankClaim.validReps)
        assertNull(plankManager.claimForCompletion())

        val jackManager = WorkoutSessionManager(detector = JumpingJackRepStateMachine())
        val startedJack = jackManager.start()
        assertEquals(ExerciseType.JUMPING_JACK, startedJack.exerciseType)
        assertEquals(WorkoutSessionStage.ACTIVE, startedJack.stage)
    }

    @Test
    fun exerciseCatalog_alignsWithCentralizedEconomyConfig() {
        val available = ExerciseCatalog.availableExercises()
        assertEquals(4, available.size)
        assertTrue(ExerciseCatalog.upcomingExercises().isEmpty())

        assertEquals(
            EconomyConfig.POINTS_PER_SQUAT_REP,
            ExerciseCatalog.definitionFor(ExerciseType.SQUAT).pointsPerUnit,
        )
        assertEquals(
            EconomyConfig.POINTS_PER_PUSH_UP_REP,
            ExerciseCatalog.definitionFor(ExerciseType.PUSH_UP).pointsPerUnit,
        )
        assertEquals(
            EconomyConfig.POINTS_PER_PLANK_SECOND,
            ExerciseCatalog.definitionFor(ExerciseType.PLANK).pointsPerUnit,
        )
        assertEquals(
            EconomyConfig.POINTS_PER_JUMPING_JACK_REP,
            ExerciseCatalog.definitionFor(ExerciseType.JUMPING_JACK).pointsPerUnit,
        )
        assertEquals("Live", ExerciseType.SQUAT.phaseLabel)
        assertEquals("Live", ExerciseType.PUSH_UP.phaseLabel)
        assertEquals("Live", ExerciseType.PLANK.phaseLabel)
        assertEquals("Live", ExerciseType.JUMPING_JACK.phaseLabel)

        assertEquals(
            EconomyConfig.POINTS_PER_PUSH_UP_REP * 4L,
            PointEconomyCalculator.pointsForExercise(ExerciseType.PUSH_UP, 4),
        )
        assertEquals(
            EconomyConfig.POINTS_PER_SQUAT_REP * 4L,
            PointEconomyCalculator.pointsForExercise(ExerciseType.SQUAT, 4),
        )
        assertEquals(
            EconomyConfig.POINTS_PER_PLANK_SECOND * 15L,
            PointEconomyCalculator.pointsForExercise(ExerciseType.PLANK, 15),
        )
        assertEquals(
            EconomyConfig.POINTS_PER_JUMPING_JACK_REP * 12L,
            PointEconomyCalculator.pointsForExercise(ExerciseType.JUMPING_JACK, 12),
        )
    }
}
