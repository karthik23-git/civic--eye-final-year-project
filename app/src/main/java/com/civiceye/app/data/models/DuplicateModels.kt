package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Confidence levels for duplicate suggestions (Module 10).
 * Safety rule: Never claim certainty — always display:
 * - low -> "Possible duplicate" (grey blue)
 * - medium -> "Likely duplicate" (amber)
 * - high -> "Very likely duplicate" (orange)
 */
enum class DuplicateConfidenceLevel(
    val apiValue: String,
    val label: String,
    val shortLabel: String,
) {
    LOW("low", "Possible duplicate", "Possible"),
    MEDIUM("medium", "Likely duplicate", "Likely"),
    HIGH("high", "Very likely duplicate", "Very likely");

    companion object {
        fun fromApiValue(value: String?): DuplicateConfidenceLevel =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: LOW
    }
}

/** Whether detection used GPS + category/time rules alone or also backend image similarity. */
enum class DuplicateMethod(val apiValue: String, val label: String) {
    GPS_RULES("gps_rules", "Rules-based"),
    GPS_PLUS_IMAGE("gps_plus_image", "GPS + Image");

    companion object {
        fun fromApiValue(value: String?): DuplicateMethod =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: GPS_RULES
    }
}

/** Lifecycle status of a duplicate candidate suggestion. */
enum class DuplicateCandidateStatus(val apiValue: String, val label: String) {
    SUGGESTED("suggested", "Suggested"),
    CONFIRMED("confirmed", "Confirmed"),
    REJECTED("rejected", "Rejected"),
    AUTO_LINKED_PENDING("auto_linked_pending", "Action needed");

    companion object {
        fun fromApiValue(value: String?): DuplicateCandidateStatus =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: SUGGESTED
    }
}

/** Immutable audit action types for complaint linking history. */
enum class LinkHistoryAction(val apiValue: String, val label: String) {
    LINKED("linked", "Linked as duplicate"),
    UNLINKED("unlinked", "Unlinked"),
    REJECTED_SUGGESTION("rejected_suggestion", "Rejected suggestion"),
    SUPPORT_ADDED("support_added", "Support added");

    companion object {
        fun fromApiValue(value: String?): LinkHistoryAction =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: LINKED
    }
}

/** Full duplicate candidate record produced by the backend (never on-device). */
@JsonClass(generateAdapter = true)
data class DuplicateCandidate(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "matched_complaint_id") val matchedComplaintId: String,
    @Json(name = "distance_m") val distanceM: Double,
    @Json(name = "same_category") val sameCategory: Boolean,
    @Json(name = "time_gap_hours") val timeGapHours: Double,
    @Json(name = "image_similarity") val imageSimilarity: Double? = null,
    val score: Int,
    @Json(name = "confidence_level") val confidenceLevel: String,
    val method: String = DuplicateMethod.GPS_RULES.apiValue,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    val status: String = DuplicateCandidateStatus.SUGGESTED.apiValue,
    @Json(name = "created_at") val createdAt: String = "",
    // Display snapshots attached by the backend for fast queue/compare rendering
    @Json(name = "complaint_summary") val complaintSummary: DuplicateComplaintSnapshot? = null,
    @Json(name = "matched_summary") val matchedSummary: DuplicateComplaintSnapshot? = null,
    @Json(name = "action_needed") val actionNeeded: Boolean = false,
    @Json(name = "action_needed_reason") val actionNeededReason: String? = null,
) {
    val confidence: DuplicateConfidenceLevel get() = DuplicateConfidenceLevel.fromApiValue(confidenceLevel)
    val detectionMethod: DuplicateMethod get() = DuplicateMethod.fromApiValue(method)
    val candidateStatus: DuplicateCandidateStatus get() = DuplicateCandidateStatus.fromApiValue(status)
}

/** Lightweight complaint snapshot used in side-by-side compare views (no citizen phone/email PII). */
@JsonClass(generateAdapter = true)
data class DuplicateComplaintSnapshot(
    val id: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val category: String,
    @Json(name = "ai_category") val aiCategory: String? = null,
    val status: String,
    val description: String = "",
    val area: String,
    val latitude: Double,
    val longitude: Double,
    @Json(name = "photo_url") val photoUrl: String? = null,
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "supporter_count") val supporterCount: Int = 1,
) {
    val complaintStatus: ComplaintStatus get() = ComplaintStatus.fromApiValue(status)
}

/** Group linking one main complaint to its linked duplicate reports and citizen supporters. */
@JsonClass(generateAdapter = true)
data class DuplicateGroup(
    @Json(name = "main_complaint_id") val mainComplaintId: String,
    @Json(name = "linked_count") val linkedCount: Int,
    @Json(name = "affected_count") val affectedCount: Int,
    @Json(name = "member_complaint_ids") val memberComplaintIds: List<String> = emptyList(),
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "main_status") val mainStatus: String = ComplaintStatus.UNDER_REVIEW.apiValue,
    @Json(name = "needs_new_main") val needsNewMain: Boolean = false,
    @Json(name = "needs_new_main_reason") val needsNewMainReason: String? = null,
    val members: List<DuplicateComplaintSnapshot> = emptyList(),
    @Json(name = "support_reports") val supportReports: List<SupportReport> = emptyList(),
    @Json(name = "link_history") val linkHistory: List<LinkHistoryItem> = emptyList(),
)

