package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import com.probob.ctrlphone.domain.exercise.ExerciseType

/**
 * Tracks points earned per exercise type for each local calendar day.
 * Never deleted during daily reset, preserving full historical breakdowns.
 */
@Entity(
    tableName = "daily_exercise_progress",
    primaryKeys = ["dayKey", "exerciseType"]
)
data class DailyExerciseProgressEntity(
    val dayKey: String,
    val exerciseType: ExerciseType,
    val earnedPoints: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)
