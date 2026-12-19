package com.probob.ctrlphone.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomySettings

/**
 * Singleton row (id = 1) holding user-configurable Phase 5 economy rules.
 * Stored in Room so cap, exchange rate, and expiry reads inside `withTransaction` are atomic.
 */
@Entity(tableName = "economy_settings")
data class EconomySettingsEntity(
    @PrimaryKey
    val id: Int = 1,
    val dailyPointCap: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val squatDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val pushUpDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val plankDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val jumpingJackDailyCap: Long = EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
    val pointsPerMinute: Long = EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
    val pointExpiryDays: Int = EconomyConfig.DEFAULT_POINT_EXPIRY_DAYS,
    val updatedAtEpochMs: Long = 0L
) {
    fun toDomain(): EconomySettings = EconomySettings(
        dailyPointCap = dailyPointCap,
        squatDailyCap = squatDailyCap,
        pushUpDailyCap = pushUpDailyCap,
        plankDailyCap = plankDailyCap,
        jumpingJackDailyCap = jumpingJackDailyCap,
        pointsPerMinute = pointsPerMinute,
        pointExpiryDays = pointExpiryDays,
        updatedAtEpochMs = updatedAtEpochMs
    )

    companion object {
        fun fromDomain(settings: EconomySettings, updatedAtEpochMs: Long): EconomySettingsEntity =
            EconomySettingsEntity(
                id = 1,
                dailyPointCap = settings.dailyPointCap,
                squatDailyCap = settings.squatDailyCap,
                pushUpDailyCap = settings.pushUpDailyCap,
                plankDailyCap = settings.plankDailyCap,
                jumpingJackDailyCap = settings.jumpingJackDailyCap,
                pointsPerMinute = settings.pointsPerMinute,
                pointExpiryDays = settings.pointExpiryDays,
                updatedAtEpochMs = updatedAtEpochMs
            )
    }
}
