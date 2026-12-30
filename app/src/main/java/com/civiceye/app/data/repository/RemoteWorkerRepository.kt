package com.civiceye.app.data.repository

import android.content.Context
import android.net.Uri
import com.civiceye.app.data.api.WorkerApiService
import com.civiceye.app.data.local.PendingSyncActionEntity
import com.civiceye.app.data.local.PendingSyncDao
import com.civiceye.app.data.local.RepairPhotoDao
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.WorkTaskDao
import com.civiceye.app.data.local.WorkerSyncActionType
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.CompleteRepairRequest
import com.civiceye.app.data.models.RepairImageType
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.RepairReport
import com.civiceye.app.data.models.StartWorkRequest
import com.civiceye.app.data.models.SyncState
import com.civiceye.app.data.models.TaskSortOption
import com.civiceye.app.data.models.WorkTaskDetail
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.data.models.WorkerIssueReason
import com.civiceye.app.data.models.WorkerIssueReport
import com.civiceye.app.data.models.WorkerSummary
import com.civiceye.app.data.models.WorkerTaskListResponse
import com.civiceye.app.notifications.WorkerSyncWorker
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.WorkerRules
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production Retrofit implementation for Module 7 (`USE_MOCK_API = false`).
 * Mirrors [FakeWorkerRepository]'s Room caching and WorkManager offline queue so workers
 * retain all tasks, photos, and status updates even on spotty cellular connections.
 */
