package com.probob.ctrlphone.domain.exercise

/**
 * Movement types supported by REPLOCK camera-verification phases.
 */
enum class ExerciseType(
    val displayName: String,
    val unitLabel: String,
    val phaseLabel: String,
) {
    SQUAT(displayName = "Squats", unitLabel = "reps", phaseLabel = "Live"),
    PUSH_UP(displayName = "Push-ups", unitLabel = "reps", phaseLabel = "Live"),
    PLANK(displayName = "Plank Hold", unitLabel = "seconds", phaseLabel = "Live"),
    JUMPING_JACK(displayName = "Jumping Jacks", unitLabel = "reps", phaseLabel = "Live"),
}
