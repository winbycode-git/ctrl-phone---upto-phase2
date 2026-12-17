package com.probob.ctrlphone.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SelectedAppDao {

    @Query("SELECT * FROM selected_apps WHERE isEnabled = 1 ORDER BY appName COLLATE NOCASE ASC")
    fun observeEnabledApps(): Flow<List<SelectedAppEntity>>

    @Query("SELECT packageName FROM selected_apps WHERE isEnabled = 1")
    suspend fun getEnabledPackageNames(): List<String>

    @Query("SELECT * FROM selected_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): SelectedAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(apps: List<SelectedAppEntity>)

    @Query("DELETE FROM selected_apps")
    suspend fun clearAll()

    @Query("DELETE FROM selected_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Transaction
    suspend fun replaceAll(apps: List<SelectedAppEntity>) {
        clearAll()
        if (apps.isNotEmpty()) {
            insertAll(apps)
        }
    }
}
