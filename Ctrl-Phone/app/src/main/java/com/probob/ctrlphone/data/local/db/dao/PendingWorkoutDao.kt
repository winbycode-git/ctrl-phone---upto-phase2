package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.PendingWorkoutEntity
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingWorkoutDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PendingWorkoutEntity)

    @Query("SELECT * FROM pending_workouts WHERE sessionKey = :sessionKey LIMIT 1")
    suspend fun findBySessionKey(sessionKey: String): PendingWorkoutEntity?

    @Query(
        """
        SELECT * FROM pending_workouts
        WHERE status IN (:inProgress, :pendingSubmit) AND validReps > 0
        ORDER BY lastUpdatedAtEpochMs DESC
        LIMIT 1
        """
    )
    fun observeLatestRecoverable(
        inProgress: PendingWorkoutStatus = PendingWorkoutStatus.IN_PROGRESS,
        pendingSubmit: PendingWorkoutStatus = PendingWorkoutStatus.PENDING_SUBMIT,
    ): Flow<PendingWorkoutEntity?>

    @Query(
        """
        SELECT * FROM pending_workouts
        WHERE status IN (:inProgress, :pendingSubmit) AND validReps > 0
        ORDER BY lastUpdatedAtEpochMs DESC
        LIMIT 1
        """
    )
    suspend fun getLatestRecoverable(
        inProgress: PendingWorkoutStatus = PendingWorkoutStatus.IN_PROGRESS,
        pendingSubmit: PendingWorkoutStatus = PendingWorkoutStatus.PENDING_SUBMIT,
    ): PendingWorkoutEntity?

    @Query("UPDATE pending_workouts SET status = :status, lastUpdatedAtEpochMs = :updatedAtMs WHERE sessionKey = :sessionKey")
    suspend fun updateStatus(
        sessionKey: String,
        status: PendingWorkoutStatus,
        updatedAtMs: Long,
    )
}
