package com.civiceye.app.data.repository

import com.civiceye.app.data.api.DashboardApiService
import com.civiceye.app.data.local.DashboardCacheDao
import com.civiceye.app.data.local.DashboardSnapshotEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AssignWorkerRequest
import com.civiceye.app.data.models.AssignmentHistoryItem
import com.civiceye.app.data.models.BulkAssignRequest
import com.civiceye.app.data.models.BulkAssignResponse
import com.civiceye.app.data.models.DashboardComplaintDetail
import com.civiceye.app.data.models.DashboardComplaintListResponse
import com.civiceye.app.data.models.DashboardPeriod
import com.civiceye.app.data.models.DashboardSnapshot
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.ReassignWorkerRequest
import com.civiceye.app.data.models.UpdateDeadlineRequest
import com.civiceye.app.data.models.UpdatePriorityRequest
import com.civiceye.app.data.models.Worker
import com.civiceye.app.data.models.WorkerDetailResponse
import com.civiceye.app.utils.DashboardRules
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.Moshi
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Retrofit + Room read-only cache implementation of [DashboardRepository]
 * used when `BuildConfig.USE_MOCK_API == false`.
 */
@Singleton
class RemoteDashboardRepository @Inject constructor(
    private val api: DashboardApiService,
    private val cacheDao: DashboardCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val networkUtils: NetworkUtils,
    moshi: Moshi,
) : DashboardRepository {

    private val snapshotAdapter = moshi.adapter(DashboardSnapshot::class.java)

    override suspend fun getDashboardSnapshot(
        period: DashboardPeriod,
        dateFrom: String?,
        dateTo: String?,
    ): ApiResult<DashboardFetchResult<DashboardSnapshot>> {
        val userId = tokenStorage.getUser()?.id
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val cacheKey = "${userId}_${period.apiValue}"
        if (!networkUtils.isConnected()) {
            return readCachedSnapshot(cacheKey)
        }
        return try {
            val summaryRes = api.getSummary(period.apiValue, dateFrom, dateTo)
            if (!summaryRes.isSuccessful) return mapHttpError(summaryRes.code(), "Unable to load dashboard summary.")
            val summary = summaryRes.body() ?: return ApiResult.Error(ApiErrorType.SERVER, "Empty summary response.")
            val trend = api.getTrend(period.apiValue, dateFrom, dateTo).body().orEmpty()
            val byArea = api.getByArea(period.apiValue, dateFrom, dateTo).body().orEmpty()
            val byCategory = api.getByCategory(period.apiValue, dateFrom, dateTo).body().orEmpty()
            val performance = api.getPerformance(period.apiValue, dateFrom, dateTo).body().orEmpty()
            val attention = api.getDashboardComplaints(overdue = true, page = 1, pageSize = 10).body()?.items.orEmpty()
            val snapshot = DashboardSnapshot(
                summary = summary,
                trend = trend,
                byArea = byArea,
                byCategory = byCategory,
                performance = performance,
                attentionItems = attention,
                cachedAt = DashboardRules.formatIso(System.currentTimeMillis()),
            )
            cacheDao.upsertSnapshot(
                DashboardSnapshotEntity(
                    cacheKey = cacheKey,
                    userId = userId,
                    periodKey = period.apiValue,
                    snapshotJson = snapshotAdapter.toJson(snapshot),
                ),
            )
            ApiResult.Success(DashboardFetchResult(snapshot))
        } catch (_: IOException) {
            readCachedSnapshot(cacheKey)
        }
    }

    override suspend fun getComplaints(
        filters: DashboardComplaintFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<DashboardFetchResult<DashboardComplaintListResponse>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to load department complaints.")
        }
        return try {
            val res = api.getDashboardComplaints(
                status = filters.status,
                category = filters.category,
                area = filters.area,
                dateFrom = filters.dateFrom,
                dateTo = filters.dateTo,
                priority = filters.priority,
                workerId = filters.workerId,
                overdue = filters.overdueOnly,
                hasWorker = filters.hasWorker,
                search = filters.search.takeIf { it.isNotBlank() },
                sort = filters.sort.apiValue,
                page = page,
                pageSize = pageSize,
            )
            if (res.isSuccessful && res.body() != null) {
                ApiResult.Success(DashboardFetchResult(res.body()!!))
            } else {
                mapHttpError(res.code(), "Failed to load complaints.")
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error while loading complaints.")
        }
    }

    override suspend fun getComplaintDetail(id: String): ApiResult<DashboardFetchResult<DashboardComplaintDetail>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to load complaint details.")
        }
        return try {
            val res = api.getDashboardComplaintDetail(id)
            if (res.isSuccessful && res.body() != null) {
                ApiResult.Success(DashboardFetchResult(res.body()!!))
            } else {
                mapHttpError(res.code(), "Failed to load complaint details.")
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error while loading details.")
        }
    }

    override suspend fun getWorkers(availableOnly: Boolean, search: String): ApiResult<DashboardFetchResult<List<Worker>>> {
        val userId = tokenStorage.getUser()?.id
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getWorkersForUser(userId)
                .map { with(DashboardEntityMappers) { it.toModel() } }
            return ApiResult.Success(DashboardFetchResult(cached, fromCache = true, offlineMessage = "Offline — cached worker list."))
        }
        return try {
            val res = api.getWorkers(if (availableOnly) true else null, search.takeIf { it.isNotBlank() })
            if (res.isSuccessful && res.body() != null) {
                val list = res.body()!!
                cacheDao.upsertWorkers(list.map { with(DashboardEntityMappers) { it.toEntity(userId) } })
                ApiResult.Success(DashboardFetchResult(list))
            } else {
                mapHttpError(res.code(), "Failed to load workers.")
            }
        } catch (_: IOException) {
            val cached = cacheDao.getWorkersForUser(userId).map { with(DashboardEntityMappers) { it.toModel() } }
            ApiResult.Success(DashboardFetchResult(cached, fromCache = true, offlineMessage = "Offline — cached worker list."))
        }
    }

    override suspend fun getWorkerDetail(workerId: String): ApiResult<DashboardFetchResult<WorkerDetailResponse>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to load worker details.")
        }
        return try {
            val res = api.getWorkerDetail(workerId)
            if (res.isSuccessful && res.body() != null) {
                ApiResult.Success(DashboardFetchResult(res.body()!!))
            } else {
                mapHttpError(res.code(), "Failed to load worker details.")
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error while loading worker details.")
        }
    }

    override suspend fun assignWorker(
        complaintId: String,
        workerId: String,
        priority: ManualPriority,
        deadlineIso: String,
        instructions: String?,
    ): ApiResult<DashboardComplaintDetail> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to assign a worker.")
        return executeDetailCall { api.assignWorker(complaintId, AssignWorkerRequest(workerId, priority.apiValue, deadlineIso, instructions)) }
    }

    override suspend fun reassignWorker(
        assignmentId: String,
        newWorkerId: String,
        reason: String,
    ): ApiResult<DashboardComplaintDetail> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to reassign a task.")
        return executeDetailCall { api.reassignWorker(assignmentId, ReassignWorkerRequest(newWorkerId, reason)) }
    }

    override suspend fun updateDeadline(
        assignmentId: String,
        newDeadlineIso: String,
        reason: String,
    ): ApiResult<DashboardComplaintDetail> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to update deadline.")
        return executeDetailCall { api.updateDeadline(assignmentId, UpdateDeadlineRequest(newDeadlineIso, reason)) }
    }

    override suspend fun updatePriority(
        assignmentId: String,
        newPriority: ManualPriority,
        remarks: String?,
    ): ApiResult<DashboardComplaintDetail> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to update priority.")
        return executeDetailCall { api.updatePriority(assignmentId, UpdatePriorityRequest(newPriority.apiValue, remarks)) }
    }

    override suspend fun bulkAssign(
        complaintIds: List<String>,
        workerId: String,
        priority: ManualPriority,
        deadlineIso: String,
        instructions: String?,
    ): ApiResult<BulkAssignResponse> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to bulk assign.")
        return try {
            val res = api.bulkAssign(BulkAssignRequest(complaintIds, workerId, priority.apiValue, deadlineIso, instructions))
            if (res.isSuccessful && res.body() != null) {
                ApiResult.Success(res.body()!!)
            } else {
                mapHttpError(res.code(), "Bulk assignment failed.")
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error during bulk assignment.")
        }
    }

    override suspend fun getAssignmentHistory(assignmentId: String): ApiResult<List<AssignmentHistoryItem>> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return try {
            val res = api.getAssignmentHistory(assignmentId)
            if (res.isSuccessful) ApiResult.Success(res.body().orEmpty()) else mapHttpError(res.code(), "Failed to load history.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error.")
        }
    }

    override suspend fun clearDashboardCache() {
        cacheDao.clearSnapshots()
        cacheDao.clearWorkers()
    }

    private suspend fun executeDetailCall(
        call: suspend () -> retrofit2.Response<DashboardComplaintDetail>,
    ): ApiResult<DashboardComplaintDetail> = try {
        val res = call()
        if (res.isSuccessful && res.body() != null) {
            ApiResult.Success(res.body()!!)
        } else {
            mapHttpError(res.code(), "Action could not be completed.")
        }
    } catch (_: IOException) {
        ApiResult.Error(ApiErrorType.NETWORK, "Network error. Please retry.")
    }

    private suspend fun readCachedSnapshot(cacheKey: String): ApiResult<DashboardFetchResult<DashboardSnapshot>> {
        val cached = cacheDao.getSnapshot(cacheKey)
            ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline and no cached dashboard data yet.")
        val decoded = runCatching { snapshotAdapter.fromJson(cached.snapshotJson) }.getOrNull()
            ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached dashboard.")
        return ApiResult.Success(
            DashboardFetchResult(
                data = decoded,
                fromCache = true,
                offlineMessage = "Offline — showing cached dashboard (read-only). Needs internet to assign or edit tasks.",
            ),
        )
    }

    private fun mapHttpError(code: Int, fallback: String): ApiResult.Error = when (code) {
        401, 403 -> ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Access denied or session expired.")
        404 -> ApiResult.Error(ApiErrorType.NOT_FOUND, "Record not found.")
        409 -> ApiResult.Error(ApiErrorType.CONFLICT, "Updated by another officer. Refreshing latest data.")
        400, 422 -> ApiResult.Error(ApiErrorType.VALIDATION, fallback)
        in 500..599 -> ApiResult.Error(ApiErrorType.SERVER, "Server error ($code). Please retry.")
        else -> ApiResult.Error(ApiErrorType.UNKNOWN, fallback)
    }
}
