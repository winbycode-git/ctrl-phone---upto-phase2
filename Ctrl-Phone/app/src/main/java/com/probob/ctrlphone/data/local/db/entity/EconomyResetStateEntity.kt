package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Singleton row (id = 1) persisting the latest daily reset boundary and timezone.
 * Survives app restarts, midnight crossings, and timezone shifts cleanly.
 */
@Entity(tableName = "economy_reset_state")
data class EconomyResetStateEntity(
    @PrimaryKey
    val id: Int = 1,
    val lastResetDayKey: String,
    val lastResetZoneId: String,
    val lastReconciledEpochMs: Long
)
