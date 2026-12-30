package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Room entity caching notifications for offline viewing and fast reactive updates.
 * Strictly scoped by [userId] so multiple accounts on one phone NEVER see each other's alerts.
 */
@Entity(
    tableName = "notifications",
    indices = [Index("userId")],
)
data class NotificationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val complaintId: String,
    val complaintCode: String,
    val type: String,
    val title: String,
    val message: String,
    val isRead: Boolean,
    val createdAt: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Room entity caching tracked complaints so citizens can inspect status offline. */
@Entity(tableName = "tracked_complaints")
data class TrackedComplaintEntity(
    @PrimaryKey val complaintCode: String,
    val id: String,
    val category: String,
    val status: String,
    val area: String,
    val district: String,
    val statusHistoryJson: String,
    val rejectionReason: String?,
    val completedAt: String?,
    val updatedAt: String,
    val isOwner: Boolean,
    val viewerUserId: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY createdAt DESC, id DESC")
    fun observeForUser(userId: String): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE userId = :userId AND isRead = 0")
    fun observeUnreadCount(userId: String): Flow<Int>

    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY createdAt DESC, id DESC")
    suspend fun getForUser(userId: String): List<NotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<NotificationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :notificationId AND userId = :userId")
    suspend fun markRead(userId: String, notificationId: String)

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId")
    suspend fun markAllRead(userId: String)

    @Query("DELETE FROM notifications WHERE id = :notificationId AND userId = :userId")
    suspend fun deleteById(userId: String, notificationId: String)

    @Query("DELETE FROM notifications WHERE userId = :userId")
    suspend fun clearForUser(userId: String)

    @Query("DELETE FROM notifications")
    suspend fun clearAll()
}

@Dao
interface TrackedComplaintDao {
    @Query("SELECT * FROM tracked_complaints WHERE complaintCode = :code LIMIT 1")
    fun observeByCode(code: String): Flow<TrackedComplaintEntity?>

    @Query("SELECT * FROM tracked_complaints WHERE complaintCode = :code LIMIT 1")
    suspend fun getByCode(code: String): TrackedComplaintEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackedComplaintEntity)

    @Query("DELETE FROM tracked_complaints")
    suspend fun clearAll()
}

/**
 * Local Room database used for offline caching of notifications, tracked complaints,
 * worker tasks, repair evidence photos, and the durable offline upload queue.
 * Cleared on logout (after warning if a worker has unsynced uploads) to protect multi-account privacy.
 */
@Database(
    entities = [
        NotificationEntity::class,
        TrackedComplaintEntity::class,
        WorkTaskEntity::class,
        RepairPhotoEntity::class,
        PendingSyncActionEntity::class,
        OfficerComplaintEntity::class,
        OfficerHistoryEntity::class,
        DepartmentEntity::class,
        DashboardSnapshotEntity::class,
        CachedWorkerEntity::class,
        PriorityPredictionEntity::class,
        PriorityQueueCacheEntity::class,
        DuplicateQueueCacheEntity::class,
        DuplicateDetailCacheEntity::class,
        SupportedComplaintEntity::class,
        VerificationQueueCacheEntity::class,
        VerificationDetailCacheEntity::class,
        PendingConfirmRepairEntity::class,
        AdminCacheEntity::class,
    ],
    version = 8,
    exportSchema = false,
)
abstract class CivicEyeDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao
    abstract fun trackedComplaintDao(): TrackedComplaintDao
    abstract fun workTaskDao(): WorkTaskDao
    abstract fun repairPhotoDao(): RepairPhotoDao
    abstract fun pendingSyncDao(): PendingSyncDao
    abstract fun officerComplaintDao(): OfficerComplaintDao
    abstract fun dashboardCacheDao(): DashboardCacheDao
    abstract fun priorityCacheDao(): PriorityCacheDao
    abstract fun duplicateCacheDao(): DuplicateCacheDao
    abstract fun verificationCacheDao(): VerificationCacheDao
    abstract fun adminCacheDao(): AdminCacheDao
}
