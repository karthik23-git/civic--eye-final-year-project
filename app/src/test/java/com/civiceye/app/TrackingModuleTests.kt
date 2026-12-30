package com.civiceye.app

import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.StatusHistoryItem
import com.civiceye.app.utils.StepVisualState
import com.civiceye.app.utils.TrackingUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Pure JVM unit tests for Module 8 (Complaint Tracking & Notifications):
 * - Reopen eligibility (status + 15-day window + pending request guard)
 * - Unread count and duplicate notification filtering
 * - Exact 8-stage status step mapping + extra statuses (reopened, rejected, withdrawn)
 * - Relative time formatting
 */
class TrackingModuleTests {

    private fun daysAgo(days: Long): String {
        val millis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days)
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(millis))
    }

    private fun sampleNotification(
        id: String,
        userId: String = "u-citizen-1",
        code: String = "CE-2026-3006",
        type: String = "status_changed",
        title: String = "Repair in Progress",
        isRead: Boolean = false,
        createdAt: String = "2026-12-20 10:00",
    ) = AppNotification(
        id = id,
        userId = userId,
        complaintId = code,
        complaintCode = code,
        type = type,
        title = title,
        message = "Status updated.",
        isRead = isRead,
        createdAt = createdAt,
    )

    @Test
    fun reopenEligibility_repairedWithin15Days_allowed() {
        val result = TrackingUtils.checkReopenEligibility(
            status = ComplaintStatus.REPAIRED,
            referenceTimestamp = daysAgo(5),
        )
        assertTrue(result.canReopen)
        assertEquals(10, result.daysRemaining)
    }

    @Test
    fun reopenEligibility_closedOnDay15_allowed() {
        val now = 1_700_000_000_000L
        val fifteenDaysEarlier = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            .format(Date(now - TimeUnit.DAYS.toMillis(15)))
        val result = TrackingUtils.checkReopenEligibility(
            status = ComplaintStatus.CLOSED,
            referenceTimestamp = fifteenDaysEarlier,
            nowMillis = now,
        )
        assertTrue(result.canReopen)
        assertEquals(0, result.daysRemaining)
    }

    @Test
    fun reopenEligibility_closedAfter20Days_blocked() {
        val result = TrackingUtils.checkReopenEligibility(
            status = ComplaintStatus.CLOSED,
            referenceTimestamp = daysAgo(20),
        )
        assertFalse(result.canReopen)
        assertTrue(result.reason.contains("15-day"))
    }

    @Test
    fun reopenEligibility_withPendingRequest_blocked() {
        val pending = ReopenRequest(
            id = "RR-1",
            complaintId = "CE-2026-3008",
            reason = "Pothole reopened after rain.",
            status = "pending",
            createdAt = daysAgo(1),
        )
        val result = TrackingUtils.checkReopenEligibility(
            status = ComplaintStatus.CLOSED,
            referenceTimestamp = daysAgo(2),
            existingRequests = listOf(pending),
        )
        assertFalse(result.canReopen)
        assertTrue(result.reason.contains("pending"))
    }

    @Test
    fun reopenEligibility_nonCompletedStatus_blocked() {
        assertFalse(
            TrackingUtils.checkReopenEligibility(
                status = ComplaintStatus.SUBMITTED,
                referenceTimestamp = daysAgo(1),
            ).canReopen,
        )
        assertFalse(
            TrackingUtils.checkReopenEligibility(
                status = ComplaintStatus.IN_PROGRESS,
                referenceTimestamp = daysAgo(1),
            ).canReopen,
        )
        assertFalse(
            TrackingUtils.checkReopenEligibility(
                status = ComplaintStatus.REJECTED,
                referenceTimestamp = daysAgo(1),
            ).canReopen,
        )
    }

    @Test
    fun validateReopenReason_enforcesMinLength() {
        assertNotNull(TrackingUtils.validateReopenReason(""))
        assertNotNull(TrackingUtils.validateReopenReason("too short"))
        assertNull(TrackingUtils.validateReopenReason("The pothole reappeared after yesterday's rain."))
    }

    @Test
    fun unreadCount_countsOnlyUnreadItems() {
        val items = listOf(
            sampleNotification(id = "n1", isRead = false),
            sampleNotification(id = "n2", isRead = true),
            sampleNotification(id = "n3", isRead = false),
            sampleNotification(id = "n4", isRead = false),
        )
        assertEquals(3, TrackingUtils.computeUnreadCount(items))
    }

    @Test
    fun deduplicateNotifications_removesSameIdAndSameEvent() {
        val items = listOf(
            sampleNotification(id = "n1", code = "CE-2026-3006", title = "Updated", createdAt = "2026-12-20 10:00"),
            sampleNotification(id = "n1", code = "CE-2026-3006", title = "Updated", createdAt = "2026-12-20 10:00"),
            sampleNotification(id = "n2", code = "CE-2026-3006", title = "Updated", createdAt = "2026-12-20 10:00"),
            sampleNotification(id = "n3", code = "CE-2026-3007", title = "Repaired", createdAt = "2026-12-20 11:00"),
        )
        val deduped = TrackingUtils.deduplicateNotifications(items)
        assertEquals(2, deduped.size)
    }

    @Test
    fun statusStepMapping_containsExact8StagesAndMapsCorrectly() {
        assertEquals(8, TrackingUtils.TRACKING_STAGES.size)
        assertEquals(0, TrackingUtils.stageIndexFor(ComplaintStatus.SUBMITTED))
        assertEquals(1, TrackingUtils.stageIndexFor(ComplaintStatus.AI_DETECTION_COMPLETED))
        assertEquals(2, TrackingUtils.stageIndexFor(ComplaintStatus.UNDER_REVIEW))
        assertEquals(3, TrackingUtils.stageIndexFor(ComplaintStatus.ASSIGNED))
        assertEquals(4, TrackingUtils.stageIndexFor(ComplaintStatus.WORK_ASSIGNED))
        assertEquals(5, TrackingUtils.stageIndexFor(ComplaintStatus.IN_PROGRESS))
        assertEquals(6, TrackingUtils.stageIndexFor(ComplaintStatus.REPAIRED))
        assertEquals(7, TrackingUtils.stageIndexFor(ComplaintStatus.CLOSED))
        assertEquals(2, TrackingUtils.stageIndexFor(ComplaintStatus.REOPENED))
        assertEquals(0, TrackingUtils.stageIndexFor(ComplaintStatus.WITHDRAWN))
        assertEquals(2, TrackingUtils.stageIndexFor(ComplaintStatus.REJECTED))
    }

    @Test
    fun buildTrackingSteps_inProgressMarksPriorCompletedCurrentHighlightedFutureUpcoming() {
        val history = listOf(
            StatusHistoryItem("submitted", "Submitted", "2026-12-10 09:00", "Citizen"),
            StatusHistoryItem("ai_detection_completed", "AI done", "2026-12-10 09:05", "System"),
            StatusHistoryItem("in_progress", "Crew working", "2026-12-12 10:00", "Worker"),
        )
        val steps = TrackingUtils.buildTrackingSteps(ComplaintStatus.IN_PROGRESS, history)
        assertEquals(StepVisualState.COMPLETED, steps[0].state)
        assertEquals(StepVisualState.COMPLETED, steps[4].state)
        assertEquals(StepVisualState.CURRENT, steps[5].state)
        assertEquals(StepVisualState.UPCOMING, steps[6].state)
        assertEquals(StepVisualState.UPCOMING, steps[7].state)
        assertEquals("2026-12-10 09:00", steps[0].timestamp)
    }

    @Test
    fun buildTrackingSteps_closedMarksAll8StagesCompleted() {
        val steps = TrackingUtils.buildTrackingSteps(ComplaintStatus.CLOSED, emptyList())
        assertTrue(steps.all { it.state == StepVisualState.COMPLETED })
    }

    @Test
    fun buildTrackingSteps_rejectedStopsAfterReview() {
        val steps = TrackingUtils.buildTrackingSteps(ComplaintStatus.REJECTED, emptyList())
        assertEquals(StepVisualState.COMPLETED, steps[0].state)
        assertEquals(StepVisualState.COMPLETED, steps[1].state)
        assertEquals(StepVisualState.UPCOMING, steps[3].state)
        assertEquals(StepVisualState.UPCOMING, steps[7].state)
    }

    @Test
    fun formatRelativeTime_formatsMinutesHoursDays() {
        val now = TrackingUtils.parseTimestampMillis("2026-12-20 12:00")!!
        assertEquals("Just now", TrackingUtils.formatRelativeTime("2026-12-20 12:00", now))
        assertEquals("15 mins ago", TrackingUtils.formatRelativeTime("2026-12-20 11:45", now))
        assertEquals("2 hours ago", TrackingUtils.formatRelativeTime("2026-12-20 10:00", now))
        assertEquals("3 days ago", TrackingUtils.formatRelativeTime("2026-12-17 12:00", now))
    }
}
