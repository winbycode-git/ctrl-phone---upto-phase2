package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType

/**
 * Pure Kotlin finite-state machine for camera-based push-up verification.
 *
 * Enforces the 6-state lifecycle:
 * WAITING_FOR_POSITION -> READY_POSITION -> DESCENDING -> BOTTOM_POSITION
 * -> ASCENDING -> VALID_REP_COMPLETED (-> READY_POSITION / WAITING_FOR_POSITION).
 */
class PushUpRepStateMachine(
    private val config: PushUpDetectionConfig = PushUpDetectionConfig(),
) : ExerciseDetector {

    override val exerciseType: ExerciseType = ExerciseType.PUSH_UP

    private var phase: PushUpPhase = PushUpPhase.WAITING_FOR_POSITION
    private var trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON
    private var repCount: Int = 0
    private var smoothedElbowAngle: Float? = null
    private var readyShoulderBaselineY: Float? = null
    private var readyArmLengthPx: Float? = null

    private var readyConsecutiveFrames: Int = 0
    private var bottomConsecutiveFrames: Int = 0
    private var bottomConfirmed: Boolean = false
    private var misalignedFrames: Int = 0

    private var descentStartedMs: Long = 0L
    private var lastValidPoseMs: Long = 0L
    private var lastRepCompletedMs: Long = 0L
    private var transientCoachingCue: String? = null
    private var transientCueUntilMs: Long = 0L

    override fun resetSession() {
        phase = PushUpPhase.WAITING_FOR_POSITION
        trackingStatus = PoseTrackingStatus.NO_PERSON
        repCount = 0
        smoothedElbowAngle = null
        readyShoulderBaselineY = null
        readyArmLengthPx = null
        readyConsecutiveFrames = 0
        bottomConsecutiveFrames = 0
        bottomConfirmed = false
        misalignedFrames = 0
        descentStartedMs = 0L
        lastValidPoseMs = 0L
        lastRepCompletedMs = 0L
        transientCoachingCue = null
        transientCueUntilMs = 0L
    }

    override fun processFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): ExerciseDetectionState {
        return processPushUpFrame(frame, isCountingActive).toExerciseDetectionState()
    }

    fun processPushUpFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): PushUpDetectionSnapshot {
        val nowMs = frame.timestampMs
        val obs = PushUpGeometry.extract(frame, config)

        if (!obs.hasRequiredLandmarks || obs.elbowAngleDeg == null || obs.shoulderCenterY == null) {
            return handleMissingLandmarks(nowMs, obs)
        }

        lastValidPoseMs = nowMs

        val prevAngle = smoothedElbowAngle
        val smoothedAngle = if (prevAngle == null) {
            obs.elbowAngleDeg
        } else {
            prevAngle + config.emaSmoothingAlpha * (obs.elbowAngleDeg - prevAngle)
        }
        smoothedElbowAngle = smoothedAngle

        val framingStatus = evaluateFraming(obs)
        if (framingStatus == PoseTrackingStatus.FRAMING_TOO_CLOSE) {
            trackingStatus = framingStatus
            return buildSnapshot(
                elbowAngle = smoothedAngle,
                obs = obs,
                guidance = "Move a little farther from the camera.",
                repJustCompleted = false,
            )
        }
        if (framingStatus == PoseTrackingStatus.FRAMING_TOO_FAR) {
            trackingStatus = framingStatus
            return buildSnapshot(
                elbowAngle = smoothedAngle,
                obs = obs,
                guidance = "Step slightly closer so your full body fits.",
                repJustCompleted = false,
            )
        }

        if (nowMs > transientCueUntilMs) {
            transientCoachingCue = null
        }

        // Transition out of single-frame completion pulse on next valid frame
        if (phase == PushUpPhase.VALID_REP_COMPLETED) {
            phase = if (obs.isBodyAligned && smoothedAngle >= config.readyElbowAngleMinDeg) {
                PushUpPhase.READY_POSITION
            } else {
                readyConsecutiveFrames = 0
                PushUpPhase.WAITING_FOR_POSITION
            }
        }

        // Position recognition works both in preview and during active workout
        if (phase == PushUpPhase.WAITING_FOR_POSITION) {
            if (obs.isBodyAligned && smoothedAngle >= config.readyElbowAngleMinDeg) {
                readyConsecutiveFrames += 1
                updateReadyCalibration(obs)
                if (readyConsecutiveFrames >= config.minReadyFrames) {
                    phase = PushUpPhase.READY_POSITION
                    misalignedFrames = 0
                    trackingStatus = PoseTrackingStatus.TRACKING_READY
                } else {
                    trackingStatus = PoseTrackingStatus.CALIBRATING_STAND
                }
            } else {
                readyConsecutiveFrames = 0
                trackingStatus = PoseTrackingStatus.CALIBRATING_STAND
            }

            if (phase == PushUpPhase.WAITING_FOR_POSITION) {
                val waitingMsg = transientCoachingCue ?: if (!obs.isBodyAligned) {
                    "Keep your body aligned."
                } else {
                    "Position your body in the frame."
                }
                return buildSnapshot(
                    elbowAngle = smoothedAngle,
                    obs = obs,
                    guidance = waitingMsg,
                    repJustCompleted = false,
                )
            }
        }

        trackingStatus = PoseTrackingStatus.TRACKING_READY

        // Keep baseline calibrated gently while holding straight-arm plank
        if (phase == PushUpPhase.READY_POSITION &&
            obs.isBodyAligned &&
            smoothedAngle >= config.readyElbowAngleMinDeg
        ) {
            updateReadyCalibration(obs)
        }

        if (!isCountingActive) {
            if (!obs.isBodyAligned) {
                misalignedFrames += 1
                if (misalignedFrames >= config.maxMisalignedFrames) {
                    phase = PushUpPhase.WAITING_FOR_POSITION
                    readyConsecutiveFrames = 0
                    return buildSnapshot(
                        elbowAngle = smoothedAngle,
                        obs = obs,
                        guidance = "Keep your body aligned.",
                        repJustCompleted = false,
                    )
                }
            } else {
                misalignedFrames = 0
            }
            return buildSnapshot(
                elbowAngle = smoothedAngle,
                obs = obs,
                guidance = "Ready? Let's begin.",
                repJustCompleted = false,
            )
        }

        val baselineShoulderY = readyShoulderBaselineY ?: obs.shoulderCenterY
        val baselineArmLen = (readyArmLengthPx ?: obs.armLengthPx ?: 160f).coerceAtLeast(40f)
        val shoulderDropNormalized = ((obs.shoulderCenterY - baselineShoulderY) / baselineArmLen)
            .coerceAtLeast(0f)

        var repCompletedNow = false

        when (phase) {
            PushUpPhase.WAITING_FOR_POSITION,
            PushUpPhase.VALID_REP_COMPLETED -> Unit

            PushUpPhase.READY_POSITION -> {
                bottomConsecutiveFrames = 0
                bottomConfirmed = false
                if (!obs.isBodyAligned) {
                    misalignedFrames += 1
                    if (misalignedFrames >= config.maxMisalignedFrames) {
                        phase = PushUpPhase.WAITING_FOR_POSITION
                        readyConsecutiveFrames = 0
                        setTransientCue("Keep your body aligned.", nowMs, 1_300L)
                    }
                } else {
                    misalignedFrames = 0
                    if (smoothedAngle <= config.descendingElbowAngleMaxDeg) {
                        phase = PushUpPhase.DESCENDING
                        descentStartedMs = nowMs
                    }
                }
            }

            PushUpPhase.DESCENDING -> {
                if (!obs.isBodyAligned) {
                    misalignedFrames += 1
                    if (misalignedFrames >= config.maxMisalignedFrames) {
                        abortRepForMisalignment(nowMs)
                    }
                } else {
                    misalignedFrames = 0
                    if (smoothedAngle <= config.bottomElbowAngleMaxDeg &&
                        shoulderDropNormalized >= config.minShoulderDropNormalized
                    ) {
                        bottomConsecutiveFrames += 1
                        if (bottomConsecutiveFrames >= config.minBottomFrames) {
                            phase = PushUpPhase.BOTTOM_POSITION
                            bottomConfirmed = true
                            setTransientCue("Push back up.", nowMs, 1_100L)
                        }
                    } else if (smoothedAngle >= config.completionElbowAngleMinDeg) {
                        // Returned to lockout before reaching target elbow depth -> incomplete rep
                        phase = PushUpPhase.READY_POSITION
                        bottomConsecutiveFrames = 0
                        bottomConfirmed = false
                        setTransientCue("Move lower.", nowMs, 1_400L)
                    }
                }
            }

            PushUpPhase.BOTTOM_POSITION -> {
                if (!obs.isBodyAligned) {
                    misalignedFrames += 1
                    if (misalignedFrames >= config.maxMisalignedFrames) {
                        abortRepForMisalignment(nowMs)
                    }
                } else {
                    misalignedFrames = 0
                    if (smoothedAngle >= config.ascendingElbowAngleMinDeg) {
                        phase = PushUpPhase.ASCENDING
                    }
                }
            }

            PushUpPhase.ASCENDING -> {
                if (!obs.isBodyAligned) {
                    misalignedFrames += 1
                    if (misalignedFrames >= config.maxMisalignedFrames) {
                        abortRepForMisalignment(nowMs)
                    }
                } else {
                    misalignedFrames = 0
                    if (smoothedAngle <= config.bottomElbowAngleMaxDeg &&
                        shoulderDropNormalized >= config.minShoulderDropNormalized
                    ) {
                        phase = PushUpPhase.BOTTOM_POSITION
                    } else if (smoothedAngle >= config.completionElbowAngleMinDeg) {
                        val cycleElapsedMs = nowMs - descentStartedMs
                        val sinceLastRepMs = if (lastRepCompletedMs == 0L) {
                            Long.MAX_VALUE
                        } else {
                            nowMs - lastRepCompletedMs
                        }
                        if (bottomConfirmed &&
                            cycleElapsedMs >= config.minPushUpDurationMs &&
                            sinceLastRepMs >= config.minInterRepCooldownMs
                        ) {
                            repCount += 1
                            lastRepCompletedMs = nowMs
                            phase = PushUpPhase.VALID_REP_COMPLETED
                            repCompletedNow = true
                            setTransientCue("REP COMPLETED!", nowMs, 1_300L)
                        } else {
                            phase = PushUpPhase.READY_POSITION
                        }
                        bottomConsecutiveFrames = 0
                        bottomConfirmed = false
                    }
                }
            }
        }

        val guidance = transientCoachingCue ?: when (phase) {
            PushUpPhase.VALID_REP_COMPLETED -> "REP COMPLETED!"
            PushUpPhase.BOTTOM_POSITION,
            PushUpPhase.ASCENDING -> "Push back up."
            PushUpPhase.DESCENDING -> "Move lower."
            PushUpPhase.READY_POSITION -> "Ready? Let's begin."
            PushUpPhase.WAITING_FOR_POSITION -> {
                if (!obs.isBodyAligned) "Keep your body aligned."
                else "Position your body in the frame."
            }
        }

        return buildSnapshot(
            elbowAngle = smoothedAngle,
            obs = obs,
            guidance = guidance,
            repJustCompleted = repCompletedNow,
        )
    }

    private fun updateReadyCalibration(obs: PushUpObservation) {
        val shoulderY = obs.shoulderCenterY ?: return
        val alpha = 0.22f
        readyShoulderBaselineY = readyShoulderBaselineY?.let {
            it + alpha * (shoulderY - it)
        } ?: shoulderY

        val armLen = obs.armLengthPx
        if (armLen != null && armLen > 20f) {
            readyArmLengthPx = readyArmLengthPx?.let {
                it + alpha * (armLen - it)
            } ?: armLen
        }
    }

    private fun abortRepForMisalignment(nowMs: Long) {
        phase = PushUpPhase.WAITING_FOR_POSITION
        readyConsecutiveFrames = 0
        bottomConsecutiveFrames = 0
        bottomConfirmed = false
        setTransientCue("Keep your body aligned.", nowMs, 1_400L)
    }

    private fun handleMissingLandmarks(
        nowMs: Long,
        obs: PushUpObservation,
    ): PushUpDetectionSnapshot {
        val elapsedSinceValid = if (lastValidPoseMs == 0L) Long.MAX_VALUE else nowMs - lastValidPoseMs
        if (elapsedSinceValid > config.landmarkResetTimeoutMs) {
            phase = PushUpPhase.WAITING_FOR_POSITION
            smoothedElbowAngle = null
            readyConsecutiveFrames = 0
            bottomConsecutiveFrames = 0
            bottomConfirmed = false
            misalignedFrames = 0
            trackingStatus = if (obs.skeleton == null) {
                PoseTrackingStatus.NO_PERSON
            } else {
                PoseTrackingStatus.PARTIAL_BODY
            }
        } else if (elapsedSinceValid > config.landmarkGracePeriodMs) {
            trackingStatus = PoseTrackingStatus.PARTIAL_BODY
        }

        val message = when (trackingStatus) {
            PoseTrackingStatus.NO_PERSON -> "Position your body in the frame."
            else -> "Keep shoulders, elbows, hips, and ankles visible."
        }

        return buildSnapshot(
            elbowAngle = smoothedElbowAngle,
            obs = obs,
            guidance = message,
            repJustCompleted = false,
        )
    }

    private fun evaluateFraming(obs: PushUpObservation): PoseTrackingStatus {
        val hRatio = obs.horizontalFramingRatio
        val vRatio = obs.verticalFramingRatio
        val maxSpan = listOfNotNull(hRatio, vRatio).maxOrNull()
        val tooClose = obs.isBodyClipped ||
            (hRatio != null && hRatio > config.maxFramingWidthRatio) ||
            (vRatio != null && vRatio > config.maxFramingHeightRatio)
        return when {
            tooClose -> PoseTrackingStatus.FRAMING_TOO_CLOSE
            maxSpan != null && maxSpan < config.minFramingSpanRatio -> PoseTrackingStatus.FRAMING_TOO_FAR
            else -> PoseTrackingStatus.TRACKING_READY
        }
    }

    private fun setTransientCue(message: String, nowMs: Long, durationMs: Long) {
        transientCoachingCue = message
        transientCueUntilMs = nowMs + durationMs
    }

    private fun buildSnapshot(
        elbowAngle: Float?,
        obs: PushUpObservation,
        guidance: String,
        repJustCompleted: Boolean,
    ): PushUpDetectionSnapshot {
        val depthProgress = if (elbowAngle == null) {
            0f
        } else {
            val span = (config.readyElbowAngleMinDeg - config.bottomElbowAngleMaxDeg).coerceAtLeast(1f)
            ((config.readyElbowAngleMinDeg - elbowAngle) / span).coerceIn(0f, 1f)
        }

        return PushUpDetectionSnapshot(
            phase = phase,
            trackingStatus = trackingStatus,
            repCount = repCount,
            pointsEarned = PointEconomyCalculator.pointsForPushUps(repCount),
            elbowAngleDeg = elbowAngle,
            bodyAlignmentDeg = obs.bodyAlignmentDeg,
            isBodyAligned = obs.isBodyAligned,
            depthProgress = depthProgress,
            guidanceMessage = guidance,
            repJustCompleted = repJustCompleted,
            skeleton = obs.skeleton,
        )
    }
}
