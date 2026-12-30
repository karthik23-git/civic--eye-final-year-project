package com.civiceye.app.utils

import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.ReopenStatus
import com.civiceye.app.data.models.StatusHistoryItem
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** Definition of one step in the 8-stage CivicEye lifecycle tracker. */
data class TrackingStage(
    val stepNumber: Int,
    val status: ComplaintStatus,
    val title: String,
    val description: String,
)

enum class StepVisualState {
    COMPLETED,
    CURRENT,
    UPCOMING,
}

data class ResolvedTrackingStep(
    val stage: TrackingStage,
    val state: StepVisualState,
    val timestamp: String? = null,
    val note: String? = null,
)

data class ReopenEligibility(
    val canReopen: Boolean,
    val reason: String,
    val daysRemaining: Int = 0,
)

/**
 * Pure Kotlin helpers for Module 8 (100% JVM unit-testable):
 * - Exact 8-stage complaint progress mapping
 * - Reopen eligibility rules (ONLY repaired/closed AND within 15 days)
 * - Unread count and duplicate notification prevention
 * - Relative time formatting ("2 hours ago")
 */
object TrackingUtils {
    const val REOPEN_WINDOW_DAYS = 15L
    const val MIN_REOPEN_REASON_LENGTH = 10
    const val MAX_REOPEN_PHOTOS = 3

    /** Exact 8-stage complaint lifecycle required by Module 8. */
    val TRACKING_STAGES: List<TrackingStage> = listOf(
        TrackingStage(1, ComplaintStatus.SUBMITTED, "Complaint Submitted", "Received by CivicEye."),
        TrackingStage(2, ComplaintStatus.AI_DETECTION_COMPLETED, "AI Detection Completed", "Issue image verified by pipeline."),
        TrackingStage(3, ComplaintStatus.UNDER_REVIEW, "Under Officer Review", "Ward officer reviewing report."),
        TrackingStage(4, ComplaintStatus.ASSIGNED, "Assigned to Department", "Routed to responsible department."),
        TrackingStage(5, ComplaintStatus.WORK_ASSIGNED, "Work Assigned to Field Worker", "Field crew scheduled."),
        TrackingStage(6, ComplaintStatus.IN_PROGRESS, "Repair in Progress", "Crew working on-site."),
        TrackingStage(7, ComplaintStatus.REPAIRED, "Repair Completed", "Repair finished, pending verification."),
        TrackingStage(8, ComplaintStatus.CLOSED, "Verified and Closed", "Verified and officially closed."),
    )

    /**
     * Maps any [ComplaintStatus] to its 0-based stage index inside [TRACKING_STAGES].
     * Extra statuses (`withdrawn`, `rejected`, `reopened`) map to the nearest meaningful stage
     * so the tracker renders cleanly without losing progress.
     */
    fun stageIndexFor(status: ComplaintStatus): Int = when (status) {
        ComplaintStatus.SUBMITTED -> 0
        ComplaintStatus.AI_DETECTION_COMPLETED -> 1
        ComplaintStatus.UNDER_REVIEW -> 2
        ComplaintStatus.ASSIGNED -> 3
        ComplaintStatus.WORK_ASSIGNED -> 4
        ComplaintStatus.IN_PROGRESS -> 5
        ComplaintStatus.REPAIRED -> 6
        ComplaintStatus.CLOSED -> 7
        ComplaintStatus.REOPENED -> 2 // Returns to officer review stage after reopen
        ComplaintStatus.WITHDRAWN -> 0
        ComplaintStatus.REJECTED -> 2
    }

    /** Builds the 8 visual steps with timestamps populated from [history]. */
    fun buildTrackingSteps(
        currentStatus: ComplaintStatus,
        history: List<StatusHistoryItem>,
    ): List<ResolvedTrackingStep> {
        val currentIdx = stageIndexFor(currentStatus)
        val historyByStatus = history.associateBy { it.complaintStatus }
        val isTerminalAlternative = currentStatus == ComplaintStatus.WITHDRAWN ||
            currentStatus == ComplaintStatus.REJECTED

        return TRACKING_STAGES.mapIndexed { idx, stage ->
            val match = historyByStatus[stage.status]
            val state = when {
                isTerminalAlternative -> {
                    when {
                        idx < currentIdx || (match != null && idx <= currentIdx) -> StepVisualState.COMPLETED
                        else -> StepVisualState.UPCOMING
                    }
                }
                currentStatus == ComplaintStatus.CLOSED -> StepVisualState.COMPLETED
                idx < currentIdx -> StepVisualState.COMPLETED
                idx == currentIdx -> StepVisualState.CURRENT
                else -> StepVisualState.UPCOMING
            }
            ResolvedTrackingStep(
                stage = stage,
                state = state,
                timestamp = match?.timestamp,
                note = match?.note,
            )
        }
    }

