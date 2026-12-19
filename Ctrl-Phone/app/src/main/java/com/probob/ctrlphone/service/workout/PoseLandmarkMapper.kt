package com.probob.ctrlphone.service.workout

import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import com.probob.ctrlphone.domain.workout.BodyPoint2D
import com.probob.ctrlphone.domain.workout.PoseFrame

object PoseLandmarkMapper {

    fun toPoseFrame(
        pose: Pose,
        rawWidth: Int,
        rawHeight: Int,
        rotationDegrees: Int,
        timestampMs: Long,
        frameId: Long = 0L
    ): PoseFrame {
        val isRotated = rotationDegrees == 90 || rotationDegrees == 270
        val uprightWidth = if (isRotated) rawHeight else rawWidth
        val uprightHeight = if (isRotated) rawWidth else rawHeight

        fun mapLandmark(type: Int): BodyPoint2D? {
            val landmark = pose.getPoseLandmark(type) ?: return null
            return BodyPoint2D(
                x = landmark.position.x,
                y = landmark.position.y,
                z = landmark.position3D.z,
                likelihood = landmark.inFrameLikelihood
            )
        }

        return PoseFrame(
            timestampMs = timestampMs,
            imageWidth = uprightWidth,
            imageHeight = uprightHeight,
            leftShoulder = mapLandmark(PoseLandmark.LEFT_SHOULDER),
            rightShoulder = mapLandmark(PoseLandmark.RIGHT_SHOULDER),
            leftElbow = mapLandmark(PoseLandmark.LEFT_ELBOW),
            rightElbow = mapLandmark(PoseLandmark.RIGHT_ELBOW),
            leftWrist = mapLandmark(PoseLandmark.LEFT_WRIST),
            rightWrist = mapLandmark(PoseLandmark.RIGHT_WRIST),
            leftHip = mapLandmark(PoseLandmark.LEFT_HIP),
            rightHip = mapLandmark(PoseLandmark.RIGHT_HIP),
            leftKnee = mapLandmark(PoseLandmark.LEFT_KNEE),
            rightKnee = mapLandmark(PoseLandmark.RIGHT_KNEE),
            leftAnkle = mapLandmark(PoseLandmark.LEFT_ANKLE),
            rightAnkle = mapLandmark(PoseLandmark.RIGHT_ANKLE),
            frameId = frameId,
        )
    }
}
