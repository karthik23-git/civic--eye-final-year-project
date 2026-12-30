package com.civiceye.app.data.repository

import com.civiceye.app.data.api.PriorityApiService
import com.civiceye.app.data.local.PriorityCacheDao
import com.civiceye.app.data.local.PriorityPredictionEntity
import com.civiceye.app.data.local.PriorityQueueCacheEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.OverridePriorityRequest
import com.civiceye.app.data.models.PriorityConfig
import com.civiceye.app.data.models.PriorityHistoryEntry
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityOverridesResponse
import com.civiceye.app.data.models.PriorityPrediction
import com.civiceye.app.data.models.PriorityQueueResponse
import com.civiceye.app.data.models.PriorityRecommendation
import com.civiceye.app.data.models.UpdatePriorityConfigRequest
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.PriorityRules
import com.squareup.moshi.Moshi
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Retrofit-backed repository for Module 9 (`USE_MOCK_API = false`).
 * Caches priority predictions and queue pages in Room for read-only offline viewing.
 */
@Singleton
class RemotePriorityRepository @Inject constructor(
    private val api: PriorityApiService,
    private val cacheDao: PriorityCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : PriorityRepository {

    private val predictionAdapter = moshi.adapter(PriorityPrediction::class.java)
    private val queueAdapter = moshi.adapter(PriorityQueueResponse::class.java)

    override suspend fun getComplaintPriority(complaintId: String): ApiResult<PriorityFetchResult<PriorityPrediction>> {
        val user = tokenStorage.getUser()
        val viewerId = user?.id ?: "anon"
        val role = user?.userRole ?: UserRole.CITIZEN
        val cacheKey = "${viewerId}_$complaintId"

        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getPrediction(cacheKey)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached priority available.")
            val decoded = runCatching { predictionAdapter.fromJson(cached.predictionJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached priority.")
            val safe = if (role == UserRole.CITIZEN || role == UserRole.WORKER) PriorityRules.toCitizenView(decoded) else decoded
            return ApiResult.Success(
                PriorityFetchResult(
                    data = safe,
                    fromCache = true,
                    offlineMessage = "Offline — showing cached priority (read-only). Needs internet to confirm or override.",
                ),
            )
        }

        return try {
            val res = api.getComplaintPriority(complaintId)
            val body = res.body()
            if (res.isSuccessful && body != null) {
                val safe = if (role == UserRole.CITIZEN || role == UserRole.WORKER) PriorityRules.toCitizenView(body) else body
                cacheDao.upsertPrediction(
                    PriorityPredictionEntity(
                        cacheKey = cacheKey,
                        viewerUserId = viewerId,
                        complaintId = complaintId,
                        predictionJson = predictionAdapter.toJson(safe),
                    ),
                )
                ApiResult.Success(PriorityFetchResult(safe))
            } else {
                mapHttpError(res.code(), "Could not load priority prediction.")
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading priority prediction.")
        }
    }

    override suspend fun getPriorityHistory(complaintId: String): List<PriorityHistoryEntry> = emptyList()

    override suspend fun confirmPriority(complaintId: String): ApiResult<PriorityPrediction> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to confirm priority.")
        }
        return try {
            val res = api.confirmPriority(complaintId)
            val body = res.body()
            if (res.isSuccessful && body != null) ApiResult.Success(body)
            else mapHttpError(res.code(), "Could not confirm priority.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to confirm priority.")
        }
    }

    override suspend fun overridePriority(
        complaintId: String,
        newLevel: PriorityLevel,
        reason: String,
    ): ApiResult<PriorityPrediction> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to override priority.")
        }
        PriorityRules.validateOverride(reason)?.let {
            return ApiResult.Error(ApiErrorType.VALIDATION, it)
        }
        return try {
            val res = api.overridePriority(complaintId, OverridePriorityRequest(newLevel.apiValue, reason.trim()))
            val body = res.body()
            if (res.isSuccessful && body != null) ApiResult.Success(body)
            else mapHttpError(res.code(), "Could not override priority.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to override priority.")
        }
    }

    override suspend fun getPriorityQueue(
        filters: PriorityQueueFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<PriorityFetchResult<PriorityQueueResponse>> {
        val viewerId = tokenStorage.getUser()?.id ?: "anon"
        val cacheKey = "${viewerId}_${filters.toCacheKey()}_p$page"
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getQueue(cacheKey)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached priority queue yet.")
            val decoded = runCatching { queueAdapter.fromJson(cached.responseJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached priority queue.")
            return ApiResult.Success(
                PriorityFetchResult(
                    data = decoded,
                    fromCache = true,
                    offlineMessage = "Offline — showing cached priority queue (read-only).",
                ),
            )
        }
        return try {
            val res = api.getPriorityQueue(
                level = filters.level,
                category = filters.category,
                area = filters.area,
                status = filters.status,
                needsConfirmation = if (filters.needsConfirmationOnly) true else null,
                page = page,
                pageSize = pageSize,
            )
            val body = res.body()
            if (res.isSuccessful && body != null) {
                cacheDao.upsertQueue(
                    PriorityQueueCacheEntity(
                        cacheKey = cacheKey,
                        viewerUserId = viewerId,
                        responseJson = queueAdapter.toJson(body),
                    ),
                )
                ApiResult.Success(PriorityFetchResult(body))
            } else {
                mapHttpError(res.code(), "Could not load priority queue.")
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading priority queue.")
        }
    }

    override suspend fun getRecommendations(): ApiResult<PriorityFetchResult<List<PriorityRecommendation>>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Offline — cannot refresh recommendations.")
        }
        return try {
            val res = api.getRecommendations()
            val body = res.body()
            if (res.isSuccessful && body != null) ApiResult.Success(PriorityFetchResult(body))
            else mapHttpError(res.code(), "Could not load priority recommendations.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading recommendations.")
        }
    }

    override suspend fun getCriticalComplaintCount(): Int =
        (getPriorityQueue(PriorityQueueFilters(level = PriorityLevel.CRITICAL.apiValue), 1, 1) as? ApiResult.Success)
            ?.data?.data?.total ?: 0

    override suspend fun getPriorityConfig(): ApiResult<PriorityConfig> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return try {
            val res = api.getPriorityConfig()
            val body = res.body()
            if (res.isSuccessful && body != null) ApiResult.Success(body)
            else mapHttpError(res.code(), "Could not load priority config.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading config.")
        }
    }

    override suspend fun updatePriorityConfig(config: PriorityConfig): ApiResult<PriorityConfig> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        PriorityRules.validateConfig(config)?.let { return ApiResult.Error(ApiErrorType.VALIDATION, it) }
        return try {
            val res = api.updatePriorityConfig(UpdatePriorityConfigRequest(config.factors, config.thresholds))
            val body = res.body()
            if (res.isSuccessful && body != null) ApiResult.Success(body)
            else mapHttpError(res.code(), "Could not save priority config.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error saving config.")
        }
    }

    override suspend fun getOverrides(): ApiResult<PriorityOverridesResponse> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return try {
            val res = api.getOverrides()
            val body = res.body()
            if (res.isSuccessful && body != null) ApiResult.Success(body)
            else mapHttpError(res.code(), "Could not load overrides.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading overrides.")
        }
    }

    override suspend fun clearCache() {
        cacheDao.clearPredictions()
        cacheDao.clearQueues()
    }

    private fun mapHttpError(code: Int, fallback: String): ApiResult.Error = when (code) {
        401, 403 -> ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Access denied or session expired.")
        404 -> ApiResult.Error(ApiErrorType.NOT_FOUND, "Priority prediction not found.")
        409 -> ApiResult.Error(ApiErrorType.CONFLICT, "Another officer updated this priority first. Refreshing latest data.")
        else -> ApiResult.Error(ApiErrorType.UNKNOWN, "$fallback (HTTP $code)")
    }
}
