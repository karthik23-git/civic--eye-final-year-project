package com.civiceye.app.data.repository

import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.CheckDuplicatesResponse
import com.civiceye.app.data.models.ComplaintDuplicatesResponse
import com.civiceye.app.data.models.DuplicateCandidate
import com.civiceye.app.data.models.DuplicateConfig
import com.civiceye.app.data.models.DuplicateDashboardStats
import com.civiceye.app.data.models.DuplicateGroup
import com.civiceye.app.data.models.DuplicateQueueResponse
import com.civiceye.app.data.models.MapDuplicateGroupInfo
import com.civiceye.app.data.models.SupportReport
import java.io.File

/** Metadata wrapper exposing Room read-only offline cache status for Module 10 views. */
data class DuplicateFetchResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
)

/** Filter state kept in ViewModel across rotation and backgrounding. */
data class DuplicateQueueFilters(
    val confidenceLevel: String? = null,
    val category: String? = null,
    val area: String? = null,
    val status: String? = "suggested",
) {
    val activeCount: Int
        get() = listOfNotNull(
            confidenceLevel?.takeIf { it.isNotBlank() },
            category?.takeIf { it.isNotBlank() },
            area?.takeIf { it.isNotBlank() },
            status?.takeIf { it.isNotBlank() },
        ).size

    fun toCacheKey(): String = listOf(
        confidenceLevel.orEmpty(),
        category.orEmpty(),
        area.orEmpty(),
        status.orEmpty(),
    ).joinToString("|")
}

/**
 * Contract for Module 10 (Duplicate Complaint Detection), implemented by
 * [FakeDuplicateRepository] (`USE_MOCK_API = true`) and [RemoteDuplicateRepository].
 */
interface DuplicateRepository {
    suspend fun checkDuplicates(
        categoryId: String,
        latitude: Double,
        longitude: Double,
        imageFile: File? = null,
    ): ApiResult<CheckDuplicatesResponse>

    suspend fun addSupport(
        mainId: String,
        note: String?,
        latitude: Double,
        longitude: Double,
        photos: List<File> = emptyList(),
    ): ApiResult<SupportReport>

    suspend fun getSupportedComplaintIds(): Set<String>

    suspend fun getComplaintDuplicates(
        complaintId: String,
    ): ApiResult<DuplicateFetchResult<ComplaintDuplicatesResponse>>

    suspend fun getOfficerDuplicates(
        filters: DuplicateQueueFilters = DuplicateQueueFilters(),
        page: Int = 1,
        pageSize: Int = 10,
    ): ApiResult<DuplicateFetchResult<DuplicateQueueResponse>>

    suspend fun getCandidateById(candidateId: String): ApiResult<DuplicateFetchResult<DuplicateCandidate>>

    suspend fun confirmDuplicate(candidateId: String): ApiResult<DuplicateGroup>

    suspend fun rejectDuplicate(
        candidateId: String,
        reason: String? = null,
    ): ApiResult<DuplicateCandidate>

    suspend fun unlinkComplaint(
        complaintId: String,
        reason: String,
    ): ApiResult<DuplicateGroup>

    suspend fun chooseMainComplaint(
        candidateId: String,
        newMainComplaintId: String,
        reason: String? = null,
    ): ApiResult<DuplicateGroup>

    suspend fun getDuplicateGroup(mainId: String): ApiResult<DuplicateFetchResult<DuplicateGroup>>

    suspend fun getDashboardStats(): DuplicateDashboardStats

    suspend fun getMapGroupInfo(complaintId: String): MapDuplicateGroupInfo?

    suspend fun getAllMapGroups(): Map<String, MapDuplicateGroupInfo>

    suspend fun getDuplicateConfig(): ApiResult<DuplicateConfig>

    suspend fun updateDuplicateConfig(config: DuplicateConfig): ApiResult<DuplicateConfig>

    suspend fun clearCache()

    // Debug/demo helpers (no-op in RemoteDuplicateRepository)
    suspend fun simulateConflictOnNextAction(targetId: String) {}
}