/** Citizen "This is the same issue" support record attached to a main complaint. */
@JsonClass(generateAdapter = true)
data class SupportReport(
    val id: String,
    @Json(name = "main_complaint_id") val mainComplaintId: String,
    @Json(name = "citizen_id") val citizenId: String,
    val note: String? = null,
    @Json(name = "photo_urls") val photoUrls: List<String> = emptyList(),
    val latitude: Double,
    val longitude: Double,
    @Json(name = "created_at") val createdAt: String = "",
)

/** Immutable audit row recording link, unlink, reject, and support events. */
@JsonClass(generateAdapter = true)
data class LinkHistoryItem(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    val action: String,
    @Json(name = "by_name") val byName: String,
    @Json(name = "by_role") val byRole: String,
    val reason: String,
    @Json(name = "created_at") val createdAt: String,
) {
    val actionType: LinkHistoryAction get() = LinkHistoryAction.fromApiValue(action)
}

/**
 * Privacy-safe public match returned by POST /api/complaints/check-duplicates.
 * NEVER exposes citizen name, mobile, email, or private remarks.
 */
@JsonClass(generateAdapter = true)
data class PublicDuplicateMatch(
    val id: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val category: String,
    val status: String,
    @Json(name = "distance_m") val distanceM: Double,
    val area: String,
    val thumbnail: String? = null,
    @Json(name = "created_at") val createdAt: String,
    @Json(name = "supporter_count") val supporterCount: Int,
    @Json(name = "confidence_level") val confidenceLevel: String = DuplicateConfidenceLevel.MEDIUM.apiValue,
    val method: String = DuplicateMethod.GPS_RULES.apiValue,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
) {
    val complaintStatus: ComplaintStatus get() = ComplaintStatus.fromApiValue(status)
    val confidence: DuplicateConfidenceLevel get() = DuplicateConfidenceLevel.fromApiValue(confidenceLevel)
    val detectionMethod: DuplicateMethod get() = DuplicateMethod.fromApiValue(method)
}

@JsonClass(generateAdapter = true)
data class CheckDuplicatesResponse(
    val matches: List<PublicDuplicateMatch>,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    val method: String = DuplicateMethod.GPS_RULES.apiValue,
)

/**
 * Response from GET /api/complaints/{id}/duplicates.
 * Privacy rule: citizens receive ONLY [mainComplaintId], [isLinkedToMain], [supporterCount],
 * and [affectedCount] — never officer candidates or other citizens' details.
 */
@JsonClass(generateAdapter = true)
data class ComplaintDuplicatesResponse(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "main_complaint_id") val mainComplaintId: String,
    @Json(name = "is_linked_to_main") val isLinkedToMain: Boolean = false,
    @Json(name = "supporter_count") val supporterCount: Int = 1,
    @Json(name = "affected_count") val affectedCount: Int = 1,
    @Json(name = "main_status") val mainStatus: String? = null,
    val candidates: List<DuplicateCandidate> = emptyList(),
    val group: DuplicateGroup? = null,
    @Json(name = "link_history") val linkHistory: List<LinkHistoryItem> = emptyList(),
    @Json(name = "demo_mode") val demoMode: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class DuplicateQueueResponse(
    val items: List<DuplicateCandidate>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
    @Json(name = "action_needed_count") val actionNeededCount: Int = 0,
    @Json(name = "total_linked_reports") val totalLinkedReports: Int = 0,
)

@JsonClass(generateAdapter = true)
data class DuplicateThresholds(
    @Json(name = "likely_min") val likelyMin: Int = 55,
    @Json(name = "very_likely_min") val veryLikelyMin: Int = 80,
)

/** Admin duplicate detection configuration (GET/PUT /api/admin/duplicates/config). */
@JsonClass(generateAdapter = true)
data class DuplicateConfig(
    @Json(name = "radius_m") val radiusM: Int = 50,
    @Json(name = "time_window_days") val timeWindowDays: Int = 30,
    val thresholds: DuplicateThresholds = DuplicateThresholds(),
    @Json(name = "image_weight_percent") val imageWeightPercent: Int = 30,
    @Json(name = "confirmed_count") val confirmedCount: Int = 0,
    @Json(name = "rejected_count") val rejectedCount: Int = 0,
    @Json(name = "updated_by_name") val updatedByName: String = "System Default",
    @Json(name = "updated_at") val updatedAt: String = "",
)

// ---- Request DTOs ----

@JsonClass(generateAdapter = true)
data class RejectDuplicateRequest(
    val reason: String? = null,
)

@JsonClass(generateAdapter = true)
data class UnlinkComplaintRequest(
    val reason: String,
)

@JsonClass(generateAdapter = true)
data class ChooseMainRequest(
    @Json(name = "main_complaint_id") val mainComplaintId: String,
    val reason: String? = null,
)

@JsonClass(generateAdapter = true)
data class UpdateDuplicateConfigRequest(
    @Json(name = "radius_m") val radiusM: Int,
    @Json(name = "time_window_days") val timeWindowDays: Int,
    val thresholds: DuplicateThresholds,
    @Json(name = "image_weight_percent") val imageWeightPercent: Int,
)

/** Summary stats pushed to Officer Dashboard (Module 6 integration). */
data class DuplicateDashboardStats(
    val duplicatesToReview: Int = 0,
    val totalLinkedReports: Int = 0,
    val actionNeededCount: Int = 0,
)

/** Map grouping info so Module 4 map can collapse linked complaints into one "xN" pin. */
data class MapDuplicateGroupInfo(
    val mainComplaintId: String,
    val affectedCount: Int,
    val memberIds: List<String>,
)