    /**
     * Checks whether a citizen can submit a new reopen request:
     * - Status MUST be `repaired` or `closed`
     * - NO pending reopen request already exists
     * - Must be within 15 days of repair/closing date ([referenceTimestamp])
     */
    fun checkReopenEligibility(
        status: ComplaintStatus,
        referenceTimestamp: String?,
        existingRequests: List<ReopenRequest> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
    ): ReopenEligibility {
        if (existingRequests.any { it.reopenStatus == ReopenStatus.PENDING }) {
            return ReopenEligibility(
                canReopen = false,
                reason = "A reopen request is already pending review.",
            )
        }
        if (status != ComplaintStatus.REPAIRED && status != ComplaintStatus.CLOSED) {
            return ReopenEligibility(
                canReopen = false,
                reason = "Only repaired or closed complaints can be reopened.",
            )
        }
        val refMillis = parseTimestampMillis(referenceTimestamp)
            ?: return ReopenEligibility(
                canReopen = true,
                reason = "Eligible for reopen.",
                daysRemaining = REOPEN_WINDOW_DAYS.toInt(),
            )
        val elapsedMillis = (nowMillis - refMillis).coerceAtLeast(0L)
        val elapsedDays = TimeUnit.MILLISECONDS.toDays(elapsedMillis)
        return if (elapsedDays <= REOPEN_WINDOW_DAYS) {
            val remaining = (REOPEN_WINDOW_DAYS - elapsedDays).toInt()
            ReopenEligibility(
                canReopen = true,
                reason = if (remaining == 0) "Last day to reopen this complaint." else "$remaining days left to reopen.",
                daysRemaining = remaining,
            )
        } else {
            ReopenEligibility(
                canReopen = false,
                reason = "The 15-day reopen window has expired ($elapsedDays days since completion).",
            )
        }
    }

    fun validateReopenReason(reason: String): String? {
        val trimmed = reason.trim()
        return when {
            trimmed.isEmpty() -> "Please explain why this issue needs to be reopened."
            trimmed.length < MIN_REOPEN_REASON_LENGTH ->
                "Reason must be at least $MIN_REOPEN_REASON_LENGTH characters."
            trimmed.length > 500 -> "Reason must be 500 characters or fewer."
            else -> null
        }
    }

    fun computeUnreadCount(notifications: List<AppNotification>): Int =
        notifications.count { !it.isRead }

    /**
     * Prevents duplicate notifications for the same event (same complaint + type + title)
     * while keeping newest entries first.
     */
    fun deduplicateNotifications(items: List<AppNotification>): List<AppNotification> {
        val seenIds = mutableSetOf<String>()
        val seenEvents = mutableSetOf<String>()
        val result = mutableListOf<AppNotification>()
        for (item in items) {
            val eventKey = "${item.userId}|${item.complaintCode}|${item.type}|${item.title}|${item.createdAt}"
            if (seenIds.add(item.id) && seenEvents.add(eventKey)) {
                result += item
            }
        }
        return result
    }

    /** Formats timestamps as human-friendly relative strings like "2 hours ago". */
    fun formatRelativeTime(
        timestamp: String?,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        val millis = parseTimestampMillis(timestamp) ?: return timestamp.orEmpty()
        val diffMillis = max(0L, nowMillis - millis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMillis)
        val hours = TimeUnit.MILLISECONDS.toHours(diffMillis)
        val days = TimeUnit.MILLISECONDS.toDays(diffMillis)

        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "$minutes min${if (minutes == 1L) "" else "s"} ago"
            hours < 24 -> "$hours hour${if (hours == 1L) "" else "s"} ago"
            days < 7 -> "$days day${if (days == 1L) "" else "s"} ago"
            else -> timestamp?.take(10).orEmpty()
        }
    }

    /** Returns the next status in the 8-stage flow for the debug simulator. */
    fun nextStageStatus(current: ComplaintStatus): ComplaintStatus {
        val idx = stageIndexFor(current)
        return if (idx < TRACKING_STAGES.lastIndex) {
            TRACKING_STAGES[idx + 1].status
        } else {
            ComplaintStatus.CLOSED
        }
    }

    /** Parses the common timestamp formats used across mock data and FastAPI ISO strings. */
    fun parseTimestampMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd hh:mm a",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    if (pattern.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = sdf.parse(cleaned)
                if (date != null) return date.time
            } catch (_: Exception) {
                // Try next format
            }
        }
        return null
    }
}
