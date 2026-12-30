package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Complete complaint lifecycle statuses shared across Citizen, Officer, and Worker modules.
 */
enum class ComplaintStatus(val apiValue: String, val label: String) {
    SUBMITTED("submitted", "Submitted"),
    AI_DETECTION_COMPLETED("ai_detection_completed", "AI Checked"),
    UNDER_REVIEW("under_review", "Under Review"),
    ASSIGNED("assigned", "Assigned"),
    WORK_ASSIGNED("work_assigned", "Work Assigned"),
    IN_PROGRESS("in_progress", "In Progress"),
    REPAIRED("repaired", "Repaired"),
    CLOSED("closed", "Closed"),
    WITHDRAWN("withdrawn", "Withdrawn"),
    REOPENED("reopened", "Reopened"),
    REJECTED("rejected", "Rejected");

    /** Citizens can edit or withdraw a complaint ONLY while its status is [SUBMITTED]. */
    val canEdit: Boolean
        get() = this == SUBMITTED

    val canWithdraw: Boolean
        get() = this == SUBMITTED

    /** Grouped helpers used for Citizen Home summary counts. */
    val isResolved: Boolean
        get() = this == REPAIRED || this == CLOSED

    val isPending: Boolean
        get() = !isResolved && this != WITHDRAWN && this != REJECTED

    companion object {
        fun fromApiValue(value: String?): ComplaintStatus {
            return entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
                ?: SUBMITTED
        }
    }
}

/** Issue category returned by GET /api/categories. */
@JsonClass(generateAdapter = true)
data class Category(
    val id: String,
    val name: String,
    val description: String = "",
    @Json(name = "icon_key") val iconKey: String = "other",
)

/** Image attachment belonging to a complaint (URL or android.resource:// URI in mock mode). */
@JsonClass(generateAdapter = true)
data class ComplaintImage(
    val id: String,
    val url: String,
    val caption: String = "",
)

/** Geographic coordinates and human-readable address for a complaint. */
@JsonClass(generateAdapter = true)
data class ComplaintLocation(
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val area: String = "",
    val district: String,
)

/** One entry in a complaint's status timeline. */
@JsonClass(generateAdapter = true)
data class StatusHistoryItem(
    val status: String,
    val note: String,
    val timestamp: String,
    @Json(name = "updated_by") val updatedBy: String = "System",
) {
    val complaintStatus: ComplaintStatus
        get() = ComplaintStatus.fromApiValue(status)
}

/** Full complaint record returned by the API. */
@JsonClass(generateAdapter = true)
data class Complaint(
    val id: String,
    @Json(name = "citizen_id") val citizenId: String,
    @Json(name = "category_id") val categoryId: String,
    @Json(name = "category_name") val categoryName: String,
    val description: String,
    val status: String,
    val location: ComplaintLocation,
    val images: List<ComplaintImage> = emptyList(),
    @Json(name = "status_history") val statusHistory: List<StatusHistoryItem> = emptyList(),
    @Json(name = "created_at") val createdAt: String,
    @Json(name = "updated_at") val updatedAt: String,
    @Json(name = "withdraw_reason") val withdrawReason: String? = null,
    @Json(name = "rejection_reason") val rejectionReason: String? = null,
    @Json(name = "completed_at") val completedAt: String? = null,
) {
    val complaintStatus: ComplaintStatus
        get() = ComplaintStatus.fromApiValue(status)
}

/** Paginated list response from GET /api/complaints/my. */
@JsonClass(generateAdapter = true)
data class ComplaintListResponse(
    val items: List<Complaint>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
    @Json(name = "pending_count") val pendingCount: Int = 0,
    @Json(name = "resolved_count") val resolvedCount: Int = 0,
)

/** Payload for PUT /api/complaints/{id} (editable only while status is "submitted"). */
@JsonClass(generateAdapter = true)
data class UpdateComplaintRequest(
    @Json(name = "category_id") val categoryId: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val area: String,
    val district: String,
)

/** Payload for PATCH /api/complaints/{id}/withdraw. */
@JsonClass(generateAdapter = true)
data class WithdrawComplaintRequest(
    val reason: String,
)

/**
 * Local representation of a photo selected during report creation or editing.
 * [existingImageId] is non-null when the image already exists on the server.
 */
data class LocalPhotoItem(
    val id: String,
    val uriString: String,
    val filePath: String? = null,
    val sizeBytes: Long = 0L,
    val mimeType: String = "image/jpeg",
    val existingImageId: String? = null,
)
