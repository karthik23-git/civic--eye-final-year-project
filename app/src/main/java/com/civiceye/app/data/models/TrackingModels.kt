package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** Notification categories defined by Module 8 + Module 7 worker alerts. */
enum class NotificationType(val apiValue: String, val label: String) {
    STATUS_CHANGED("status_changed", "Status Updates"),
    REPAIR_COMPLETED("repair_completed", "Repair Completed"),
    COMPLAINT_REJECTED("complaint_rejected", "Complaint Rejected"),
    REOPEN_UPDATE("reopen_update", "Reopen Updates"),
    // TODO(Module 9 - SLA / Escalation): Trigger deadline alerts from backend scheduler.
    DEADLINE_ALERT("deadline_alert", "Deadline Alerts"),
    // TODO(Module 6 - Assignment): Triggered when an officer assigns a new field task to a worker.
    TASK_ASSIGNED("task_assigned", "Task Assigned"),
    TASK_REASSIGNED("task_reassigned", "Task Reassigned"),
    DEADLINE_CHANGED("deadline_changed", "Deadline Changed"),
    TASK_OVERDUE("task_overdue", "Task Overdue"),
    WORKER_ISSUE("worker_issue", "Worker Issue"),
    // TODO(Module 11 - Repair Verification): Triggered when an officer sends a repair back for rework.
    REWORK_NEEDED("rework_needed", "Rework Needed"),
    NEW_COMPLAINT("new_complaint", "New Complaint"),
    REROUTED_COMPLAINT("rerouted_complaint", "Rerouted Complaint"),
    CRITICAL_COMPLAINT("critical_complaint", "Critical Complaint"),
    PRIORITY_RAISED("priority_raised", "Priority Raised"),
    DUPLICATE_SUGGESTED("duplicate_suggested", "Duplicate Suggested"),
    REPORT_LINKED("report_linked", "Report Linked"),
    SUPPORTERS_MILESTONE("supporters_milestone", "Supporters Milestone"),
    VERIFICATION_WAITING("verification_waiting", "Waiting for Verification"),
    REPAIR_DISPUTED("repair_disputed", "Repair Disputed"),
    TASK_VERIFIED("task_verified", "Task Verified"),
    REPAIR_CONFIRM_REQUEST("repair_confirm_request", "Confirm Repair"),
    CONFIRM_REMINDER("confirm_reminder", "Confirmation Reminder"),
    REPORT_READY("report_ready", "Report Ready"),
    REPORT_FAILED("report_failed", "Report Failed"),
    SYSTEM_ALERT("system_alert", "System Alert");

    companion object {
        fun fromApiValue(value: String?): NotificationType {
            return entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
                ?: STATUS_CHANGED
        }
    }
}

/** In-app / push notification record returned by GET /api/notifications. */
@JsonClass(generateAdapter = true)
data class AppNotification(
    val id: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val type: String,
    val title: String,
    val message: String,
    @Json(name = "is_read") val isRead: Boolean,
    @Json(name = "created_at") val createdAt: String,
) {
    val notificationType: NotificationType
        get() = NotificationType.fromApiValue(type)
}

@JsonClass(generateAdapter = true)
data class NotificationListResponse(
    val items: List<AppNotification>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "unread_count") val unreadCount: Int,
    @Json(name = "has_more") val hasMore: Boolean,
)

@JsonClass(generateAdapter = true)
data class UnreadCountResponse(
    @Json(name = "unread_count") val unreadCount: Int,
)

/** Payload for POST /api/devices/register. */
@JsonClass(generateAdapter = true)
data class DeviceToken(
    val token: String,
    val platform: String = "android",
    @Json(name = "last_updated") val lastUpdated: String = "",
)

enum class ReopenStatus(val apiValue: String, val label: String) {
    PENDING("pending", "Pending Review"),
    ACCEPTED("accepted", "Accepted"),
    REJECTED("rejected", "Rejected");

