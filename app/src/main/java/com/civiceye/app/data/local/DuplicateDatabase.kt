package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** Cached officer duplicate review queue (read-only offline mode). */
@Entity(tableName = "duplicate_queue_cache")
data class DuplicateQueueCacheEntity(
    @PrimaryKey val filterKey: String,
    val payloadJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Cached per-complaint duplicate info (group or citizen link summary). */
@Entity(tableName = "duplicate_detail_cache")
data class DuplicateDetailCacheEntity(
    @PrimaryKey val complaintId: String,
    val payloadJson: String,
    val viewerRole: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Cached supported complaint IDs for the active citizen so "Supported" tags stay visible offline. */
@Entity(tableName = "supported_complaints_cache")
data class SupportedComplaintEntity(
    @PrimaryKey val compositeKey: String, // "$citizenId|$mainComplaintId"
    val citizenId: String,
    val mainComplaintId: String,
    val createdAt: String,
)

@Dao
interface DuplicateCacheDao {
    @Query("SELECT * FROM duplicate_queue_cache WHERE filterKey = :filterKey LIMIT 1")
    suspend fun getQueue(filterKey: String): DuplicateQueueCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueue(entity: DuplicateQueueCacheEntity)

    @Query("SELECT * FROM duplicate_detail_cache WHERE complaintId = :complaintId AND viewerRole = :viewerRole LIMIT 1")
    suspend fun getDetail(complaintId: String, viewerRole: String): DuplicateDetailCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDetail(entity: DuplicateDetailCacheEntity)

    @Query("SELECT mainComplaintId FROM supported_complaints_cache WHERE citizenId = :citizenId")
    suspend fun getSupportedIds(citizenId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupported(entity: SupportedComplaintEntity)

    @Query("DELETE FROM duplicate_queue_cache")
    suspend fun clearQueues()

    @Query("DELETE FROM duplicate_detail_cache")
    suspend fun clearDetails()

    @Query("DELETE FROM supported_complaints_cache")
    suspend fun clearSupported()
}
