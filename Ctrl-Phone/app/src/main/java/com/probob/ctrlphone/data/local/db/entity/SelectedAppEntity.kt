package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "selected_apps")
data class SelectedAppEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val addedAtEpochMs: Long,
    val isEnabled: Boolean = true
)
