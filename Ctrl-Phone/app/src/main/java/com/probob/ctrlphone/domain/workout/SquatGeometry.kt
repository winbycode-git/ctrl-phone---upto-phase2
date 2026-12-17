package com.probob.ctrlphone.domain.workout

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

internal data class BiomechanicalObservation(
    val hasRequiredLowerBody: Boolean,
    val kneeAngleDeg: Float?,
    val hipCenterY: Float?,
    val bodySpanPx: Float?,
    val framingRatio: Float?,
    val isBodyClipped: Boolean,
    val torsoLeanDeg: Float?,
    val skeleton: NormalizedPoseSkeleton?
)

internal object SquatGeometry {

    fun extract(frame: PoseFrame, config: SquatDetectionConfig): BiomechanicalObservation {
        if (frame.imageWidth <= 0 || frame.imageHeight <= 0) {
            return BiomechanicalObservation(
                hasRequiredLowerBody = false,
                kneeAngleDeg = null,
                hipCenterY = null,
                bodySpanPx = null,
                framingRatio = null,
                isBodyClipped = false,
                torsoLeanDeg = null,
                skeleton = null
            )
        }

        val minLikelihood = config.minLandmarkLikelihood

        val leftSideValid = isValidSide(frame.leftHip, frame.leftKnee, frame.leftAnkle, minLikelihood)
        val rightSideValid = isValidSide(frame.rightHip, frame.rightKnee, frame.rightAnkle, minLikelihood)

        val leftAngle = if (leftSideValid) {
            computeAngleDegrees(frame.leftHip!!, frame.leftKnee!!, frame.leftAnkle!!)
        } else {
            null
        }
        val rightAngle = if (rightSideValid) {
            computeAngleDegrees(frame.rightHip!!, frame.rightKnee!!, frame.rightAnkle!!)
        } else {
            null
        }

        val combinedKneeAngle = when {
            leftAngle != null && rightAngle != null -> (leftAngle + rightAngle) / 2f
            leftAngle != null -> leftAngle
            rightAngle != null -> rightAngle
            else -> null
        }

        val visibleHips = listOfNotNull(
            frame.leftHip?.takeIf { it.likelihood >= minLikelihood },
            frame.rightHip?.takeIf { it.likelihood >= minLikelihood }
        )
        val visibleShoulders = listOfNotNull(
            frame.leftShoulder?.takeIf { it.likelihood >= minLikelihood },
            frame.rightShoulder?.takeIf { it.likelihood >= minLikelihood }
        )
        val visibleAnkles = listOfNotNull(
            frame.leftAnkle?.takeIf { it.likelihood >= minLikelihood },
            frame.rightAnkle?.takeIf { it.likelihood >= minLikelihood }
        )

        val hipCenterY = visibleHips.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat()
        val hipCenterX = visibleHips.takeIf { it.isNotEmpty() }?.map { it.x }?.average()?.toFloat()
        val shoulderCenterY = visibleShoulders.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat()
        val shoulderCenterX = visibleShoulders.takeIf { it.isNotEmpty() }?.map { it.x }?.average()?.toFloat()
        val ankleCenterY = visibleAnkles.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat()

        val allVisible = listOfNotNull(
            frame.leftShoulder?.takeIf { it.likelihood >= minLikelihood },
            frame.rightShoulder?.takeIf { it.likelihood >= minLikelihood },
            frame.leftHip?.takeIf { it.likelihood >= minLikelihood },
            frame.rightHip?.takeIf { it.likelihood >= minLikelihood },
            frame.leftKnee?.takeIf { it.likelihood >= minLikelihood },
            frame.rightKnee?.takeIf { it.likelihood >= minLikelihood },
            frame.leftAnkle?.takeIf { it.likelihood >= minLikelihood },
            frame.rightAnkle?.takeIf { it.likelihood >= minLikelihood }
        )

        val topY = allVisible.minOfOrNull { it.y }
        val bottomY = allVisible.maxOfOrNull { it.y }
        val imgH = frame.imageHeight.toFloat()
        val imgW = frame.imageWidth.toFloat()

        val rawSpan = if (shoulderCenterY != null && ankleCenterY != null) {
            max(ankleCenterY - shoulderCenterY, 1f)
        } else if (topY != null && bottomY != null) {
            max(bottomY - topY, 1f)
        } else {
            null
        }

        val framingRatio = if (topY != null && bottomY != null) {
            ((bottomY - topY) / imgH).coerceAtLeast(0f)
        } else {
            null
        }

        val isClipped = if (topY != null && bottomY != null) {
            topY < imgH * 0.02f || bottomY > imgH * 0.985f
        } else {
            false
        }

        val torsoLean = if (shoulderCenterX != null && shoulderCenterY != null &&
            hipCenterX != null && hipCenterY != null
        ) {
            computeTorsoLeanDegrees(
                dx = shoulderCenterX - hipCenterX,
                dy = hipCenterY - shoulderCenterY
            )
        } else {
            null
        }

        val skeleton = if (allVisible.isNotEmpty()) {
            fun norm(pt: BodyPoint2D?): NormalizedPoint? {
                val p = pt?.takeIf { it.likelihood >= minLikelihood } ?: return null
                return NormalizedPoint(
                    x = (p.x / imgW).coerceIn(0f, 1f),
                    y = (p.y / imgH).coerceIn(0f, 1f)
                )
            }
            NormalizedPoseSkeleton(
                leftShoulder = norm(frame.leftShoulder),
                rightShoulder = norm(frame.rightShoulder),
                leftHip = norm(frame.leftHip),
                rightHip = norm(frame.rightHip),
                leftKnee = norm(frame.leftKnee),
                rightKnee = norm(frame.rightKnee),
                leftAnkle = norm(frame.leftAnkle),
                rightAnkle = norm(frame.rightAnkle)
            )
        } else {
            null
        }

        return BiomechanicalObservation(
            hasRequiredLowerBody = combinedKneeAngle != null && hipCenterY != null,
            kneeAngleDeg = combinedKneeAngle,
            hipCenterY = hipCenterY,
            bodySpanPx = rawSpan,
            framingRatio = framingRatio,
            isBodyClipped = isClipped,
            torsoLeanDeg = torsoLean,
            skeleton = skeleton
        )
    }

