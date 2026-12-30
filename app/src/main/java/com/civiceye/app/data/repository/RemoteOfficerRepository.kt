package com.civiceye.app.data.repository

import com.civiceye.app.data.api.OfficerApiService
import com.civiceye.app.data.local.DepartmentEntity
import com.civiceye.app.data.local.OfficerComplaintDao
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ApproveComplaintRequest
import com.civiceye.app.data.models.ComplaintHistoryItem
import com.civiceye.app.data.models.Department
import com.civiceye.app.data.models.OfficerComplaintDetail
import com.civiceye.app.data.models.OfficerComplaintListResponse
import com.civiceye.app.data.models.RejectComplaintRequest
import com.civiceye.app.data.models.RejectionReason
import com.civiceye.app.data.models.RerouteComplaintRequest
import com.civiceye.app.data.models.StartReviewRequest
import com.civiceye.app.data.models.UpsertCategoryRequest
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.Moshi
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real Retrofit implementation for Module 5 (`USE_MOCK_API = false`).
 * Caches queue reads in Room for read-only offline viewing and blocks mutations offline.
 */
@Singleton
class RemoteOfficerRepository @Inject constructor(
    private val apiService: OfficerApiService,
    private val officerDao: OfficerComplaintDao,
    private val tokenStorage: SecureTokenStorage,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : OfficerRepository {

    override suspend fun getComplaints(
        filters: OfficerFilterState,
        page: Int,
        pageSize: Int,
    ): ApiResult<OfficerFetchResult<OfficerComplaintListResponse>> {
        val userId = tokenStorage.getUser()?.id.orEmpty()
        if (!networkUtils.isConnected()) {
            val cached = officerDao.getForUser(userId).map { with(OfficerEntityMappers) { it.toModel(moshi) } }
            return ApiResult.Success(
                OfficerFetchResult(
                    data = OfficerComplaintListResponse(cached, 1, cached.size, cached.size, false),
                    fromCache = true,
                    offlineMessage = "Offline — showing cached queue (read-only). Needs internet to take actions.",
                ),
            )
        }
        return try {
            val resp = apiService.getComplaints(
                status = filters.status,
                category = filters.categoryId,
                area = filters.area,
                dateFrom = filters.dateFrom,
                dateTo = filters.dateTo,
                needsManualReview = filters.needsManualReviewOnly.takeIf { it },
                search = filters.search.takeIf { it.isNotBlank() },
                sort = filters.sort.apiValue,
                page = page,
                pageSize = pageSize,
            )
            if (resp.isSuccessful && resp.body() != null) {
                val body = resp.body()!!
                officerDao.upsertAll(body.items.map { with(OfficerEntityMappers) { it.toEntity(moshi, userId) } })
                ApiResult.Success(OfficerFetchResult(body))
            } else {
                parseHttpError(resp.code(), resp.errorBody()?.string())
            }
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to reach server. Check your connection.")
        }
    }

    override suspend fun getComplaintDetail(id: String): ApiResult<OfficerFetchResult<OfficerComplaintDetail>> {
        val userId = tokenStorage.getUser()?.id.orEmpty()
        if (!networkUtils.isConnected()) {
            val entity = officerDao.getById(id, userId)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline and complaint not cached yet.")
            val history = officerDao.getHistory(id).map { with(OfficerEntityMappers) { it.toModel() } }
            return ApiResult.Success(
                OfficerFetchResult(
                    data = OfficerComplaintDetail(with(OfficerEntityMappers) { entity.toModel(moshi) }, history),
                    fromCache = true,
                    offlineMessage = "Offline — read-only view. Needs internet to approve, reject, or reroute.",
                ),
            )
        }
        return try {
            val resp = apiService.getComplaintDetail(id)
            if (resp.isSuccessful && resp.body() != null) {
                val detail = resp.body()!!
                officerDao.upsert(with(OfficerEntityMappers) { detail.complaint.toEntity(moshi, userId) })
                officerDao.upsertHistory(detail.history.map { with(OfficerEntityMappers) { it.toEntity() } })
                ApiResult.Success(OfficerFetchResult(detail))
            } else {
                parseHttpError(resp.code(), resp.errorBody()?.string())
            }
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to load complaint details.")
        }
    }

    override suspend fun startReview(id: String): ApiResult<OfficerComplaintDetail> =
        mutate("Needs internet to start review.") { apiService.startReview(id, StartReviewRequest()) }

    override suspend fun approveComplaint(
        id: String,
        finalCategoryId: String,
        departmentId: String,
        remarks: String?,
    ): ApiResult<OfficerComplaintDetail> =
        mutate("Needs internet to approve complaints.") {
            apiService.approveComplaint(id, ApproveComplaintRequest(finalCategoryId, departmentId, remarks))
        }

    override suspend fun rejectComplaint(
        id: String,
        reason: RejectionReason,
        remarks: String,
    ): ApiResult<OfficerComplaintDetail> =
        mutate("Needs internet to reject complaints.") {
            apiService.rejectComplaint(id, RejectComplaintRequest(reason.apiValue, remarks.trim()))
        }

    override suspend fun rerouteComplaint(
        id: String,
        targetDepartmentId: String,
        reason: String,
    ): ApiResult<OfficerComplaintDetail> =
        mutate("Needs internet to reroute complaints.") {
            apiService.rerouteComplaint(id, RerouteComplaintRequest(targetDepartmentId, reason.trim()))
        }

    override suspend fun getComplaintHistory(id: String): ApiResult<List<ComplaintHistoryItem>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Success(officerDao.getHistory(id).map { with(OfficerEntityMappers) { it.toModel() } })
        }
        return try {
            val resp = apiService.getComplaintHistory(id)
            if (resp.isSuccessful && resp.body() != null) {
                val list = resp.body()!!
                officerDao.upsertHistory(list.map { with(OfficerEntityMappers) { it.toEntity() } })
                ApiResult.Success(list)
            } else {
                parseHttpError(resp.code(), resp.errorBody()?.string())
            }
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to load history.")
        }
    }

    override suspend fun getDepartments(): ApiResult<List<Department>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Success(officerDao.getDepartments().map { Department(it.id, it.name) })
        }
        return try {
            val resp = apiService.getDepartments()
            if (resp.isSuccessful && resp.body() != null) {
                val list = resp.body()!!
                officerDao.upsertDepartments(list.map { DepartmentEntity(it.id, it.name) })
                ApiResult.Success(list)
            } else {
                parseHttpError(resp.code(), resp.errorBody()?.string())
            }
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to load departments.")
        }
    }

    override suspend fun getAdminCategories(): ApiResult<List<AdminCategory>> {
        return try {
            val resp = apiService.getAdminCategories()
            if (resp.isSuccessful && resp.body() != null) ApiResult.Success(resp.body()!!)
            else parseHttpError(resp.code(), resp.errorBody()?.string())
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to load categories.")
        }
    }

    override suspend fun createCategory(
        name: String,
        departmentId: String,
        isActive: Boolean,
    ): ApiResult<AdminCategory> {
        return try {
            val resp = apiService.createCategory(UpsertCategoryRequest(name.trim(), departmentId, isActive))
            if (resp.isSuccessful && resp.body() != null) ApiResult.Success(resp.body()!!)
            else parseHttpError(resp.code(), resp.errorBody()?.string())
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to create category.")
        }
    }

    override suspend fun updateCategory(
        id: String,
        name: String,
        departmentId: String,
        isActive: Boolean,
    ): ApiResult<AdminCategory> {
        return try {
            val resp = apiService.updateCategory(id, UpsertCategoryRequest(name.trim(), departmentId, isActive))
            if (resp.isSuccessful && resp.body() != null) ApiResult.Success(resp.body()!!)
            else parseHttpError(resp.code(), resp.errorBody()?.string())
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to update category.")
        }
    }

    override suspend fun clearOfficerCache() {
        officerDao.clearComplaints()
        officerDao.clearHistory()
        officerDao.clearDepartments()
    }

    private suspend fun mutate(
        offlineError: String,
        call: suspend () -> retrofit2.Response<OfficerComplaintDetail>,
    ): ApiResult<OfficerComplaintDetail> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, offlineError)
        val userId = tokenStorage.getUser()?.id.orEmpty()
        return try {
            val resp = call()
            if (resp.isSuccessful && resp.body() != null) {
                val detail = resp.body()!!
                officerDao.upsert(with(OfficerEntityMappers) { detail.complaint.toEntity(moshi, userId) })
                officerDao.upsertHistory(detail.history.map { with(OfficerEntityMappers) { it.toEntity() } })
                ApiResult.Success(detail)
            } else {
                parseHttpError(resp.code(), resp.errorBody()?.string())
            }
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error while saving decision.")
        }
    }

    private fun parseHttpError(code: Int, rawBody: String?): ApiResult.Error {
        val message = try {
            val json = rawBody?.let { JSONObject(it) }
            json?.optString("detail")?.takeIf { it.isNotBlank() }
                ?: json?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } ?: when (code) {
            403 -> "This complaint belongs to another department."
            404 -> "Complaint not found."
            409 -> "Another officer already updated this complaint. Refreshing latest data."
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
