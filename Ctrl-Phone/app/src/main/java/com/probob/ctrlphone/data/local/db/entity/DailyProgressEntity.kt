package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_progress")
data class DailyProgressEntity(
    @PrimaryKey
    val dayKey: String,
    val earnedPoints: Long = 0L,
    val earnedMinutes: Int = 0,
    val spentPoints: Long = 0L,
    val expiredPoints: Long = 0L,
    val unlockedSessionsCount: Int = 0,
    val updatedAtEpochMs: Long = 0L
)
