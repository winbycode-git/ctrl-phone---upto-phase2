package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Immutable archive record of each finished, declined, renewed, or exited 30-day commitment cycle.
 */
@Entity(
    tableName = "commitment_history",
    indices = [
        Index(value = ["endedAtEpochMs"])
    ]
)
data class CommitmentHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val cycleNumber: Int,
    val startDayKey: String,
    val endDayKey: String,
    val targetDays: Int,
    val completedDays: Int,
    val missedDays: Int,
    val outcome: String,
    val endedAtEpochMs: Long,
)
