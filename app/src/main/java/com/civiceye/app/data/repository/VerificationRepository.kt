package com.civiceye.app.data.repository

import com.civiceye.app.data.models.AiVerification
import com.civiceye.app.data.models.ChecklistItem
import com.civiceye.app.data.models.CitizenConfirmAnswer
import com.civiceye.app.data.models.CitizenConfirmation
import com.civiceye.app.data.models.CitizenRepairResponse
import com.civiceye.app.data.models.VerificationConfig
import com.civiceye.app.data.models.VerificationDashboardStats
import com.civiceye.app.data.models.VerificationDecision
import com.civiceye.app.data.models.VerificationDetailResponse
import com.civiceye.app.data.models.VerificationQueueResponse
import com.civiceye.app.data.models.ApiResult
import java.io.File

/** Metadata wrapper exposing Room read-only offline cache state for Module 11 views. */
data class VerificationFetchResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
)

/** Filter state kept in ViewModel across rotation and backgrounding. */
data class VerificationQueueFilters(
    val category: String? = null,
    val area: String? = null,
    val worker: String? = null,
    val aiVerdict: String? = null,
    val overdueOnly: Boolean = false,
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val sort: String = "waiting_desc",
) {
    val activeCount: Int
        get() = listOfNotNull(
            category?.takeIf { it.isNotBlank() },
            area?.takeIf { it.isNotBlank() },
            worker?.takeIf { it.isNotBlank() },
            aiVerdict?.takeIf { it.isNotBlank() },
            dateFrom?.takeIf { it.isNotBlank() },
            dateTo?.takeIf { it.isNotBlank() },
        ).size + if (overdueOnly) 1 else 0

    fun toCacheKey(): String = listOf(
        category.orEmpty(),
        area.orEmpty(),
        worker.orEmpty(),
        aiVerdict.orEmpty(),
        overdueOnly.toString(),
        dateFrom.orEmpty(),
        dateTo.orEmpty(),
        sort,
    ).joinToString("|")
}

/**
 * Contract for Module 11 (Repair Verification System), implemented by
 * [FakeVerificationRepository] (`USE_MOCK_API = true`) and [RemoteVerificationRepository].
 */
interface VerificationRepository {
    suspend fun getVerificationQueue(
        filters: VerificationQueueFilters = VerificationQueueFilters(),
        page: Int = 1,
        pageSize: Int = 12,
    ): ApiResult<VerificationFetchResult<VerificationQueueResponse>>

    suspend fun getVerificationDetail(
        complaintId: String,
    ): ApiResult<VerificationFetchResult<VerificationDetailResponse>>

    suspend fun verifyRepair(
        complaintId: String,
        checklist: List<ChecklistItem>,
        remarks: String? = null,
        markSiteInspection: Boolean = false,
        officerCheckedPhotos: Boolean = false,
    ): ApiResult<VerificationDecision>

    suspend fun sendBackForRework(
        complaintId: String,
        reason: String,
        photoFile: File? = null,
    ): ApiResult<VerificationDecision>

    suspend fun rerunAiVerification(
        complaintId: String,
    ): ApiResult<AiVerification>

    suspend fun getCitizenRepairView(
        complaintId: String,
    ): ApiResult<VerificationFetchResult<CitizenRepairResponse>>

    suspend fun submitCitizenConfirmation(
        complaintId: String,
        answer: CitizenConfirmAnswer,
        note: String? = null,
        photos: List<File> = emptyList(),
    ): ApiResult<CitizenConfirmation>

    /** Flushes offline-queued citizen confirmations once internet returns (called by WorkManager). */
    suspend fun flushPendingConfirmations(): Int

    suspend fun getDashboardStats(): VerificationDashboardStats

    /** Plain verification outcome label ("Verified" / "Rework") for Worker History (no AI ratings). */
    suspend fun getWorkerOutcomeMap(): Map<String, String>

    suspend fun getVerificationConfig(): ApiResult<VerificationConfig>

    suspend fun updateVerificationConfig(config: VerificationConfig): ApiResult<VerificationConfig>

    suspend fun clearCache()

    // Debug/demo helper (no-op in RemoteVerificationRepository)
    suspend fun simulateConflictOnNextAction(complaintId: String) {}
}
