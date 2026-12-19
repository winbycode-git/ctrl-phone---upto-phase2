package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType

/**
 * Pure Kotlin finite-state machine for real-time Plank Hold posture verification and timing.
 *
 * Enforces:
 * - Hold duration ONLY increments while valid horizontal plank alignment is actively maintained.
 * - Any posture loss or missing landmarks immediately pauses timing without crediting invalid time.
 */
class PlankHoldStateMachine(
    private val config: PlankDetectionConfig = PlankDetectionConfig(),
) : ExerciseDetector {

    override val exerciseType: ExerciseType = ExerciseType.PLANK

    private var phase: PlankPhase = PlankPhase.WAITING_FOR_POSITION
    private var trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON

    private var smoothedBodyAlignmentDeg: Float? = null
    private var smoothedKneeAlignmentDeg: Float? = null

    private var entryStableFrames: Int = 0
    private var recoveryFrames: Int = 0
    private var invalidPostureFrames: Int = 0

    private var accumulatedHoldMs: Long = 0L
    private var lastValidHoldFrameMs: Long? = null
    private var lastEmittedHoldSeconds: Int = 0
    private var lastValidPoseMs: Long = 0L

    override fun resetSession() {
        phase = PlankPhase.WAITING_FOR_POSITION
        trackingStatus = PoseTrackingStatus.NO_PERSON
        smoothedBodyAlignmentDeg = null
        smoothedKneeAlignmentDeg = null
        entryStableFrames = 0
        recoveryFrames = 0
        invalidPostureFrames = 0
        accumulatedHoldMs = 0L
        lastValidHoldFrameMs = null
        lastEmittedHoldSeconds = 0
        lastValidPoseMs = 0L
    }

    override fun onSessionPaused() {
        // Prevent bridging hold duration across a pause/background gap.
        lastValidHoldFrameMs = null
        entryStableFrames = 0
        recoveryFrames = 0
    }

    override fun processFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): ExerciseDetectionState {
        return processPlankFrame(frame, isCountingActive).toExerciseDetectionState()
    }

    fun processPlankFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): PlankDetectionSnapshot {
        val nowMs = frame.timestampMs
        val obs = PlankGeometry.extract(frame, config)

        if (!obs.hasRequiredLandmarks || obs.bodyAlignmentDeg == null || obs.kneeAlignmentDeg == null) {
            return handleMissingLandmarks(nowMs, obs)
        }

        lastValidPoseMs = nowMs

        val smoothedBody = smoothAngle(smoothedBodyAlignmentDeg, obs.bodyAlignmentDeg)
        val smoothedKnee = smoothAngle(smoothedKneeAlignmentDeg, obs.kneeAlignmentDeg)
        smoothedBodyAlignmentDeg = smoothedBody
        smoothedKneeAlignmentDeg = smoothedKnee

        if (obs.framingStatus == PoseTrackingStatus.FRAMING_TOO_CLOSE) {
            lastValidHoldFrameMs = null
            trackingStatus = PoseTrackingStatus.FRAMING_TOO_CLOSE
            pauseIfHolding()
            return buildSnapshot(
                bodyDeg = smoothedBody,
                kneeDeg = smoothedKnee,
                isPostureValid = false,
                guidance = "Move a little farther from the camera.",
                secondJustEarned = false,
                skeleton = obs.skeleton,
            )
        }
        if (obs.framingStatus == PoseTrackingStatus.FRAMING_TOO_FAR) {
            lastValidHoldFrameMs = null
            trackingStatus = PoseTrackingStatus.FRAMING_TOO_FAR
            pauseIfHolding()
            return buildSnapshot(
                bodyDeg = smoothedBody,
                kneeDeg = smoothedKnee,
                isPostureValid = false,
                guidance = "Step slightly closer so your full body fits.",
                secondJustEarned = false,
                skeleton = obs.skeleton,
            )
        }

        val isHorizontal = obs.bodyHorizontalAngleDeg != null &&
            obs.bodyHorizontalAngleDeg <= config.maxBodyHorizontalAngleDeg
        val isBodyStraight = smoothedBody >= config.minBodyAlignmentAngleDeg &&
            obs.bodyAlignmentDeg >= config.minBodyAlignmentAngleDeg - 2f
        val areKneesStraight = smoothedKnee >= config.minKneeAlignmentAngleDeg &&
            obs.kneeAlignmentDeg >= config.minKneeAlignmentAngleDeg - 2f
        val isPostureValid = (isHorizontal &&
            isBodyStraight &&
            areKneesStraight &&
            obs.isShoulderElevatedOverAnkle) || obs.isFrontFacingPlank

        var secondEarnedNow = false

        if (!isCountingActive) {
            lastValidHoldFrameMs = null
            invalidPostureFrames = 0
            recoveryFrames = 0
            phase = PlankPhase.WAITING_FOR_POSITION
            if (isPostureValid) {
                entryStableFrames += 1
                trackingStatus = if (entryStableFrames >= config.minEntryFrames) {
                    PoseTrackingStatus.TRACKING_READY
                } else {
                    PoseTrackingStatus.CALIBRATING_STAND
                }
            } else {
                entryStableFrames = 0
                trackingStatus = PoseTrackingStatus.CALIBRATING_STAND
            }

            val previewMsg = if (isPostureValid) {
                "Plank aligned! Tap Start Workout."
            } else {
                postureCorrectionMessage(obs, isHorizontal, areKneesStraight)
            }
            return buildSnapshot(
                bodyDeg = smoothedBody,
                kneeDeg = smoothedKnee,
                isPostureValid = isPostureValid,
                guidance = previewMsg,
                secondJustEarned = false,
                skeleton = obs.skeleton,
            )
        }

        trackingStatus = PoseTrackingStatus.TRACKING_READY

        when (phase) {
            PlankPhase.WAITING_FOR_POSITION,
            PlankPhase.LANDMARKS_LOST -> {
                lastValidHoldFrameMs = null
                if (isPostureValid) {
                    entryStableFrames += 1
                    if (entryStableFrames >= config.minEntryFrames) {
                        phase = PlankPhase.HOLDING_PLANK
                        lastValidHoldFrameMs = nowMs
                        invalidPostureFrames = 0
                        recoveryFrames = 0
                    }
                } else {
                    entryStableFrames = 0
                }
            }

            PlankPhase.HOLDING_PLANK -> {
                if (isPostureValid) {
                    invalidPostureFrames = 0
                    val prevMs = lastValidHoldFrameMs
                    if (prevMs != null && nowMs > prevMs) {
                        val deltaMs = (nowMs - prevMs).coerceAtMost(config.maxFrameDeltaMs)
                        accumulatedHoldMs += deltaMs
                    }
                    lastValidHoldFrameMs = nowMs

                    val totalSec = (accumulatedHoldMs / 1_000L).toInt()
                    if (totalSec > lastEmittedHoldSeconds) {
                        lastEmittedHoldSeconds = totalSec
                        secondEarnedNow = true
                    }
                } else {
                    // Immediately stop timing when posture drops out of alignment
                    lastValidHoldFrameMs = null
                    invalidPostureFrames += 1
                    if (invalidPostureFrames >= config.maxInvalidGraceFrames) {
                        phase = PlankPhase.POSTURE_LOST
                        recoveryFrames = 0
                    }
                }
            }

            PlankPhase.POSTURE_LOST -> {
                lastValidHoldFrameMs = null
                if (isPostureValid) {
                    recoveryFrames += 1
                    if (recoveryFrames >= config.minRecoveryFrames) {
                        phase = PlankPhase.HOLDING_PLANK
                        lastValidHoldFrameMs = nowMs
                        invalidPostureFrames = 0
                        recoveryFrames = 0
                    }
                } else {
                    recoveryFrames = 0
                }
            }
        }

        val guidance = when (phase) {
            PlankPhase.HOLDING_PLANK -> {
                if (isPostureValid) {
                    "Solid plank! Keep holding."
                } else {
                    postureCorrectionMessage(obs, isHorizontal, areKneesStraight)
                }
            }
            PlankPhase.POSTURE_LOST,
            PlankPhase.WAITING_FOR_POSITION -> {
                if (isPostureValid) {
                    "Hold steady — locking plank..."
                } else {
                    postureCorrectionMessage(obs, isHorizontal, areKneesStraight)
                }
            }
            PlankPhase.LANDMARKS_LOST -> "Keep shoulders, hips, knees, and ankles visible."
        }

        return buildSnapshot(
            bodyDeg = smoothedBody,
            kneeDeg = smoothedKnee,
            isPostureValid = isPostureValid,
            guidance = guidance,
            secondJustEarned = secondEarnedNow,
            skeleton = obs.skeleton,
        )
    }

    private fun pauseIfHolding() {
        if (phase == PlankPhase.HOLDING_PLANK) {
            phase = PlankPhase.POSTURE_LOST
            recoveryFrames = 0
        }
    }

    private fun handleMissingLandmarks(
        nowMs: Long,
        obs: PlankObservation,
    ): PlankDetectionSnapshot {
        // Never advance hold time when landmarks are missing
        lastValidHoldFrameMs = null
        entryStableFrames = 0
        recoveryFrames = 0

        val elapsedSinceValid = if (lastValidPoseMs == 0L) Long.MAX_VALUE else nowMs - lastValidPoseMs
        if (elapsedSinceValid > config.landmarkResetTimeoutMs) {
            phase = PlankPhase.WAITING_FOR_POSITION
            smoothedBodyAlignmentDeg = null
            smoothedKneeAlignmentDeg = null
            invalidPostureFrames = 0
            trackingStatus = if (obs.skeleton == null) {
                PoseTrackingStatus.NO_PERSON
            } else {
                PoseTrackingStatus.PARTIAL_BODY
            }
        } else if (elapsedSinceValid > config.landmarkGracePeriodMs) {
            if (phase == PlankPhase.HOLDING_PLANK || phase == PlankPhase.POSTURE_LOST) {
                phase = PlankPhase.LANDMARKS_LOST
            }
            trackingStatus = PoseTrackingStatus.PARTIAL_BODY
        }

        val message = when (trackingStatus) {
            PoseTrackingStatus.NO_PERSON -> "Position your body in the frame."
            else -> "Keep shoulders, hips, knees, and ankles visible."
        }

        return buildSnapshot(
            bodyDeg = smoothedBodyAlignmentDeg,
            kneeDeg = smoothedKneeAlignmentDeg,
            isPostureValid = false,
            guidance = message,
            secondJustEarned = false,
            skeleton = obs.skeleton,
        )
    }

    private fun postureCorrectionMessage(
        obs: PlankObservation,
        isHorizontal: Boolean,
        areKneesStraight: Boolean,
    ): String {
        if (!isHorizontal) return "Get into a horizontal plank position."
        if (!areKneesStraight) return "Keep your legs straight."
        val sag = obs.hipSagNormalized
        return when {
            sag != null && sag > 0.05f -> "Lift your hips to align your plank."
            sag != null && sag < -0.05f -> "Lower your hips to keep your body straight."
            else -> "Keep your body aligned."
        }
    }

    private fun smoothAngle(previous: Float?, observed: Float): Float {
        return previous?.let { it + config.emaSmoothingAlpha * (observed - it) } ?: observed
    }

    private fun buildSnapshot(
        bodyDeg: Float?,
        kneeDeg: Float?,
        isPostureValid: Boolean,
        guidance: String,
        secondJustEarned: Boolean,
        skeleton: NormalizedPoseSkeleton?,
    ): PlankDetectionSnapshot {
        val validSeconds = (accumulatedHoldMs / 1_000L).toInt()
        val alignmentProgress = if (bodyDeg == null) {
            0f
        } else {
            val span = (180f - config.minBodyAlignmentAngleDeg).coerceAtLeast(1f)
            ((bodyDeg - config.minBodyAlignmentAngleDeg) / span).coerceIn(0f, 1f)
        }

        return PlankDetectionSnapshot(
            phase = phase,
            trackingStatus = trackingStatus,
            validHoldSeconds = validSeconds,
            pointsEarned = PointEconomyCalculator.pointsForPlank(validSeconds),
            bodyAlignmentDeg = bodyDeg,
            kneeAlignmentDeg = kneeDeg,
            alignmentProgress = alignmentProgress,
            isPostureValid = isPostureValid,
            guidanceMessage = guidance,
            secondJustEarned = secondJustEarned,
            skeleton = skeleton,
        )
    }
}
