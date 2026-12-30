package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** Read-only offline cache for Officer Dashboard KPIs, charts, performance, and attention list. */
@Entity(tableName = "dashboard_snapshots")
data class DashboardSnapshotEntity(
    @PrimaryKey val cacheKey: String, // "${userId}_${periodKey}"
    val userId: String,
    val periodKey: String,
    val snapshotJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Read-only offline cache of department workers shown on Officer Worker List. */
@Entity(tableName = "dashboard_workers")
data class CachedWorkerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String?,
    val departmentId: String,
    val departmentName: String,
    val isAvailable: Boolean,
    val activeTaskCount: Int,
    val completedCount: Int,
    val overdueCount: Int,
    val avgCompletionHours: Double,
    val lastLocationUpdated: String?,
    val lastLat: Double?,
    val lastLng: Double?,
    val cachedForUserId: String,
)

@Dao
interface DashboardCacheDao {
    @Query("SELECT * FROM dashboard_snapshots WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getSnapshot(cacheKey: String): DashboardSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(entity: DashboardSnapshotEntity)

    @Query("SELECT * FROM dashboard_workers WHERE cachedForUserId = :userId ORDER BY isAvailable DESC, activeTaskCount ASC, name ASC")
    suspend fun getWorkersForUser(userId: String): List<CachedWorkerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkers(items: List<CachedWorkerEntity>)

    @Query("DELETE FROM dashboard_snapshots")
    suspend fun clearSnapshots()

    @Query("DELETE FROM dashboard_workers")
    suspend fun clearWorkers()
}
