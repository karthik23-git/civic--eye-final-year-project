package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Exact rejection reason keys required by Module 5.
 * Shown in RejectReasonPicker and sent to citizens via Module 8 notifications.
 */
enum class RejectionReason(val apiValue: String, val label: String) {
    NOT_INFRASTRUCTURE_ISSUE("not_infrastructure_issue", "Not an infrastructure issue"),
    UNCLEAR_PHOTO("unclear_photo", "Unclear or unusable photo"),
    WRONG_LOCATION("wrong_location", "Wrong or invalid location"),
    ALREADY_RESOLVED("already_resolved", "Already resolved"),
    SPAM_OR_FAKE("spam_or_fake", "Spam or fake report"),
    OTHER("other", "Other (requires remarks)");

    companion object {
        fun fromApiValue(value: String?): RejectionReason? =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
    }
}

/** Officer review decision types. */
enum class ReviewDecisionType(val apiValue: String) {
    APPROVE("approve"),
    REJECT("reject"),
    REROUTE("reroute"),
}

/** Sort options supported by GET /api/officer/complaints. */
enum class OfficerSortOption(val apiValue: String, val label: String) {
    NEWEST("newest", "Newest first"),
    OLDEST("oldest", "Oldest first"),
    // TODO(Module 9 - AI Priority): Rank by predicted severity once priority model is active.
    PRIORITY("priority", "Priority"),
}

/** Department returned by GET /api/departments. */
@JsonClass(generateAdapter = true)
data class Department(
    val id: String,
    val name: String,
)

/**
 * Category + department mapping managed by Admin in Module 5.
 * Separate from Module 2's simple [Category] so citizen submission stays untouched.
 */
@JsonClass(generateAdapter = true)
data class AdminCategory(
    val id: String,
    val name: String,
    @Json(name = "department_id") val departmentId: String,
    @Json(name = "department_name") val departmentName: String = "",
    @Json(name = "is_active") val isActive: Boolean = true,
    @Json(name = "complaint_count") val complaintCount: Int = 0,
)

/**
 * Privacy-safe complaint model returned to Officers & Admins in Module 5.
 * Citizen phone number and email are intentionally EXCLUDED — only complaint code & optional name.
 * Citizen's original category, AI category, and officer's final category are stored SEPARATELY
 * so the citizen's original submission is never overwritten.
 */
@JsonClass(generateAdapter = true)
data class OfficerComplaint(
    val id: String,
    @Json(name = "complaint_code") val complaintCode: String,
    @Json(name = "citizen_name") val citizenName: String = "Citizen",
    @Json(name = "citizen_category_id") val citizenCategoryId: String,
    @Json(name = "citizen_category") val citizenCategory: String,
    @Json(name = "ai_category") val aiCategory: String? = null,
    @Json(name = "ai_confidence") val aiConfidence: Float? = null,
    @Json(name = "needs_manual_review") val needsManualReview: Boolean = false,
    @Json(name = "final_category_id") val finalCategoryId: String? = null,
    @Json(name = "final_category") val finalCategory: String,
    @Json(name = "department_id") val departmentId: String,
    @Json(name = "department_name") val departmentName: String,
    // TODO(Module 9 - AI Priority Prediction): Populate severity score/label from ML service.
    val priority: String? = null,
    val status: String,
    val area: String,
    val district: String,
    @Json(name = "created_at") val createdAt: String,
    @Json(name = "updated_at") val updatedAt: String,
    @Json(name = "photo_urls") val photoUrls: List<String> = emptyList(),
    @Json(name = "annotated_photo_url") val annotatedPhotoUrl: String? = null,
    val latitude: Double,
    val longitude: Double,
    val description: String,
    @Json(name = "rejection_reason") val rejectionReason: String? = null,
) {
    val complaintStatus: ComplaintStatus
        get() = ComplaintStatus.fromApiValue(status)
}

/** Audit-ready decision payload submitted by officers. */
@JsonClass(generateAdapter = true)
data class ReviewDecision(
    @Json(name = "complaint_id") val complaintId: String,
    val decision: String,
    @Json(name = "final_category_id") val finalCategoryId: String? = null,
    @Json(name = "department_id") val departmentId: String? = null,
    val priority: String? = null,
    val remarks: String? = null,
    @Json(name = "rejection_reason") val rejectionReason: String? = null,
)

/**
 * Immutable history record created for EVERY review action.
 * Never edited or deleted in Module 5.
 */
@JsonClass(generateAdapter = true)
data class ComplaintHistoryItem(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    val action: String,
    @Json(name = "from_status") val fromStatus: String?,
    @Json(name = "to_status") val toStatus: String,
    @Json(name = "changed_by_name") val changedByName: String,
    @Json(name = "changed_by_role") val changedByRole: String,
    val remarks: String? = null,
    @Json(name = "created_at") val createdAt: String,
)

@JsonClass(generateAdapter = true)
data class OfficerComplaintDetail(
    val complaint: OfficerComplaint,
    val history: List<ComplaintHistoryItem> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class OfficerComplaintListResponse(
    val items: List<OfficerComplaint>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
)

@JsonClass(generateAdapter = true)
data class StartReviewRequest(
    val remarks: String? = null,
)

@JsonClass(generateAdapter = true)
data class ApproveComplaintRequest(
    @Json(name = "final_category_id") val finalCategoryId: String,
    @Json(name = "department_id") val departmentId: String,
    val remarks: String? = null,
)

@JsonClass(generateAdapter = true)
data class RejectComplaintRequest(
    @Json(name = "rejection_reason") val rejectionReason: String,
    val remarks: String,
)

@JsonClass(generateAdapter = true)
data class RerouteComplaintRequest(
    @Json(name = "department_id") val departmentId: String,
    val reason: String,
)

@JsonClass(generateAdapter = true)
data class UpsertCategoryRequest(
    val name: String,
    @Json(name = "department_id") val departmentId: String,
    @Json(name = "is_active") val isActive: Boolean = true,
)
