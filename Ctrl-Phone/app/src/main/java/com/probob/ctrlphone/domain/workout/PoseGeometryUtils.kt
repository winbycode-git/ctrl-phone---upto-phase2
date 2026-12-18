package com.probob.ctrlphone.domain.workout

import kotlin.math.min

internal data class FramingMetrics(
    val horizontalRatio: Float?,
    val verticalRatio: Float?,
    val isBodyClipped: Boolean,
    val skeleton: NormalizedPoseSkeleton?,
)

internal object PoseGeometryUtils {

    fun isValidTriplet(
        a: BodyPoint2D?,
        b: BodyPoint2D?,
        c: BodyPoint2D?,
        minLikelihood: Float,
    ): Boolean {
        if (a == null || b == null || c == null) return false
        return min(a.likelihood, min(b.likelihood, c.likelihood)) >= minLikelihood
    }

    fun visiblePair(
        left: BodyPoint2D?,
        right: BodyPoint2D?,
        minLikelihood: Float,
    ): List<BodyPoint2D> = listOfNotNull(
        left?.takeIf { it.likelihood >= minLikelihood },
        right?.takeIf { it.likelihood >= minLikelihood },
    )

    fun averagePoint(points: List<BodyPoint2D>, minLikelihood: Float): BodyPoint2D? {
        if (points.isEmpty()) return null
        val x = points.asSequence().map { it.x }.average().toFloat()
        val y = points.asSequence().map { it.y }.average().toFloat()
        return BodyPoint2D(x = x, y = y, likelihood = minLikelihood)
    }

    fun averageNonNull(a: Float?, b: Float?): Float? = when {
        a != null && b != null -> (a + b) / 2f
        a != null -> a
        else -> b
    }

    fun evaluateFramingAndSkeleton(
        frame: PoseFrame,
        minLikelihood: Float,
    ): FramingMetrics {
        if (frame.imageWidth <= 0 || frame.imageHeight <= 0) {
            return FramingMetrics(null, null, false, null)
        }

        val allVisible = listOfNotNull(
            frame.leftShoulder?.takeIf { it.likelihood >= minLikelihood },
            frame.rightShoulder?.takeIf { it.likelihood >= minLikelihood },
            frame.leftElbow?.takeIf { it.likelihood >= minLikelihood },
            frame.rightElbow?.takeIf { it.likelihood >= minLikelihood },
            frame.leftWrist?.takeIf { it.likelihood >= minLikelihood },
            frame.rightWrist?.takeIf { it.likelihood >= minLikelihood },
            frame.leftHip?.takeIf { it.likelihood >= minLikelihood },
            frame.rightHip?.takeIf { it.likelihood >= minLikelihood },
            frame.leftKnee?.takeIf { it.likelihood >= minLikelihood },
            frame.rightKnee?.takeIf { it.likelihood >= minLikelihood },
            frame.leftAnkle?.takeIf { it.likelihood >= minLikelihood },
            frame.rightAnkle?.takeIf { it.likelihood >= minLikelihood },
        )

        if (allVisible.isEmpty()) {
            return FramingMetrics(null, null, false, null)
        }

        val imgW = frame.imageWidth.toFloat()
        val imgH = frame.imageHeight.toFloat()
        val minX = allVisible.minOf { it.x }
        val maxX = allVisible.maxOf { it.x }
        val minY = allVisible.minOf { it.y }
        val maxY = allVisible.maxOf { it.y }

        val horizontalRatio = ((maxX - minX) / imgW).coerceAtLeast(0f)
        val verticalRatio = ((maxY - minY) / imgH).coerceAtLeast(0f)
        val isClipped = minX < imgW * 0.008f ||
            maxX > imgW * 0.992f ||
            minY < imgH * 0.008f ||
            maxY > imgH * 0.992f

        fun norm(pt: BodyPoint2D?): NormalizedPoint? {
            val p = pt?.takeIf { it.likelihood >= minLikelihood } ?: return null
            return NormalizedPoint(
                x = (p.x / imgW).coerceIn(0f, 1f),
                y = (p.y / imgH).coerceIn(0f, 1f),
            )
        }

        val skeleton = NormalizedPoseSkeleton(
            leftShoulder = norm(frame.leftShoulder),
            rightShoulder = norm(frame.rightShoulder),
            leftElbow = norm(frame.leftElbow),
            rightElbow = norm(frame.rightElbow),
            leftWrist = norm(frame.leftWrist),
            rightWrist = norm(frame.rightWrist),
            leftHip = norm(frame.leftHip),
            rightHip = norm(frame.rightHip),
            leftKnee = norm(frame.leftKnee),
            rightKnee = norm(frame.rightKnee),
            leftAnkle = norm(frame.leftAnkle),
            rightAnkle = norm(frame.rightAnkle),
        )

        return FramingMetrics(
            horizontalRatio = horizontalRatio,
            verticalRatio = verticalRatio,
            isBodyClipped = isClipped,
            skeleton = skeleton,
        )
    }

    fun evaluateBodyFramingStatus(
        metrics: FramingMetrics,
        minSpanRatio: Float,
        maxWidthRatio: Float,
        maxHeightRatio: Float,
    ): PoseTrackingStatus {
        val hRatio = metrics.horizontalRatio
        val vRatio = metrics.verticalRatio
        val maxSpan = listOfNotNull(hRatio, vRatio).maxOrNull()
        val tooClose = metrics.isBodyClipped ||
            (hRatio != null && hRatio > maxWidthRatio) ||
            (vRatio != null && vRatio > maxHeightRatio)
        return when {
            tooClose -> PoseTrackingStatus.FRAMING_TOO_CLOSE
            maxSpan != null && maxSpan < minSpanRatio -> PoseTrackingStatus.FRAMING_TOO_FAR
            else -> PoseTrackingStatus.TRACKING_READY
        }
    }
}
