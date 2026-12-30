package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * AI opinion verdict on a repaired complaint's before/after comparison (Module 11).
 * Safety rule: AI verdicts are OPINIONS only — they NEVER change complaint status.
 * Never claim "100%" or "Fixed" from AI.
 */
enum class AiVerdict(val apiValue: String, val label: String) {
    APPEARS_RESOLVED("appears_resolved", "Appears resolved"),
    PROBLEM_STILL_VISIBLE("problem_still_visible", "Problem still visible"),
    INCONCLUSIVE("inconclusive", "Inconclusive");

    companion object {
        fun fromApiValue(value: String?): AiVerdict =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: INCONCLUSIVE
    }
}

/** Quality flags returned by the backend comparison service alongside plain-word explanations. */
enum class VerificationQualityFlag(val apiValue: String, val plainText: String) {
    BLURRY("blurry", "After photo is blurry"),
    TOO_DARK("too_dark", "After photo is too dark"),
    WRONG_ANGLE("wrong_angle", "Photo taken from a different angle"),
    DIFFERENT_SCENE("different_scene", "After photo appears to show a different scene"),
    NO_GPS("no_gps", "GPS location missing on completion photo"),
    GPS_FAR("gps_far", "Worker completion location is far from site");

    companion object {
        fun fromApiValue(value: String?): VerificationQualityFlag? =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
    }
}

/** Status of the backend AI before/after verification job. */
enum class AiVerificationStatus(val apiValue: String) {
    PENDING("pending"),
    COMPLETED("completed"),
    FAILED("failed");

    companion object {
        fun fromApiValue(value: String?): AiVerificationStatus =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: PENDING
    }
}

/** Officer decision keys — only human officers set verified or rework_needed. */
enum class VerificationDecisionType(val apiValue: String, val label: String) {
    VERIFIED("verified", "Verified and Closed"),
    REWORK_NEEDED("rework_needed", "Rework Needed");

    companion object {
        fun fromApiValue(value: String?): VerificationDecisionType =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: VERIFIED
    }
}

/** Citizen post-closure repair answer. */
enum class CitizenConfirmAnswer(val apiValue: String, val label: String) {
    CONFIRMED("confirmed", "Yes, fixed"),
    NOT_FIXED("not_fixed", "No, still a problem");

    companion object {
        fun fromApiValue(value: String?): CitizenConfirmAnswer =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: CONFIRMED
    }
}

/** Mandatory 5-item verification checklist keys for officers. */
enum class VerificationChecklistKey(val apiKey: String, val label: String) {
    PROBLEM_FIXED("problem_fixed", "Problem is fixed"),
    SURFACE_RESTORED("surface_restored", "Surface / structure restored safely"),
    AREA_CLEANED("area_cleaned", "Area cleaned of debris"),
    SAME_LOCATION("same_location", "Before & after show the same location"),
    PHOTOS_CLEAR("photos_clear", "Photos are clear and well-lit");
}

@JsonClass(generateAdapter = true)
data class ChecklistItem(
    val key: String,
    val checked: Boolean,
)

/** Full worker completion evidence shown to officers during repair verification. */
@JsonClass(generateAdapter = true)
data class RepairEvidence(
    @Json(name = "task_id") val taskId: String,
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "problem_photos") val problemPhotos: List<String> = emptyList(),
    @Json(name = "before_photos") val beforePhotos: List<String> = emptyList(),
    @Json(name = "after_photos") val afterPhotos: List<String> = emptyList(),
    @Json(name = "annotated_problem_url") val annotatedProblemUrl: String? = null,
    @Json(name = "completion_latitude") val completionLatitude: Double? = null,
    @Json(name = "completion_longitude") val completionLongitude: Double? = null,
    @Json(name = "complaint_latitude") val complaintLatitude: Double = 0.0,
    @Json(name = "complaint_longitude") val complaintLongitude: Double = 0.0,
    @Json(name = "distance_from_site_m") val distanceFromSiteM: Double? = null,
    @Json(name = "photo_taken_at") val photoTakenAt: List<String> = emptyList(),
    @Json(name = "repair_description") val repairDescription: String = "",
    @Json(name = "materials_used") val materialsUsed: String? = null,
    @Json(name = "work_started_at") val workStartedAt: String? = null,
    @Json(name = "work_completed_at") val workCompletedAt: String? = null,
)

