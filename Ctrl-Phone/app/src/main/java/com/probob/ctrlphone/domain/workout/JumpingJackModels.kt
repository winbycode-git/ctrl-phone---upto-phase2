package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.exercise.ExerciseType

enum class JumpingJackPhase(val label: String) {
    WAITING_FOR_POSITION("POSITIONING"),
    CLOSED_READY("READY"),
    OPENING("OPENING"),
    OPEN_PEAK("OPEN PEAK"),
    CLOSING("CLOSING"),
    VALID_REP_COMPLETED("REP +1"),
}

data class JumpingJackDetectionSnapshot(
    val phase: JumpingJackPhase = JumpingJackPhase.WAITING_FOR_POSITION,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val repCount: Int = 0,
    val pointsEarned: Long = 0L,
    val wristRaiseRatio: Float? = null,
    val ankleSpreadRatio: Float? = null,
    val extensionProgress: Float = 0f,
    val isUprightStance: Boolean = false,
    val guidanceMessage: String = "Position your body in the frame.",
    val repJustCompleted: Boolean = false,
    val skeleton: NormalizedPoseSkeleton? = null,
) {
    fun toExerciseDetectionState(): ExerciseDetectionState {
        return ExerciseDetectionState(
            exerciseType = ExerciseType.JUMPING_JACK,
            phaseLabel = phase.label,
            trackingStatus = trackingStatus,
            repCount = repCount,
            pointsEarned = pointsEarned,
            primaryAngleDeg = ankleSpreadRatio,
            movementProgress = extensionProgress,
            isBodyAligned = isUprightStance,
            guidanceMessage = guidanceMessage,
            repJustCompleted = repJustCompleted,
            skeleton = skeleton,
        )
    }
}
