package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus

/**
 * Checkpoints active workout progress so interrupted or killed sessions with verified
 * reps/seconds can be safely recovered after app restart without silent data loss.
 */
@Entity(
    tableName = "pending_workouts",
    indices = [
        Index(value = ["status", "lastUpdatedAtEpochMs"])
    ]
)
data class PendingWorkoutEntity(
    @PrimaryKey
    val sessionKey: String,
    val exerciseType: ExerciseType,
    val validReps: Int,
    val durationSeconds: Int,
    val startedAtEpochMs: Long,
    val lastUpdatedAtEpochMs: Long,
    val monotonicActiveDurationMs: Long,
    val status: PendingWorkoutStatus = PendingWorkoutStatus.IN_PROGRESS,
)
