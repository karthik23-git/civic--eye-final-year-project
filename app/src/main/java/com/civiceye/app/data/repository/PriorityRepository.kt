package com.civiceye.app.data.repository

import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.PriorityConfig
import com.civiceye.app.data.models.PriorityHistoryEntry
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityOverridesResponse
import com.civiceye.app.data.models.PriorityPrediction
import com.civiceye.app.data.models.PriorityQueueResponse
import com.civiceye.app.data.models.PriorityRecommendation

/** Wrapper exposing offline Room cache metadata for Module 9 read-only views. */
data class PriorityFetchResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
)

/** Active filter state preserved in ViewModel across rotation and backgrounding. */
data class PriorityQueueFilters(
    val level: String? = null,
    val category: String? = null,
    val area: String? = null,
    val status: String? = null,
    val needsConfirmationOnly: Boolean = false,
) {
    val activeCount: Int
        get() = listOfNotNull(
            level?.takeIf { it.isNotBlank() },
            category?.takeIf { it.isNotBlank() },
            area?.takeIf { it.isNotBlank() },
            status?.takeIf { it.isNotBlank() },
        ).size + if (needsConfirmationOnly) 1 else 0

    fun toCacheKey(): String = listOf(
        level.orEmpty(),
        category.orEmpty(),
        area.orEmpty(),
        status.orEmpty(),
        needsConfirmationOnly.toString(),
    ).joinToString("|")
}

/**
 * Contract for Module 9 (AI Priority Prediction), implemented by [FakePriorityRepository]
 * when `USE_MOCK_API = true` and [RemotePriorityRepository] against the FastAPI backend.
 */
interface PriorityRepository {
    suspend fun getComplaintPriority(complaintId: String): ApiResult<PriorityFetchResult<PriorityPrediction>>
    suspend fun getPriorityHistory(complaintId: String): List<PriorityHistoryEntry>
    suspend fun confirmPriority(complaintId: String): ApiResult<PriorityPrediction>
    suspend fun overridePriority(
        complaintId: String,
        newLevel: PriorityLevel,
        reason: String,
    ): ApiResult<PriorityPrediction>

    suspend fun getPriorityQueue(
        filters: PriorityQueueFilters = PriorityQueueFilters(),
        page: Int = 1,
        pageSize: Int = 10,
    ): ApiResult<PriorityFetchResult<PriorityQueueResponse>>

    suspend fun getRecommendations(): ApiResult<PriorityFetchResult<List<PriorityRecommendation>>>
    suspend fun getCriticalComplaintCount(): Int

    suspend fun getPriorityConfig(): ApiResult<PriorityConfig>
    suspend fun updatePriorityConfig(config: PriorityConfig): ApiResult<PriorityConfig>
    suspend fun getOverrides(): ApiResult<PriorityOverridesResponse>

    suspend fun clearCache()

    // Debug/demo helpers (no-op in RemotePriorityRepository)
    suspend fun simulateConflictOnNextAction(complaintId: String) {}
    suspend fun simulateNewSignalRecalculation(complaintId: String, reason: String): ApiResult<PriorityPrediction>? = null
    suspend fun simulateFailedPrediction(complaintId: String) {}
}
