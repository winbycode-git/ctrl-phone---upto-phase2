package com.probob.ctrlphone

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.workout.BodyPoint2D
import com.probob.ctrlphone.domain.workout.PlankHoldStateMachine
import com.probob.ctrlphone.domain.workout.PlankPhase
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlankHoldStateMachineTest {

    private fun makePlankFrame(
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
        width: Int = 1280,
        height: Int = 720,
    ): PoseFrame {
        val rightProb = if (rightVisible) likelihood else 0.1f
        return PoseFrame(
            timestampMs = timestampMs,
            imageWidth = width,
            imageHeight = height,
            leftShoulder = BodyPoint2D(shoulderX, shoulderY, likelihood = likelihood),
            rightShoulder = BodyPoint2D(shoulderX + 6f, shoulderY + 4f, likelihood = rightProb),
            leftHip = BodyPoint2D(hipX, hipY, likelihood = likelihood),
            rightHip = BodyPoint2D(hipX + 6f, hipY + 4f, likelihood = rightProb),
            leftKnee = BodyPoint2D(kneeX, kneeY, likelihood = likelihood),
            rightKnee = BodyPoint2D(kneeX + 6f, kneeY + 4f, likelihood = rightProb),
            leftAnkle = BodyPoint2D(ankleX, ankleY, likelihood = likelihood),
            rightAnkle = BodyPoint2D(ankleX + 6f, ankleY + 4f, likelihood = rightProb),
        )
    }

    // Straight forearm plank (shoulder to ankle straight ~180 deg, horizontal ~12 deg)
    private fun validPlankFrame(t: Long, rightVisible: Boolean = true): PoseFrame = makePlankFrame(
        timestampMs = t,
        shoulderX = 320f,
        shoulderY = 400f,
        hipX = 560f,
        hipY = 450f,
        kneeX = 800f,
        kneeY = 500f,
        ankleX = 1040f,
        ankleY = 550f,
        rightVisible = rightVisible,
    )

    // Diagonal 3/4 camera perspective plank (~28 deg horizontal, ~154 deg alignment)
    private fun threeQuarterPlankFrame(t: Long): PoseFrame = makePlankFrame(
        timestampMs = t,
        shoulderX = 420f,
        shoulderY = 300f,
        hipX = 580f,
        hipY = 410f,
        kneeX = 720f,
        kneeY = 475f,
        ankleX = 860f,
        ankleY = 535f,
    )

    // Standing vertically (horizontal angle ~90 deg -> invalid)
    private fun standingFrame(t: Long): PoseFrame = makePlankFrame(
        timestampMs = t,
        shoulderX = 640f,
        shoulderY = 140f,
        hipX = 640f,
        hipY = 360f,
        kneeX = 640f,
        kneeY = 510f,
        ankleX = 640f,
        ankleY = 660f,
    )

    // Hips sagging strongly (~122 deg body angle)
    private fun saggingHipsFrame(t: Long): PoseFrame = makePlankFrame(
        timestampMs = t,
        shoulderX = 320f,
        shoulderY = 380f,
        hipX = 560f,
        hipY = 605f,
        kneeX = 800f,
        kneeY = 570f,
        ankleX = 1040f,
        ankleY = 540f,
    )

    // Knees bent down to floor (~100 deg knee angle)
    private fun bentKneesFrame(t: Long): PoseFrame = makePlankFrame(
        timestampMs = t,
        shoulderX = 320f,
        shoulderY = 400f,
        hipX = 560f,
        hipY = 450f,
        kneeX = 800f,
        kneeY = 560f,
        ankleX = 1040f,
        ankleY = 480f,
    )

    @Test
    fun validPlankHold_startsTimerOnlyAfterValidEntryAndAccumulatesSeconds() {
        val machine = PlankHoldStateMachine()
        var t = 1_000L

        // Preview mode must never accumulate hold time even with valid plank posture
        repeat(6) {
            val snap = machine.processPlankFrame(validPlankFrame(t), isCountingActive = false)
            assertEquals(0, snap.validHoldSeconds)
            assertEquals(0L, snap.pointsEarned)
            assertTrue(snap.isPostureValid)
            t += 500L
        }

        // Standing while active must keep timer at 0
        repeat(4) {
            val snap = machine.processPlankFrame(standingFrame(t), isCountingActive = true)
            assertEquals(PlankPhase.WAITING_FOR_POSITION, snap.phase)
            assertEquals(0, snap.validHoldSeconds)
            t += 250L
        }

        // Enter valid plank (3 frames to lock in), then hold for 4 full seconds (16 steps * 250ms)
        repeat(3) {
            machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        var lastSnap = machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
        assertEquals(PlankPhase.HOLDING_PLANK, lastSnap.phase)
        t += 250L

        repeat(15) {
            lastSnap = machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
            t += 250L
        }

        // Total valid frames after entry lock: 16 intervals * 250ms = 4,000ms -> 4s
        assertEquals(4, lastSnap.validHoldSeconds)
        assertEquals(4L * EconomyConfig.POINTS_PER_PLANK_SECOND, lastSnap.pointsEarned)
    }

    @Test
    fun invalidPosture_immediatelyPausesTimingAndNeverCountsBadDuration() {
        val machine = PlankHoldStateMachine()
        var t = 1_000L

        // Lock entry + accumulate 2 seconds (8 * 250ms)
        repeat(3) {
            machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        repeat(8) {
            machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        val beforeDrop = machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
        assertEquals(2, beforeDrop.validHoldSeconds)
        t += 250L

        // Sag hips for 4 full seconds -> phase transitions to POSTURE_LOST and 0 extra seconds added
        var sawPostureLost = false
        var sawLiftHipsGuidance = false
        repeat(16) {
            val snap = machine.processPlankFrame(saggingHipsFrame(t), isCountingActive = true)
            if (snap.phase == PlankPhase.POSTURE_LOST) sawPostureLost = true
            if (snap.guidanceMessage.contains("Lift your hips", ignoreCase = true)) {
                sawLiftHipsGuidance = true
            }
            assertEquals(2, snap.validHoldSeconds)
            t += 250L
        }
        assertTrue(sawPostureLost)
        assertTrue(sawLiftHipsGuidance)

        // Recover valid plank (2 recovery frames + 8 * 250ms = +2s -> total 4s)
        repeat(2) {
            machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        var recovered = machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
        t += 250L
        repeat(7) {
            recovered = machine.processPlankFrame(validPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        assertEquals(PlankPhase.HOLDING_PLANK, recovered.phase)
        assertEquals(4, recovered.validHoldSeconds)
    }

    @Test
    fun bentKnees_isRejectedWithClearGuidance() {
        val machine = PlankHoldStateMachine()
        var t = 1_000L
        var sawLegsCue = false
        repeat(5) {
            val snap = machine.processPlankFrame(bentKneesFrame(t), isCountingActive = true)
            assertFalse(snap.isPostureValid)
            assertEquals(0, snap.validHoldSeconds)
            if (snap.guidanceMessage.contains("legs straight", ignoreCase = true)) {
                sawLegsCue = true
            }
            t += 250L
        }
        assertTrue(sawLegsCue)
    }

    @Test
    fun diagonalThreeQuarterPerspective_andUnilateralSide_areSupported() {
        val machine = PlankHoldStateMachine()
        var t = 1_000L
        repeat(3) {
            machine.processPlankFrame(threeQuarterPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        var snap = machine.processPlankFrame(threeQuarterPlankFrame(t), isCountingActive = true)
        t += 250L
        repeat(7) {
            snap = machine.processPlankFrame(threeQuarterPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        assertEquals(PlankPhase.HOLDING_PLANK, snap.phase)
        assertEquals(2, snap.validHoldSeconds)

        val unilateralMachine = PlankHoldStateMachine()
        var u = 1_000L
        repeat(3) {
            unilateralMachine.processPlankFrame(validPlankFrame(u, rightVisible = false), isCountingActive = true)
            u += 250L
        }
        repeat(4) {
            unilateralMachine.processPlankFrame(validPlankFrame(u, rightVisible = false), isCountingActive = true)
            u += 250L
        }
        val unilateralSnap = unilateralMachine.processPlankFrame(
            validPlankFrame(u, rightVisible = false),
            isCountingActive = true,
        )
        assertEquals(1, unilateralSnap.validHoldSeconds)
    }

    @Test
    fun missingLandmarks_pausesTimerAndResetsAfterExtendedTimeout() {
        val machine = PlankHoldStateMachine()
        var t = 1_000L
        repeat(3) { machine.processPlankFrame(validPlankFrame(t), isCountingActive = true); t += 250L }
        repeat(4) { machine.processPlankFrame(validPlankFrame(t), isCountingActive = true); t += 250L }
        assertEquals(1, machine.processPlankFrame(validPlankFrame(t), isCountingActive = true).validHoldSeconds)

        // Occlude for 700ms -> LANDMARKS_LOST, 0 extra time counted
        val occluded = PoseFrame(timestampMs = t + 700L, imageWidth = 1280, imageHeight = 720)
        val pausedSnap = machine.processPlankFrame(occluded, isCountingActive = true)
        assertEquals(PlankPhase.LANDMARKS_LOST, pausedSnap.phase)
        assertEquals(1, pausedSnap.validHoldSeconds)

        // Extended loss > 1600ms -> resets phase to WAITING_FOR_POSITION while keeping earned 1s
        val timeoutSnap = machine.processPlankFrame(
            PoseFrame(timestampMs = t + 2_200L, imageWidth = 1280, imageHeight = 720),
            isCountingActive = true,
        )
        assertEquals(PlankPhase.WAITING_FOR_POSITION, timeoutSnap.phase)
        assertEquals(PoseTrackingStatus.NO_PERSON, timeoutSnap.trackingStatus)
        assertEquals(1, timeoutSnap.validHoldSeconds)
    }

    @Test
    fun frontFacingFloorPlank_startsTimerWithoutPureSideProfile() {
        fun frontPlankFrame(t: Long): PoseFrame = PoseFrame(
            timestampMs = t,
            imageWidth = 480,
            imageHeight = 640,
            leftShoulder = BodyPoint2D(165f, 340f, likelihood = 0.88f),
            rightShoulder = BodyPoint2D(315f, 340f, likelihood = 0.88f),
            leftElbow = BodyPoint2D(155f, 430f, likelihood = 0.72f),
            rightElbow = BodyPoint2D(325f, 430f, likelihood = 0.72f),
            leftWrist = BodyPoint2D(205f, 455f, likelihood = 0.45f),
            rightWrist = BodyPoint2D(275f, 455f, likelihood = 0.45f),
            leftHip = BodyPoint2D(195f, 390f, likelihood = 0.65f),
            rightHip = BodyPoint2D(285f, 390f, likelihood = 0.65f),
            leftKnee = BodyPoint2D(210f, 430f, likelihood = 0.40f),
            rightKnee = BodyPoint2D(270f, 430f, likelihood = 0.40f),
            leftAnkle = BodyPoint2D(215f, 455f, likelihood = 0.30f),
            rightAnkle = BodyPoint2D(265f, 455f, likelihood = 0.30f),
        )

        val machine = PlankHoldStateMachine()
        var t = 1_000L
        repeat(2) { machine.processPlankFrame(frontPlankFrame(t), isCountingActive = true); t += 250L }
        var snap = machine.processPlankFrame(frontPlankFrame(t), isCountingActive = true)
        t += 250L
        repeat(8) {
            snap = machine.processPlankFrame(frontPlankFrame(t), isCountingActive = true)
            t += 250L
        }
        assertEquals(PlankPhase.HOLDING_PLANK, snap.phase)
        assertEquals(2, snap.validHoldSeconds)
    }

    @Test
    fun portraitNearEdgePlank_withLowConfidenceAnkles_accumulatesHoldSeconds() {
        fun portraitSidePlank(t: Long): PoseFrame = PoseFrame(
            timestampMs = t,
            imageWidth = 480,
            imageHeight = 640,
            leftShoulder = BodyPoint2D(45f, 405f, likelihood = 0.85f),
            leftHip = BodyPoint2D(205f, 445f, likelihood = 0.72f),
            leftKnee = BodyPoint2D(335f, 480f, likelihood = 0.50f),
            leftAnkle = BodyPoint2D(460f, 515f, likelihood = 0.28f),
        )

        val machine = PlankHoldStateMachine()
        var t = 1_000L
        repeat(2) { machine.processPlankFrame(portraitSidePlank(t), isCountingActive = true); t += 250L }
        var snap = machine.processPlankFrame(portraitSidePlank(t), isCountingActive = true)
        t += 250L
        repeat(8) {
            snap = machine.processPlankFrame(portraitSidePlank(t), isCountingActive = true)
            t += 250L
        }
        assertEquals(PlankPhase.HOLDING_PLANK, snap.phase)
        assertEquals(2, snap.validHoldSeconds)
    }
}
