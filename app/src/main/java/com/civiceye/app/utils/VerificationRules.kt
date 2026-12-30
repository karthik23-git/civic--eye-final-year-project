package com.civiceye.app.utils

import com.civiceye.app.data.models.AiVerdict
import com.civiceye.app.data.models.AiVerification
import com.civiceye.app.data.models.ChecklistItem
import com.civiceye.app.data.models.RepairEvidence
import com.civiceye.app.data.models.VerificationChecklistKey
import com.civiceye.app.data.models.VerificationConfig
import com.civiceye.app.data.models.VerificationQualityFlag

/**
 * Pure Kotlin validation, safety, and quality rules for Module 11 (Repair Verification).
 *
 * Core safety guarantee: AI verdicts NEVER change status. Officers make the final decision,
 * closing requires before + after photos and a worker report, and poor image/GPS quality
 * forces the AI opinion label to "Inconclusive".
 */
object VerificationRules {
    const val MIN_REWORK_REASON_LENGTH = 10
    const val MIN_RADIUS_M = 20
    const val MAX_RADIUS_M = 300
    const val MIN_WINDOW_DAYS = 1
    const val MAX_WINDOW_DAYS = 60
    const val MIN_AI_CONFIDENCE = 0.3
    const val MAX_AI_CONFIDENCE = 0.9
    const val MAX_CONFIRM_PHOTOS = 3
    const val OVERDUE_VERIFY_HOURS = 24

    fun defaultConfig(): VerificationConfig = VerificationConfig(
        locationRadiusM = 100,
        confirmWindowDays = 15,
        minAiConfidence = 0.55,
        updatedByName = "System Default",
    )

    fun defaultChecklist(): List<ChecklistItem> = VerificationChecklistKey.entries.map {
        ChecklistItem(key = it.apiKey, checked = false)
    }

    /**
     * Effective AI opinion shown to the officer: if quality flags indicate poor image/GPS
     * evidence, or confidence is below [minConfidence], always downgrade display to Inconclusive.
     */
    fun effectiveVerdict(
        ai: AiVerification,
        minConfidence: Double = defaultConfig().minAiConfidence,
    ): AiVerdict {
        val poorQuality = ai.parsedFlags.any {
            it == VerificationQualityFlag.BLURRY ||
                it == VerificationQualityFlag.TOO_DARK ||
                it == VerificationQualityFlag.DIFFERENT_SCENE ||
                it == VerificationQualityFlag.NO_GPS
        }
        if (poorQuality || ai.confidence < minConfidence) return AiVerdict.INCONCLUSIVE
        return ai.aiVerdict
    }

    /** True when closing requires an explicit warning + "I have checked the photos myself" checkbox. */
    fun requiresManualOverrideWarning(
        ai: AiVerification,
        evidence: RepairEvidence,
        radiusM: Int = defaultConfig().locationRadiusM,
    ): Boolean {
        val farGps = (evidence.distanceFromSiteM != null && evidence.distanceFromSiteM > radiusM) ||
            VerificationQualityFlag.GPS_FAR in ai.parsedFlags
        return ai.aiVerdict == AiVerdict.PROBLEM_STILL_VISIBLE || farGps
    }

    /** Checks mandatory evidence required before an officer can verify and close a complaint. */
    fun validateVerifyEvidence(evidence: RepairEvidence): String? = when {
        evidence.beforePhotos.isEmpty() ->
            "Cannot close: at least 1 before photo is required."
        evidence.afterPhotos.isEmpty() ->
            "Cannot close: at least 1 after photo is required."
        evidence.repairDescription.isBlank() ->
            "Cannot close: worker completion report is missing."
        else -> null
    }

    /** Validates the mandatory reason (>= 10 characters) when sending work back for rework. */
    fun validateReworkReason(reason: String): String? {
        val trimmed = reason.trim()
        return if (trimmed.length < MIN_REWORK_REASON_LENGTH) {
            "Please explain what still needs work (at least $MIN_REWORK_REASON_LENGTH characters)."
        } else {
            null
        }
    }

    /** Validates citizen dispute note when answering "No, still a problem". */
    fun validateDisputeNote(note: String): String? {
        return if (note.trim().length < MIN_REWORK_REASON_LENGTH) {
            "Please describe why the issue is still present (at least $MIN_REWORK_REASON_LENGTH characters)."
        } else {
            null
        }
    }

    /** Validates Admin verification settings (radius 20..300 m, window 1..60 d, conf 0.3..0.9). */
    fun validateConfig(config: VerificationConfig): String? = when {
        config.locationRadiusM !in MIN_RADIUS_M..MAX_RADIUS_M ->
            "Location radius must be between $MIN_RADIUS_M and $MAX_RADIUS_M metres."
        config.confirmWindowDays !in MIN_WINDOW_DAYS..MAX_WINDOW_DAYS ->
            "Citizen confirmation window must be between $MIN_WINDOW_DAYS and $MAX_WINDOW_DAYS days."
        config.minAiConfidence < MIN_AI_CONFIDENCE || config.minAiConfidence > MAX_AI_CONFIDENCE ->
            "Minimum AI confidence must be between $MIN_AI_CONFIDENCE and $MAX_AI_CONFIDENCE."
        else -> null
    }

    /** Calculates remaining days inside the citizen confirmation window (0 if expired). */
    fun remainingConfirmDays(
        verifiedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        windowDays: Int = defaultConfig().confirmWindowDays,
    ): Int {
        val elapsedDays = ((nowMillis - verifiedAtMillis).coerceAtLeast(0L) / 86_400_000L).toInt()
        return (windowDays - elapsedDays).coerceAtLeast(0)
    }

    /** Safe non-percentage opinion label (never outputs "100%" or "Fixed"). */
    fun formatConfidenceLabel(confidence: Double): String {
        val pct = (confidence * 100.0).toInt().coerceIn(0, 99)
        return "$pct% model confidence (opinion)"
    }
}
