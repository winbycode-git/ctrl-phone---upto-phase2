package com.probob.ctrlphone

import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.security.IntegrityErrorCode
import com.probob.ctrlphone.domain.security.RewardSecurityValidator
import com.probob.ctrlphone.domain.security.RewardValidationResult
import com.probob.ctrlphone.domain.security.TimeIntegrityValidator
import com.probob.ctrlphone.domain.workout.BodyPoint2D
import com.probob.ctrlphone.domain.workout.FrameValidationStatus
import com.probob.ctrlphone.domain.workout.JumpingJackRepStateMachine
import com.probob.ctrlphone.domain.workout.PlankHoldStateMachine
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseFrameIntegrityGate
import com.probob.ctrlphone.domain.workout.PushUpRepStateMachine
import com.probob.ctrlphone.domain.workout.SquatExerciseDetector
import com.probob.ctrlphone.domain.workout.WorkoutSessionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase6SecurityAndIntegrityTest {

    private fun validFrame(timestampMs: Long, frameId: Long = 0L): PoseFrame {
        return PoseFrame(
            timestampMs = timestampMs,
            imageWidth = 480,
            imageHeight = 640,
            leftShoulder = BodyPoint2D(200f, 180f, 0f, 0.9f),
            rightShoulder = BodyPoint2D(280f, 180f, 0f, 0.9f),
            leftElbow = BodyPoint2D(180f, 250f, 0f, 0.9f),
            rightElbow = BodyPoint2D(300f, 250f, 0f, 0.9f),
            leftWrist = BodyPoint2D(170f, 320f, 0f, 0.9f),
            rightWrist = BodyPoint2D(310f, 320f, 0f, 0.9f),
            leftHip = BodyPoint2D(210f, 350f, 0f, 0.9f),
            rightHip = BodyPoint2D(270f, 350f, 0f, 0.9f),
            leftKnee = BodyPoint2D(210f, 470f, 0f, 0.9f),
            rightKnee = BodyPoint2D(270f, 470f, 0f, 0.9f),
            leftAnkle = BodyPoint2D(210f, 580f, 0f, 0.9f),
            rightAnkle = BodyPoint2D(270f, 580f, 0f, 0.9f),
            frameId = frameId,
        )
    }

    @Test
    fun frameIntegrityGate_rejectsDuplicateIdsNonMonotonicTimestampsAndCorruptCoordinates() {
        val gate = PoseFrameIntegrityGate()
        assertEquals(FrameValidationStatus.VALID, gate.validate(validFrame(timestampMs = 100L, frameId = 1L)))
        assertEquals(FrameValidationStatus.DUPLICATE_FRAME_ID, gate.validate(validFrame(timestampMs = 150L, frameId = 1L)))
        assertEquals(FrameValidationStatus.NON_MONOTONIC_TIMESTAMP, gate.validate(validFrame(timestampMs = 100L, frameId = 2L)))
        assertEquals(FrameValidationStatus.NON_MONOTONIC_TIMESTAMP, gate.validate(validFrame(timestampMs = 80L, frameId = 3L)))
        assertEquals(
            FrameValidationStatus.INVALID_DIMENSIONS,
            gate.validate(validFrame(timestampMs = 200L, frameId = 4L).copy(imageWidth = 0))
        )
        assertEquals(
            FrameValidationStatus.INVALID_COORDINATES,
            gate.validate(
                validFrame(timestampMs = 250L, frameId = 5L).copy(
                    leftHip = BodyPoint2D(Float.NaN, 300f, 0f, 0.9f)
                )
            )
        )
        assertEquals(
            FrameValidationStatus.INVALID_COORDINATES,
            gate.validate(
                validFrame(timestampMs = 300L, frameId = 6L).copy(
                    rightKnee = BodyPoint2D(250f, Float.POSITIVE_INFINITY, 0f, 0.9f)
                )
            )
        )
        assertEquals(FrameValidationStatus.VALID, gate.validate(validFrame(timestampMs = 350L, frameId = 7L)))
    }

    @Test
    fun sessionManager_usesMonotonicDurationAndExcludesPausedTimeAcrossAllFourExercises() {
        val detectors = listOf(
            SquatExerciseDetector(),
            PushUpRepStateMachine(),
            PlankHoldStateMachine(),
            JumpingJackRepStateMachine(),
        )
        for (detector in detectors) {
            var wallMs = 1_750_000_000_000L
            var monoMs = 10_000L
            val manager = WorkoutSessionManager(
                detector = detector,
                clock = { wallMs },
                monotonicClock = { monoMs },
            )
            manager.start()

            // Feed 1 valid frame + 1 duplicate frame + 1 invalid frame
            manager.processFrame(validFrame(timestampMs = monoMs, frameId = 1L))
            manager.processFrame(validFrame(timestampMs = monoMs, frameId = 1L))
            manager.processFrame(validFrame(timestampMs = monoMs + 50L, frameId = 2L).copy(imageWidth = -1))

            monoMs += 5_000L
            wallMs += 3_600_000L // Simulate malicious +1h wall clock jump mid-workout
            manager.pause()

            // Advance 60 seconds while paused (must NOT count!)
            monoMs += 60_000L
            manager.resume()
            monoMs += 3_000L

            val snapshot = manager.claimForCompletion()
            assertNotNull(snapshot)
            assertEquals(8_000L, snapshot!!.monotonicActiveDurationMs)
            assertEquals(8, snapshot.durationSeconds)
            assertEquals(1, snapshot.rejectedDuplicateFrames)
            assertEquals(1, snapshot.rejectedInvalidFrames)

            // Duplicate claim must return null
            assertNull(manager.claimForCompletion())
        }
    }

    @Test
    fun rewardSecurityValidator_acceptsGenuineWorkoutsForAllFourExercises() {
        val nowMs = 1_750_000_000_000L
        val cases = listOf(
            Triple(ExerciseType.SQUAT, 10, 20),
            Triple(ExerciseType.PUSH_UP, 10, 20),
            Triple(ExerciseType.PLANK, 30, 30),
            Triple(ExerciseType.JUMPING_JACK, 20, 15),
        )
        for ((type, units, durationSec) in cases) {
            val res = RewardSecurityValidator.validateCompletedWorkout(
                sessionKey = "workout_${type.name.lowercase()}_valid1",
                exerciseType = type,
                validUnits = units,
                durationSeconds = durationSec,
                startedAtEpochMs = nowMs - durationSec * 1_000L,
                completedAtEpochMs = nowMs,
                nowEpochMs = nowMs,
                monotonicActiveDurationMs = durationSec * 1_000L,
                lastTrustedEpochMs = nowMs - 60_000L,
            )
            assertTrue("Expected $type to pass validation, got $res", res is RewardValidationResult.Valid)
        }
    }

    @Test
    fun rewardSecurityValidator_rejectsSpoofedAmountsInvalidKeysClockRollbackAndImplausibleRates() {
        val nowMs = 1_750_000_000_000L

        // Invalid session key
        val badKey = RewardSecurityValidator.validateCompletedWorkout(
            sessionKey = "bad key!!",
            exerciseType = ExerciseType.SQUAT,
            validUnits = 5,
            durationSeconds = 15,
            startedAtEpochMs = nowMs - 15_000L,
            completedAtEpochMs = nowMs,
            nowEpochMs = nowMs,
        )
        assertEquals(IntegrityErrorCode.INVALID_SESSION_ID, (badKey as RewardValidationResult.Rejected).code)

        // Spoofed reward amount (5 push-ups = 50 canonical pts, claiming 500)
        val spoofed = RewardSecurityValidator.validateCompletedWorkout(
            sessionKey = "push_spoof_1",
            exerciseType = ExerciseType.PUSH_UP,
            validUnits = 5,
            durationSeconds = 20,
            startedAtEpochMs = nowMs - 20_000L,
            completedAtEpochMs = nowMs,
            nowEpochMs = nowMs,
            claimedPoints = 500L,
        )
        assertEquals(IntegrityErrorCode.REWARD_AMOUNT_MISMATCH, (spoofed as RewardValidationResult.Rejected).code)

        // Implausible squat burst (50 squats in 1s)
        val burstSquat = RewardSecurityValidator.validateCompletedWorkout(
            sessionKey = "squat_burst_1",
            exerciseType = ExerciseType.SQUAT,
            validUnits = 50,
            durationSeconds = 1,
            startedAtEpochMs = nowMs - 1_000L,
            completedAtEpochMs = nowMs,
            nowEpochMs = nowMs,
            monotonicActiveDurationMs = 1_000L,
        )
        assertEquals(IntegrityErrorCode.IMPLAUSIBLE_EXERCISE_RATE, (burstSquat as RewardValidationResult.Rejected).code)

        // Implausible plank (60s hold reported in 5s elapsed)
        val impossiblePlank = RewardSecurityValidator.validateCompletedWorkout(
            sessionKey = "plank_bad_1",
            exerciseType = ExerciseType.PLANK,
            validUnits = 60,
            durationSeconds = 5,
            startedAtEpochMs = nowMs - 5_000L,
            completedAtEpochMs = nowMs,
            nowEpochMs = nowMs,
            monotonicActiveDurationMs = 5_000L,
        )
        assertEquals(IntegrityErrorCode.IMPLAUSIBLE_EXERCISE_RATE, (impossiblePlank as RewardValidationResult.Rejected).code)

        // Device clock rolled back 1 hour
        val rollback = RewardSecurityValidator.validateCompletedWorkout(
            sessionKey = "jack_rollback_1",
            exerciseType = ExerciseType.JUMPING_JACK,
            validUnits = 10,
            durationSeconds = 15,
            startedAtEpochMs = nowMs - 15_000L,
            completedAtEpochMs = nowMs,
            nowEpochMs = nowMs,
            lastTrustedEpochMs = nowMs + 3_600_000L,
        )
        assertEquals(IntegrityErrorCode.CLOCK_ROLLBACK_DETECTED, (rollback as RewardValidationResult.Rejected).code)
        assertTrue(rollback.retryable)

        // Monotonic duration drift > 120s
        val drift = RewardSecurityValidator.validateCompletedWorkout(
            sessionKey = "push_drift_1",
            exerciseType = ExerciseType.PUSH_UP,
            validUnits = 5,
            durationSeconds = 300,
            startedAtEpochMs = nowMs - 300_000L,
            completedAtEpochMs = nowMs,
            nowEpochMs = nowMs,
            monotonicActiveDurationMs = 15_000L,
        )
        assertEquals(IntegrityErrorCode.DURATION_MISMATCH, (drift as RewardValidationResult.Rejected).code)
    }

    @Test
    fun unlockSessionValidation_blocksClockRollbackResurrection() {
        val startMs = 1_750_000_000_000L
        val expiresMs = startMs + 5 * 60_000L
        val rolledBackNow = startMs + 60_000L
        val lastTrustedAfterExpiry = expiresMs + 10 * 60_000L

        assertFalse(
            TimeIntegrityValidator.isUnlockSessionValid(
                startedAtMs = startMs,
                expiresAtMs = expiresMs,
                nowEpochMs = rolledBackNow,
                lastTrustedEpochMs = lastTrustedAfterExpiry,
            )
        )
        assertTrue(
            TimeIntegrityValidator.isUnlockSessionValid(
                startedAtMs = startMs,
                expiresAtMs = expiresMs,
                nowEpochMs = startMs + 60_000L,
                lastTrustedEpochMs = startMs + 55_000L,
            )
        )
    }

    @Test
    fun auditBalance_detectsDiscrepancyBetweenStoredBalanceAndPointLots() {
        val clean = RewardSecurityValidator.auditBalance(
            recordedBalance = 150L,
            ledgerLotsBalance = 150L,
            checkedAtEpochMs = 1_750_000_000_000L,
        )
        assertTrue(clean.isConsistent)
        assertEquals(0L, clean.discrepancy)

        val tampered = RewardSecurityValidator.auditBalance(
            recordedBalance = 999L,
            ledgerLotsBalance = 150L,
            checkedAtEpochMs = 1_750_000_000_000L,
        )
        assertFalse(tampered.isConsistent)
        assertEquals(849L, tampered.discrepancy)
    }
}