@Singleton
class RemoteWorkerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiService: WorkerApiService,
    private val workTaskDao: WorkTaskDao,
    private val repairPhotoDao: RepairPhotoDao,
    private val pendingSyncDao: PendingSyncDao,
    private val tokenStorage: SecureTokenStorage,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : WorkerRepository {

    private suspend fun currentWorkerId(): String = tokenStorage.getUser()?.id.orEmpty()

    override fun observePendingSyncCount(workerId: String): Flow<Int> =
        pendingSyncDao.observePendingCount(workerId)

    override fun observePendingTaskIds(workerId: String): Flow<Set<String>> =
        pendingSyncDao.observePendingForWorker(workerId).map { list -> list.map { it.taskId }.toSet() }

    override fun observePhotosForTask(taskId: String): Flow<List<RepairPhoto>> =
        repairPhotoDao.observePhotosForTask(taskId).map { list ->
            list.map { with(WorkerEntityMappers) { it.toModel() } }
        }

    override suspend fun getSummary(): ApiResult<TaskFetchResult<WorkerSummary>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Offline — showing cached tasks.")
        }
        return try {
            val response = apiService.getSummary()
            if (response.isSuccessful && response.body() != null) {
                ApiResult.Success(TaskFetchResult(response.body()!!))
            } else {
                parseHttpError(response.code(), response.errorBody()?.string())
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Could not reach server. Please check your connection.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "Failed to load summary.")
        }
    }

    override suspend fun getTasks(
        statusFilter: String?,
        sort: TaskSortOption,
        search: String?,
        priorityFilter: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<TaskFetchResult<WorkerTaskListResponse>> {
        val workerId = currentWorkerId()
        if (!networkUtils.isConnected()) {
            val cached = workTaskDao.getTasksForWorker(workerId).map {
                with(WorkerEntityMappers) { it.toDetail(moshi, emptyList()).task }
            }
            return ApiResult.Success(
                TaskFetchResult(
                    data = WorkerTaskListResponse(items = cached, page = 1, pageSize = cached.size, total = cached.size),
                    fromCache = true,
                    offlineMessage = "You are offline. Showing saved tasks.",
                ),
            )
        }
        return try {
            val response = apiService.getTasks(statusFilter, sort.apiValue, search, priorityFilter, page, pageSize)
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                with(WorkerEntityMappers) {
                    workTaskDao.upsertAll(body.items.map { it.toEntity(moshi) })
                }
                ApiResult.Success(TaskFetchResult(body))
            } else {
                parseHttpError(response.code(), response.errorBody()?.string())
            }
        } catch (_: IOException) {
            val cached = workTaskDao.getTasksForWorker(workerId).map {
                with(WorkerEntityMappers) { it.toDetail(moshi, emptyList()).task }
            }
            ApiResult.Success(
                TaskFetchResult(
                    data = WorkerTaskListResponse(items = cached, page = 1, pageSize = cached.size, total = cached.size),
                    fromCache = true,
                    offlineMessage = "Connection unstable. Showing saved tasks.",
                ),
            )
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "Failed to load assigned tasks.")
        }
    }

    override suspend fun getTaskDetail(taskId: String): ApiResult<TaskFetchResult<WorkTaskDetail>> {
        val workerId = currentWorkerId()
        if (!networkUtils.isConnected()) {
            val cached = workTaskDao.getTaskById(taskId, workerId)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline and this task is not cached.")
            val photos = repairPhotoDao.getPhotosForTask(taskId).map {
                with(WorkerEntityMappers) { it.toModel() }
            }
            return ApiResult.Success(
                TaskFetchResult(
                    data = with(WorkerEntityMappers) { cached.toDetail(moshi, photos) },
                    fromCache = true,
                    offlineMessage = "Offline — viewing cached task details.",
                ),
            )
        }
        return try {
            val response = apiService.getTaskDetail(taskId)
            if (response.isSuccessful && response.body() != null) {
                val detail = response.body()!!
                with(WorkerEntityMappers) {
                    workTaskDao.upsert(detail.task.toEntity(moshi, detail.updates, detail.report))
                    val serverPhotos = (detail.beforePhotos + detail.afterPhotos).map { it.toEntity(workerId) }
                    if (serverPhotos.isNotEmpty()) repairPhotoDao.upsertAll(serverPhotos)
                }
                ApiResult.Success(TaskFetchResult(detail))
            } else {
                parseHttpError(response.code(), response.errorBody()?.string())
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Could not reach server. Please retry.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "Failed to load task details.")
        }
    }

    override suspend fun startWork(taskId: String, remarks: String?): ApiResult<WorkTaskDetail> {
        val workerId = currentWorkerId()
        if (!networkUtils.isConnected()) {
            workTaskDao.updateStatus(taskId, workerId, WorkTaskStatus.IN_PROGRESS.apiValue)
            pendingSyncDao.enqueue(
                PendingSyncActionEntity(
                    taskId = taskId,
                    workerId = workerId,
                    actionType = WorkerSyncActionType.START_WORK,
                    payloadJson = moshi.adapter(QueuedStartPayload::class.java)
                        .toJson(QueuedStartPayload(remarks?.trim())),
                ),
            )
            triggerQueueSync()
            val cached = workTaskDao.getTaskById(taskId, workerId)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Queued offline.")
            val photos = repairPhotoDao.getPhotosForTask(taskId).map {
                with(WorkerEntityMappers) { it.toModel() }
            }
            return ApiResult.Success(with(WorkerEntityMappers) { cached.toDetail(moshi, photos) })
        }
        return try {
            val response = apiService.startWork(taskId, StartWorkRequest(remarks?.trim()))
            if (response.isSuccessful && response.body() != null) {
                val detail = response.body()!!
                with(WorkerEntityMappers) {
                    workTaskDao.upsert(detail.task.toEntity(moshi, detail.updates, detail.report))
                }
                ApiResult.Success(detail)
            } else {
                parseHttpError(response.code(), response.errorBody()?.string())
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network interrupted. Please try again.")
        }
    }

    override suspend fun addEvidencePhoto(
        taskId: String,
        imageType: RepairImageType,
        sourceFilePath: String,
        latitude: Double?,
        longitude: Double?,
        capturedAt: String,
        isFromGallery: Boolean,
    ): ApiResult<RepairPhoto> = withContext(Dispatchers.IO) {
        val workerId = currentWorkerId()
        val photoId = "rp-${UUID.randomUUID().toString().take(8)}"
        val persistentPath = WorkerEntityMappers.copyToPersistentStorage(context, sourceFilePath, photoId)
        val localUri = Uri.fromFile(File(persistentPath)).toString()

        val queuedPhoto = RepairPhoto(
            id = photoId,
            taskId = taskId,
            imageType = imageType.apiValue,
            url = localUri,
            localPath = persistentPath,
            capturedAt = capturedAt,
            latitude = latitude,
            longitude = longitude,
            isFromGallery = isFromGallery,
            syncState = SyncState.PENDING_SYNC.apiValue,
        )
        with(WorkerEntityMappers) { repairPhotoDao.upsert(queuedPhoto.toEntity(workerId)) }

        pendingSyncDao.enqueue(
            PendingSyncActionEntity(
                taskId = taskId,
                workerId = workerId,
                actionType = WorkerSyncActionType.UPLOAD_PHOTO,
                payloadJson = moshi.adapter(QueuedPhotoPayload::class.java).toJson(
                    QueuedPhotoPayload(photoId, imageType.apiValue, persistentPath, latitude, longitude, capturedAt, isFromGallery),
                ),
            ),
        )
        triggerQueueSync()
        ApiResult.Success(queuedPhoto)
    }

    override suspend fun removeEvidencePhoto(taskId: String, photoId: String): ApiResult<Unit> {
        repairPhotoDao.deleteById(photoId)
        pendingSyncDao.deletePhotoAction(taskId, photoId)
        return ApiResult.Success(Unit)
    }

    override suspend fun completeRepair(
        taskId: String,
        repairDescription: String,
        materialsUsed: String?,
        completionLatitude: Double?,
        completionLongitude: Double?,
        distanceFromSiteMeters: Double?,
    ): ApiResult<RepairReport> {
        val workerId = currentWorkerId()
        if (!networkUtils.isConnected()) {
            pendingSyncDao.enqueue(
                PendingSyncActionEntity(
                    taskId = taskId,
                    workerId = workerId,
                    actionType = WorkerSyncActionType.COMPLETE_REPAIR,
                    payloadJson = moshi.adapter(QueuedCompletePayload::class.java).toJson(
                        QueuedCompletePayload(repairDescription.trim(), materialsUsed?.trim(), completionLatitude, completionLongitude, distanceFromSiteMeters),
                    ),
                ),
            )
            workTaskDao.updateStatus(taskId, workerId, WorkTaskStatus.REPAIRED.apiValue)
            triggerQueueSync()
            return ApiResult.Success(
                RepairReport(
                    taskId = taskId,
                    repairDescription = repairDescription.trim(),
                    materialsUsed = materialsUsed?.trim(),
                    workCompletedAt = WorkerRules.nowIsoTimestamp(),
                    completionLatitude = completionLatitude,
                    completionLongitude = completionLongitude,
                    distanceFromSiteMeters = distanceFromSiteMeters,
                ),
            )
        }
        return try {
            val response = apiService.completeRepair(
                taskId,
                CompleteRepairRequest(repairDescription.trim(), materialsUsed?.trim(), completionLatitude, completionLongitude, distanceFromSiteMeters),
            )
            if (response.isSuccessful && response.body() != null) {
                workTaskDao.updateStatus(taskId, workerId, WorkTaskStatus.REPAIRED.apiValue)
                ApiResult.Success(response.body()!!)
            } else {
                parseHttpError(response.code(), response.errorBody()?.string())
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network interrupted. Completion was not confirmed.")
        }
    }

    override suspend fun reportIssue(
        taskId: String,
        reason: WorkerIssueReason,
        remarks: String,
        photoFilePath: String?,
    ): ApiResult<WorkerIssueReport> {
        return try {
            val textType = "text/plain".toMediaTypeOrNull()
            val photoPart = photoFilePath?.let { path ->
                val f = File(path)
                if (f.exists()) {
                    MultipartBody.Part.createFormData("photo", f.name, f.asRequestBody("image/jpeg".toMediaTypeOrNull()))
                } else null
            }
            val response = apiService.reportIssue(
                taskId,
                reason.apiValue.toRequestBody(textType),
                remarks.trim().toRequestBody(textType),
                photoPart,
            )
            if (response.isSuccessful && response.body() != null) {
                ApiResult.Success(response.body()!!)
            } else {
                parseHttpError(response.code(), response.errorBody()?.string())
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Could not send issue report right now.")
        }
    }

    override suspend fun processQueuedAction(action: PendingSyncActionEntity): SyncAttemptResult {
        return try {
            when (action.actionType) {
                WorkerSyncActionType.START_WORK -> {
                    val p = moshi.adapter(QueuedStartPayload::class.java).fromJson(action.payloadJson)
                        ?: return SyncAttemptResult.PERMANENT_FAILURE
                    val resp = apiService.startWork(action.taskId, StartWorkRequest(p.remarks))
                    when {
                        resp.isSuccessful -> SyncAttemptResult.SUCCEEDED
                        resp.code() in 400..499 -> SyncAttemptResult.PERMANENT_FAILURE
                        else -> SyncAttemptResult.RETRY_LATER
                    }
                }
                WorkerSyncActionType.UPLOAD_PHOTO -> {
                    val p = moshi.adapter(QueuedPhotoPayload::class.java).fromJson(action.payloadJson)
                        ?: return SyncAttemptResult.PERMANENT_FAILURE
                    val file = File(p.localPath)
                    if (!file.exists()) return SyncAttemptResult.PERMANENT_FAILURE
                    val textType = "text/plain".toMediaTypeOrNull()
                    val part = MultipartBody.Part.createFormData(
                        "images",
                        file.name,
                        file.asRequestBody("image/jpeg".toMediaTypeOrNull()),
                    )
                    val resp = apiService.uploadRepairPhotos(
                        taskId = action.taskId,
                        imageType = p.imageType.toRequestBody(textType),
                        latitude = p.latitude?.toString()?.toRequestBody(textType),
                        longitude = p.longitude?.toString()?.toRequestBody(textType),
                        capturedAt = p.capturedAt.toRequestBody(textType),
                        isFromGallery = p.isFromGallery.toString().toRequestBody(textType),
                        images = listOf(part),
                    )
                    when {
                        resp.isSuccessful -> {
                            val url = resp.body()?.firstOrNull()?.url ?: Uri.fromFile(file).toString()
                            repairPhotoDao.markPhotoSynced(p.photoId, SyncState.SYNCED.apiValue, url)
                            SyncAttemptResult.SUCCEEDED
                        }
                        resp.code() in 400..499 -> SyncAttemptResult.PERMANENT_FAILURE
                        else -> SyncAttemptResult.RETRY_LATER
                    }
                }
                WorkerSyncActionType.COMPLETE_REPAIR -> {
                    val p = moshi.adapter(QueuedCompletePayload::class.java).fromJson(action.payloadJson)
                        ?: return SyncAttemptResult.PERMANENT_FAILURE
                    val resp = apiService.completeRepair(
                        action.taskId,
                        CompleteRepairRequest(p.repairDescription, p.materialsUsed, p.completionLatitude, p.completionLongitude, p.distanceFromSiteMeters),
                    )
                    when {
                        resp.isSuccessful -> SyncAttemptResult.SUCCEEDED
                        resp.code() in 400..499 -> SyncAttemptResult.PERMANENT_FAILURE
                        else -> SyncAttemptResult.RETRY_LATER
                    }
                }
                else -> SyncAttemptResult.PERMANENT_FAILURE
            }
        } catch (_: IOException) {
            SyncAttemptResult.RETRY_LATER
        } catch (_: Exception) {
            SyncAttemptResult.PERMANENT_FAILURE
        }
    }

    override fun triggerQueueSync() {
        WorkerSyncWorker.enqueueSync(context)
    }

    override suspend fun hasUnsyncedUploads(workerId: String): Boolean =
        pendingSyncDao.countPendingForWorker(workerId) > 0

    override suspend fun clearWorkerCache() {
        workTaskDao.clearAll()
        repairPhotoDao.clearAll()
        pendingSyncDao.clearAll()
    }

    private fun parseHttpError(code: Int, rawBody: String?): ApiResult.Error {
        val message = try {
            val json = rawBody?.let { JSONObject(it) }
            json?.optString("detail")?.takeIf { it.isNotBlank() }
                ?: json?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } ?: when (code) {
            403 -> "This task is not assigned to you."
            404 -> "Task not found."
            409 -> "This task was updated by the officer. Refreshing latest data."
            else -> "Server error ($code). Please try again."
        }
        val type = when (code) {
            401, 403 -> ApiErrorType.UNAUTHORIZED
            404 -> ApiErrorType.NOT_FOUND
            409 -> ApiErrorType.CONFLICT
            in 400..499 -> ApiErrorType.VALIDATION
            else -> ApiErrorType.SERVER
        }
        return ApiResult.Error(type, message)
    }
}