    fun computeAngleDegrees(a: BodyPoint2D, vertex: BodyPoint2D, b: BodyPoint2D): Float {
        val v1x = a.x - vertex.x
        val v1y = a.y - vertex.y
        val v2x = b.x - vertex.x
        val v2y = b.y - vertex.y

        val mag1 = sqrt(v1x * v1x + v1y * v1y)
        val mag2 = sqrt(v2x * v2x + v2y * v2y)
        if (mag1 < 1e-3f || mag2 < 1e-3f) return 180f

        val cosTheta = ((v1x * v2x + v1y * v2y) / (mag1 * mag2)).coerceIn(-1f, 1f)
        return (acos(cosTheta.toDouble()) * (180.0 / PI)).toFloat()
    }

    private fun computeTorsoLeanDegrees(dx: Float, dy: Float): Float {
        val safeDy = max(abs(dy), 1e-3f)
        val mag = sqrt(dx * dx + safeDy * safeDy)
        val cosVertical = (safeDy / mag).coerceIn(-1f, 1f)
        return (acos(cosVertical.toDouble()) * (180.0 / PI)).toFloat()
    }

    private fun isValidSide(
        hip: BodyPoint2D?,
        knee: BodyPoint2D?,
        ankle: BodyPoint2D?,
        minLikelihood: Float
    ): Boolean {
        if (hip == null || knee == null || ankle == null) return false
        return min(hip.likelihood, min(knee.likelihood, ankle.likelihood)) >= minLikelihood
    }
}