    companion object {
        fun fromApiValue(value: String?): ReopenStatus {
            return entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
                ?: PENDING
        }
    }
}

/** Reopen request model returned by POST/GET /api/complaints/{id}/reopen-requests. */
@JsonClass(generateAdapter = true)
data class ReopenRequest(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    val reason: String,
    @Json(name = "photo_urls") val photoUrls: List<String> = emptyList(),
    val status: String,
    @Json(name = "created_at") val createdAt: String,
) {
    val reopenStatus: ReopenStatus
        get() = ReopenStatus.fromApiValue(status)
}

/**
 * Privacy-safe tracking response from GET /api/complaints/track/{complaint_code}.
 * Contains NO citizen name, phone, or email unless the backend confirms ownership.
 */
@JsonClass(generateAdapter = true)
data class TrackedComplaint(
    val id: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val category: String,
    val status: String,
    val area: String,
    val district: String = "",
    @Json(name = "status_history") val statusHistory: List<StatusHistoryItem> = emptyList(),
    @Json(name = "rejection_reason") val rejectionReason: String? = null,
    @Json(name = "completed_at") val completedAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "is_owner") val isOwner: Boolean = false,
) {
    val complaintStatus: ComplaintStatus
        get() = ComplaintStatus.fromApiValue(status)
}

/** User-controlled push notification preferences stored in DataStore. */
data class NotificationPreferences(
    val pushEnabled: Boolean = true,
    val statusChangedEnabled: Boolean = true,
    val repairCompletedEnabled: Boolean = true,
    val complaintRejectedEnabled: Boolean = true,
    val reopenUpdateEnabled: Boolean = true,
    val deadlineAlertEnabled: Boolean = true,
) {
    fun isTypeEnabled(type: NotificationType): Boolean {
        if (!pushEnabled) return false
        return when (type) {
            NotificationType.STATUS_CHANGED -> statusChangedEnabled
            NotificationType.REPAIR_COMPLETED -> repairCompletedEnabled
            NotificationType.COMPLAINT_REJECTED -> complaintRejectedEnabled
            NotificationType.REOPEN_UPDATE -> reopenUpdateEnabled
            NotificationType.DEADLINE_ALERT -> deadlineAlertEnabled
            NotificationType.TASK_ASSIGNED -> statusChangedEnabled
            NotificationType.TASK_REASSIGNED -> statusChangedEnabled
            NotificationType.DEADLINE_CHANGED -> deadlineAlertEnabled
            NotificationType.TASK_OVERDUE -> deadlineAlertEnabled
            NotificationType.WORKER_ISSUE -> complaintRejectedEnabled
            NotificationType.REWORK_NEEDED -> complaintRejectedEnabled
            NotificationType.NEW_COMPLAINT -> statusChangedEnabled
            NotificationType.REROUTED_COMPLAINT -> statusChangedEnabled
            NotificationType.CRITICAL_COMPLAINT -> deadlineAlertEnabled
            NotificationType.PRIORITY_RAISED -> deadlineAlertEnabled
            NotificationType.DUPLICATE_SUGGESTED -> statusChangedEnabled
            NotificationType.REPORT_LINKED -> statusChangedEnabled
            NotificationType.SUPPORTERS_MILESTONE -> deadlineAlertEnabled
            NotificationType.VERIFICATION_WAITING -> statusChangedEnabled
            NotificationType.REPAIR_DISPUTED -> complaintRejectedEnabled
            NotificationType.TASK_VERIFIED -> repairCompletedEnabled
            NotificationType.REPAIR_CONFIRM_REQUEST -> repairCompletedEnabled
            NotificationType.CONFIRM_REMINDER -> deadlineAlertEnabled
            NotificationType.REPORT_READY -> repairCompletedEnabled
            NotificationType.REPORT_FAILED -> complaintRejectedEnabled
            NotificationType.SYSTEM_ALERT -> deadlineAlertEnabled
        }
    }
}
