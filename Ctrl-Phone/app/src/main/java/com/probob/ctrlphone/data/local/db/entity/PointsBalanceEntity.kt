package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.economy.EconomyConfig

@Entity(tableName = "points_balance")
data class PointsBalanceEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val availablePoints: Long = EconomyConfig.INITIAL_POINTS,
    val availableScreenTimeMinutes: Int = EconomyConfig.INITIAL_SCREEN_TIME_MINUTES,
    val totalEarnedScreenTimeMinutes: Int = 0,
    val updatedAtEpochMs: Long = 0L
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
