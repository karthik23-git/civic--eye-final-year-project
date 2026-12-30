package com.civiceye.app.utils

import com.civiceye.app.data.models.ComplaintDuplicatesResponse
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.DuplicateConfig
import com.civiceye.app.data.models.DuplicateConfidenceLevel
import com.civiceye.app.data.models.DuplicateThresholds

/**
 * Pure Kotlin validation, eligibility, chain-flattening, and safety helpers for Module 10.
 *
 * Important: Actual duplicate scoring runs on the FastAPI backend — these helpers enforce
 * consistent UI rules, citizen privacy stripping, and Admin configuration validation.
 */
object DuplicateRules {
    const val MIN_RADIUS_M = 10
    const val MAX_RADIUS_M = 200
    const val MIN_TIME_WINDOW_DAYS = 1
    const val MAX_TIME_WINDOW_DAYS = 90
    const val MIN_UNLINK_REASON_LENGTH = 5
    const val MAX_SUPPORT_PHOTOS = 3
    const val CHECK_DUPLICATES_TIMEOUT_MS = 10_000L

    /** Supporter thresholds that trigger `supporters_milestone` alerts for officers. */
    val SUPPORTER_MILESTONES = listOf(5, 10, 25, 50)

    /** Configurable category relation groups (e.g., pothole & road damage are related). */
    private val relatedCategoryGroups = listOf(
        setOf("pothole", "road_damage", "road damage"),
        setOf("drainage_blockage", "drainage blockage", "waterlogging"),
        setOf("garbage", "waste", "sanitation"),
        setOf("broken_streetlight", "broken streetlight", "streetlight"),
    )

    fun defaultConfig(): DuplicateConfig = DuplicateConfig(
        radiusM = 50,
        timeWindowDays = 30,
        thresholds = DuplicateThresholds(likelyMin = 55, veryLikelyMin = 80),
        imageWeightPercent = 30,
        updatedByName = "System Default",
    )

    /** True when two category names/keys are identical or belong to the same related group. */
    fun areCategoriesRelated(catA: String, catB: String): Boolean {
        val a = catA.trim().lowercase()
        val b = catB.trim().lowercase()
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        return relatedCategoryGroups.any { group -> a in group && b in group }
    }

    /**
     * Checks whether a complaint pair qualifies as a duplicate candidate under Module 10 rules:
     * - same or related category
     * - within configured radius (default 50 m)
     * - within configured time window (default 30 days)
     * - main complaint is NOT closed or rejected (after a repair, a new report is new or a reopen)
     */
    fun isEligibleCandidate(
        distanceM: Double,
        timeGapHours: Double,
        categoryA: String,
        categoryB: String,
        mainStatus: ComplaintStatus,
        config: DuplicateConfig = defaultConfig(),
    ): Boolean {
        if (mainStatus == ComplaintStatus.CLOSED || mainStatus == ComplaintStatus.REJECTED) return false
        if (!areCategoriesRelated(categoryA, categoryB)) return false
        if (distanceM > config.radiusM) return false
        if (timeGapHours < 0 || timeGapHours > config.timeWindowDays * 24.0) return false
        return true
    }

    /** Maps a 0..100 score to a confidence level without claiming certainty. */
    fun confidenceForScore(
        score: Int,
        thresholds: DuplicateThresholds = DuplicateThresholds(),
    ): DuplicateConfidenceLevel {
        val clamped = score.coerceIn(0, 100)
        return when {
            clamped >= thresholds.veryLikelyMin -> DuplicateConfidenceLevel.HIGH
            clamped >= thresholds.likelyMin -> DuplicateConfidenceLevel.MEDIUM
            else -> DuplicateConfidenceLevel.LOW
        }
    }

    /** Friendly non-certain label ("Possible duplicate", "Likely duplicate", "Very likely duplicate"). */
    fun confidenceLabel(level: DuplicateConfidenceLevel): String = level.label

    /**
     * Flattens transitive link chains safely with cycle protection.
     * Example: if A -> B and B -> C, calling `resolveRootMain("A", mapOf("A" to "B", "B" to "C"))`
     * returns `"C"`, ensuring all three appear in one group under the final main complaint.
     */
    fun resolveRootMain(
        complaintId: String,
        parentLinks: Map<String, String>,
    ): String {
        var current = complaintId
        val visited = mutableSetOf<String>()
        while (current in parentLinks && current !in visited) {
            visited.add(current)
            val next = parentLinks[current] ?: break
            if (next == current) break
            current = next
        }
        return current
    }

    /** Groups a set of complaint IDs by their final root main complaint ID. */
    fun buildFlatGroups(
        allIds: Collection<String>,
        parentLinks: Map<String, String>,
    ): Map<String, List<String>> = allIds.groupBy { resolveRootMain(it, parentLinks) }

    /** Mandatory reason check before undoing (unlinking) a confirmed duplicate link. */
    fun validateUnlinkReason(reason: String): String? {
        val trimmed = reason.trim()
        return if (trimmed.length < MIN_UNLINK_REASON_LENGTH) {
            "Please enter a reason (at least $MIN_UNLINK_REASON_LENGTH characters) to unlink this complaint."
        } else {
            null
        }
    }

    /** Admin settings validation (radius 10..200m, window 1..90d, ordered thresholds, weight 0..60%). */
    fun validateConfig(config: DuplicateConfig): String? = when {
        config.radiusM !in MIN_RADIUS_M..MAX_RADIUS_M ->
            "Search radius must be between $MIN_RADIUS_M and $MAX_RADIUS_M metres."
        config.timeWindowDays !in MIN_TIME_WINDOW_DAYS..MAX_TIME_WINDOW_DAYS ->
            "Time window must be between $MIN_TIME_WINDOW_DAYS and $MAX_TIME_WINDOW_DAYS days."
        config.thresholds.likelyMin <= 0 ->
            "Likely threshold must be greater than 0."
        config.thresholds.veryLikelyMin <= config.thresholds.likelyMin ->
            "Very likely threshold must be greater than Likely (${config.thresholds.likelyMin})."
        config.thresholds.veryLikelyMin > 100 ->
            "Very likely threshold cannot exceed 100."
        config.imageWeightPercent !in 0..60 ->
            "Image similarity weight must be between 0% and 60% (never rely on images alone)."
        else -> null
    }

    /**
     * Strips officer-only candidates, group members, support reports, and link audit details
     * so citizens see ONLY the link to the main complaint and total supporter count.
     */
    fun toCitizenView(response: ComplaintDuplicatesResponse): ComplaintDuplicatesResponse =
        response.copy(
            candidates = emptyList(),
            group = null,
            linkHistory = emptyList(),
        )

    /** True when the given complaint ID already has a support record from this citizen. */
    fun hasCitizenAlreadySupported(
        citizenId: String,
        existingSupporterIds: Collection<String>,
    ): Boolean = citizenId in existingSupporterIds

    /** Returns milestone number if [newCount] just reached one of 5, 10, 25, or 50. */
    fun crossedSupporterMilestone(oldCount: Int, newCount: Int): Int? =
        SUPPORTER_MILESTONES.firstOrNull { milestone -> oldCount < milestone && newCount >= milestone }
}
