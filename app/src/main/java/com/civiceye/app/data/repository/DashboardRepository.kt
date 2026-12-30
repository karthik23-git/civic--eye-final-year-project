package com.civiceye.app.data.repository

import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AssignmentHistoryItem
import com.civiceye.app.data.models.BulkAssignResponse
import com.civiceye.app.data.models.DashboardComplaintDetail
import com.civiceye.app.data.models.DashboardComplaintListResponse
import com.civiceye.app.data.models.DashboardPeriod
import com.civiceye.app.data.models.DashboardSnapshot
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.data.models.Worker
import com.civiceye.app.data.models.WorkerDetailResponse

/** Wraps dashboard responses with offline cache status so UI locks write actions gracefully. */
data class DashboardFetchResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
)

/** Filter state persisted in ViewModel across rotation and backgrounding (Screen 2). */
data class DashboardComplaintFilters(
    val status: String? = null,
    val category: String? = null,
    val area: String? = null,
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val priority: String? = null,
    val workerId: String? = null,
    val overdueOnly: Boolean? = null,
    val hasWorker: Boolean? = null,
    val search: String = "",
    val sort: OfficerSortOption = OfficerSortOption.NEWEST,
) {
    val activeCount: Int
        get() = listOfNotNull(
            status?.takeIf { it.isNotBlank() },
            category?.takeIf { it.isNotBlank() },
            area?.takeIf { it.isNotBlank() },
            dateFrom?.takeIf { it.isNotBlank() },
            dateTo?.takeIf { it.isNotBlank() },
            priority?.takeIf { it.isNotBlank() },
            workerId?.takeIf { it.isNotBlank() },
        ).size + (if (overdueOnly == true) 1 else 0) + (if (hasWorker != null) 1 else 0)
}

/**
 * Contract for Module 6 (Government Officer Dashboard & Worker Assignment).
 * Bound to [FakeDashboardRepository] or [RemoteDashboardRepository] via `BuildConfig.USE_MOCK_API`.
 */
interface DashboardRepository {
    suspend fun getDashboardSnapshot(
        period: DashboardPeriod,
        dateFrom: String? = null,
        dateTo: String? = null,
    ): ApiResult<DashboardFetchResult<DashboardSnapshot>>

    suspend fun getComplaints(
        filters: DashboardComplaintFilters,
        page: Int = 1,
        pageSize: Int = 8,
    ): ApiResult<DashboardFetchResult<DashboardComplaintListResponse>>

    suspend fun getComplaintDetail(id: String): ApiResult<DashboardFetchResult<DashboardComplaintDetail>>

    suspend fun getWorkers(
        availableOnly: Boolean = false,
        search: String = "",
    ): ApiResult<DashboardFetchResult<List<Worker>>>

    suspend fun getWorkerDetail(workerId: String): ApiResult<DashboardFetchResult<WorkerDetailResponse>>

    suspend fun assignWorker(
        complaintId: String,
        workerId: String,
        priority: ManualPriority,
        deadlineIso: String,
        instructions: String?,
    ): ApiResult<DashboardComplaintDetail>

    suspend fun reassignWorker(
        assignmentId: String,
        newWorkerId: String,
        reason: String,
    ): ApiResult<DashboardComplaintDetail>

    suspend fun updateDeadline(
        assignmentId: String,
        newDeadlineIso: String,
        reason: String,
    ): ApiResult<DashboardComplaintDetail>

    suspend fun updatePriority(
        assignmentId: String,
        newPriority: ManualPriority,
        remarks: String?,
    ): ApiResult<DashboardComplaintDetail>

    suspend fun bulkAssign(
        complaintIds: List<String>,
        workerId: String,
        priority: ManualPriority,
        deadlineIso: String,
        instructions: String?,
    ): ApiResult<BulkAssignResponse>

    suspend fun getAssignmentHistory(assignmentId: String): ApiResult<List<AssignmentHistoryItem>>

    /** Clears all cached dashboard snapshots and workers on logout. */
    suspend fun clearDashboardCache()

    /** Debug helpers for verifying 409 conflicts and Module 7 worker-issue alerts in mock mode. */
    suspend fun simulateConflictOnNextAction(complaintId: String) {}
    suspend fun simulateWorkerIssue(complaintId: String, issueText: String) {}
}
