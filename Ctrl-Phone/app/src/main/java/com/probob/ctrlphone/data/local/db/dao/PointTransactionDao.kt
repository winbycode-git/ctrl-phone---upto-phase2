package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PointTransactionDao {

    @Query("SELECT * FROM point_transactions ORDER BY createdAtEpochMs DESC, id DESC LIMIT :limit")
    fun observeRecentTransactions(limit: Int): Flow<List<PointTransactionEntity>>

    @Query("SELECT * FROM point_transactions WHERE idempotencyKey = :key LIMIT 1")
    suspend fun findByIdempotencyKey(key: String): PointTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: PointTransactionEntity): Long
}
