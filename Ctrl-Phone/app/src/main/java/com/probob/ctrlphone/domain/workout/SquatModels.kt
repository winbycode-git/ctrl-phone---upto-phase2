package com.probob.ctrlphone.domain.workout

data class BodyPoint2D(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val likelihood: Float
)

data class PoseFrame(
    val timestampMs: Long,
    val imageWidth: Int,
    val imageHeight: Int,
    val leftShoulder: BodyPoint2D? = null,
    val rightShoulder: BodyPoint2D? = null,
    val leftElbow: BodyPoint2D? = null,
    val rightElbow: BodyPoint2D? = null,
    val leftWrist: BodyPoint2D? = null,
    val rightWrist: BodyPoint2D? = null,
    val leftHip: BodyPoint2D? = null,
    val rightHip: BodyPoint2D? = null,
    val leftKnee: BodyPoint2D? = null,
    val rightKnee: BodyPoint2D? = null,
    val leftAnkle: BodyPoint2D? = null,
    val rightAnkle: BodyPoint2D? = null,
    /** Optional unique sequence or hardware ID used to prevent duplicate frame processing. */
    val frameId: Long = 0L,
)

enum class SquatPhase(val label: String) {
    STANDING("STANDING"),
    DESCENDING("DESCENDING"),
    BOTTOM_POSITION("BOTTOM"),
    ASCENDING("ASCENDING"),
    VALID_REP_COMPLETED("REP +1")
}

enum class PoseTrackingStatus(val label: String) {
    NO_PERSON("NO PERSON"),
    PARTIAL_BODY("STEP BACK"),
    FRAMING_TOO_CLOSE("TOO CLOSE"),
    FRAMING_TOO_FAR("TOO FAR"),
    CALIBRATING_STAND("STAND STRAIGHT"),
    TRACKING_READY("LOCKED ON")
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class NormalizedPoseSkeleton(
    val leftShoulder: NormalizedPoint? = null,
    val rightShoulder: NormalizedPoint? = null,
    val leftElbow: NormalizedPoint? = null,
    val rightElbow: NormalizedPoint? = null,
    val leftWrist: NormalizedPoint? = null,
    val rightWrist: NormalizedPoint? = null,
    val leftHip: NormalizedPoint? = null,
    val rightHip: NormalizedPoint? = null,
    val leftKnee: NormalizedPoint? = null,
    val rightKnee: NormalizedPoint? = null,
    val leftAnkle: NormalizedPoint? = null,
    val rightAnkle: NormalizedPoint? = null,
)

data class SquatDetectionSnapshot(
    val phase: SquatPhase = SquatPhase.STANDING,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val repCount: Int = 0,
    val pointsEarned: Long = 0L,
    val kneeAngleDeg: Float? = null,
    val depthProgress: Float = 0f,
    val guidanceMessage: String = "Position yourself in the frame.",
    val repJustCompleted: Boolean = false,
    val skeleton: NormalizedPoseSkeleton? = null
)
