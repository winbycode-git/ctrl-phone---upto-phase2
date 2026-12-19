package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.CommitmentHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CommitmentHistoryDao {

    @Query("SELECT * FROM commitment_history ORDER BY endedAtEpochMs DESC, id DESC LIMIT :limit")
    fun observeHistory(limit: Int = 20): Flow<List<CommitmentHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CommitmentHistoryEntity): Long
}
