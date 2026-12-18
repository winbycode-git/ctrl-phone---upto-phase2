package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.exercise.ExerciseType

enum class PlankPhase(val label: String) {
    WAITING_FOR_POSITION("POSITIONING"),
    HOLDING_PLANK("HOLDING"),
    POSTURE_LOST("PAUSED · FORM"),
    LANDMARKS_LOST("PAUSED · FRAME"),
}

data class PlankDetectionSnapshot(
    val phase: PlankPhase = PlankPhase.WAITING_FOR_POSITION,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val validHoldSeconds: Int = 0,
    val pointsEarned: Long = 0L,
    val bodyAlignmentDeg: Float? = null,
    val kneeAlignmentDeg: Float? = null,
    val alignmentProgress: Float = 0f,
    val isPostureValid: Boolean = false,
    val guidanceMessage: String = "Position your body in the frame.",
    val secondJustEarned: Boolean = false,
    val skeleton: NormalizedPoseSkeleton? = null,
) {
    fun toExerciseDetectionState(): ExerciseDetectionState {
        return ExerciseDetectionState(
            exerciseType = ExerciseType.PLANK,
            phaseLabel = phase.label,
            trackingStatus = trackingStatus,
            repCount = validHoldSeconds,
            pointsEarned = pointsEarned,
            primaryAngleDeg = bodyAlignmentDeg,
            movementProgress = alignmentProgress,
            isBodyAligned = isPostureValid,
            guidanceMessage = guidanceMessage,
            repJustCompleted = secondJustEarned,
            skeleton = skeleton,
        )
    }
}
