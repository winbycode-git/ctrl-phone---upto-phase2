package com.probob.ctrlphone

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.workout.BodyPoint2D
import com.probob.ctrlphone.domain.workout.JumpingJackDetectionConfig
import com.probob.ctrlphone.domain.workout.JumpingJackPhase
import com.probob.ctrlphone.domain.workout.JumpingJackRepStateMachine
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JumpingJackRepStateMachineTest {

    private fun makeJackFrame(
        timestampMs: Long,
        leftWristX: Float,
        leftWristY: Float,
        rightWristX: Float,
        rightWristY: Float,
        leftAnkleX: Float,
        rightAnkleX: Float,
        shoulderY: Float = 280f,
        hipY: Float = 560f,
        ankleY: Float = 960f,
        likelihood: Float = 0.95f,
        width: Int = 720,
        height: Int = 1280,
    ): PoseFrame {
        return PoseFrame(
            timestampMs = timestampMs,
            imageWidth = width,
            imageHeight = height,
            leftShoulder = BodyPoint2D(290f, shoulderY, likelihood = likelihood),
            rightShoulder = BodyPoint2D(430f, shoulderY, likelihood = likelihood),
            leftWrist = BodyPoint2D(leftWristX, leftWristY, likelihood = likelihood),
            rightWrist = BodyPoint2D(rightWristX, rightWristY, likelihood = likelihood),
            leftHip = BodyPoint2D(310f, hipY, likelihood = likelihood),
            rightHip = BodyPoint2D(410f, hipY, likelihood = likelihood),
            leftAnkle = BodyPoint2D(leftAnkleX, ankleY, likelihood = likelihood),
            rightAnkle = BodyPoint2D(rightAnkleX, ankleY, likelihood = likelihood),
        )
    }

    // Closed ready stance: arms down near hips, feet together (~80px apart vs refWidth ~119px -> spread 0.67)
    private fun closedStanceFrame(t: Long): PoseFrame = makeJackFrame(
        timestampMs = t,
        leftWristX = 260f,
        leftWristY = 550f,
        rightWristX = 460f,
        rightWristY = 550f,
        leftAnkleX = 320f,
        rightAnkleX = 400f,
    )

    // Mid opening/closing: arms near shoulder height, feet moderately apart
    private fun midOpenFrame(t: Long): PoseFrame = makeJackFrame(
        timestampMs = t,
        leftWristX = 160f,
        leftWristY = 275f,
        rightWristX = 560f,
        rightWristY = 275f,
        leftAnkleX = 275f,
        rightAnkleX = 445f,
    )

    // Full open peak: wrists high overhead, ankles wide (~240px apart -> spread 2.02)
    private fun openPeakFrame(t: Long): PoseFrame = makeJackFrame(
        timestampMs = t,
        leftWristX = 250f,
        leftWristY = 140f,
        rightWristX = 470f,
        rightWristY = 140f,
        leftAnkleX = 240f,
        rightAnkleX = 480f,
    )

    // Incomplete: arms overhead but feet stayed closed
    private fun armsOnlyFrame(t: Long): PoseFrame = makeJackFrame(
        timestampMs = t,
        leftWristX = 250f,
        leftWristY = 140f,
        rightWristX = 470f,
        rightWristY = 140f,
        leftAnkleX = 320f,
        rightAnkleX = 400f,
    )

    // Incomplete: feet wide but arms stayed down
    private fun legsOnlyFrame(t: Long): PoseFrame = makeJackFrame(
        timestampMs = t,
        leftWristX = 260f,
        leftWristY = 550f,
        rightWristX = 460f,
        rightWristY = 550f,
        leftAnkleX = 240f,
        rightAnkleX = 480f,
    )

    // Incomplete: single arm raised with wide legs
    private fun singleArmWaveFrame(t: Long): PoseFrame = makeJackFrame(
        timestampMs = t,
        leftWristX = 250f,
        leftWristY = 140f,
        rightWristX = 460f,
        rightWristY = 550f,
        leftAnkleX = 240f,
        rightAnkleX = 480f,
    )

    private fun runCompleteJackCycle(
        machine: JumpingJackRepStateMachine,
        startTimeMs: Long,
        stepMs: Long = 60L,
    ): Long {
        var t = startTimeMs
        var sawReady = false
        var sawOpening = false
        var sawPeak = false
        var sawClosing = false
        var sawCompleted = false

        repeat(4) {
            val snap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
            if (snap.phase == JumpingJackPhase.CLOSED_READY) sawReady = true
            t += stepMs
        }
        repeat(3) {
            val snap = machine.processJumpingJackFrame(midOpenFrame(t), isCountingActive = true)
            if (snap.phase == JumpingJackPhase.OPENING) sawOpening = true
            t += stepMs
        }
        repeat(4) {
            val snap = machine.processJumpingJackFrame(openPeakFrame(t), isCountingActive = true)
            if (snap.phase == JumpingJackPhase.OPEN_PEAK) sawPeak = true
            t += stepMs
        }
        repeat(3) {
            val snap = machine.processJumpingJackFrame(midOpenFrame(t), isCountingActive = true)
            if (snap.phase == JumpingJackPhase.CLOSING) sawClosing = true
            t += stepMs
        }
        repeat(4) {
            val snap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
            if (snap.phase == JumpingJackPhase.CLOSING) sawClosing = true
            if (snap.phase == JumpingJackPhase.VALID_REP_COMPLETED && snap.repJustCompleted) {
                sawCompleted = true
            }
            t += stepMs
        }

        assertTrue("Expected CLOSED_READY", sawReady)
        assertTrue("Expected OPENING", sawOpening)
        assertTrue("Expected OPEN_PEAK", sawPeak)
        assertTrue("Expected CLOSING", sawClosing)
        assertTrue("Expected VALID_REP_COMPLETED", sawCompleted)
        return t
    }

    @Test
    fun completeJumpingJackCycle_transitionsAllStatesAndAwardsPoints() {
        val machine = JumpingJackRepStateMachine()
        val endTime = runCompleteJackCycle(machine, startTimeMs = 1_000L)

        var t = endTime
        repeat(5) {
            val snap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
            assertEquals(1, snap.repCount)
            assertFalse(snap.repJustCompleted)
            assertEquals(EconomyConfig.POINTS_PER_JUMPING_JACK_REP, snap.pointsEarned)
            t += 80L
        }
    }

    @Test
    fun multipleConsecutiveJacks_accumulateAccurately() {
        val machine = JumpingJackRepStateMachine()
        var t = 1_000L
        repeat(3) {
            t = runCompleteJackCycle(machine, startTimeMs = t) + 350L
        }
        val snap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
        assertEquals(3, snap.repCount)
        assertEquals(3L * EconomyConfig.POINTS_PER_JUMPING_JACK_REP, snap.pointsEarned)
    }

    @Test
    fun incompleteMovements_armsOnlyLegsOnlyAndSingleArm_areRejected() {
        val machine = JumpingJackRepStateMachine()
        var t = 1_000L

        repeat(4) { machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true); t += 60L }

        // Arms only
        repeat(5) { machine.processJumpingJackFrame(armsOnlyFrame(t), isCountingActive = true); t += 60L }
        repeat(4) {
            val snap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
            assertEquals(0, snap.repCount)
            t += 60L
        }

        // Legs only
        repeat(5) { machine.processJumpingJackFrame(legsOnlyFrame(t), isCountingActive = true); t += 60L }
        repeat(4) {
            val snap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
            assertEquals(0, snap.repCount)
            t += 60L
        }

        // Single arm wave + wide legs
        repeat(5) { machine.processJumpingJackFrame(singleArmWaveFrame(t), isCountingActive = true); t += 60L }
        repeat(4) {
            val snap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
            assertEquals(0, snap.repCount)
            t += 60L
        }
    }

    @Test
    fun duplicateCooldownAndFastBounceGuards_rejectFalseReps() {
        val fastMachine = JumpingJackRepStateMachine(
            JumpingJackDetectionConfig(minCycleDurationMs = 700L)
        )
        var t = 1_000L
        repeat(4) { fastMachine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true); t += 20L }
        repeat(3) { fastMachine.processJumpingJackFrame(midOpenFrame(t), isCountingActive = true); t += 20L }
        repeat(4) { fastMachine.processJumpingJackFrame(openPeakFrame(t), isCountingActive = true); t += 20L }
        repeat(4) {
            val snap = fastMachine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = true)
            assertEquals(0, snap.repCount)
            t += 20L
        }

        val cooldownMachine = JumpingJackRepStateMachine(
            JumpingJackDetectionConfig(
                minCycleDurationMs = 100L,
                minInterRepCooldownMs = 3_000L,
            )
        )
        val firstEnd = runCompleteJackCycle(cooldownMachine, startTimeMs = 1_000L, stepMs = 40L)
        var c = firstEnd + 40L
        repeat(3) { cooldownMachine.processJumpingJackFrame(midOpenFrame(c), isCountingActive = true); c += 20L }
        repeat(4) { cooldownMachine.processJumpingJackFrame(openPeakFrame(c), isCountingActive = true); c += 20L }
        repeat(3) { cooldownMachine.processJumpingJackFrame(midOpenFrame(c), isCountingActive = true); c += 20L }
        repeat(4) {
            val snap = cooldownMachine.processJumpingJackFrame(closedStanceFrame(c), isCountingActive = true)
            assertEquals(1, snap.repCount)
            assertFalse(snap.repJustCompleted)
            c += 20L
        }
    }

    @Test
    fun nonUprightHorizontalPose_neverCountsJumpingJacks() {
        val machine = JumpingJackRepStateMachine()
        val lyingHorizontal = makeJackFrame(
            timestampMs = 1_000L,
            leftWristX = 180f,
            leftWristY = 500f,
            rightWristX = 540f,
            rightWristY = 500f,
            leftAnkleX = 240f,
            rightAnkleX = 480f,
            shoulderY = 520f,
            hipY = 520f,
            ankleY = 520f,
        )
        val snap = machine.processJumpingJackFrame(lyingHorizontal, isCountingActive = true)
        assertEquals(JumpingJackPhase.WAITING_FOR_POSITION, snap.phase)
        assertFalse(snap.isUprightStance)
        assertEquals(0, snap.repCount)
    }

    @Test
    fun countingInactive_andMissingLandmarks_behaveSafely() {
        val machine = JumpingJackRepStateMachine()
        var t = 1_000L
        repeat(4) { machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = false); t += 60L }
        repeat(4) { machine.processJumpingJackFrame(openPeakFrame(t), isCountingActive = false); t += 60L }
        val inactiveSnap = machine.processJumpingJackFrame(closedStanceFrame(t), isCountingActive = false)
        assertEquals(0, inactiveSnap.repCount)

        // Extended landmark loss resets cleanly
        val lostSnap = machine.processJumpingJackFrame(
            PoseFrame(timestampMs = t + 2_000L, imageWidth = 720, imageHeight = 1280),
            isCountingActive = true,
        )
        assertEquals(JumpingJackPhase.WAITING_FOR_POSITION, lostSnap.phase)
        assertEquals(PoseTrackingStatus.NO_PERSON, lostSnap.trackingStatus)
    }
}
