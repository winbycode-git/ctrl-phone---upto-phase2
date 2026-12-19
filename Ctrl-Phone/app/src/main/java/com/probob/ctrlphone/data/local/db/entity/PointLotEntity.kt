package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.model.PointLotStatus

/**
 * Tracks individual point grants (lots) with immutable creation and expiration timestamps.
 * Spent in FIFO order (earliest expiresAtEpochMs first) and expired atomically inside DB transactions.
 */
@Entity(
    tableName = "point_lots",
    indices = [
        Index(value = ["sourceKey"], unique = true),
        Index(value = ["status", "expiresAtEpochMs"])
    ]
)
data class PointLotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sourceKey: String,
    val exerciseType: ExerciseType? = null,
    val originalPoints: Long,
    val remainingPoints: Long,
    val expiredPoints: Long = 0L,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val status: PointLotStatus = PointLotStatus.ACTIVE
)
