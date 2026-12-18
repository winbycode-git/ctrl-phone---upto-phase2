package com.probob.ctrlphone.domain.workout

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class JumpingJackObservation(
    val hasRequiredLandmarks: Boolean,
    val isUprightStance: Boolean,
    val minWristRaiseRatio: Float?,
    val maxWristRaiseRatio: Float?,
    val ankleSpreadRatio: Float?,
    val framingStatus: PoseTrackingStatus,
    val skeleton: NormalizedPoseSkeleton?,
)

internal object JumpingJackGeometry {

    fun extract(frame: PoseFrame, config: JumpingJackDetectionConfig): JumpingJackObservation {
        if (frame.imageWidth <= 0 || frame.imageHeight <= 0) {
            return JumpingJackObservation(
                hasRequiredLandmarks = false,
                isUprightStance = false,
                minWristRaiseRatio = null,
                maxWristRaiseRatio = null,
                ankleSpreadRatio = null,
                framingStatus = PoseTrackingStatus.NO_PERSON,
                skeleton = null,
            )
        }

        val minLikelihood = config.minLandmarkLikelihood
        val framingMetrics = PoseGeometryUtils.evaluateFramingAndSkeleton(frame, minLikelihood)
        val framingStatus = PoseGeometryUtils.evaluateBodyFramingStatus(
            metrics = framingMetrics,
            minSpanRatio = config.minFramingSpanRatio,
            maxWidthRatio = config.maxFramingWidthRatio,
            maxHeightRatio = config.maxFramingHeightRatio,
        )

        val ls = frame.leftShoulder?.takeIf { it.likelihood >= minLikelihood }
        val rs = frame.rightShoulder?.takeIf { it.likelihood >= minLikelihood }
        val lw = frame.leftWrist?.takeIf { it.likelihood >= minLikelihood }
        val rw = frame.rightWrist?.takeIf { it.likelihood >= minLikelihood }
        val lh = frame.leftHip?.takeIf { it.likelihood >= minLikelihood }
        val rh = frame.rightHip?.takeIf { it.likelihood >= minLikelihood }
        val la = frame.leftAnkle?.takeIf { it.likelihood >= minLikelihood }
        val ra = frame.rightAnkle?.takeIf { it.likelihood >= minLikelihood }

        if (ls == null || rs == null || lw == null || rw == null ||
            lh == null || rh == null || la == null || ra == null
        ) {
            return JumpingJackObservation(
                hasRequiredLandmarks = false,
                isUprightStance = false,
                minWristRaiseRatio = null,
                maxWristRaiseRatio = null,
                ankleSpreadRatio = null,
                framingStatus = framingStatus,
                skeleton = framingMetrics.skeleton,
            )
        }

        val shoulderCenterY = (ls.y + rs.y) / 2f
        val hipCenterY = (lh.y + rh.y) / 2f
        val ankleCenterY = (la.y + ra.y) / 2f

        val torsoHeightPx = (hipCenterY - shoulderCenterY).coerceAtLeast(24f)
        val isUpright = (hipCenterY > shoulderCenterY + 12f) && (ankleCenterY > hipCenterY + 12f)

        val leftRaise = (ls.y - lw.y) / torsoHeightPx
        val rightRaise = (rs.y - rw.y) / torsoHeightPx
        val minRaise = min(leftRaise, rightRaise)
        val maxRaise = max(leftRaise, rightRaise)

        val shoulderWidthPx = abs(rs.x - ls.x)
        val hipWidthPx = abs(rh.x - lh.x)
        val referenceWidthPx = max(hipWidthPx, shoulderWidthPx * 0.85f).coerceAtLeast(16f)
        val ankleSpreadRatio = abs(ra.x - la.x) / referenceWidthPx

        return JumpingJackObservation(
            hasRequiredLandmarks = true,
            isUprightStance = isUpright,
            minWristRaiseRatio = minRaise,
            maxWristRaiseRatio = maxRaise,
            ankleSpreadRatio = ankleSpreadRatio,
            framingStatus = framingStatus,
            skeleton = framingMetrics.skeleton,
        )
    }
}
