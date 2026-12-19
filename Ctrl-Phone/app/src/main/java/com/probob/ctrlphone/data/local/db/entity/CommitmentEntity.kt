package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.model.CommitmentStatus

@Entity(tableName = "commitment_state")
data class CommitmentEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val startDateEpochMs: Long? = null,
    val targetDays: Int = EconomyConfig.COMMITMENT_TARGET_DAYS,
    val currentStreakDays: Int = 0,
    val completedDays: Int = 0,
    val lastActiveDayKey: String? = null,
    val status: CommitmentStatus = CommitmentStatus.NOT_STARTED,
    val endDateEpochMs: Long? = null,
    val startDayKey: String? = null,
    val endDayKey: String? = null,
    val zoneId: String = "",
    val cycleNumber: Int = 0,
    val missedDays: Int = 0,
    val renewalDecision: String? = null,
    val completedAtEpochMs: Long? = null,
    val exitedAtEpochMs: Long? = null,
    val lastMilestoneNotified: Int = 0,
    val lastCompletionNotifiedCycle: Int = 0,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
