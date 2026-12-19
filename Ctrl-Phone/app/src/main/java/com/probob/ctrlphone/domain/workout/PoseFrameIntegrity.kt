package com.probob.ctrlphone.domain.workout

enum class FrameValidationStatus {
    VALID,
    DUPLICATE_FRAME_ID,
    NON_MONOTONIC_TIMESTAMP,
    INVALID_DIMENSIONS,
    INVALID_COORDINATES,
}

/**
 * Pure Kotlin gate protecting every exercise detector against repeated camera frames,
 * out-of-order timestamps, and corrupted/NaN pose landmark coordinates.
 */
class PoseFrameIntegrityGate {
    private var lastFrameId: Long = 0L
    private var lastTimestampMs: Long = Long.MIN_VALUE
    private var hasSeenFrame: Boolean = false

    fun reset() {
        lastFrameId = 0L
        lastTimestampMs = Long.MIN_VALUE
        hasSeenFrame = false
    }

    fun validate(frame: PoseFrame): FrameValidationStatus {
        if (frame.imageWidth <= 0 || frame.imageHeight <= 0) {
            return FrameValidationStatus.INVALID_DIMENSIONS
        }

        if (!areLandmarksFinite(frame)) {
            return FrameValidationStatus.INVALID_COORDINATES
        }

        if (frame.frameId > 0L && hasSeenFrame && frame.frameId <= lastFrameId) {
            return FrameValidationStatus.DUPLICATE_FRAME_ID
        }

        if (hasSeenFrame && frame.timestampMs <= lastTimestampMs) {
            // Allow equal timestamp only when an explicit strictly newer frameId was assigned?
            // No: identical monotonic timestamp represents a duplicate/stale frame burst.
            return FrameValidationStatus.NON_MONOTONIC_TIMESTAMP
        }

        hasSeenFrame = true
        if (frame.frameId > 0L) {
            lastFrameId = frame.frameId
        }
        lastTimestampMs = frame.timestampMs
        return FrameValidationStatus.VALID
    }

    private fun areLandmarksFinite(frame: PoseFrame): Boolean {
        return isPointValid(frame.leftShoulder) &&
            isPointValid(frame.rightShoulder) &&
            isPointValid(frame.leftElbow) &&
            isPointValid(frame.rightElbow) &&
            isPointValid(frame.leftWrist) &&
            isPointValid(frame.rightWrist) &&
            isPointValid(frame.leftHip) &&
            isPointValid(frame.rightHip) &&
            isPointValid(frame.leftKnee) &&
            isPointValid(frame.rightKnee) &&
            isPointValid(frame.leftAnkle) &&
            isPointValid(frame.rightAnkle)
    }

    private fun isPointValid(point: BodyPoint2D?): Boolean {
        if (point == null) return true
        return point.x.isFinite() &&
            point.y.isFinite() &&
            point.z.isFinite() &&
            point.likelihood.isFinite()
    }
}
