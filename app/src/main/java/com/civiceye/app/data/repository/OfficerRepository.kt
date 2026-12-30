package com.civiceye.app.data.repository

import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ComplaintHistoryItem
import com.civiceye.app.data.models.Department
import com.civiceye.app.data.models.OfficerComplaintDetail
import com.civiceye.app.data.models.OfficerComplaintListResponse
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.data.models.RejectionReason

/** Wraps API responses with cache state so screens can show an offline banner and lock actions. */
data class OfficerFetchResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
)

/** Filter parameters persisted in ViewModel across rotation and backgrounding. */
data class OfficerFilterState(
    val status: String? = null,
    val categoryId: String? = null,
    val area: String? = null,
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val needsManualReviewOnly: Boolean = false,
    val search: String = "",
    val sort: OfficerSortOption = OfficerSortOption.NEWEST,
) {
    val activeFilterCount: Int
        get() = listOfNotNull(
            categoryId?.takeIf { it.isNotBlank() },
            area?.takeIf { it.isNotBlank() },
            dateFrom?.takeIf { it.isNotBlank() },
            dateTo?.takeIf { it.isNotBlank() },
        ).size + if (needsManualReviewOnly) 1 else 0
}

/**
 * Repository contract for Module 5 (Smart Complaint Management + Admin Categories).
 * Swapped cleanly via `BuildConfig.USE_MOCK_API`.
 *
 * TODO(Module 6 - Assignment): Link approved/assigned complaints to worker task creation.
 * TODO(Module 9 - AI Priority): Fetch & display ML priority scores.
 * TODO(Module 10 - Duplicate Detection): Attach suspected duplicate clusters.
 * TODO(Module 11 - Repair Verification): Add verify/rework endpoints after workers mark repaired.
 */
interface OfficerRepository {
    suspend fun getComplaints(
        filters: OfficerFilterState,
        page: Int = 1,
        pageSize: Int = 6,
    ): ApiResult<OfficerFetchResult<OfficerComplaintListResponse>>

    suspend fun getComplaintDetail(id: String): ApiResult<OfficerFetchResult<OfficerComplaintDetail>>

    suspend fun startReview(id: String): ApiResult<OfficerComplaintDetail>

    suspend fun approveComplaint(
        id: String,
        finalCategoryId: String,
        departmentId: String,
        remarks: String?,
    ): ApiResult<OfficerComplaintDetail>

    suspend fun rejectComplaint(
        id: String,
        reason: RejectionReason,
        remarks: String,
    ): ApiResult<OfficerComplaintDetail>

    suspend fun rerouteComplaint(
        id: String,
        targetDepartmentId: String,
        reason: String,
    ): ApiResult<OfficerComplaintDetail>

    suspend fun getComplaintHistory(id: String): ApiResult<List<ComplaintHistoryItem>>

    suspend fun getDepartments(): ApiResult<List<Department>>

    // ---- Admin-only category <-> department mapping ----
    suspend fun getAdminCategories(): ApiResult<List<AdminCategory>>

    suspend fun createCategory(
        name: String,
        departmentId: String,
        isActive: Boolean = true,
    ): ApiResult<AdminCategory>

    suspend fun updateCategory(
        id: String,
        name: String,
        departmentId: String,
        isActive: Boolean,
    ): ApiResult<AdminCategory>

    /** Clears all cached officer complaints, history, and departments on logout. */
    suspend fun clearOfficerCache()

    /** Debug helpers for verifying 409 conflicts and live citizen withdrawal in mock mode. */
    suspend fun simulateConflictOnNextAction(id: String) {}
    suspend fun simulateWithdrawnByCitizen(id: String) {}
}
