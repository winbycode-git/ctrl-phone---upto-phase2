package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.EconomyResetStateEntity

@Dao
interface EconomyResetStateDao {

    @Query("SELECT * FROM economy_reset_state WHERE id = 1")
    suspend fun getState(): EconomyResetStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EconomyResetStateEntity)
}
