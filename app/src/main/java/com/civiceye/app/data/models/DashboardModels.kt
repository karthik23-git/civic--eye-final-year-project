package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Period presets for Officer Dashboard summary and charts.
 * Custom date range uses [dateFrom]/[dateTo] in `yyyy-MM-dd` format.
 */
enum class DashboardPeriod(val apiValue: String, val label: String) {
    TODAY("today", "Today"),
    DAYS_7("7d", "7 days"),
    DAYS_30("30d", "30 days"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromApiValue(value: String?): DashboardPeriod =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: DAYS_30
    }
}

/**
 * Manual priorities assigned by officers in Module 6.
 * Default deadline suggestions: critical = 24 h, high = 3 days, medium = 7 days.
 *
 * TODO(Module 9 - AI Priority Prediction): Pre-select priority suggested by ML severity model.
 */
enum class ManualPriority(val apiValue: String, val label: String, val defaultDeadlineHours: Int) {
    LOW("low", "Low", 24 * 14),
    MEDIUM("medium", "Medium", 24 * 7),
    HIGH("high", "High", 24 * 3),
    CRITICAL("critical", "Critical", 24);

    companion object {
        fun fromApiValue(value: String?): ManualPriority? =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
    }
}

/** Summary KPI counts returned by GET /api/officer/dashboard/summary. */
@JsonClass(generateAdapter = true)
data class DashboardSummary(
    val total: Int = 0,
    @Json(name = "assigned_waiting") val assignedWaiting: Int = 0,
    @Json(name = "work_assigned") val workAssigned: Int = 0,
    @Json(name = "in_progress") val inProgress: Int = 0,
    @Json(name = "repaired_waiting_verification") val repairedWaitingVerification: Int = 0,
    val closed: Int = 0,
    val overdue: Int = 0,
    val critical: Int = 0,
    @Json(name = "average_resolution_hours") val averageResolutionHours: Double = 0.0,
    val period: String = DashboardPeriod.DAYS_30.apiValue,
)

/** Month-by-month performance breakdown shown inside Department Performance screen. */
@JsonClass(generateAdapter = true)
data class MonthlyPerformancePoint(
    val month: String,
    val resolved: Int,
    val overdue: Int,
    @Json(name = "avg_resolution_hours") val avgResolutionHours: Double,
    @Json(name = "resolution_rate") val resolutionRate: Double,
)

/** Department performance metrics returned by GET /api/officer/dashboard/performance. */
@JsonClass(generateAdapter = true)
data class DepartmentPerformance(
    @Json(name = "department_id") val departmentId: String,
    val name: String,
    val total: Int,
    val resolved: Int,
    val pending: Int,
    val overdue: Int,
    @Json(name = "avg_resolution_hours") val avgResolutionHours: Double,
    @Json(name = "resolution_rate") val resolutionRate: Double,
    val monthly: List<MonthlyPerformancePoint> = emptyList(),
)

/** Per-area complaint totals returned by GET /api/officer/dashboard/by-area. */
@JsonClass(generateAdapter = true)
data class AreaCount(
    val area: String,
    val total: Int,
    val pending: Int,
)

/** Per-category complaint totals returned by GET /api/officer/dashboard/by-category. */
@JsonClass(generateAdapter = true)
data class CategoryCount(
    val category: String,
    val total: Int,
)

/** Single date point for the received vs. resolved trend chart. */
@JsonClass(generateAdapter = true)
data class TrendPoint(
    val date: String,
    val received: Int,
    val resolved: Int,
)

/**
 * Field worker model returned by GET /api/officer/workers.
 * Privacy rule: [phone] is populated ONLY for officers of the same department (or admins).
 * We intentionally do NOT include "good/bad" labels — officers judge from raw counts.
 */
@JsonClass(generateAdapter = true)
data class Worker(
    val id: String,
    val name: String,
    val phone: String? = null,
    @Json(name = "department_id") val departmentId: String,
    @Json(name = "department_name") val departmentName: String = "",
    @Json(name = "is_available") val isAvailable: Boolean,
    @Json(name = "active_task_count") val activeTaskCount: Int = 0,
    @Json(name = "completed_count") val completedCount: Int = 0,
    @Json(name = "overdue_count") val overdueCount: Int = 0,
    @Json(name = "avg_completion_hours") val avgCompletionHours: Double = 0.0,
    @Json(name = "last_location_updated") val lastLocationUpdated: String? = null,
    @Json(name = "last_lat") val lastLat: Double? = null,
    @Json(name = "last_lng") val lastLng: Double? = null,
)

/** Task assignment record linking a complaint to a field worker. */
@JsonClass(generateAdapter = true)
data class Assignment(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "worker_id") val workerId: String,
    @Json(name = "worker_name") val workerName: String = "",
    @Json(name = "assigned_by") val assignedBy: String,
    val priority: String,
    val deadline: String,
    val instructions: String? = null,
    val status: String,
    @Json(name = "assigned_at") val assignedAt: String,
    @Json(name = "reassigned_from") val reassignedFrom: String? = null,
    @Json(name = "reassign_reason") val reassignReason: String? = null,
)

