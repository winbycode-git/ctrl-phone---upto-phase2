package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.economy.PointEconomyCalculator

/**
 * Pure Kotlin finite-state machine for squat verification.
 *
 * Enforces the 5-state lifecycle:
 * STANDING -> DESCENDING -> BOTTOM_POSITION -> ASCENDING -> VALID_REP_COMPLETED (-> STANDING).
 */
class SquatRepStateMachine(
    private val config: SquatDetectionConfig = SquatDetectionConfig()
) {
    private var phase: SquatPhase = SquatPhase.STANDING
    private var trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON
    private var repCount: Int = 0
    private var smoothedKneeAngle: Float? = null
    private var standingHipBaselineY: Float? = null
    private var standingBodySpanPx: Float? = null
    private var standingCalibrated: Boolean = false

    private var descentStartedMs: Long = 0L
    private var bottomConsecutiveFrames: Int = 0
    private var bottomConfirmed: Boolean = false
    private var lastValidPoseMs: Long = 0L
    private var lastRepCompletedMs: Long = 0L
    private var transientCoachingCue: String? = null
    private var transientCueUntilMs: Long = 0L

    fun resetSession() {
        phase = SquatPhase.STANDING
        trackingStatus = PoseTrackingStatus.NO_PERSON
        repCount = 0
        smoothedKneeAngle = null
        standingHipBaselineY = null
        standingBodySpanPx = null
        standingCalibrated = false
        descentStartedMs = 0L
        bottomConsecutiveFrames = 0
        bottomConfirmed = false
        lastValidPoseMs = 0L
        lastRepCompletedMs = 0L
        transientCoachingCue = null
        transientCueUntilMs = 0L
    }

    fun processFrame(
        frame: PoseFrame,
        isCountingActive: Boolean
    ): SquatDetectionSnapshot {
        val nowMs = frame.timestampMs
        val obs = SquatGeometry.extract(frame, config)

        if (!obs.hasRequiredLowerBody || obs.kneeAngleDeg == null || obs.hipCenterY == null) {
            return handleMissingLandmarks(nowMs, obs)
        }

        lastValidPoseMs = nowMs

        // Smooth knee flexion angle to prevent ML Kit frame-to-frame noise
        val prevAngle = smoothedKneeAngle
        val smoothedAngle = if (prevAngle == null) {
            obs.kneeAngleDeg
        } else {
            prevAngle + config.emaSmoothingAlpha * (obs.kneeAngleDeg - prevAngle)
        }
        smoothedKneeAngle = smoothedAngle

        val framingStatus = evaluateFraming(obs)
        if (framingStatus == PoseTrackingStatus.FRAMING_TOO_CLOSE) {
            trackingStatus = framingStatus
            return buildSnapshot(
                kneeAngle = smoothedAngle,
                guidance = "Move a little farther from the camera.",
                repJustCompleted = false,
                skeleton = obs.skeleton
            )
        }
        if (framingStatus == PoseTrackingStatus.FRAMING_TOO_FAR) {
            trackingStatus = framingStatus
            return buildSnapshot(
                kneeAngle = smoothedAngle,
                guidance = "Step slightly closer so your full body fits.",
                repJustCompleted = false,
                skeleton = obs.skeleton
            )
        }

        // Update standing calibration baseline while standing upright
        if (phase == SquatPhase.STANDING && smoothedAngle >= config.standingKneeAngleMinDeg) {
            standingCalibrated = true
            val alpha = 0.2f
            standingHipBaselineY = standingHipBaselineY?.let { it + alpha * (obs.hipCenterY - it) } ?: obs.hipCenterY
            val observedSpan = obs.bodySpanPx
            if (observedSpan != null && observedSpan > 20f) {
                standingBodySpanPx = standingBodySpanPx?.let { it + alpha * (observedSpan - it) } ?: observedSpan
            }
        }

        if (!standingCalibrated) {
            trackingStatus = PoseTrackingStatus.CALIBRATING_STAND
            return buildSnapshot(
                kneeAngle = smoothedAngle,
                guidance = "Stand straight to begin.",
                repJustCompleted = false,
                skeleton = obs.skeleton
            )
        }

        trackingStatus = PoseTrackingStatus.TRACKING_READY

        if (!isCountingActive) {
            return buildSnapshot(
                kneeAngle = smoothedAngle,
                guidance = "Stand straight and tap Start Workout.",
                repJustCompleted = false,
                skeleton = obs.skeleton
            )
        }

        // Clear transient cue if expired
        if (nowMs > transientCueUntilMs) {
            transientCoachingCue = null
        }

        // Normalize hip vertical displacement relative to standing body span
        val baselineHip = standingHipBaselineY ?: obs.hipCenterY
        val baselineSpan = (standingBodySpanPx ?: obs.bodySpanPx ?: 300f).coerceAtLeast(80f)
        val hipDropNormalized = ((obs.hipCenterY - baselineHip) / baselineSpan).coerceAtLeast(0f)

        val torsoTooLow = obs.torsoLeanDeg != null && obs.torsoLeanDeg > config.maxTorsoLeanAngleDeg
        var repCompletedNow = false

        when (phase) {
            SquatPhase.VALID_REP_COMPLETED -> {
                // Transition cleanly back to STANDING on subsequent frame
                phase = SquatPhase.STANDING
            }
            SquatPhase.STANDING -> {
                bottomConsecutiveFrames = 0
                bottomConfirmed = false
                if (smoothedAngle <= config.descendingKneeAngleMaxDeg && !torsoTooLow) {
                    phase = SquatPhase.DESCENDING
                    descentStartedMs = nowMs
                }
            }
            SquatPhase.DESCENDING -> {
                if (torsoTooLow) {
                    // Leaning forward without bending knees cleanly -> reset safely
                    phase = SquatPhase.STANDING
                    setTransientCue("Keep your chest up and bend knees.", nowMs, 1_400L)
                } else if (smoothedAngle <= config.bottomKneeAngleMaxDeg &&
                    hipDropNormalized >= config.minHipDropNormalized
                ) {
                    bottomConsecutiveFrames += 1
                    if (bottomConsecutiveFrames >= config.minConsecutiveFramesForBottom) {
                        phase = SquatPhase.BOTTOM_POSITION
                        bottomConfirmed = true
                        setTransientCue("Good form! Drive up.", nowMs, 1_200L)
                    }
                } else if (smoothedAngle >= config.completionKneeAngleMinDeg) {
                    // Incomplete squat (returned up before reaching bottom depth)
                    phase = SquatPhase.STANDING
                    bottomConsecutiveFrames = 0
                    bottomConfirmed = false
                    setTransientCue("Go a little lower for a full rep.", nowMs, 1_500L)
                }
            }
            SquatPhase.BOTTOM_POSITION -> {
                if (smoothedAngle >= config.ascendingKneeAngleMinDeg) {
                    phase = SquatPhase.ASCENDING
                }
            }
            SquatPhase.ASCENDING -> {
                if (smoothedAngle <= config.bottomKneeAngleMaxDeg &&
                    hipDropNormalized >= config.minHipDropNormalized
                ) {
                    // User dipped back down into bottom before standing up
                    phase = SquatPhase.BOTTOM_POSITION
                } else if (smoothedAngle >= config.completionKneeAngleMinDeg) {
                    val cycleElapsedMs = nowMs - descentStartedMs
                    val sinceLastRepMs = if (lastRepCompletedMs == 0L) Long.MAX_VALUE else nowMs - lastRepCompletedMs
                    if (bottomConfirmed &&
                        cycleElapsedMs >= config.minSquatDurationMs &&
                        sinceLastRepMs >= config.minInterRepCooldownMs
                    ) {
                        repCount += 1
                        lastRepCompletedMs = nowMs
                        phase = SquatPhase.VALID_REP_COMPLETED
                        repCompletedNow = true
                        setTransientCue("Squat detected!", nowMs, 1_300L)
                    } else {
                        phase = SquatPhase.STANDING
                    }
                    bottomConsecutiveFrames = 0
                    bottomConfirmed = false
                }
            }
        }

        val guidance = transientCoachingCue ?: when (phase) {
            SquatPhase.VALID_REP_COMPLETED -> "Squat detected!"
            SquatPhase.BOTTOM_POSITION -> "Good form!"
            SquatPhase.DESCENDING -> "Lower hips smoothly..."
            SquatPhase.ASCENDING -> "Drive through heels..."
            SquatPhase.STANDING -> "Ready — squat down."
        }

        return buildSnapshot(
            kneeAngle = smoothedAngle,
            guidance = guidance,
            repJustCompleted = repCompletedNow,
            skeleton = obs.skeleton
        )
    }

    private fun handleMissingLandmarks(
        nowMs: Long,
        obs: BiomechanicalObservation
    ): SquatDetectionSnapshot {
        val elapsedSinceValid = if (lastValidPoseMs == 0L) Long.MAX_VALUE else nowMs - lastValidPoseMs
        if (elapsedSinceValid > config.landmarkResetTimeoutMs) {
            phase = SquatPhase.STANDING
            smoothedKneeAngle = null
            bottomConsecutiveFrames = 0
            bottomConfirmed = false
            trackingStatus = if (obs.skeleton == null) {
                PoseTrackingStatus.NO_PERSON
            } else {
                PoseTrackingStatus.PARTIAL_BODY
            }
        } else if (elapsedSinceValid > config.landmarkGracePeriodMs) {
            trackingStatus = PoseTrackingStatus.PARTIAL_BODY
        }

        val msg = when (trackingStatus) {
            PoseTrackingStatus.NO_PERSON -> "Position yourself in the frame."
            else -> "Keep your hips, knees, and ankles visible."
        }

        return buildSnapshot(
            kneeAngle = smoothedKneeAngle,
            guidance = msg,
            repJustCompleted = false,
            skeleton = obs.skeleton
        )
    }

    private fun evaluateFraming(obs: BiomechanicalObservation): PoseTrackingStatus {
        val ratio = obs.framingRatio
        return when {
            obs.isBodyClipped || (ratio != null && ratio > config.maxFramingHeightRatio) -> {
                PoseTrackingStatus.FRAMING_TOO_CLOSE
            }
            ratio != null && ratio < config.minFramingHeightRatio -> {
                PoseTrackingStatus.FRAMING_TOO_FAR
            }
            else -> PoseTrackingStatus.TRACKING_READY
        }
    }

    private fun setTransientCue(message: String, nowMs: Long, durationMs: Long) {
        transientCoachingCue = message
        transientCueUntilMs = nowMs + durationMs
    }

    private fun buildSnapshot(
        kneeAngle: Float?,
        guidance: String,
        repJustCompleted: Boolean,
        skeleton: NormalizedPoseSkeleton?
    ): SquatDetectionSnapshot {
        val depthProgress = if (kneeAngle == null) {
            0f
        } else {
            val span = (config.standingKneeAngleMinDeg - config.bottomKneeAngleMaxDeg).coerceAtLeast(1f)
            ((config.standingKneeAngleMinDeg - kneeAngle) / span).coerceIn(0f, 1f)
        }

        return SquatDetectionSnapshot(
            phase = phase,
            trackingStatus = trackingStatus,
            repCount = repCount,
            pointsEarned = PointEconomyCalculator.pointsForSquats(repCount),
            kneeAngleDeg = kneeAngle,
            depthProgress = depthProgress,
            guidanceMessage = guidance,
            repJustCompleted = repJustCompleted,
            skeleton = skeleton
        )
    }
}
