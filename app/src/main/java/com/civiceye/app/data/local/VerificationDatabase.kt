package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** Cached officer verification queue (read-only offline mode). */
@Entity(tableName = "verification_queue_cache")
data class VerificationQueueCacheEntity(
    @PrimaryKey val filterKey: String,
    val payloadJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Cached officer verification detail (read-only offline mode). */
@Entity(tableName = "verification_detail_cache")
data class VerificationDetailCacheEntity(
    @PrimaryKey val complaintId: String,
    val payloadJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Offline WorkManager queue for citizen Confirm / Dispute Repair answers. */
@Entity(tableName = "pending_confirm_repair")
data class PendingConfirmRepairEntity(
    @PrimaryKey val complaintId: String,
    val answer: String,
    val note: String?,
    val photoPathsJson: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Dao
interface VerificationCacheDao {
    @Query("SELECT * FROM verification_queue_cache WHERE filterKey = :filterKey LIMIT 1")
    suspend fun getQueue(filterKey: String): VerificationQueueCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueue(entity: VerificationQueueCacheEntity)

    @Query("SELECT * FROM verification_detail_cache WHERE complaintId = :complaintId LIMIT 1")
    suspend fun getDetail(complaintId: String): VerificationDetailCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDetail(entity: VerificationDetailCacheEntity)

    @Query("SELECT * FROM pending_confirm_repair ORDER BY createdAtMillis ASC")
    suspend fun getPendingConfirmations(): List<PendingConfirmRepairEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingConfirmation(entity: PendingConfirmRepairEntity)

    @Query("DELETE FROM pending_confirm_repair WHERE complaintId = :complaintId")
    suspend fun deletePendingConfirmation(complaintId: String)

    @Query("DELETE FROM verification_queue_cache")
    suspend fun clearQueues()

    @Query("DELETE FROM verification_detail_cache")
    suspend fun clearDetails()

    @Query("DELETE FROM pending_confirm_repair")
    suspend fun clearPendingConfirmations()
}