/** Immutable audit entry for assignment, reassignment, deadline, and priority edits. */
@JsonClass(generateAdapter = true)
data class AssignmentHistoryItem(
    val id: String,
    @Json(name = "assignment_id") val assignmentId: String,
    @Json(name = "complaint_id") val complaintId: String,
    val action: String,
    @Json(name = "changed_by_name") val changedByName: String,
    @Json(name = "changed_by_role") val changedByRole: String,
    val remarks: String? = null,
    @Json(name = "created_at") val createdAt: String,
)

/**
 * Privacy-safe complaint item for Officer Dashboard / All Complaints / Details.
 * Citizen phone number and email are intentionally EXCLUDED.
 */
@JsonClass(generateAdapter = true)
data class DashboardComplaint(
    val id: String,
    @Json(name = "complaint_code") val complaintCode: String,
    @Json(name = "citizen_name") val citizenName: String = "Citizen",
    @Json(name = "citizen_category") val citizenCategory: String,
    @Json(name = "final_category") val finalCategory: String,
    @Json(name = "ai_category") val aiCategory: String? = null,
    @Json(name = "ai_confidence") val aiConfidence: Float? = null,
    @Json(name = "needs_manual_review") val needsManualReview: Boolean = false,
    @Json(name = "department_id") val departmentId: String,
    @Json(name = "department_name") val departmentName: String,
    val status: String,
    val priority: String? = null,
    val area: String,
    val district: String,
    val latitude: Double,
    val longitude: Double,
    val description: String,
    @Json(name = "photo_urls") val photoUrls: List<String> = emptyList(),
    @Json(name = "annotated_photo_url") val annotatedPhotoUrl: String? = null,
    @Json(name = "created_at") val createdAt: String,
    @Json(name = "updated_at") val updatedAt: String,
    @Json(name = "worker_id") val workerId: String? = null,
    @Json(name = "worker_name") val workerName: String? = null,
    @Json(name = "assignment_id") val assignmentId: String? = null,
    val deadline: String? = null,
    val instructions: String? = null,
    @Json(name = "is_overdue") val isOverdue: Boolean = false,
    @Json(name = "latest_worker_issue") val latestWorkerIssue: String? = null,
) {
    val complaintStatus: ComplaintStatus
        get() = ComplaintStatus.fromApiValue(status)

    val manualPriority: ManualPriority?
        get() = ManualPriority.fromApiValue(priority)
}

@JsonClass(generateAdapter = true)
data class DashboardComplaintListResponse(
    val items: List<DashboardComplaint>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
)

@JsonClass(generateAdapter = true)
data class DashboardComplaintDetail(
    val complaint: DashboardComplaint,
    val assignment: Assignment? = null,
    val worker: Worker? = null,
    val history: List<ComplaintHistoryItem> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class WorkerDetailResponse(
    val worker: Worker,
    @Json(name = "current_tasks") val currentTasks: List<DashboardComplaint> = emptyList(),
    @Json(name = "completed_tasks") val completedTasks: List<DashboardComplaint> = emptyList(),
)

/** Combined payload cached read-only in Room for offline dashboard viewing. */
@JsonClass(generateAdapter = true)
data class DashboardSnapshot(
    val summary: DashboardSummary,
    val trend: List<TrendPoint>,
    @Json(name = "by_area") val byArea: List<AreaCount>,
    @Json(name = "by_category") val byCategory: List<CategoryCount>,
    val performance: List<DepartmentPerformance>,
    @Json(name = "attention_items") val attentionItems: List<DashboardComplaint>,
    @Json(name = "cached_at") val cachedAt: String,
)

// ---- Request DTOs ----

@JsonClass(generateAdapter = true)
data class AssignWorkerRequest(
    @Json(name = "worker_id") val workerId: String,
    val priority: String,
    val deadline: String,
    val instructions: String? = null,
)

@JsonClass(generateAdapter = true)
data class ReassignWorkerRequest(
    @Json(name = "worker_id") val newWorkerId: String,
    val reason: String,
)

@JsonClass(generateAdapter = true)
data class UpdateDeadlineRequest(
    val deadline: String,
    val reason: String,
)

@JsonClass(generateAdapter = true)
data class UpdatePriorityRequest(
    val priority: String,
    val remarks: String? = null,
)

@JsonClass(generateAdapter = true)
data class BulkAssignRequest(
    @Json(name = "complaint_ids") val complaintIds: List<String>,
    @Json(name = "worker_id") val workerId: String,
    val priority: String,
    val deadline: String,
    val instructions: String? = null,
)

@JsonClass(generateAdapter = true)
data class BulkAssignResponse(
    @Json(name = "assigned_count") val assignedCount: Int,
    @Json(name = "skipped_ids") val skippedIds: List<String> = emptyList(),
)
