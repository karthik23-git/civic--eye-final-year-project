package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Data models and DTOs for Module 12: Admin, Analytics & Reports.
 *
 * All statistics and PDF/Excel report files come from the FastAPI backend — never computed
 * locally as official metrics. Mock data carries `demo_mode = true` ("Demo data" badge).
 */

/** Period query keys accepted by GET /api/admin/analytics endpoints. */
enum class AdminAnalyticsPeriod(val apiValue: String, val label: String) {
    TODAY("today", "Today"),
    DAYS_7("7d", "7 days"),
    DAYS_30("30d", "30 days"),
    MONTHS_12("12m", "12 months"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromApiValue(value: String?): AdminAnalyticsPeriod =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: DAYS_30
    }
}

/** Report lifecycle status (always displayed with icon + text + color). */
enum class ReportStatus(val apiValue: String, val label: String) {
    QUEUED("queued", "Queued"),
    GENERATING("generating", "Generating"),
    READY("ready", "Ready"),
    FAILED("failed", "Failed");

    companion object {
        fun fromApiValue(value: String?): ReportStatus =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: QUEUED
    }
}

/** Report file format keys. */
enum class ReportFormat(val apiValue: String, val label: String, val mimeType: String, val extension: String) {
    PDF("pdf", "PDF", "application/pdf", "pdf"),
    XLSX(
        "xlsx",
        "Excel (XLSX)",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "xlsx",
    );

    companion object {
        fun fromApiValue(value: String?): ReportFormat =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: PDF
    }
}

/** Exact report type keys supported by POST /api/admin/reports. */
enum class ReportType(
    val apiValue: String,
    val label: String,
    val previewSummary: String,
) {
    MONTHLY_SUMMARY(
        "monthly_summary",
        "Monthly Summary",
        "Total, resolved, pending, critical, overdue, reopened, average resolution time, category & area counts, and trend. Excludes citizen emails & phones.",
    ),
    YEARLY_SUMMARY(
        "yearly_summary",
        "Yearly Summary",
        "12-month totals, resolution rate, category & area breakdown, and received-vs-resolved trend. Excludes citizen personal details.",
    ),
    DEPARTMENT_PERFORMANCE(
        "department_performance",
        "Department Performance",
        "Totals, resolution rate, overdue counts, average resolution time per department, and plain worker counts.",
    ),
    AREA_WISE_COMPLAINTS(
        "area_wise_complaints",
        "Area-wise Complaints",
        "Complaint codes, areas, open/resolved counts, and hotspot summaries with no citizen contact details.",
    ),
    CATEGORY_WISE(
        "category_wise",
        "Category-wise Breakdown",
        "Volume and resolution time split across civic issue categories.",
    ),
    RESOLUTION_TIME(
        "resolution_time",
        "Resolution Time",
        "Average created-to-closed hours by period, department, and category with stated definitions.",
    ),
    OVERDUE_COMPLAINTS(
        "overdue_complaints",
        "Overdue Complaints",
        "Active overdue complaint codes, area, department, age, and assigned worker name (admin only).",
    ),
    WORKER_PERFORMANCE(
        "worker_performance",
        "Worker Summary (Plain Counts)",
        "Admin-only plain completed/active/overdue counts by worker name without rankings or good/bad labels.",
    ),
    INFRASTRUCTURE_PROBLEM_REPORT(
        "infrastructure_problem_report",
        "Infrastructure Problem Report",
        "Most frequent problem types, most affected areas, and hotspots with map coordinates in the Excel sheet.",
    );

    companion object {
        fun fromApiValue(value: String?): ReportType =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: MONTHLY_SUMMARY
    }
}

