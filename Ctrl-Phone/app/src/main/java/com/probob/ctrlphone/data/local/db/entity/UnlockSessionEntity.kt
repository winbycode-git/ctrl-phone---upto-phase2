package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.model.SessionStatus

@Entity(
    tableName = "unlock_sessions",
    indices = [
        Index(value = ["sessionKey"], unique = true),
        Index(value = ["packageName", "status"])
    ]
)
data class UnlockSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionKey: String,
    val packageName: String,
    val startedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val durationMinutes: Int,
    val pointsSpent: Long,
    val status: SessionStatus
)
