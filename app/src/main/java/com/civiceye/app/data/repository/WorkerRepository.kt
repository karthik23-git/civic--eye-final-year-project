package com.civiceye.app.data.repository

import com.civiceye.app.data.local.PendingSyncActionEntity
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.RepairImageType
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.RepairReport
import com.civiceye.app.data.models.TaskSortOption
import com.civiceye.app.data.models.WorkTask
import com.civiceye.app.data.models.WorkTaskDetail
import com.civiceye.app.data.models.WorkerIssueReason
import com.civiceye.app.data.models.WorkerIssueReport
import com.civiceye.app.data.models.WorkerSummary
import com.civiceye.app.data.models.WorkerTaskListResponse
import kotlinx.coroutines.flow.Flow

/** Result wrapper telling UI whether tasks came from the live/mock API or offline Room cache. */
data class TaskFetchResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
)

/**
 * Abstraction for Module 7 (Field Worker Management).
 * Hilt swaps between [FakeWorkerRepository] and [RemoteWorkerRepository] via `BuildConfig.USE_MOCK_API`.
 *
 * TODO(Module 6 - Assignment): Replace seeded assigned tasks with live assignments created by officers.
 * TODO(Module 11 - Repair Verification): Officer approval/rejection sets `closed` or `rejected_by_officer`.
 */
interface WorkerRepository {
    fun observePendingSyncCount(workerId: String): Flow<Int>
    fun observePendingTaskIds(workerId: String): Flow<Set<String>>
    fun observePhotosForTask(taskId: String): Flow<List<RepairPhoto>>

    suspend fun getSummary(): ApiResult<TaskFetchResult<WorkerSummary>>

    suspend fun getTasks(
        statusFilter: String? = null,
        sort: TaskSortOption = TaskSortOption.DEADLINE,
        search: String? = null,
        priorityFilter: String? = null,
        page: Int = 1,
        pageSize: Int = 20,
    ): ApiResult<TaskFetchResult<WorkerTaskListResponse>>

    suspend fun getTaskDetail(taskId: String): ApiResult<TaskFetchResult<WorkTaskDetail>>

    /** Moves `work_assigned -> in_progress`. Queues in WorkManager if offline. */
    suspend fun startWork(taskId: String, remarks: String?): ApiResult<WorkTaskDetail>

    /**
     * Persists a compressed evidence photo into app-private files storage (`filesDir/worker_uploads/`)
     * so it survives app close / phone restarts, uploads immediately if online, or queues in
     * WorkManager with exponential backoff if offline.
     */
    suspend fun addEvidencePhoto(
        taskId: String,
        imageType: RepairImageType,
        sourceFilePath: String,
        latitude: Double?,
        longitude: Double?,
        capturedAt: String,
        isFromGallery: Boolean,
    ): ApiResult<RepairPhoto>

    suspend fun removeEvidencePhoto(taskId: String, photoId: String): ApiResult<Unit>

    /** Completes a repair (enforces forward-only rule + before/after photos + description >= 10). */
    suspend fun completeRepair(
        taskId: String,
        repairDescription: String,
        materialsUsed: String?,
        completionLatitude: Double?,
        completionLongitude: Double?,
        distanceFromSiteMeters: Double?,
    ): ApiResult<RepairReport>

    /** Reports an access/materials/safety blocker without changing task status. */
    suspend fun reportIssue(
        taskId: String,
        reason: WorkerIssueReason,
        remarks: String,
        photoFilePath: String?,
    ): ApiResult<WorkerIssueReport>

    /** Processes one queued WorkManager item (called exclusively by [com.civiceye.app.notifications.WorkerSyncWorker]). */
    suspend fun processQueuedAction(action: PendingSyncActionEntity): SyncAttemptResult

    /** Triggers WorkManager to drain any pending offline actions when network returns. */
    fun triggerQueueSync()

    suspend fun hasUnsyncedUploads(workerId: String): Boolean
    suspend fun clearWorkerCache()

    /** Debug helper so reviewers can test 409 reassignment conflicts cleanly in mock mode. */
    suspend fun simulateConflictOnNextAction(taskId: String) {}
}

/** Return status for a single queued sync action executed inside WorkManager. */
enum class SyncAttemptResult {
    SUCCEEDED,
    RETRY_LATER,
    PERMANENT_FAILURE,
}
