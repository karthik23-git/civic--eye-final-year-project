package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Exact priority level keys required by Module 9 (AI Priority Prediction):
 * `low`, `medium`, `high`, `critical`.
 *
 * Default editable deadlines when assigning a worker in Module 6:
 * - critical: 24 hours
 * - high: 3 days (72 hours)
 * - medium: 7 days (168 hours)
 * - low: 14 days (336 hours)
 */
enum class PriorityLevel(
    val apiValue: String,
    val label: String,
    val citizenLabel: String,
    val defaultDeadlineHours: Int,
) {
    LOW("low", "Low", "Low priority", 24 * 14),
    MEDIUM("medium", "Medium", "Medium priority", 24 * 7),
    HIGH("high", "High", "High priority", 24 * 3),
    CRITICAL("critical", "Critical", "Critical priority", 24);

    companion object {
        fun fromApiValue(value: String?): PriorityLevel =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

/** Whether a backend prediction came from transparent rules or a trained ML model. */
enum class PriorityMethod(val apiValue: String, val label: String) {
    RULES("rules", "Rules-based"),
    MODEL("model", "Model");

    companion object {
        fun fromApiValue(value: String?): PriorityMethod =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: RULES
    }
}

/** Processing status for a complaint's priority prediction. */
enum class PriorityPredictionStatus(val apiValue: String) {
    PENDING("pending"),
    COMPLETED("completed"),
    FAILED("failed");

    companion object {
        fun fromApiValue(value: String?): PriorityPredictionStatus =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: COMPLETED
    }
}

/**
 * Exact 8 factor keys used by the backend priority engine.
 * Note: Factors NEVER use citizen personal details (name, gender, religion, caste, income, phone)
 * and NEVER use area wealth or social status.
 */
enum class PriorityFactorKey(val apiValue: String, val displayLabel: String) {
    SEVERITY("severity", "Issue severity"),
    ROAD_IMPORTANCE("road_importance", "Road importance"),
    REPEATED_COMPLAINTS("repeated_complaints", "Repeated complaints"),
    PEOPLE_AFFECTED("people_affected", "People affected"),
    HAZARD_TYPE("hazard_type", "Hazard type"),
    LOCATION_SENSITIVITY("location_sensitivity", "Location sensitivity"),
    AGE_OF_COMPLAINT("age_of_complaint", "Age of complaint"),
    WEATHER_RISK("weather_risk", "Weather risk");

    companion object {
        fun fromApiValue(value: String?): PriorityFactorKey? =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
    }
}

/** One explainable scoring factor inside a priority prediction ("Why this priority?"). */
@JsonClass(generateAdapter = true)
data class PriorityFactor(
    val key: String,
    val label: String,
    @Json(name = "value_text") val valueText: String,
    val points: Int,
    @Json(name = "max_points") val maxPoints: Int,
)

/** Audit record created whenever an officer overrides a predicted priority level. */
@JsonClass(generateAdapter = true)
data class PriorityOverride(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "old_level") val oldLevel: String,
    @Json(name = "new_level") val newLevel: String,
    val reason: String,
    @Json(name = "changed_by_name") val changedByName: String,
    @Json(name = "changed_by_role") val changedByRole: String,
    @Json(name = "created_at") val createdAt: String,
) {
    val oldPriorityLevel: PriorityLevel get() = PriorityLevel.fromApiValue(oldLevel)
    val newPriorityLevel: PriorityLevel get() = PriorityLevel.fromApiValue(newLevel)
}

/** Non-blocking suggestion shown when new data arrives AFTER an officer already overrode priority. */
@JsonClass(generateAdapter = true)
data class PrioritySuggestedChange(
    @Json(name = "suggested_level") val suggestedLevel: String,
    @Json(name = "suggested_score") val suggestedScore: Int,
    val reason: String,
    @Json(name = "created_at") val createdAt: String,
) {
    val level: PriorityLevel get() = PriorityLevel.fromApiValue(suggestedLevel)
}

/**
 * Full priority prediction response from GET /api/complaints/{id}/priority.
 * Privacy/safety rule: When requested by a citizen, the backend omits [factors], [score],
 * [method], [modelVersion], [overrideInfo], and [suggestedChange] so citizens see only the final [level].
 */
@JsonClass(generateAdapter = true)
data class PriorityPrediction(
    @Json(name = "complaint_id") val complaintId: String,
    val level: String,
    val score: Int = 0,
    val method: String = PriorityMethod.RULES.apiValue,
    @Json(name = "model_version") val modelVersion: String = "",
    val factors: List<PriorityFactor> = emptyList(),
    @Json(name = "needs_officer_confirmation") val needsOfficerConfirmation: Boolean = false,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    @Json(name = "created_at") val createdAt: String = "",
    val status: String = PriorityPredictionStatus.COMPLETED.apiValue,
    @Json(name = "is_confirmed") val isConfirmed: Boolean = false,
    @Json(name = "confirmed_by_name") val confirmedByName: String? = null,
    @Json(name = "override_info") val overrideInfo: PriorityOverride? = null,
    @Json(name = "top_reason") val topReason: String = "",
    @Json(name = "suggested_change") val suggestedChange: PrioritySuggestedChange? = null,
) {
    val priorityLevel: PriorityLevel get() = PriorityLevel.fromApiValue(level)
    val priorityMethod: PriorityMethod get() = PriorityMethod.fromApiValue(method)
    val predictionStatus: PriorityPredictionStatus get() = PriorityPredictionStatus.fromApiValue(status)
    /** Final effective level respects an officer's override if one exists. */
    val effectiveLevel: PriorityLevel
        get() = overrideInfo?.newPriorityLevel ?: priorityLevel
}

/** Row item in GET /api/officer/complaints/priority-queue. */
@JsonClass(generateAdapter = true)
data class PriorityQueueItem(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val level: String,
    val score: Int,
    @Json(name = "top_reason") val topReason: String,
    val category: String,
    val area: String,
    @Json(name = "department_id") val departmentId: String,
    @Json(name = "department_name") val departmentName: String,
    val status: String,
    @Json(name = "age_label") val ageLabel: String,
    @Json(name = "needs_officer_confirmation") val needsOfficerConfirmation: Boolean,
    @Json(name = "is_confirmed") val isConfirmed: Boolean = false,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    val method: String = PriorityMethod.RULES.apiValue,
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "override_info") val overrideInfo: PriorityOverride? = null,
    @Json(name = "prediction_status") val predictionStatus: String = PriorityPredictionStatus.COMPLETED.apiValue,
) {
    val priorityLevel: PriorityLevel get() = PriorityLevel.fromApiValue(level)
    val complaintStatus: ComplaintStatus get() = ComplaintStatus.fromApiValue(status)
    val priorityMethod: PriorityMethod get() = PriorityMethod.fromApiValue(method)
    val predStatus: PriorityPredictionStatus get() = PriorityPredictionStatus.fromApiValue(predictionStatus)
}

