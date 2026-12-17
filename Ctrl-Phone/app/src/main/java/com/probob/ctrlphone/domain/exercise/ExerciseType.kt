package com.probob.ctrlphone.domain.exercise

/**
 * Planned movement types supported by future camera-verification phases.
 * Phase 1 defines the domain contract only (no camera or rep-counting logic).
 */
enum class ExerciseType(
    val displayName: String,
    val unitLabel: String,
    val phaseLabel: String
) {
    SQUAT(displayName = "Squats", unitLabel = "reps", phaseLabel = "Live"),
    PUSH_UP(displayName = "Push-ups", unitLabel = "reps", phaseLabel = "Future"),
    PLANK(displayName = "Plank Hold", unitLabel = "seconds", phaseLabel = "Future"),
    JUMPING_JACK(displayName = "Jumping Jacks", unitLabel = "reps", phaseLabel = "Future")
}
