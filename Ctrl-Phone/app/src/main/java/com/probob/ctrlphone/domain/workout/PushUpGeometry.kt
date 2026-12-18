package com.probob.ctrlphone.domain.workout

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

internal data class PushUpObservation(
    val hasRequiredLandmarks: Boolean,
    val elbowAngleDeg: Float?,
    val shoulderCenterY: Float?,
    val armLengthPx: Float?,
    val bodyAlignmentDeg: Float?,
    val bodyHorizontalAngleDeg: Float?,
    val areWristsBelowShoulders: Boolean,
    val isBodyAligned: Boolean,
    val horizontalFramingRatio: Float?,
    val verticalFramingRatio: Float?,
    val isBodyClipped: Boolean,
    val skeleton: NormalizedPoseSkeleton?,
)

internal object PushUpGeometry {

    fun extract(frame: PoseFrame, config: PushUpDetectionConfig): PushUpObservation {
        if (frame.imageWidth <= 0 || frame.imageHeight <= 0) {
            return PushUpObservation(
                hasRequiredLandmarks = false,
                elbowAngleDeg = null,
                shoulderCenterY = null,
                armLengthPx = null,
                bodyAlignmentDeg = null,
                bodyHorizontalAngleDeg = null,
                areWristsBelowShoulders = false,
                isBodyAligned = false,
                horizontalFramingRatio = null,
                verticalFramingRatio = null,
                isBodyClipped = false,
                skeleton = null,
            )
        }

        val minLikelihood = config.minLandmarkLikelihood
        val lowerBodyMinLikelihood = (minLikelihood * 0.72f).coerceAtMost(minLikelihood)

        val leftArmValid = PoseGeometryUtils.isValidTriplet(
            frame.leftShoulder,
            frame.leftElbow,
            frame.leftWrist,
            minLikelihood,
        )
        val rightArmValid = PoseGeometryUtils.isValidTriplet(
            frame.rightShoulder,
            frame.rightElbow,
            frame.rightWrist,
            minLikelihood,
        )

        val leftElbowAngle = if (leftArmValid) {
            SquatGeometry.computeAngleDegrees(frame.leftShoulder!!, frame.leftElbow!!, frame.leftWrist!!)
        } else {
            null
        }
        val rightElbowAngle = if (rightArmValid) {
            SquatGeometry.computeAngleDegrees(frame.rightShoulder!!, frame.rightElbow!!, frame.rightWrist!!)
        } else {
            null
        }

        val elbowAngleDeg = PoseGeometryUtils.averageNonNull(leftElbowAngle, rightElbowAngle)

        val leftArmLen = if (leftArmValid) {
            segmentLength(frame.leftShoulder!!, frame.leftElbow!!) +
                segmentLength(frame.leftElbow, frame.leftWrist!!)
        } else {
            null
        }
        val rightArmLen = if (rightArmValid) {
            segmentLength(frame.rightShoulder!!, frame.rightElbow!!) +
                segmentLength(frame.rightElbow, frame.rightWrist!!)
        } else {
            null
        }
        val armLengthPx = PoseGeometryUtils.averageNonNull(leftArmLen, rightArmLen)

        val shoulderCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftShoulder, frame.rightShoulder, minLikelihood),
            minLikelihood,
        )
        val elbowCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftElbow, frame.rightElbow, minLikelihood),
            minLikelihood,
        )
        val wristCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftWrist, frame.rightWrist, minLikelihood),
            minLikelihood,
        )
        val hipCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftHip, frame.rightHip, lowerBodyMinLikelihood),
            lowerBodyMinLikelihood,
        )
        val ankleCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftAnkle, frame.rightAnkle, lowerBodyMinLikelihood),
            lowerBodyMinLikelihood,
        )

        val bodyAlignmentDeg = if (shoulderCenter != null && hipCenter != null && ankleCenter != null) {
            SquatGeometry.computeAngleDegrees(shoulderCenter, hipCenter, ankleCenter)
        } else {
            null
        }

        val bodyHorizontalAngleDeg = if (shoulderCenter != null && ankleCenter != null) {
            val dx = abs(ankleCenter.x - shoulderCenter.x)
            val dy = abs(ankleCenter.y - shoulderCenter.y)
            (atan2(dy.toDouble(), max(dx, 1e-3f).toDouble()) * (180.0 / PI)).toFloat()
        } else {
            null
        }

        val refArm = (armLengthPx ?: 120f).coerceAtLeast(30f)
        val wristTolerance = refArm * 0.18f
        val areWristsBelowShoulders = if (shoulderCenter != null && wristCenter != null) {
            wristCenter.y >= shoulderCenter.y - wristTolerance
        } else {
            false
        }
        val areWristsSupportingFloor = areWristsBelowShoulders &&
            (elbowCenter == null || wristCenter == null || wristCenter.y >= elbowCenter.y - refArm * 0.25f)

        val isPostureValid = if (
            bodyHorizontalAngleDeg != null &&
            bodyHorizontalAngleDeg <= config.maxBodyHorizontalAngleDeg
        ) {
            bodyAlignmentDeg != null && bodyAlignmentDeg >= config.minBodyAlignmentAngleDeg
        } else {
            // Front-facing / steep front-diagonal camera view: torso & legs foreshorten along depth
            shoulderCenter != null &&
                hipCenter != null &&
                abs(hipCenter.y - shoulderCenter.y) <= refArm * 0.85f &&
                (ankleCenter == null || (ankleCenter.y - shoulderCenter.y) <= refArm * 1.65f)
        }

        val isBodyAligned = areWristsSupportingFloor && isPostureValid

        val framingMetrics = PoseGeometryUtils.evaluateFramingAndSkeleton(frame, lowerBodyMinLikelihood)

        val hasRequired = elbowAngleDeg != null &&
            shoulderCenter != null &&
            hipCenter != null &&
            wristCenter != null

        return PushUpObservation(
            hasRequiredLandmarks = hasRequired,
            elbowAngleDeg = elbowAngleDeg,
            shoulderCenterY = shoulderCenter?.y,
            armLengthPx = armLengthPx,
            bodyAlignmentDeg = bodyAlignmentDeg,
            bodyHorizontalAngleDeg = bodyHorizontalAngleDeg,
            areWristsBelowShoulders = areWristsBelowShoulders,
            isBodyAligned = isBodyAligned,
            horizontalFramingRatio = framingMetrics.horizontalRatio,
            verticalFramingRatio = framingMetrics.verticalRatio,
            isBodyClipped = framingMetrics.isBodyClipped,
            skeleton = framingMetrics.skeleton,
        )
    }

    private fun segmentLength(a: BodyPoint2D, b: BodyPoint2D): Float {
        return hypot(a.x - b.x, a.y - b.y)
    }
}
