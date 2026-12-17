package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PointsBalanceDao {

    @Query("SELECT * FROM points_balance WHERE id = 1")
    fun observeBalance(): Flow<PointsBalanceEntity?>

    @Query("SELECT * FROM points_balance WHERE id = 1")
    suspend fun getBalance(): PointsBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: PointsBalanceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PointsBalanceEntity)
}
