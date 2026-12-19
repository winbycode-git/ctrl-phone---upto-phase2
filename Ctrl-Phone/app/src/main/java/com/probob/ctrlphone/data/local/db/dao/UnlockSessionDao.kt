package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.domain.model.SessionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface UnlockSessionDao {

    @Query(
        "SELECT * FROM unlock_sessions WHERE status = :activeStatus ORDER BY expiresAtEpochMs ASC"
    )
    fun observeActiveSessions(activeStatus: SessionStatus): Flow<List<UnlockSessionEntity>>

    @Query(
        "SELECT * FROM unlock_sessions WHERE status = :activeStatus ORDER BY expiresAtEpochMs ASC"
    )
    suspend fun getActiveSessionsSync(activeStatus: SessionStatus): List<UnlockSessionEntity>

    @Query(
        """
        SELECT * FROM unlock_sessions
        WHERE packageName = :packageName
          AND status = :activeStatus
          AND expiresAtEpochMs > :nowMs
          AND startedAtEpochMs <= expiresAtEpochMs
        ORDER BY expiresAtEpochMs DESC
        LIMIT 1
        """
    )
    suspend fun getActiveSessionForPackage(
        packageName: String,
        nowMs: Long,
        activeStatus: SessionStatus
    ): UnlockSessionEntity?

    @Query("SELECT * FROM unlock_sessions WHERE sessionKey = :sessionKey LIMIT 1")
    suspend fun findBySessionKey(sessionKey: String): UnlockSessionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(session: UnlockSessionEntity): Long

    @Query(
        """
        UPDATE unlock_sessions
        SET status = :expiredStatus
        WHERE status = :activeStatus
          AND (expiresAtEpochMs <= :nowMs OR startedAtEpochMs >= expiresAtEpochMs OR startedAtEpochMs <= 0)
        """
    )
    suspend fun expireStaleSessions(
        nowMs: Long,
        activeStatus: SessionStatus,
        expiredStatus: SessionStatus
    ): Int

    @Query(
        "UPDATE unlock_sessions SET status = :revokedStatus WHERE status = :activeStatus"
    )
    suspend fun revokeAllActiveSessions(
        activeStatus: SessionStatus,
        revokedStatus: SessionStatus
    ): Int

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM unlock_sessions")
    fun observeTotalUnlockedMinutes(): Flow<Int>
}