/** AI before/after comparison opinion returned by the FastAPI backend. */
@JsonClass(generateAdapter = true)
data class AiVerification(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "after_image_id") val afterImageId: String = "",
    val verdict: String = AiVerdict.INCONCLUSIVE.apiValue,
    val confidence: Double = 0.0,
    @Json(name = "same_location_score") val sameLocationScore: Double = 0.0,
    @Json(name = "quality_flags") val qualityFlags: List<String> = emptyList(),
    @Json(name = "residual_detections") val residualDetections: List<AiDetection> = emptyList(),
    @Json(name = "annotated_after_url") val annotatedAfterUrl: String? = null,
    @Json(name = "model_version") val modelVersion: String = "rules-mock-v1",
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    val status: String = AiVerificationStatus.COMPLETED.apiValue,
    @Json(name = "created_at") val createdAt: String = "",
) {
    val aiVerdict: AiVerdict get() = AiVerdict.fromApiValue(verdict)
    val jobStatus: AiVerificationStatus get() = AiVerificationStatus.fromApiValue(status)
    val parsedFlags: List<VerificationQualityFlag>
        get() = qualityFlags.mapNotNull { VerificationQualityFlag.fromApiValue(it) }
}

/** Immutable audit row recording an officer's verification or rework decision. */
@JsonClass(generateAdapter = true)
data class VerificationDecision(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    val decision: String,
    val reason: String? = null,
    val checklist: List<ChecklistItem> = emptyList(),
    @Json(name = "decided_by_name") val decidedByName: String,
    @Json(name = "decided_by_role") val decidedByRole: String,
    @Json(name = "ai_verdict_at_decision") val aiVerdictAtDecision: String? = null,
    @Json(name = "rework_photo_url") val reworkPhotoUrl: String? = null,
    @Json(name = "site_inspection_marked") val siteInspectionMarked: Boolean = false,
    @Json(name = "created_at") val createdAt: String = "",
) {
    val decisionType: VerificationDecisionType get() = VerificationDecisionType.fromApiValue(decision)
}

/** Citizen post-closure repair confirmation or dispute record. */
@JsonClass(generateAdapter = true)
data class CitizenConfirmation(
    @Json(name = "complaint_id") val complaintId: String,
    val answer: String,
    val note: String? = null,
    @Json(name = "photo_urls") val photoUrls: List<String> = emptyList(),
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "pending_sync") val pendingSync: Boolean = false,
) {
    val answerType: CitizenConfirmAnswer get() = CitizenConfirmAnswer.fromApiValue(answer)
}

/** Queue card summary returned by GET /api/officer/verifications. */
@JsonClass(generateAdapter = true)
data class VerificationQueueItem(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val category: String,
    val area: String,
    val department: String,
    @Json(name = "worker_name") val workerName: String,
    val status: String,
    @Json(name = "work_completed_at") val workCompletedAt: String,
    @Json(name = "waiting_hours") val waitingHours: Int,
    @Json(name = "ai_verdict") val aiVerdict: String,
    @Json(name = "ai_status") val aiStatus: String = AiVerificationStatus.COMPLETED.apiValue,
    @Json(name = "quality_flags") val qualityFlags: List<String> = emptyList(),
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    @Json(name = "is_overdue") val isOverdue: Boolean = false,
    @Json(name = "reopened_by_citizen") val reopenedByCitizen: Boolean = false,
) {
    val verdictEnum: AiVerdict get() = AiVerdict.fromApiValue(aiVerdict)
    val complaintStatus: ComplaintStatus get() = ComplaintStatus.fromApiValue(status)
    val parsedFlags: List<VerificationQualityFlag>
        get() = qualityFlags.mapNotNull { VerificationQualityFlag.fromApiValue(it) }
}

