package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.model.TransactionType

@Entity(
    tableName = "point_transactions",
    indices = [
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["createdAtEpochMs"])
    ]
)
data class PointTransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val idempotencyKey: String,
    val type: TransactionType,
    val pointsDelta: Long,
    val minutesDelta: Int,
    val targetPackageName: String? = null,
    val description: String,
    val createdAtEpochMs: Long
)
