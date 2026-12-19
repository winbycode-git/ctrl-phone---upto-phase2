package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.probob.ctrlphone.data.local.db.entity.PointLotEntity
import com.probob.ctrlphone.domain.model.PointLotStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface PointLotDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(lot: PointLotEntity): Long

    @Query("SELECT * FROM point_lots WHERE sourceKey = :sourceKey LIMIT 1")
    suspend fun findBySourceKey(sourceKey: String): PointLotEntity?

    /**
     * Returns all spendable lots in strict FIFO expiration order (earliest expiring first).
     */
    @Query(
        """
        SELECT * FROM point_lots
        WHERE status = :activeStatus AND remainingPoints > 0 AND expiresAtEpochMs > :nowMs
        ORDER BY expiresAtEpochMs ASC, createdAtEpochMs ASC, id ASC
        """
    )
    suspend fun getSpendableLotsFifo(
        nowMs: Long,
        activeStatus: PointLotStatus = PointLotStatus.ACTIVE
    ): List<PointLotEntity>

    /**
     * Returns all active lots whose expiration timestamp has elapsed.
     */
    @Query(
        """
        SELECT * FROM point_lots
        WHERE status = :activeStatus AND remainingPoints > 0 AND expiresAtEpochMs <= :nowMs
        ORDER BY expiresAtEpochMs ASC, id ASC
        """
    )
    suspend fun getOverdueLots(
        nowMs: Long,
        activeStatus: PointLotStatus = PointLotStatus.ACTIVE
    ): List<PointLotEntity>

    @Query(
        """
        SELECT COALESCE(SUM(remainingPoints), 0) FROM point_lots
        WHERE status = :activeStatus AND remainingPoints > 0 AND expiresAtEpochMs > :nowMs
        """
    )
    suspend fun sumActiveNonExpiredPoints(
        nowMs: Long,
        activeStatus: PointLotStatus = PointLotStatus.ACTIVE
    ): Long

    @Query(
        """
        SELECT * FROM point_lots
        WHERE status = :activeStatus AND remainingPoints > 0
        ORDER BY expiresAtEpochMs ASC, createdAtEpochMs ASC, id ASC
        """
    )
    fun observeActiveLots(
        activeStatus: PointLotStatus = PointLotStatus.ACTIVE
    ): Flow<List<PointLotEntity>>

    @Query("SELECT * FROM point_lots ORDER BY createdAtEpochMs DESC, id DESC LIMIT :limit")
    fun observeRecentLots(limit: Int): Flow<List<PointLotEntity>>

    @Update
    suspend fun update(lot: PointLotEntity)

    @Update
    suspend fun updateAll(lots: List<PointLotEntity>)
}
