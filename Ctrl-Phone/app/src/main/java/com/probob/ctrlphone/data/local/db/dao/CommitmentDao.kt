package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CommitmentDao {

    @Query("SELECT * FROM commitment_state WHERE id = 1")
    fun observeCommitment(): Flow<CommitmentEntity?>

    @Query("SELECT * FROM commitment_state WHERE id = 1")
    suspend fun getCommitment(): CommitmentEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: CommitmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CommitmentEntity)
}
