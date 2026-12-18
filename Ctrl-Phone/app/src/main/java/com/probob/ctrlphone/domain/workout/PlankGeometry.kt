package com.probob.ctrlphone.domain.workout

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

internal data class PlankObservation(
    val hasRequiredLandmarks: Boolean,
    val bodyAlignmentDeg: Float?,
    val kneeAlignmentDeg: Float?,
    val bodyHorizontalAngleDeg: Float?,
    val hipSagNormalized: Float?,
    val isShoulderElevatedOverAnkle: Boolean,
    val isFrontFacingPlank: Boolean,
    val framingStatus: PoseTrackingStatus,
    val skeleton: NormalizedPoseSkeleton?,
)

internal object PlankGeometry {

    fun extract(frame: PoseFrame, config: PlankDetectionConfig): PlankObservation {
        if (frame.imageWidth <= 0 || frame.imageHeight <= 0) {
            return PlankObservation(
                hasRequiredLandmarks = false,
                bodyAlignmentDeg = null,
                kneeAlignmentDeg = null,
                bodyHorizontalAngleDeg = null,
                hipSagNormalized = null,
                isShoulderElevatedOverAnkle = false,
                isFrontFacingPlank = false,
                framingStatus = PoseTrackingStatus.NO_PERSON,
                skeleton = null,
            )
        }

        val minLikelihood = config.minLandmarkLikelihood
        val lowerBodyMinLikelihood = (minLikelihood * 0.72f).coerceAtMost(minLikelihood)

        val framingMetrics = PoseGeometryUtils.evaluateFramingAndSkeleton(frame, lowerBodyMinLikelihood)
        val framingStatus = PoseGeometryUtils.evaluateBodyFramingStatus(
            metrics = framingMetrics,
            minSpanRatio = config.minFramingSpanRatio,
            maxWidthRatio = config.maxFramingWidthRatio,
            maxHeightRatio = config.maxFramingHeightRatio,
        )

        val ls = frame.leftShoulder?.takeIf { it.likelihood >= minLikelihood }
        val rs = frame.rightShoulder?.takeIf { it.likelihood >= minLikelihood }
        val shoulderCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftShoulder, frame.rightShoulder, minLikelihood),
            minLikelihood,
        )
        val hipCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftHip, frame.rightHip, lowerBodyMinLikelihood),
            lowerBodyMinLikelihood,
        )
        val kneeCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftKnee, frame.rightKnee, lowerBodyMinLikelihood),
            lowerBodyMinLikelihood,
        )
        val ankleCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftAnkle, frame.rightAnkle, lowerBodyMinLikelihood),
            lowerBodyMinLikelihood,
        )
        val elbowCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftElbow, frame.rightElbow, lowerBodyMinLikelihood),
            lowerBodyMinLikelihood,
        )
        val wristCenter = PoseGeometryUtils.averagePoint(
            PoseGeometryUtils.visiblePair(frame.leftWrist, frame.rightWrist, lowerBodyMinLikelihood),
            lowerBodyMinLikelihood,
        )

        val distalAnchor = ankleCenter ?: kneeCenter

        val bodyAlignmentDeg = if (shoulderCenter != null && hipCenter != null && distalAnchor != null) {
            SquatGeometry.computeAngleDegrees(shoulderCenter, hipCenter, distalAnchor)
        } else {
            null
        }

        val leftKneeValid = PoseGeometryUtils.isValidTriplet(
            frame.leftHip,
            frame.leftKnee,
            frame.leftAnkle,
            lowerBodyMinLikelihood,
        )
        val rightKneeValid = PoseGeometryUtils.isValidTriplet(
            frame.rightHip,
            frame.rightKnee,
            frame.rightAnkle,
            lowerBodyMinLikelihood,
        )
        val leftKneeDeg = if (leftKneeValid) {
            SquatGeometry.computeAngleDegrees(frame.leftHip!!, frame.leftKnee!!, frame.leftAnkle!!)
        } else {
            null
        }
        val rightKneeDeg = if (rightKneeValid) {
            SquatGeometry.computeAngleDegrees(frame.rightHip!!, frame.rightKnee!!, frame.rightAnkle!!)
        } else {
            null
        }
        // When ankle is occluded in low front views, treat knee alignment neutrally (175 deg)
        val kneeAlignmentDeg = PoseGeometryUtils.averageNonNull(leftKneeDeg, rightKneeDeg)
            ?: if (shoulderCenter != null && hipCenter != null && kneeCenter != null) 175f else null

        val bodyHorizontalAngleDeg = if (shoulderCenter != null && distalAnchor != null) {
            val dx = abs(distalAnchor.x - shoulderCenter.x)
            val dy = abs(distalAnchor.y - shoulderCenter.y)
            (atan2(dy.toDouble(), max(dx, 1e-3f).toDouble()) * (180.0 / PI)).toFloat()
        } else {
            null
        }

        val bodySpanPx = if (shoulderCenter != null && distalAnchor != null) {
            hypot(distalAnchor.x - shoulderCenter.x, distalAnchor.y - shoulderCenter.y).coerceAtLeast(1f)
        } else {
            null
        }

        val hipSagNormalized = if (
            shoulderCenter != null &&
            hipCenter != null &&
            distalAnchor != null &&
            bodySpanPx != null &&
            abs(distalAnchor.x - shoulderCenter.x) > bodySpanPx * 0.20f
        ) {
            val t = ((hipCenter.x - shoulderCenter.x) / (distalAnchor.x - shoulderCenter.x)).coerceIn(0f, 1f)
            val expectedY = shoulderCenter.y + (distalAnchor.y - shoulderCenter.y) * t
            (hipCenter.y - expectedY) / bodySpanPx
        } else {
            null
        }

        val isShoulderElevated = if (shoulderCenter != null && distalAnchor != null && bodySpanPx != null) {
            shoulderCenter.y <= distalAnchor.y + bodySpanPx * 0.18f
        } else {
            false
        }

        // Support front-facing floor plank where shoulders are clearly separated horizontally
        // and torso/legs are foreshortened into a compact band rather than tall upright standing.
        val isFrontFacingPlank = if (
            ls != null &&
            rs != null &&
            shoulderCenter != null &&
            hipCenter != null &&
            distalAnchor != null
        ) {
            val shoulderWidth = abs(rs.x - ls.x)
            val torsoSpan = hypot(hipCenter.x - shoulderCenter.x, hipCenter.y - shoulderCenter.y)
                .coerceAtLeast(1f)
            val isWideFrontView = shoulderWidth >= torsoSpan * 0.28f && shoulderWidth >= 24f
            val compactTorso = abs(hipCenter.y - shoulderCenter.y) <= shoulderWidth * 0.95f
            val compactLower = abs(distalAnchor.y - hipCenter.y) <= shoulderWidth * 1.15f
            val armsDown = elbowCenter == null ||
                wristCenter == null ||
                wristCenter.y >= elbowCenter.y - shoulderWidth * 0.20f
            isWideFrontView && compactTorso && compactLower && armsDown
        } else {
            false
        }

        val hasRequired = shoulderCenter != null &&
            hipCenter != null &&
            distalAnchor != null &&
            kneeAlignmentDeg != null

        return PlankObservation(
            hasRequiredLandmarks = hasRequired,
            bodyAlignmentDeg = bodyAlignmentDeg,
            kneeAlignmentDeg = kneeAlignmentDeg,
            bodyHorizontalAngleDeg = bodyHorizontalAngleDeg,
            hipSagNormalized = hipSagNormalized,
            isShoulderElevatedOverAnkle = isShoulderElevated,
            isFrontFacingPlank = isFrontFacingPlank,
            framingStatus = framingStatus,
            skeleton = framingMetrics.skeleton,
        )
    }
}