@JsonClass(generateAdapter = true)
data class AdminSummary(
    @Json(name = "total_users") val totalUsers: Int = 0,
    val citizens: Int = 0,
    val officers: Int = 0,
    val workers: Int = 0,
    val admins: Int = 0,
    @Json(name = "active_users") val activeUsers: Int = 0,
    @Json(name = "total_complaints") val totalComplaints: Int = 0,
    val resolved: Int = 0,
    val pending: Int = 0,
    val critical: Int = 0,
    val overdue: Int = 0,
    val reopened: Int = 0,
    @Json(name = "average_resolution_hours") val averageResolutionHours: Double = 0.0,
    val period: String = AdminAnalyticsPeriod.DAYS_30.apiValue,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "demo_mode") val demoMode: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class UserAccount(
    val id: String,
    @Json(name = "full_name") val fullName: String,
    val email: String,
    val phone: String = "",
    val role: String,
    @Json(name = "department_id") val departmentId: String? = null,
    @Json(name = "department_name") val departmentName: String? = null,
    @Json(name = "is_active") val isActive: Boolean = true,
    @Json(name = "must_change_password") val mustChangePassword: Boolean = false,
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "last_login_at") val lastLoginAt: String? = null,
) {
    val userRole: UserRole get() = UserRole.fromApiValue(role)
}

@JsonClass(generateAdapter = true)
data class AdminUserListResponse(
    val items: List<UserAccount>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
)

