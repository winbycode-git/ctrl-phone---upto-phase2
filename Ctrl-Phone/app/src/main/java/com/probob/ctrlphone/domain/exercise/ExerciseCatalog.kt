package com.probob.ctrlphone.domain.exercise

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator

enum class ExerciseDifficulty(val label: String) {
    BEGINNER("BEGINNER"),
    INTERMEDIATE("INTERMEDIATE"),
    ADVANCED("ADVANCED"),
}

/**
 * Central metadata & economy-linked configuration for every supported or planned exercise.
 */
data class ExerciseDefinition(
    val type: ExerciseType,
    val title: String,
    val difficulty: ExerciseDifficulty,
    val pointsPerUnit: Long,
    val defaultTargetUnits: Int,
    val shortInstructions: String,
    val cameraPlacementHint: String,
    val isAvailable: Boolean,
)

object ExerciseCatalog {

    val squats = ExerciseDefinition(
        type = ExerciseType.SQUAT,
        title = "Squats",
        difficulty = ExerciseDifficulty.BEGINNER,
        pointsPerUnit = PointEconomyCalculator.pointsPerRep(ExerciseType.SQUAT),
        defaultTargetUnits = EconomyConfig.SQUAT_SESSION_TARGET_REPS,
        shortInstructions = "Prop phone upright 1.5–2m away. Drop hips below parallel and stand straight.",
        cameraPlacementHint = "Front or side body view · Shoulders to ankles visible",
        isAvailable = true,
    )

    val pushUps = ExerciseDefinition(
        type = ExerciseType.PUSH_UP,
        title = "Push-ups",
        difficulty = ExerciseDifficulty.INTERMEDIATE,
        pointsPerUnit = PointEconomyCalculator.pointsPerRep(ExerciseType.PUSH_UP),
        defaultTargetUnits = EconomyConfig.PUSH_UP_SESSION_TARGET_REPS,
        shortInstructions = "Place phone sideways on floor. Keep body aligned, bend elbows to 90°, press back up.",
        cameraPlacementHint = "Side profile view · Shoulders, elbows, hips, and ankles visible",
        isAvailable = true,
    )

    val plank = ExerciseDefinition(
        type = ExerciseType.PLANK,
        title = "Plank Hold",
        difficulty = ExerciseDifficulty.INTERMEDIATE,
        pointsPerUnit = PointEconomyCalculator.pointsPerRep(ExerciseType.PLANK),
        defaultTargetUnits = EconomyConfig.PLANK_SESSION_TARGET_SECONDS,
        shortInstructions = "Place phone sideways on floor. Hold a straight shoulder-to-ankle line to keep timer active.",
        cameraPlacementHint = "Side profile view · Shoulders, hips, knees, and ankles visible",
        isAvailable = true,
    )

    val jumpingJacks = ExerciseDefinition(
        type = ExerciseType.JUMPING_JACK,
        title = "Jumping Jacks",
        difficulty = ExerciseDifficulty.BEGINNER,
        pointsPerUnit = PointEconomyCalculator.pointsPerRep(ExerciseType.JUMPING_JACK),
        defaultTargetUnits = EconomyConfig.JUMPING_JACK_SESSION_TARGET_REPS,
        shortInstructions = "Stand upright facing camera. Jump feet wide with arms overhead, then close cleanly.",
        cameraPlacementHint = "Full-body front view · Wrists, shoulders, hips, and ankles visible",
        isAvailable = true,
    )

    fun allExercises(): List<ExerciseDefinition> = listOf(squats, pushUps, plank, jumpingJacks)

    fun availableExercises(): List<ExerciseDefinition> = allExercises().filter { it.isAvailable }

    fun upcomingExercises(): List<ExerciseDefinition> = allExercises().filterNot { it.isAvailable }

    fun definitionFor(type: ExerciseType): ExerciseDefinition = when (type) {
        ExerciseType.SQUAT -> squats
        ExerciseType.PUSH_UP -> pushUps
        ExerciseType.PLANK -> plank
        ExerciseType.JUMPING_JACK -> jumpingJacks
    }
}
