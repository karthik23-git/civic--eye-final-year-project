package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Action types stored in the durable offline WorkManager upload queue. */
object WorkerSyncActionType {
    const val START_WORK = "START_WORK"
    const val UPLOAD_PHOTO = "UPLOAD_PHOTO"
    const val COMPLETE_REPAIR = "COMPLETE_REPAIR"
    const val REPORT_ISSUE = "REPORT_ISSUE"
}

/** Queue record status for [PendingSyncActionEntity]. */
object QueueItemStatus {
    const val PENDING = "PENDING"
    const val IN_FLIGHT = "IN_FLIGHT"
    const val FAILED = "FAILED"
    const val SYNCED = "SYNCED"
}

/**
 * Room entity caching assigned worker tasks for offline access in poor-network field areas.
 * Strictly scoped by [assignedWorkerId] so one worker never views another worker's queue.
 */
@Entity(
    tableName = "work_tasks",
    indices = [Index("assignedWorkerId")],
)
data class WorkTaskEntity(
    @PrimaryKey val id: String,
    val complaintId: String,
    val complaintCode: String,
    val category: String,
    val title: String,
    val description: String,
    val priority: String?,
    val status: String,
    val deadline: String,
    val area: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val assignedBy: String,
    val assignedAt: String,
    val problemPhotosJson: String,
    val reworkReason: String?,
    val assignedWorkerId: String,
    val updatesJson: String = "[]",
    val reportJson: String? = null,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Room entity storing before/after evidence photos (including offline queued photos). */
@Entity(
    tableName = "repair_photos",
    indices = [Index("taskId")],
)
data class RepairPhotoEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val workerId: String,
    val imageType: String,
    val url: String,
    val localPath: String?,
    val capturedAt: String,
    val latitude: Double?,
    val longitude: Double?,
    val isFromGallery: Boolean,
    val syncState: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Durable offline queue drained by WorkManager with exponential backoff.
 * Survives process death, app close, and device restarts so field workers never lose photos.
 */
@Entity(
    tableName = "pending_sync_actions",
    indices = [Index("taskId"), Index("workerId")],
)
data class PendingSyncActionEntity(
    @PrimaryKey(autoGenerate = true) val queueId: Long = 0,
    val taskId: String,
    val workerId: String,
    val actionType: String,
    val payloadJson: String,
    val attemptCount: Int = 0,
    val maxAttempts: Int = 5,
    val status: String = QueueItemStatus.PENDING,
    val lastError: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Dao
interface WorkTaskDao {
    @Query("SELECT * FROM work_tasks WHERE assignedWorkerId = :workerId ORDER BY deadline ASC")
    fun observeTasksForWorker(workerId: String): Flow<List<WorkTaskEntity>>

    @Query("SELECT * FROM work_tasks WHERE id = :taskId AND assignedWorkerId = :workerId LIMIT 1")
    fun observeTaskById(taskId: String, workerId: String): Flow<WorkTaskEntity?>

    @Query("SELECT * FROM work_tasks WHERE assignedWorkerId = :workerId ORDER BY deadline ASC")
    suspend fun getTasksForWorker(workerId: String): List<WorkTaskEntity>

    @Query("SELECT * FROM work_tasks WHERE id = :taskId AND assignedWorkerId = :workerId LIMIT 1")
    suspend fun getTaskById(taskId: String, workerId: String): WorkTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<WorkTaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: WorkTaskEntity)

    @Query("UPDATE work_tasks SET status = :status WHERE id = :taskId AND assignedWorkerId = :workerId")
    suspend fun updateStatus(taskId: String, workerId: String, status: String)

    @Query("DELETE FROM work_tasks WHERE assignedWorkerId = :workerId")
    suspend fun clearForWorker(workerId: String)

    @Query("DELETE FROM work_tasks")
    suspend fun clearAll()
}

@Dao
interface RepairPhotoDao {
    @Query("SELECT * FROM repair_photos WHERE taskId = :taskId ORDER BY createdAtMillis ASC")
    fun observePhotosForTask(taskId: String): Flow<List<RepairPhotoEntity>>

    @Query("SELECT * FROM repair_photos WHERE taskId = :taskId ORDER BY createdAtMillis ASC")
    suspend fun getPhotosForTask(taskId: String): List<RepairPhotoEntity>

    @Query("SELECT * FROM repair_photos WHERE id = :photoId LIMIT 1")
    suspend fun getPhotoById(photoId: String): RepairPhotoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(photo: RepairPhotoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(photos: List<RepairPhotoEntity>)

    @Query("UPDATE repair_photos SET syncState = :syncState, url = :url WHERE id = :photoId")
    suspend fun markPhotoSynced(photoId: String, syncState: String, url: String)

    @Query("UPDATE repair_photos SET syncState = :syncState WHERE id = :photoId")
    suspend fun updateSyncState(photoId: String, syncState: String)

    @Query("DELETE FROM repair_photos WHERE id = :photoId")
    suspend fun deleteById(photoId: String)

    @Query("DELETE FROM repair_photos")
    suspend fun clearAll()
}

@Dao
interface PendingSyncDao {
    @Query(
        "SELECT * FROM pending_sync_actions " +
            "WHERE workerId = :workerId AND status != 'SYNCED' " +
            "ORDER BY createdAtMillis ASC",
    )
    fun observePendingForWorker(workerId: String): Flow<List<PendingSyncActionEntity>>

    @Query(
        "SELECT COUNT(*) FROM pending_sync_actions " +
            "WHERE workerId = :workerId AND status != 'SYNCED'",
    )
    fun observePendingCount(workerId: String): Flow<Int>

    @Query(
        "SELECT * FROM pending_sync_actions " +
            "WHERE workerId = :workerId AND status != 'SYNCED' " +
            "ORDER BY createdAtMillis ASC",
    )
    suspend fun getPendingForWorker(workerId: String): List<PendingSyncActionEntity>

    @Query("SELECT * FROM pending_sync_actions WHERE status != 'SYNCED' ORDER BY createdAtMillis ASC")
    suspend fun getAllPending(): List<PendingSyncActionEntity>

    @Query("SELECT COUNT(*) FROM pending_sync_actions WHERE workerId = :workerId AND status != 'SYNCED'")
    suspend fun countPendingForWorker(workerId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(action: PendingSyncActionEntity): Long

    @Query("UPDATE pending_sync_actions SET status = :status, attemptCount = :attempts, lastError = :lastError WHERE queueId = :queueId")
    suspend fun updateProgress(queueId: Long, status: String, attempts: Int, lastError: String?)

    @Query("DELETE FROM pending_sync_actions WHERE queueId = :queueId")
    suspend fun deleteById(queueId: Long)

    @Query("DELETE FROM pending_sync_actions WHERE taskId = :taskId AND actionType = 'UPLOAD_PHOTO' AND payloadJson LIKE '%' || :photoId || '%'")
    suspend fun deletePhotoAction(taskId: String, photoId: String)

    @Query("DELETE FROM pending_sync_actions WHERE status = 'SYNCED'")
    suspend fun pruneSynced()

    @Query("DELETE FROM pending_sync_actions")
    suspend fun clearAll()
}
