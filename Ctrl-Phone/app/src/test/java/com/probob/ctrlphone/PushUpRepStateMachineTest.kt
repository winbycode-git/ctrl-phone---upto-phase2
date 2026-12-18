package com.probob.ctrlphone

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.workout.BodyPoint2D
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.domain.workout.PushUpDetectionConfig
import com.probob.ctrlphone.domain.workout.PushUpPhase
import com.probob.ctrlphone.domain.workout.PushUpRepStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushUpRepStateMachineTest {

    private fun makeSidePlankFrame(
        timestampMs: Long,
        shoulderX: Float,
        shoulderY: Float,
        elbowX: Float,
        elbowY: Float,
        wristX: Float,
        wristY: Float,
        hipX: Float,
        hipY: Float,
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
            rightShoulder = BodyPoint2D(shoulderX + 8f, shoulderY + 6f, likelihood = rightProb),
            leftElbow = BodyPoint2D(elbowX, elbowY, likelihood = likelihood),
            rightElbow = BodyPoint2D(elbowX + 8f, elbowY + 6f, likelihood = rightProb),
            leftWrist = BodyPoint2D(wristX, wristY, likelihood = likelihood),
            rightWrist = BodyPoint2D(wristX + 8f, wristY + 6f, likelihood = rightProb),
            leftHip = BodyPoint2D(hipX, hipY, likelihood = likelihood),
            rightHip = BodyPoint2D(hipX + 6f, hipY + 4f, likelihood = rightProb),
            leftAnkle = BodyPoint2D(ankleX, ankleY, likelihood = likelihood),
            rightAnkle = BodyPoint2D(ankleX + 6f, ankleY + 4f, likelihood = rightProb),
        )
    }

    // Side-profile plank facing left (shoulder at x=340, ankle at x=980, wrist on floor y=560)
    private fun readyPlankFrame(t: Long, rightVisible: Boolean = true, mirrorX: Boolean = false): PoseFrame {
        fun x(v: Float) = if (mirrorX) 1280f - v else v
        return makeSidePlankFrame(
            timestampMs = t,
            shoulderX = x(340f),
            shoulderY = 310f,
            elbowX = x(350f),
            elbowY = 435f,
            wristX = x(340f),
            wristY = 560f,
            hipX = x(660f),
            hipY = 435f,
            ankleX = x(980f),
            ankleY = 560f,
            rightVisible = rightVisible,
        )
    }

    // Mid descent/ascent: elbow ~ 127 deg, straight plank line
    private fun descendingFrame(t: Long, rightVisible: Boolean = true, mirrorX: Boolean = false): PoseFrame {
        fun x(v: Float) = if (mirrorX) 1280f - v else v
        return makeSidePlankFrame(
            timestampMs = t,
            shoulderX = x(338f),
            shoulderY = 395f,
            elbowX = x(395f),
            elbowY = 468f,
            wristX = x(370f),
            wristY = 560f,
            hipX = x(660f),
            hipY = 478f,
            ankleX = x(980f),
            ankleY = 560f,
            rightVisible = rightVisible,
        )
    }

    // Bottom depth: elbow ~ 83 deg (upper arm horizontal, forearm near vertical), straight body line
    private fun bottomFrame(t: Long, rightVisible: Boolean = true, mirrorX: Boolean = false): PoseFrame {
        fun x(v: Float) = if (mirrorX) 1280f - v else v
        return makeSidePlankFrame(
            timestampMs = t,
            shoulderX = x(335f),
            shoulderY = 475f,
            elbowX = x(420f),
            elbowY = 475f,
            wristX = x(410f),
            wristY = 560f,
            hipX = x(660f),
            hipY = 518f,
            ankleX = x(980f),
            ankleY = 560f,
            rightVisible = rightVisible,
        )
    }

    // Shallow push-up: bends slightly (~142 deg) without hitting bottom depth
    private fun shallowPushUpFrame(t: Long): PoseFrame = makeSidePlankFrame(
        timestampMs = t,
        shoulderX = 340f,
        shoulderY = 355f,
        elbowX = 385f,
        elbowY = 450f,
        wristX = 340f,
        wristY = 560f,
        hipX = 660f,
        hipY = 458f,
        ankleX = 980f,
        ankleY = 560f,
    )

    // Standing upright bending arms (must be rejected because body is vertical, not a push-up plank)
    private fun standingArmBendFrame(t: Long, elbowBent: Boolean): PoseFrame = makeSidePlankFrame(
        timestampMs = t,
        shoulderX = 640f,
        shoulderY = 180f,
        elbowX = 640f,
        elbowY = 310f,
        wristX = if (elbowBent) 730f else 640f,
        wristY = if (elbowBent) 250f else 430f,
        hipX = 640f,
        hipY = 430f,
        ankleX = 640f,
        ankleY = 660f,
        width = 1280,
        height = 720,
    )

    // Sagging hips breaking plank alignment (< 135 deg at hip)
    private fun saggingHipFrame(t: Long): PoseFrame = makeSidePlankFrame(
        timestampMs = t,
        shoulderX = 340f,
        shoulderY = 340f,
        elbowX = 360f,
        elbowY = 450f,
        wristX = 340f,
        wristY = 560f,
        hipX = 660f,
        hipY = 615f,
        ankleX = 980f,
        ankleY = 520f,
    )

    private fun runCompletePushUpCycle(
        machine: PushUpRepStateMachine,
        startTimeMs: Long,
        stepMs: Long = 80L,
        rightVisible: Boolean = true,
        mirrorX: Boolean = false,
    ): Long {
        var t = startTimeMs
        var sawReady = false
        var sawDescending = false
        var sawBottom = false
        var sawAscending = false
        var sawCompleted = false

        repeat(4) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t, rightVisible, mirrorX), isCountingActive = true)
            t += stepMs
            if (snap.phase == PushUpPhase.READY_POSITION) sawReady = true
        }
        repeat(4) {
            val snap = machine.processPushUpFrame(descendingFrame(t, rightVisible, mirrorX), isCountingActive = true)
            t += stepMs
            if (snap.phase == PushUpPhase.DESCENDING) sawDescending = true
        }
        repeat(5) {
            val snap = machine.processPushUpFrame(bottomFrame(t, rightVisible, mirrorX), isCountingActive = true)
            t += stepMs
            if (snap.phase == PushUpPhase.BOTTOM_POSITION) sawBottom = true
        }
        repeat(5) {
            val snap = machine.processPushUpFrame(descendingFrame(t, rightVisible, mirrorX), isCountingActive = true)
            t += stepMs
            if (snap.phase == PushUpPhase.ASCENDING) sawAscending = true
        }
        repeat(5) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t, rightVisible, mirrorX), isCountingActive = true)
            t += stepMs
            if (snap.phase == PushUpPhase.ASCENDING) sawAscending = true
            if (snap.phase == PushUpPhase.VALID_REP_COMPLETED && snap.repJustCompleted) {
                sawCompleted = true
            }
        }

        assertTrue("Expected READY_POSITION phase", sawReady)
        assertTrue("Expected DESCENDING phase", sawDescending)
        assertTrue("Expected BOTTOM_POSITION phase", sawBottom)
        assertTrue("Expected ASCENDING phase", sawAscending)
        assertTrue("Expected VALID_REP_COMPLETED event", sawCompleted)
        return t
    }

    @Test
    fun completePushUpCycle_transitionsAllSixStatesAndAwardsCentralizedPoints() {
        val machine = PushUpRepStateMachine()
        val endTime = runCompletePushUpCycle(machine, startTimeMs = 1_000L)

        // Holding steady in ready plank after completion must not double-count
        var t = endTime
        repeat(5) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            assertEquals(1, snap.repCount)
            assertFalse(snap.repJustCompleted)
            assertEquals(EconomyConfig.POINTS_PER_PUSH_UP_REP, snap.pointsEarned)
            t += 100L
        }
    }

    @Test
    fun multipleConsecutivePushUps_accumulateWithoutDuplicates() {
        val machine = PushUpRepStateMachine()
        var t = 1_000L
        repeat(3) {
            t = runCompletePushUpCycle(machine, startTimeMs = t) + 500L
        }
        val finalSnap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
        assertEquals(3, finalSnap.repCount)
        assertEquals(3L * EconomyConfig.POINTS_PER_PUSH_UP_REP, finalSnap.pointsEarned)
    }

    @Test
    fun incompleteShallowPushUp_isRejectedWithoutCounting() {
        val machine = PushUpRepStateMachine()
        var t = 1_000L
        repeat(4) {
            machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(5) {
            machine.processPushUpFrame(shallowPushUpFrame(t), isCountingActive = true)
            t += 80L
        }
        var sawMoveLowerGuidance = false
        repeat(5) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            assertFalse(snap.repJustCompleted)
            assertEquals(0, snap.repCount)
            if (snap.guidanceMessage.contains("Move lower", ignoreCase = true)) {
                sawMoveLowerGuidance = true
            }
            t += 80L
        }
        assertTrue(sawMoveLowerGuidance)
    }

    @Test
    fun standingArmBend_isRejectedBecauseBodyNotHorizontalPlank() {
        val machine = PushUpRepStateMachine()
        var t = 1_000L
        repeat(5) {
            val snap = machine.processPushUpFrame(standingArmBendFrame(t, elbowBent = false), isCountingActive = true)
            assertEquals(PushUpPhase.WAITING_FOR_POSITION, snap.phase)
            assertFalse(snap.isBodyAligned)
            t += 80L
        }
        repeat(6) {
            val snap = machine.processPushUpFrame(standingArmBendFrame(t, elbowBent = true), isCountingActive = true)
            assertEquals(PushUpPhase.WAITING_FOR_POSITION, snap.phase)
            assertEquals(0, snap.repCount)
            t += 80L
        }
        repeat(5) {
            val snap = machine.processPushUpFrame(standingArmBendFrame(t, elbowBent = false), isCountingActive = true)
            assertEquals(0, snap.repCount)
            t += 80L
        }
    }

    @Test
    fun saggingHipMisalignment_abortsActiveRepSafely() {
        val machine = PushUpRepStateMachine()
        var t = 1_000L
        repeat(4) {
            machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(3) {
            machine.processPushUpFrame(descendingFrame(t), isCountingActive = true)
            t += 80L
        }
        var sawAlignmentCue = false
        repeat(6) {
            val snap = machine.processPushUpFrame(saggingHipFrame(t), isCountingActive = true)
            if (snap.guidanceMessage.contains("aligned", ignoreCase = true)) {
                sawAlignmentCue = true
            }
            t += 80L
        }
        assertTrue(sawAlignmentCue)
        val after = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
        assertEquals(0, after.repCount)
    }

    @Test
    fun tooFastBounceNoise_isRejectedByDurationGuard() {
        val config = PushUpDetectionConfig(minPushUpDurationMs = 900L)
        val machine = PushUpRepStateMachine(config)
        var t = 1_000L
        repeat(4) {
            machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            t += 20L
        }
        repeat(4) {
            machine.processPushUpFrame(descendingFrame(t), isCountingActive = true)
            t += 20L
        }
        repeat(4) {
            machine.processPushUpFrame(bottomFrame(t), isCountingActive = true)
            t += 20L
        }
        repeat(6) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            assertEquals(0, snap.repCount)
            assertFalse(snap.repJustCompleted)
            t += 20L
        }
    }

    @Test
    fun countingInactive_recognizesReadyPositionWithoutCountingReps() {
        val machine = PushUpRepStateMachine()
        var t = 1_000L
        var sawReadyGuidance = false
        repeat(4) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = false)
            if (snap.phase == PushUpPhase.READY_POSITION &&
                snap.guidanceMessage.contains("Ready", ignoreCase = true)
            ) {
                sawReadyGuidance = true
            }
            t += 80L
        }
        assertTrue(sawReadyGuidance)

        repeat(5) {
            machine.processPushUpFrame(bottomFrame(t), isCountingActive = false)
            t += 80L
        }
        repeat(5) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = false)
            assertEquals(0, snap.repCount)
            assertEquals(0L, snap.pointsEarned)
            t += 80L
        }
    }

    @Test
    fun temporaryLandmarkLoss_recoversGracefully_whileExtendedLossResets() {
        val machine = PushUpRepStateMachine()
        var t = 1_000L
        repeat(4) {
            machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(4) {
            machine.processPushUpFrame(descendingFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(5) {
            machine.processPushUpFrame(bottomFrame(t), isCountingActive = true)
            t += 80L
        }

        // Brief 200ms drop within 500ms grace period
        val occluded = PoseFrame(timestampMs = t, imageWidth = 1280, imageHeight = 720)
        machine.processPushUpFrame(occluded, isCountingActive = true)
        t += 200L

        repeat(4) {
            machine.processPushUpFrame(descendingFrame(t), isCountingActive = true)
            t += 80L
        }
        var counted = false
        repeat(5) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            if (snap.repJustCompleted) counted = true
            t += 80L
        }
        assertTrue("Short occlusion within grace period should preserve valid rep", counted)

        // Extended drop > 1600ms mid-rep resets state cleanly without awarding an extra rep
        repeat(4) {
            machine.processPushUpFrame(descendingFrame(t), isCountingActive = true)
            t += 80L
        }
        repeat(5) {
            machine.processPushUpFrame(bottomFrame(t), isCountingActive = true)
            t += 80L
        }
        val lostSnap = machine.processPushUpFrame(
            PoseFrame(timestampMs = t + 2_000L, imageWidth = 1280, imageHeight = 720),
            isCountingActive = true,
        )
        assertEquals(PushUpPhase.WAITING_FOR_POSITION, lostSnap.phase)
        assertEquals(PoseTrackingStatus.NO_PERSON, lostSnap.trackingStatus)

        val afterReturn = machine.processPushUpFrame(readyPlankFrame(t + 2_100L), isCountingActive = true)
        assertEquals(1, afterReturn.repCount)
    }

    @Test
    fun unilateralSideProfileAndMirroredOrientation_detectValidPushUp() {
        val leftFacingMachine = PushUpRepStateMachine()
        runCompletePushUpCycle(
            machine = leftFacingMachine,
            startTimeMs = 1_000L,
            rightVisible = false,
            mirrorX = false,
        )
        assertEquals(
            1,
            leftFacingMachine.processPushUpFrame(
                readyPlankFrame(5_000L, rightVisible = false, mirrorX = false),
                isCountingActive = true,
            ).repCount,
        )

        val rightFacingMachine = PushUpRepStateMachine()
        runCompletePushUpCycle(
            machine = rightFacingMachine,
            startTimeMs = 1_000L,
            rightVisible = false,
            mirrorX = true,
        )
        assertEquals(
            1,
            rightFacingMachine.processPushUpFrame(
                readyPlankFrame(5_000L, rightVisible = false, mirrorX = true),
                isCountingActive = true,
            ).repCount,
        )
    }

    @Test
    fun framingTooClose_andTooFar_surfaceGuidanceWithoutFalseReps() {
        val machine = PushUpRepStateMachine()
        val clippedClose = makeSidePlankFrame(
            timestampMs = 1_000L,
            shoulderX = 10f,
            shoulderY = 200f,
            elbowX = 40f,
            elbowY = 440f,
            wristX = 15f,
            wristY = 710f,
            hipX = 640f,
            hipY = 430f,
            ankleX = 1270f,
            ankleY = 660f,
        )
        val closeSnap = machine.processPushUpFrame(clippedClose, isCountingActive = true)
        assertEquals(PoseTrackingStatus.FRAMING_TOO_CLOSE, closeSnap.trackingStatus)
        assertTrue(closeSnap.guidanceMessage.contains("farther", ignoreCase = true))
        assertEquals(0, closeSnap.repCount)

        val tinyFar = makeSidePlankFrame(
            timestampMs = 1_200L,
            shoulderX = 560f,
            shoulderY = 340f,
            elbowX = 562f,
            elbowY = 365f,
            wristX = 560f,
            wristY = 390f,
            hipX = 630f,
            hipY = 365f,
            ankleX = 700f,
            ankleY = 390f,
        )
        val farSnap = machine.processPushUpFrame(tinyFar, isCountingActive = true)
        assertEquals(PoseTrackingStatus.FRAMING_TOO_FAR, farSnap.trackingStatus)
        assertTrue(farSnap.guidanceMessage.contains("closer", ignoreCase = true))
        assertEquals(0, farSnap.repCount)
    }

    @Test
    fun interRepCooldown_preventsDuplicateCounting() {
        val config = PushUpDetectionConfig(
            minPushUpDurationMs = 100L,
            minInterRepCooldownMs = 3_000L,
        )
        val machine = PushUpRepStateMachine(config)
        val firstEnd = runCompletePushUpCycle(machine, startTimeMs = 1_000L, stepMs = 40L)

        // Immediately run a second full movement within the 3,000ms cooldown window
        var t = firstEnd + 40L
        repeat(4) { machine.processPushUpFrame(descendingFrame(t), isCountingActive = true); t += 20L }
        repeat(5) { machine.processPushUpFrame(bottomFrame(t), isCountingActive = true); t += 20L }
        repeat(5) { machine.processPushUpFrame(descendingFrame(t), isCountingActive = true); t += 20L }
        repeat(5) {
            val snap = machine.processPushUpFrame(readyPlankFrame(t), isCountingActive = true)
            assertFalse("Cooldown window must prevent duplicate rep", snap.repJustCompleted)
            assertEquals(1, snap.repCount)
            t += 20L
        }
    }

    @Test
    fun frontFacingFloorPushUp_andLowConfidenceAnkles_detectValidRep() {
        fun frontFrame(
            t: Long,
            shoulderY: Float,
            elbowXOffset: Float,
            elbowY: Float,
            wristY: Float = 520f,
        ): PoseFrame = PoseFrame(
            timestampMs = t,
            imageWidth = 480,
            imageHeight = 640,
            leftShoulder = BodyPoint2D(150f, shoulderY, likelihood = 0.90f),
            rightShoulder = BodyPoint2D(330f, shoulderY, likelihood = 0.90f),
            leftElbow = BodyPoint2D(150f - elbowXOffset, elbowY, likelihood = 0.70f),
            rightElbow = BodyPoint2D(330f + elbowXOffset, elbowY, likelihood = 0.70f),
            leftWrist = BodyPoint2D(145f, wristY, likelihood = 0.42f),
            rightWrist = BodyPoint2D(335f, wristY, likelihood = 0.42f),
            leftHip = BodyPoint2D(185f, shoulderY + 35f, likelihood = 0.55f),
            rightHip = BodyPoint2D(295f, shoulderY + 35f, likelihood = 0.55f),
            leftAnkle = BodyPoint2D(205f, shoulderY + 80f, likelihood = 0.15f),
            rightAnkle = BodyPoint2D(275f, shoulderY + 80f, likelihood = 0.15f),
        )

        val machine = PushUpRepStateMachine()
        var t = 1_000L
        // Top plank (~170 deg elbows)
        repeat(3) {
            machine.processPushUpFrame(frontFrame(t, 280f, 10f, 400f), isCountingActive = true)
            t += 80L
        }
        // Bottom push-up (~95 deg elbows, shoulders dropped toward floor)
        repeat(4) {
            machine.processPushUpFrame(frontFrame(t, 415f, 95f, 415f), isCountingActive = true)
            t += 80L
        }
        // Push back up to top plank
        var counted = false
        repeat(6) {
            val snap = machine.processPushUpFrame(frontFrame(t, 280f, 10f, 400f), isCountingActive = true)
            if (snap.repJustCompleted) counted = true
            t += 80L
        }
        assertTrue("Front-facing push-up with occluded ankles should count", counted)
        assertEquals(1, machine.processPushUpFrame(frontFrame(t, 280f, 10f, 400f), isCountingActive = true).repCount)
    }

    @Test
    fun portraitNearEdgePushUp_withModerateConfidence_isNotBlockedByFraming() {
        fun portraitSideFrame(t: Long, shoulderY: Float, elbowX: Float, elbowY: Float): PoseFrame = PoseFrame(
            timestampMs = t,
            imageWidth = 480,
            imageHeight = 640,
            leftShoulder = BodyPoint2D(55f, shoulderY, likelihood = 0.85f),
            leftElbow = BodyPoint2D(elbowX, elbowY, likelihood = 0.60f),
            leftWrist = BodyPoint2D(90f, 520f, likelihood = 0.40f),
            leftHip = BodyPoint2D(250f, shoulderY + 45f, likelihood = 0.70f),
            leftAnkle = BodyPoint2D(458f, 520f, likelihood = 0.30f),
        )

        val machine = PushUpRepStateMachine()
        var t = 1_000L
        repeat(3) { machine.processPushUpFrame(portraitSideFrame(t, 370f, 75f, 445f), isCountingActive = true); t += 80L }
        repeat(4) { machine.processPushUpFrame(portraitSideFrame(t, 470f, 125f, 470f), isCountingActive = true); t += 80L }
        var counted = false
        repeat(6) {
            val snap = machine.processPushUpFrame(portraitSideFrame(t, 370f, 75f, 445f), isCountingActive = true)
            if (snap.repJustCompleted) counted = true
            t += 80L
        }
        assertTrue("Portrait side-profile push-up near edges should count", counted)
    }
}
