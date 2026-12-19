package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.EconomySettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EconomySettingsDao {

    @Query("SELECT * FROM economy_settings WHERE id = 1")
    fun observeSettings(): Flow<EconomySettingsEntity?>

    @Query("SELECT * FROM economy_settings WHERE id = 1")
    suspend fun getSettings(): EconomySettingsEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: EconomySettingsEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EconomySettingsEntity)
}
