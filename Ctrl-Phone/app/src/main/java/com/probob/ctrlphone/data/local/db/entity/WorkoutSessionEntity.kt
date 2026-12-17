package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.exercise.ExerciseType

@Entity(
    tableName = "workout_sessions",
    indices = [
        Index(value = ["sessionKey"], unique = true),
        Index(value = ["completedAtEpochMs"])
    ]
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionKey: String,
    val exerciseType: ExerciseType,
    val validReps: Int,
    val pointsEarned: Long,
    val durationSeconds: Int,
    val startedAtEpochMs: Long,
    val completedAtEpochMs: Long
)
