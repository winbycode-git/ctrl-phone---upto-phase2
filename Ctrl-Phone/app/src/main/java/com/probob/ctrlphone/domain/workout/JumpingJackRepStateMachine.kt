package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlin.math.min

/**
 * Pure Kotlin finite-state machine for pose-based Jumping Jack verification.
 *
 * Enforces the complete open-and-close cycle:
 * WAITING_FOR_POSITION -> CLOSED_READY -> OPENING -> OPEN_PEAK -> CLOSING -> VALID_REP_COMPLETED
 */
class JumpingJackRepStateMachine(
    private val config: JumpingJackDetectionConfig = JumpingJackDetectionConfig(),
) : ExerciseDetector {

    override val exerciseType: ExerciseType = ExerciseType.JUMPING_JACK

    private var phase: JumpingJackPhase = JumpingJackPhase.WAITING_FOR_POSITION
    private var trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON
    private var repCount: Int = 0

    private var smoothedMinRaise: Float? = null
    private var smoothedMaxRaise: Float? = null
    private var smoothedSpread: Float? = null

    private var readyConsecutiveFrames: Int = 0
    private var peakConsecutiveFrames: Int = 0
    private var peakConfirmed: Boolean = false

    private var cycleStartedMs: Long = 0L
    private var lastValidPoseMs: Long = 0L
    private var lastRepCompletedMs: Long = 0L
    private var transientCoachingCue: String? = null
    private var transientCueUntilMs: Long = 0L

    override fun resetSession() {
        phase = JumpingJackPhase.WAITING_FOR_POSITION
        trackingStatus = PoseTrackingStatus.NO_PERSON
        repCount = 0
        smoothedMinRaise = null
        smoothedMaxRaise = null
        smoothedSpread = null
        readyConsecutiveFrames = 0
        peakConsecutiveFrames = 0
        peakConfirmed = false
        cycleStartedMs = 0L
        lastValidPoseMs = 0L
        lastRepCompletedMs = 0L
        transientCoachingCue = null
        transientCueUntilMs = 0L
    }

    override fun processFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): ExerciseDetectionState {
        return processJumpingJackFrame(frame, isCountingActive).toExerciseDetectionState()
    }

    fun processJumpingJackFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): JumpingJackDetectionSnapshot {
        val nowMs = frame.timestampMs
        val obs = JumpingJackGeometry.extract(frame, config)

        if (!obs.hasRequiredLandmarks ||
            obs.minWristRaiseRatio == null ||
            obs.maxWristRaiseRatio == null ||
            obs.ankleSpreadRatio == null
        ) {
            return handleMissingLandmarks(nowMs, obs)
        }

        lastValidPoseMs = nowMs

        val minRaise = smooth(smoothedMinRaise, obs.minWristRaiseRatio)
        val maxRaise = smooth(smoothedMaxRaise, obs.maxWristRaiseRatio)
        val spread = smooth(smoothedSpread, obs.ankleSpreadRatio)
        smoothedMinRaise = minRaise
        smoothedMaxRaise = maxRaise
        smoothedSpread = spread

        if (obs.framingStatus == PoseTrackingStatus.FRAMING_TOO_CLOSE) {
            trackingStatus = PoseTrackingStatus.FRAMING_TOO_CLOSE
            return buildSnapshot(minRaise, spread, obs.isUprightStance, "Move a little farther from the camera.", false, obs.skeleton)
        }
        if (obs.framingStatus == PoseTrackingStatus.FRAMING_TOO_FAR) {
            trackingStatus = PoseTrackingStatus.FRAMING_TOO_FAR
            return buildSnapshot(minRaise, spread, obs.isUprightStance, "Step slightly closer so your full body fits.", false, obs.skeleton)
        }

        if (nowMs > transientCueUntilMs) {
            transientCoachingCue = null
        }

        if (!obs.isUprightStance) {
            phase = JumpingJackPhase.WAITING_FOR_POSITION
            readyConsecutiveFrames = 0
            peakConsecutiveFrames = 0
            peakConfirmed = false
            trackingStatus = PoseTrackingStatus.CALIBRATING_STAND
            return buildSnapshot(
                minRaise = minRaise,
                spread = spread,
                isUpright = false,
                guidance = "Stand upright facing the camera.",
                repJustCompleted = false,
                skeleton = obs.skeleton,
            )
        }

        val isClosedStance = maxRaise <= config.closedWristRaiseMaxRatio &&
            spread <= config.closedAnkleSpreadMaxRatio
        val isFullOpenPeak = minRaise >= config.openWristRaiseMinRatio &&
            spread >= config.openAnkleSpreadMinRatio
        val isOpeningStarted = minRaise >= config.openingWristRaiseMinRatio ||
            spread >= config.openingAnkleSpreadMinRatio

        if (phase == JumpingJackPhase.VALID_REP_COMPLETED) {
            phase = if (isClosedStance) {
                JumpingJackPhase.CLOSED_READY
            } else {
                JumpingJackPhase.CLOSING
            }
        }

        if (phase == JumpingJackPhase.WAITING_FOR_POSITION) {
            if (isClosedStance) {
                readyConsecutiveFrames += 1
                if (readyConsecutiveFrames >= config.minReadyFrames) {
                    phase = JumpingJackPhase.CLOSED_READY
                    trackingStatus = PoseTrackingStatus.TRACKING_READY
                } else {
                    trackingStatus = PoseTrackingStatus.CALIBRATING_STAND
                }
            } else {
                readyConsecutiveFrames = 0
                trackingStatus = PoseTrackingStatus.CALIBRATING_STAND
            }

            if (phase == JumpingJackPhase.WAITING_FOR_POSITION) {
                return buildSnapshot(
                    minRaise = minRaise,
                    spread = spread,
                    isUpright = true,
                    guidance = "Stand with arms down and feet together.",
                    repJustCompleted = false,
                    skeleton = obs.skeleton,
                )
            }
        }

        trackingStatus = PoseTrackingStatus.TRACKING_READY

        if (!isCountingActive) {
            return buildSnapshot(
                minRaise = minRaise,
                spread = spread,
                isUpright = true,
                guidance = "Ready? Tap Start Workout.",
                repJustCompleted = false,
                skeleton = obs.skeleton,
            )
        }

        var repCompletedNow = false

        when (phase) {
            JumpingJackPhase.WAITING_FOR_POSITION,
            JumpingJackPhase.VALID_REP_COMPLETED -> Unit

            JumpingJackPhase.CLOSED_READY -> {
                peakConsecutiveFrames = 0
                peakConfirmed = false
                if (isOpeningStarted) {
                    phase = JumpingJackPhase.OPENING
                    cycleStartedMs = nowMs
                }
            }

            JumpingJackPhase.OPENING -> {
                if (isFullOpenPeak) {
                    peakConsecutiveFrames += 1
                    if (peakConsecutiveFrames >= config.minPeakFrames) {
                        phase = JumpingJackPhase.OPEN_PEAK
                        peakConfirmed = true
                    }
                } else if (isClosedStance) {
                    // Returned to closed stance without hitting full overhead + wide-feet peak
                    phase = JumpingJackPhase.CLOSED_READY
                    peakConsecutiveFrames = 0
                    peakConfirmed = false
                    setTransientCue("Reach arms overhead & jump feet wide.", nowMs, 1_300L)
                }
            }

            JumpingJackPhase.OPEN_PEAK -> {
                if (minRaise <= config.closingWristRaiseMaxRatio ||
                    spread <= config.closingAnkleSpreadMaxRatio
                ) {
                    phase = JumpingJackPhase.CLOSING
                }
            }

            JumpingJackPhase.CLOSING -> {
                if (isFullOpenPeak) {
                    phase = JumpingJackPhase.OPEN_PEAK
                } else if (isClosedStance) {
                    val cycleElapsedMs = nowMs - cycleStartedMs
                    val sinceLastRepMs = if (lastRepCompletedMs == 0L) {
                        Long.MAX_VALUE
                    } else {
                        nowMs - lastRepCompletedMs
                    }
                    if (peakConfirmed &&
                        cycleElapsedMs >= config.minCycleDurationMs &&
                        sinceLastRepMs >= config.minInterRepCooldownMs
                    ) {
                        repCount += 1
                        lastRepCompletedMs = nowMs
                        phase = JumpingJackPhase.VALID_REP_COMPLETED
                        repCompletedNow = true
                        setTransientCue("JACK +1!", nowMs, 950L)
                    } else {
                        phase = JumpingJackPhase.CLOSED_READY
                    }
                    peakConsecutiveFrames = 0
                    peakConfirmed = false
                }
            }
        }

        val guidance = transientCoachingCue ?: when (phase) {
            JumpingJackPhase.VALID_REP_COMPLETED -> "JACK +1!"
            JumpingJackPhase.OPEN_PEAK,
            JumpingJackPhase.CLOSING -> "Bring arms and feet back in."
            JumpingJackPhase.OPENING -> "Arms overhead, feet wide!"
            JumpingJackPhase.CLOSED_READY -> "Jump open!"
            JumpingJackPhase.WAITING_FOR_POSITION -> "Stand with arms down and feet together."
        }

        return buildSnapshot(
            minRaise = minRaise,
            spread = spread,
            isUpright = true,
            guidance = guidance,
            repJustCompleted = repCompletedNow,
            skeleton = obs.skeleton,
        )
    }

    private fun handleMissingLandmarks(
        nowMs: Long,
        obs: JumpingJackObservation,
    ): JumpingJackDetectionSnapshot {
        val elapsedSinceValid = if (lastValidPoseMs == 0L) Long.MAX_VALUE else nowMs - lastValidPoseMs
        if (elapsedSinceValid > config.landmarkResetTimeoutMs) {
            phase = JumpingJackPhase.WAITING_FOR_POSITION
            smoothedMinRaise = null
            smoothedMaxRaise = null
            smoothedSpread = null
            readyConsecutiveFrames = 0
            peakConsecutiveFrames = 0
            peakConfirmed = false
            trackingStatus = if (obs.skeleton == null) {
                PoseTrackingStatus.NO_PERSON
            } else {
                PoseTrackingStatus.PARTIAL_BODY
            }
        } else if (elapsedSinceValid > config.landmarkGracePeriodMs) {
            trackingStatus = PoseTrackingStatus.PARTIAL_BODY
        }

        val msg = when (trackingStatus) {
            PoseTrackingStatus.NO_PERSON -> "Position your body in the frame."
            else -> "Keep shoulders, wrists, hips, and ankles visible."
        }

        return buildSnapshot(
            minRaise = smoothedMinRaise,
            spread = smoothedSpread,
            isUpright = false,
            guidance = msg,
            repJustCompleted = false,
            skeleton = obs.skeleton,
        )
    }

    private fun smooth(prev: Float?, current: Float): Float {
        return prev?.let { it + config.emaSmoothingAlpha * (current - it) } ?: current
    }

    private fun setTransientCue(message: String, nowMs: Long, durationMs: Long) {
        transientCoachingCue = message
        transientCueUntilMs = nowMs + durationMs
    }

    private fun buildSnapshot(
        minRaise: Float?,
        spread: Float?,
        isUpright: Boolean,
        guidance: String,
        repJustCompleted: Boolean,
        skeleton: NormalizedPoseSkeleton?,
    ): JumpingJackDetectionSnapshot {
        val armProgress = if (minRaise == null) {
            0f
        } else {
            val span = (config.openWristRaiseMinRatio - config.closedWristRaiseMaxRatio).coerceAtLeast(0.05f)
            ((minRaise - config.closedWristRaiseMaxRatio) / span).coerceIn(0f, 1f)
        }
        val legProgress = if (spread == null) {
            0f
        } else {
            val span = (config.openAnkleSpreadMinRatio - config.closedAnkleSpreadMaxRatio).coerceAtLeast(0.05f)
            ((spread - config.closedAnkleSpreadMaxRatio) / span).coerceIn(0f, 1f)
        }
        val combinedProgress = min(armProgress, legProgress)

        return JumpingJackDetectionSnapshot(
            phase = phase,
            trackingStatus = trackingStatus,
            repCount = repCount,
            pointsEarned = PointEconomyCalculator.pointsForJumpingJacks(repCount),
            wristRaiseRatio = minRaise,
            ankleSpreadRatio = spread,
            extensionProgress = combinedProgress,
            isUprightStance = isUpright,
            guidanceMessage = guidance,
            repJustCompleted = repJustCompleted,
            skeleton = skeleton,
        )
    }
}