@JsonClass(generateAdapter = true)
data class PriorityQueueResponse(
    val items: List<PriorityQueueItem>,
    val page: Int,
    @Json(name = "page_size") val pageSize: Int,
    val total: Int,
    @Json(name = "has_more") val hasMore: Boolean,
)

/** Top priority recommendation returned by GET /api/officer/priority/recommendations. */
@JsonClass(generateAdapter = true)
data class PriorityRecommendation(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val level: String,
    val score: Int,
    @Json(name = "short_reason") val shortReason: String,
    val category: String,
    val area: String,
    val status: String,
    @Json(name = "needs_officer_confirmation") val needsOfficerConfirmation: Boolean,
) {
    val priorityLevel: PriorityLevel get() = PriorityLevel.fromApiValue(level)
    val complaintStatus: ComplaintStatus get() = ComplaintStatus.fromApiValue(status)
}

/** Editable maximum points weight for one scoring factor (Admin Priority Settings). */
@JsonClass(generateAdapter = true)
data class PriorityFactorWeight(
    val key: String,
    val label: String,
    val description: String = "",
    @Json(name = "max_points") val maxPoints: Int,
    @Json(name = "is_placeholder") val isPlaceholder: Boolean = false,
)

/** Score cutoffs mapping 0..100 score to low / medium / high / critical. */
@JsonClass(generateAdapter = true)
data class PriorityThresholds(
    @Json(name = "medium_min") val mediumMin: Int = 30,
    @Json(name = "high_min") val highMin: Int = 55,
    @Json(name = "critical_min") val criticalMin: Int = 80,
)

/** Admin configuration for weights & score thresholds (GET/PUT /api/admin/priority/config). */
@JsonClass(generateAdapter = true)
data class PriorityConfig(
    val factors: List<PriorityFactorWeight>,
    val thresholds: PriorityThresholds = PriorityThresholds(),
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "updated_by_name") val updatedByName: String = "System Default",
)

/** Summary count item for the read-only Overrides review panel. */
@JsonClass(generateAdapter = true)
data class OverrideCountStat(
    val label: String,
    val count: Int,
)

@JsonClass(generateAdapter = true)
data class PriorityOverridesResponse(
    val items: List<PriorityOverride>,
    @Json(name = "by_officer") val byOfficer: List<OverrideCountStat> = emptyList(),
    @Json(name = "by_reason") val byReason: List<OverrideCountStat> = emptyList(),
)

/** History entry displayed inside the Priority section on Officer Complaint Details. */
@JsonClass(generateAdapter = true)
data class PriorityHistoryEntry(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    val action: String,
    val note: String,
    @Json(name = "changed_by") val changedBy: String,
    @Json(name = "created_at") val createdAt: String,
)

// ---- Request DTOs ----

@JsonClass(generateAdapter = true)
data class OverridePriorityRequest(
    @Json(name = "new_level") val newLevel: String,
    val reason: String,
)

@JsonClass(generateAdapter = true)
data class UpdatePriorityConfigRequest(
    val factors: List<PriorityFactorWeight>,
    val thresholds: PriorityThresholds,
)
