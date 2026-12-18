package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.exercise.ExerciseType

enum class PushUpPhase(val label: String) {
    WAITING_FOR_POSITION("WAITING"),
    READY_POSITION("READY"),
    DESCENDING("DESCENDING"),
    BOTTOM_POSITION("BOTTOM"),
    ASCENDING("ASCENDING"),
    VALID_REP_COMPLETED("REP +1"),
}

data class PushUpDetectionSnapshot(
    val phase: PushUpPhase = PushUpPhase.WAITING_FOR_POSITION,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val repCount: Int = 0,
    val pointsEarned: Long = 0L,
    val elbowAngleDeg: Float? = null,
    val bodyAlignmentDeg: Float? = null,
    val isBodyAligned: Boolean = false,
    val depthProgress: Float = 0f,
    val guidanceMessage: String = "Position your body in the frame.",
    val repJustCompleted: Boolean = false,
    val skeleton: NormalizedPoseSkeleton? = null,
) {
    fun toExerciseDetectionState(): ExerciseDetectionState {
        return ExerciseDetectionState(
            exerciseType = ExerciseType.PUSH_UP,
            phaseLabel = phase.label,
            trackingStatus = trackingStatus,
            repCount = repCount,
            pointsEarned = pointsEarned,
            primaryAngleDeg = elbowAngleDeg,
            movementProgress = depthProgress,
            isBodyAligned = isBodyAligned,
            guidanceMessage = guidanceMessage,
            repJustCompleted = repJustCompleted,
            skeleton = skeleton,
        )
    }
}