@JsonClass(generateAdapter = true)
data class VerificationQueueResponse(
    val items: List<VerificationQueueItem>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
    @Json(name = "waiting_count") val waitingCount: Int = 0,
    @Json(name = "reopened_after_close_count") val reopenedAfterCloseCount: Int = 0,
    @Json(name = "avg_verify_hours") val avgVerifyHours: Double = 0.0,
)

/** Full detail bundle returned by GET /api/officer/verifications/{complaint_id}. */
@JsonClass(generateAdapter = true)
data class VerificationDetailResponse(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val category: String,
    val area: String,
    val department: String,
    @Json(name = "worker_name") val workerName: String,
    @Json(name = "worker_rework_count") val workerReworkCount: Int = 0, // Plain count only (no AI rating)
    val status: String,
    val evidence: RepairEvidence,
    @Json(name = "ai_verification") val aiVerification: AiVerification,
    val history: List<VerificationDecision> = emptyList(),
    @Json(name = "citizen_confirmation") val citizenConfirmation: CitizenConfirmation? = null,
    @Json(name = "site_inspection_marked") val siteInspectionMarked: Boolean = false,
) {
    val complaintStatus: ComplaintStatus get() = ComplaintStatus.fromApiValue(status)
}

/**
 * Privacy-safe citizen view returned by GET /api/complaints/{id}/repair.
 * NEVER exposes worker personal details (name/phone/email) or AI verdict/factors.
 */
@JsonClass(generateAdapter = true)
data class CitizenRepairResponse(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val status: String,
    @Json(name = "before_photos") val beforePhotos: List<String> = emptyList(),
    @Json(name = "after_photos") val afterPhotos: List<String> = emptyList(),
    @Json(name = "work_completed_at") val workCompletedAt: String? = null,
    @Json(name = "verified_at") val verifiedAt: String? = null,
    @Json(name = "confirm_window_days") val confirmWindowDays: Int = 15,
    @Json(name = "remaining_days") val remainingDays: Int = 0,
    @Json(name = "can_confirm") val canConfirm: Boolean = false,
    val confirmation: CitizenConfirmation? = null,
) {
    val complaintStatus: ComplaintStatus get() = ComplaintStatus.fromApiValue(status)
}

/** Admin configuration for Module 11 + read-only officer/AI summary stats. */
@JsonClass(generateAdapter = true)
data class VerificationConfig(
    @Json(name = "location_radius_m") val locationRadiusM: Int = 100,
    @Json(name = "confirm_window_days") val confirmWindowDays: Int = 15,
    @Json(name = "min_ai_confidence") val minAiConfidence: Double = 0.55,
    @Json(name = "verified_count") val verifiedCount: Int = 0,
    @Json(name = "rework_count") val reworkCount: Int = 0,
    @Json(name = "ai_agreed_count") val aiAgreedCount: Int = 0,
    @Json(name = "ai_decisions_total") val aiDecisionsTotal: Int = 0,
    @Json(name = "updated_by_name") val updatedByName: String = "System Default",
    @Json(name = "updated_at") val updatedAt: String = "",
)

/** Summary metrics surfaced on Officer Dashboard (Module 6 integration). */
data class VerificationDashboardStats(
    val waitingForVerification: Int = 0,
    val reopenedAfterClose: Int = 0,
    val avgVerifyHours: Double = 0.0,
)

// ---- Request DTOs ----

@JsonClass(generateAdapter = true)
data class VerifyRepairRequest(
    val checklist: List<ChecklistItem>,
    val remarks: String? = null,
    @Json(name = "mark_site_inspection") val markSiteInspection: Boolean = false,
    @Json(name = "officer_checked_photos") val officerCheckedPhotos: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class UpdateVerificationConfigRequest(
    @Json(name = "location_radius_m") val locationRadiusM: Int,
    @Json(name = "confirm_window_days") val confirmWindowDays: Int,
    @Json(name = "min_ai_confidence") val minAiConfidence: Double,
)