@JsonClass(generateAdapter = true)
data class AdminDepartment(
    val id: String,
    val name: String,
    val description: String = "",
    @Json(name = "is_active") val isActive: Boolean = true,
    @Json(name = "officer_count") val officerCount: Int = 0,
    @Json(name = "worker_count") val workerCount: Int = 0,
    @Json(name = "complaint_count") val complaintCount: Int = 0,
    @Json(name = "open_complaint_count") val openComplaintCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class Permission(
    val key: String,
    val label: String,
    val description: String = "",
)

@JsonClass(generateAdapter = true)
data class RolePermissions(
    val role: String,
    @Json(name = "permission_keys") val permissionKeys: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AuditLogItem(
    val id: String,
    @Json(name = "actor_name") val actorName: String,
    @Json(name = "actor_role") val actorRole: String,
    val action: String,
    @Json(name = "entity_type") val entityType: String,
    @Json(name = "entity_id") val entityId: String,
    @Json(name = "old_value") val oldValue: String? = null,
    @Json(name = "new_value") val newValue: String? = null,
    @Json(name = "ip_address") val ipAddress: String? = null,
    @Json(name = "created_at") val createdAt: String = "",
)

@JsonClass(generateAdapter = true)
data class AuditLogResponse(
    val items: List<AuditLogItem>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
)

@JsonClass(generateAdapter = true)
data class ReportRequest(
    val id: String,
    val type: String,
    val format: String,
    val period: String,
    val filters: Map<String, String> = emptyMap(),
    val status: String,
    @Json(name = "file_url") val fileUrl: String? = null,
    @Json(name = "file_size") val fileSize: Long = 0L,
    @Json(name = "created_by") val createdBy: String = "",
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "expires_at") val expiresAt: String = "",
    @Json(name = "error_message") val errorMessage: String? = null,
    @Json(name = "local_file_path") val localFilePath: String? = null,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
) {
    val reportType: ReportType get() = ReportType.fromApiValue(type)
    val reportFormat: ReportFormat get() = ReportFormat.fromApiValue(format)
    val reportStatus: ReportStatus get() = ReportStatus.fromApiValue(status)
}

@JsonClass(generateAdapter = true)
data class AreaBreakdownItem(
    val area: String,
    val total: Int,
    val resolved: Int,
    val pending: Int,
)

@JsonClass(generateAdapter = true)
data class DepartmentBreakdownItem(
    @Json(name = "department_id") val departmentId: String,
    val name: String,
    val total: Int,
    val resolved: Int,
    val overdue: Int,
    @Json(name = "avg_resolution_hours") val avgResolutionHours: Double,
    @Json(name = "worker_count") val workerCount: Int,
)

@JsonClass(generateAdapter = true)
data class CategoryBreakdownItem(
    val category: String,
    val total: Int,
    val resolved: Int,
)

@JsonClass(generateAdapter = true)
data class ResolutionTimeBucket(
    val label: String,
    @Json(name = "avg_hours") val avgHours: Double,
    val count: Int,
)

@JsonClass(generateAdapter = true)
data class AiPerformanceStats(
    @Json(name = "detection_manual_review_count") val detectionManualReviewCount: Int = 0,
    @Json(name = "detection_total_count") val detectionTotalCount: Int = 0,
    @Json(name = "category_override_count") val categoryOverrideCount: Int = 0,
    @Json(name = "category_confirmed_count") val categoryConfirmedCount: Int = 0,
    @Json(name = "priority_override_count") val priorityOverrideCount: Int = 0,
    @Json(name = "priority_confirmed_count") val priorityConfirmedCount: Int = 0,
    @Json(name = "duplicate_confirmed_count") val duplicateConfirmedCount: Int = 0,
    @Json(name = "duplicate_rejected_count") val duplicateRejectedCount: Int = 0,
    @Json(name = "verification_agreed_count") val verificationAgreedCount: Int = 0,
    @Json(name = "verification_disagreed_count") val verificationDisagreedCount: Int = 0,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "demo_mode") val demoMode: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SystemSettings(
    @Json(name = "reopen_window_days") val reopenWindowDays: Int = 15,
    @Json(name = "confirm_window_days") val confirmWindowDays: Int = 15,
    @Json(name = "overdue_hours_critical") val overdueHoursCritical: Int = 24,
    @Json(name = "overdue_hours_high") val overdueHoursHigh: Int = 72,
    @Json(name = "overdue_hours_medium") val overdueHoursMedium: Int = 168,
    @Json(name = "report_expiry_days") val reportExpiryDays: Int = 7,
    @Json(name = "updated_by_name") val updatedByName: String = "System Default",
    @Json(name = "updated_at") val updatedAt: String = "",
)

@JsonClass(generateAdapter = true)
data class PasswordResetResult(
    @Json(name = "user_id") val userId: String,
    @Json(name = "temporary_password") val temporaryPassword: String,
    val message: String = "Shown once. User must change password at next login.",
)

// ---- Request DTOs ----

@JsonClass(generateAdapter = true)
data class CreateUserRequest(
    @Json(name = "full_name") val fullName: String,
    val email: String,
    val phone: String,
    val role: String,
    @Json(name = "department_id") val departmentId: String?,
    @Json(name = "temporary_password") val temporaryPassword: String,
)

@JsonClass(generateAdapter = true)
data class UpdateUserRequest(
    @Json(name = "full_name") val fullName: String,
    val phone: String,
    val role: String,
    @Json(name = "department_id") val departmentId: String?,
)

@JsonClass(generateAdapter = true)
data class UpdateUserStatusRequest(
    @Json(name = "is_active") val isActive: Boolean,
    val reason: String,
)

@JsonClass(generateAdapter = true)
data class CreateDepartmentRequest(
    val name: String,
    val description: String,
)

@JsonClass(generateAdapter = true)
data class UpdateDepartmentRequest(
    val name: String,
    val description: String,
)

@JsonClass(generateAdapter = true)
data class UpdateDepartmentStatusRequest(
    @Json(name = "is_active") val isActive: Boolean,
)

@JsonClass(generateAdapter = true)
data class UpdateRolePermissionsRequest(
    @Json(name = "permission_keys") val permissionKeys: List<String>,
)

@JsonClass(generateAdapter = true)
data class CreateReportRequest(
    val type: String,
    val format: String,
    val period: String,
    @Json(name = "date_from") val dateFrom: String? = null,
    @Json(name = "date_to") val dateTo: String? = null,
    val filters: Map<String, String> = emptyMap(),
)
