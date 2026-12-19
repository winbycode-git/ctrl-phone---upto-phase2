package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.exercise.ExerciseType

/**
 * Unified detection state emitted by any pose-based [ExerciseDetector].
 * Keeps UI, session management, and economy integration decoupled from exercise-specific math.
 */
data class ExerciseDetectionState(
    val exerciseType: ExerciseType,
    val phaseLabel: String,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val repCount: Int = 0,
    val pointsEarned: Long = 0L,
    val primaryAngleDeg: Float? = null,
    val movementProgress: Float = 0f,
    val isBodyAligned: Boolean = true,
    val guidanceMessage: String = "Position your body in the frame.",
    val repJustCompleted: Boolean = false,
    val skeleton: NormalizedPoseSkeleton? = null,
)

/**
 * Strategy contract for camera-verified exercise repetition detectors.
 * Squat, Push-up, and future Plank / Jumping Jack modules implement separate strategies
 * behind this common boundary.
 */
interface ExerciseDetector {
    val exerciseType: ExerciseType

    fun resetSession()

    /** Called when an active workout pauses so time-based detectors never bridge pause gaps. */
    fun onSessionPaused() {}

    fun processFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): ExerciseDetectionState
}

/**
 * Adapter exposing the Phase 2 [SquatRepStateMachine] through the unified [ExerciseDetector] contract
 * without altering the squat engine's internal logic or existing public API.
 */
class SquatExerciseDetector(
    private val stateMachine: SquatRepStateMachine = SquatRepStateMachine(),
) : ExerciseDetector {

    override val exerciseType: ExerciseType = ExerciseType.SQUAT

    override fun resetSession() {
        stateMachine.resetSession()
    }

    override fun processFrame(
        frame: PoseFrame,
        isCountingActive: Boolean,
    ): ExerciseDetectionState {
        return stateMachine.processFrame(frame, isCountingActive).toExerciseDetectionState()
    }
}

fun SquatDetectionSnapshot.toExerciseDetectionState(): ExerciseDetectionState {
    return ExerciseDetectionState(
        exerciseType = ExerciseType.SQUAT,
        phaseLabel = phase.label,
        trackingStatus = trackingStatus,
        repCount = repCount,
        pointsEarned = pointsEarned,
        primaryAngleDeg = kneeAngleDeg,
        movementProgress = depthProgress,
        isBodyAligned = true,
        guidanceMessage = guidanceMessage,
        repJustCompleted = repJustCompleted,
        skeleton = skeleton,
    )
}
