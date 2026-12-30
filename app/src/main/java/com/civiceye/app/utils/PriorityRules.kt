package com.civiceye.app.utils

import com.civiceye.app.data.models.PriorityConfig
import com.civiceye.app.data.models.PriorityFactorKey
import com.civiceye.app.data.models.PriorityFactorWeight
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityPrediction
import com.civiceye.app.data.models.PriorityThresholds

/**
 * Pure Kotlin validation & scoring helpers for Module 9 (AI Priority Prediction).
 *
 * Keeping these rules pure (no Android framework calls) makes every safety check
 * easy to unit-test and explain during a viva or code review.
 */
object PriorityRules {
    const val MIN_OVERRIDE_REASON_LENGTH = 10
    const val TOTAL_WEIGHT_REQUIRED = 100
    private const val HOUR_MS = 60L * 60L * 1000L

    /** Default transparent scoring weights totaling exactly 100 points. */
    fun defaultConfig(): PriorityConfig = PriorityConfig(
        factors = listOf(
            PriorityFactorWeight(
                key = PriorityFactorKey.SEVERITY.apiValue,
                label = "Issue severity",
                description = "Size, depth, or physical extent visible in the photo and report.",
                maxPoints = 20,
            ),
            PriorityFactorWeight(
                key = PriorityFactorKey.ROAD_IMPORTANCE.apiValue,
                label = "Road importance",
                description = "Highway, arterial/main road, bus route, or residential lane.",
                maxPoints = 20,
            ),
            PriorityFactorWeight(
                key = PriorityFactorKey.REPEATED_COMPLAINTS.apiValue,
                label = "Repeated complaints",
                description = "Number of similar reports near the same location.",
                maxPoints = 15,
            ),
            PriorityFactorWeight(
                key = PriorityFactorKey.PEOPLE_AFFECTED.apiValue,
                label = "People affected",
                description = "Estimated footfall and commuter volume impacted.",
                maxPoints = 15,
            ),
            PriorityFactorWeight(
                key = PriorityFactorKey.HAZARD_TYPE.apiValue,
                label = "Hazard type",
                description = "Immediate physical danger such as live wires, open drains, or skids.",
                maxPoints = 10,
            ),
            PriorityFactorWeight(
                key = PriorityFactorKey.LOCATION_SENSITIVITY.apiValue,
                label = "Location sensitivity",
                description = "Proximity to hospitals, schools, bus stands, or crossings (never area wealth).",
                maxPoints = 10,
            ),
            PriorityFactorWeight(
                key = PriorityFactorKey.AGE_OF_COMPLAINT.apiValue,
                label = "Age of complaint",
                description = "How long the issue has remained unresolved since submission.",
                maxPoints = 5,
            ),
            PriorityFactorWeight(
                key = PriorityFactorKey.WEATHER_RISK.apiValue,
                label = "Weather risk (placeholder)",
                description = "Optional future rain/flood risk signal when weather API is connected.",
                maxPoints = 5,
                isPlaceholder = true,
            ),
        ),
        thresholds = PriorityThresholds(mediumMin = 30, highMin = 55, criticalMin = 80),
        updatedByName = "System Default",
    )

    /**
     * Maps a 0..100 score to a [PriorityLevel] using configurable [thresholds].
     * Example defaults: 0..29 = low, 30..54 = medium, 55..79 = high, 80..100 = critical.
     */
    fun levelForScore(
        score: Int,
        thresholds: PriorityThresholds = PriorityThresholds(),
    ): PriorityLevel {
        val clamped = score.coerceIn(0, 100)
        return when {
            clamped >= thresholds.criticalMin -> PriorityLevel.CRITICAL
            clamped >= thresholds.highMin -> PriorityLevel.HIGH
            clamped >= thresholds.mediumMin -> PriorityLevel.MEDIUM
            else -> PriorityLevel.LOW
        }
    }

    /**
     * Safety rule: critical predictions ALWAYS require human officer confirmation.
     * The system never auto-closes, auto-rejects, or auto-assigns based on priority.
     */
    fun requiresOfficerConfirmation(level: PriorityLevel): Boolean =
        level == PriorityLevel.CRITICAL

    /**
     * Default editable deadline offset in milliseconds based on priority level:
     * - critical: 24 hours
     * - high: 3 days (72 h)
     * - medium: 7 days (168 h)
     * - low: 14 days (336 h)
     */
    fun defaultDeadlineMillis(
        level: PriorityLevel,
        nowMillis: Long = System.currentTimeMillis(),
    ): Long = nowMillis + level.defaultDeadlineHours * HOUR_MS

    /** Validates an officer override request (mandatory reason >= 10 characters). */
    fun validateOverride(
        reason: String,
    ): String? {
        val trimmed = reason.trim()
        if (trimmed.length < MIN_OVERRIDE_REASON_LENGTH) {
            return "Please enter a reason of at least $MIN_OVERRIDE_REASON_LENGTH characters to override priority."
        }
        return null
    }

    /** Validates that factor weights are non-negative and sum to exactly 100 points. */
    fun validateWeights(factors: List<PriorityFactorWeight>): String? {
        if (factors.isEmpty()) return "At least one priority factor is required."
        if (factors.any { it.maxPoints < 0 }) return "Factor weights cannot be negative."
        val sum = factors.sumOf { it.maxPoints }
        if (sum != TOTAL_WEIGHT_REQUIRED) {
            return "Factor weights must total exactly $TOTAL_WEIGHT_REQUIRED (currently $sum)."
        }
        return null
    }

    /** Validates that thresholds are strictly ordered within 1..100. */
    fun validateThresholds(thresholds: PriorityThresholds): String? = when {
        thresholds.mediumMin <= 0 -> "Medium threshold must be greater than 0."
        thresholds.highMin <= thresholds.mediumMin -> "High threshold must be greater than Medium (${thresholds.mediumMin})."
        thresholds.criticalMin <= thresholds.highMin -> "Critical threshold must be greater than High (${thresholds.highMin})."
        thresholds.criticalMin > 100 -> "Critical threshold cannot exceed 100."
        else -> null
    }

    /** Validates the entire Admin Priority Settings form before saving. */
    fun validateConfig(config: PriorityConfig): String? =
        validateWeights(config.factors) ?: validateThresholds(config.thresholds)

    /**
     * Strips internal explanation details for citizens so they see ONLY the final
     * priority label (e.g. "High priority"), never factors, scores, or override remarks.
     */
    fun toCitizenView(prediction: PriorityPrediction): PriorityPrediction = prediction.copy(
        level = prediction.effectiveLevel.apiValue,
        score = 0,
        method = "",
        modelVersion = "",
        factors = emptyList(),
        needsOfficerConfirmation = false,
        overrideInfo = null,
        topReason = "",
        suggestedChange = null,
    )

    /** Citizen-friendly label — intentionally makes NO promise of repair time. */
    fun citizenLabel(level: PriorityLevel): String = level.citizenLabel
}
