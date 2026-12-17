package com.probob.ctrlphone

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.workout.BodyPoint2D
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.domain.workout.SquatDetectionConfig
import com.probob.ctrlphone.domain.workout.SquatPhase
import com.probob.ctrlphone.domain.workout.SquatRepStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SquatRepStateMachineTest {

    private fun makeFrame(
        timestampMs: Long,
        shoulderX: Float,
        shoulderY: Float,
        hipX: Float,
        hipY: Float,
        kneeX: Float,
        kneeY: Float,
        ankleX: Float,
        ankleY: Float,
        likelihood: Float = 0.95f,
        rightVisible: Boolean = true,
        width: Int = 720,
        height: Int = 1280
    ): PoseFrame {
        val rightProb = if (rightVisible) likelihood else 0.1f
        return PoseFrame(
            timestampMs = timestampMs,
            imageWidth = width,
            imageHeight = height,
            leftShoulder = BodyPoint2D(shoulderX - 30f, shoulderY, likelihood = likelihood),
            rightShoulder = BodyPoint2D(shoulderX + 30f, shoulderY, likelihood = rightProb),
            leftHip = BodyPoint2D(hipX - 25f, hipY, likelihood = likelihood),
            rightHip = BodyPoint2D(hipX + 25f, hipY, likelihood = rightProb),
            leftKnee = BodyPoint2D(kneeX - 25f, kneeY, likelihood = likelihood),
            rightKnee = BodyPoint2D(kneeX + 25f, kneeY, likelihood = rightProb),
            leftAnkle = BodyPoint2D(ankleX - 25f, ankleY, likelihood = likelihood),
            rightAnkle = BodyPoint2D(ankleX + 25f, ankleY, likelihood = rightProb)
        )
    }

    private fun standingFrame(t: Long, rightVisible: Boolean = true): PoseFrame =
        makeFrame(t, 360f, 260f, 360f, 600f, 360f, 840f, 360f, 1080f, rightVisible = rightVisible)

    private fun descendingFrame(t: Long, rightVisible: Boolean = true): PoseFrame =
        makeFrame(t, 355f, 345f, 335f, 665f, 420f, 865f, 360f, 1080f, rightVisible = rightVisible)

    private fun bottomFrame(t: Long, rightVisible: Boolean = true): PoseFrame =
        makeFrame(t, 330f, 535f, 275f, 855f, 475f, 900f, 360f, 1080f, rightVisible = rightVisible)

    private fun shallowSquatFrame(t: Long): PoseFrame =
        makeFrame(t, 358f, 315f, 345f, 635f, 395f, 855f, 360f, 1080f)

    private fun runCompleteSquatCycle(
        machine: SquatRepStateMachine,
        startTimeMs: Long,
        stepMs: Long = 80L,
        rightVisible: Boolean = true
    ): Pair<Long, Boolean> {
        var t = startTimeMs
        var sawDescending = false
        var sawBottom = false
        var sawAscending = false
        var sawCompleted = false

        // Stand steady
        repeat(3) {
            val snap = machine.processFrame(standingFrame(t, rightVisible), isCountingActive = true)
            t += stepMs
            if (snap.phase == SquatPhase.DESCENDING) sawDescending = true
        }
        // Descend
        repeat(4) {
            val snap = machine.processFrame(descendingFrame(t, rightVisible), isCountingActive = true)
            t += stepMs
            if (snap.phase == SquatPhase.DESCENDING) sawDescending = true
        }
        // Bottom depth
        repeat(5) {
            val snap = machine.processFrame(bottomFrame(t, rightVisible), isCountingActive = true)
            t += stepMs
            if (snap.phase == SquatPhase.BOTTOM_POSITION) sawBottom = true
        }
        // Ascend
        repeat(3) {
            val snap = machine.processFrame(descendingFrame(t, rightVisible), isCountingActive = true)
            t += stepMs
            if (snap.phase == SquatPhase.ASCENDING) sawAscending = true
        }
        // Return to stand
        repeat(4) {
            val snap = machine.processFrame(standingFrame(t, rightVisible), isCountingActive = true)
            t += stepMs
            if (snap.phase == SquatPhase.VALID_REP_COMPLETED && snap.repJustCompleted) {
                sawCompleted = true
            }
        }

        assertTrue("Expected DESCENDING phase", sawDescending)
        assertTrue("Expected BOTTOM_POSITION phase", sawBottom)
        assertTrue("Expected ASCENDING phase", sawAscending)
        assertTrue("Expected VALID_REP_COMPLETED event", sawCompleted)
        return t to sawCompleted
    }

    @Test
    fun completeSquatCycle_transitionsAllStatesAndAwardsCentralizedPoints() {
        val machine = SquatRepStateMachine()
        val (_, completed) = runCompleteSquatCycle(machine, startTimeMs = 1_000L)
        assertTrue(completed)

        val finalSnap = machine.processFrame(standingFrame(5_000L), isCountingActive = true)
        assertEquals(1, finalSnap.repCount)
        assertEquals(EconomyConfig.POINTS_PER_SQUAT_REP, finalSnap.pointsEarned)
        assertEquals(SquatPhase.STANDING, finalSnap.phase)
    }

    @Test
    fun multipleConsecutiveSquats_countAccuratelyWithoutDuplicates() {
        val machine = SquatRepStateMachine()
        var t = 1_000L
        repeat(3) {
            val (nextT, _) = runCompleteSquatCycle(machine, startTimeMs = t)
            t = nextT + 500L
        }
        val snap = machine.processFrame(standingFrame(t), isCountingActive = true)
        assertEquals(3, snap.repCount)
        assertEquals(3L * EconomyConfig.POINTS_PER_SQUAT_REP, snap.pointsEarned)
    }

    @Test
    fun incompleteShallowSquat_doesNotCount() {
        val machine = SquatRepStateMachine()
        var t = 1_000L
        repeat(3) {
            machine.processFrame(standingFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(6) {
            machine.processFrame(shallowSquatFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(5) {
            val snap = machine.processFrame(standingFrame(t), isCountingActive = true)
            assertFalse(snap.repJustCompleted)
            assertEquals(0, snap.repCount)
            t += 80L
        }
    }

    @Test
    fun tooFastMovementNoise_isRejectedByDurationGuard() {
        val config = SquatDetectionConfig(minSquatDurationMs = 900L)
        val machine = SquatRepStateMachine(config)
        var t = 1_000L
        repeat(3) {
            machine.processFrame(standingFrame(t), isCountingActive = true)
            t += 20L
        }
        repeat(4) {
            machine.processFrame(descendingFrame(t), isCountingActive = true)
            t += 20L
        }
        repeat(4) {
            machine.processFrame(bottomFrame(t), isCountingActive = true)
            t += 20L
        }
        repeat(6) {
            val snap = machine.processFrame(standingFrame(t), isCountingActive = true)
            assertEquals(0, snap.repCount)
            t += 20L
        }
    }

    @Test
    fun countingInactive_neverIncrementsReps() {
        val machine = SquatRepStateMachine()
        var t = 1_000L
        repeat(4) {
            machine.processFrame(standingFrame(t), isCountingActive = false)
            t += 100L
        }
        repeat(5) {
            machine.processFrame(bottomFrame(t), isCountingActive = false)
            t += 100L
        }
        repeat(5) {
            val snap = machine.processFrame(standingFrame(t), isCountingActive = false)
            assertEquals(0, snap.repCount)
            assertEquals(0L, snap.pointsEarned)
            t += 100L
        }
    }

    @Test
    fun temporaryLandmarkLoss_recoversGracefully_whileExtendedLossResets() {
        val machine = SquatRepStateMachine()
        var t = 1_000L
        repeat(3) {
            machine.processFrame(standingFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(4) {
            machine.processFrame(descendingFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(5) {
            machine.processFrame(bottomFrame(t), isCountingActive = true)
            t += 80L
        }
        // Brief 200ms occlusion (within 500ms grace period)
        val occludedFrame = PoseFrame(timestampMs = t, imageWidth = 720, imageHeight = 1280)
        machine.processFrame(occludedFrame, isCountingActive = true)
        t += 200L

        repeat(3) {
            machine.processFrame(descendingFrame(t), isCountingActive = true)
            t += 80L
        }
        var counted = false
        repeat(5) {
            val snap = machine.processFrame(standingFrame(t), isCountingActive = true)
            if (snap.repJustCompleted) counted = true
            t += 80L
        }
        assertTrue("Short landmark loss should not abort valid squat", counted)

        // Now go to bottom and drop landmarks for > 1600ms -> should reset cleanly with NO rep
        repeat(4) {
            machine.processFrame(descendingFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(5) {
            machine.processFrame(bottomFrame(t), isCountingActive = true)
            t += 80L
        }
        val lostSnap = machine.processFrame(
            PoseFrame(timestampMs = t + 2_000L, imageWidth = 720, imageHeight = 1280),
            isCountingActive = true
        )
        assertEquals(SquatPhase.STANDING, lostSnap.phase)
        assertEquals(PoseTrackingStatus.NO_PERSON, lostSnap.trackingStatus)
        val afterReturn = machine.processFrame(standingFrame(t + 2_100L), isCountingActive = true)
        assertEquals(1, afterReturn.repCount)
    }

    @Test
    fun sideProfileSingleLegVisible_stillDetectsValidSquat() {
        val machine = SquatRepStateMachine()
        runCompleteSquatCycle(machine, startTimeMs = 1_000L, rightVisible = false)
        val snap = machine.processFrame(standingFrame(5_000L, rightVisible = false), isCountingActive = true)
        assertEquals(1, snap.repCount)
    }

    @Test
    fun framingTooClose_surfacesClearGuidanceWithoutFalseRep() {
        val machine = SquatRepStateMachine()
        val clippedCloseFrame = makeFrame(
            timestampMs = 1_000L,
            shoulderX = 360f,
            shoulderY = 10f,
            hipX = 360f,
            hipY = 580f,
            kneeX = 360f,
            kneeY = 920f,
            ankleX = 360f,
            ankleY = 1270f
        )
        val snap = machine.processFrame(clippedCloseFrame, isCountingActive = true)
        assertEquals(PoseTrackingStatus.FRAMING_TOO_CLOSE, snap.trackingStatus)
        assertTrue(snap.guidanceMessage.contains("farther", ignoreCase = true))
        assertEquals(0, snap.repCount)
    }
}
