package com.civiceye.app.data.repository

import com.civiceye.app.data.local.NotificationDao
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.TrackedComplaintDao
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.NotificationListResponse
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.ReopenStatus
import com.civiceye.app.data.models.StatusHistoryItem
import com.civiceye.app.data.models.TrackedComplaint
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.TrackingUtils
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mock implementation for Module 8 used when `BuildConfig.USE_MOCK_API == true`.
 *
 * Seeds:
 * - **10 notifications** across all notification types for demo citizen `u-citizen-1`
 *   (plus 2 separate notifications for `u-officer-1` to verify multi-account isolation)
 * - **Complaints covering ALL 8 lifecycle stages** (`CE-2026-3001` .. `CE-2026-3008`),
 *   plus `CE-2026-3009` (reopened), `CE-2026-3010` (rejected with reason),
 *   and `CE-2026-3011` (repaired > 15 days ago — ineligible for reopen),
 *   plus mirrors Module 2's `CE-2026-1041..1046` IDs for seamless cross-module tracking.
 * - `simulateStatusChange(code)` advances any complaint to its next stage and fires a
 *   matching in-app + local notification (respecting user preferences & duplicate guard).
 */
@Singleton
class FakeTrackingRepository @Inject constructor(
    private val notificationDao: NotificationDao,
    private val trackedDao: TrackedComplaintDao,
    private val tokenStorage: SecureTokenStorage,
    private val prefsStorage: NotificationPreferencesStorage,
    private val notificationHelper: NotificationHelper,
    private val networkUtils: NetworkUtils,
    moshi: Moshi,
) : TrackingRepository {

    private val historyAdapter: JsonAdapter<List<StatusHistoryItem>> =
        moshi.adapter(Types.newParameterizedType(List::class.java, StatusHistoryItem::class.java))

    private val trackedRecords = mutableMapOf<String, TrackedComplaint>()
    private val notificationStore = mutableMapOf<String, MutableList<AppNotification>>()
    private val reopenStore = mutableMapOf<String, MutableList<ReopenRequest>>()
    private var nextEventCounter = 100
    private var seeded = false

    private fun ensureSeeded() {
        if (seeded) return
        seeded = true

        // 8-stage showcase complaints (Erode neighborhoods, zero PII)
        val stageList = listOf(
            "CE-2026-3001" to (ComplaintStatus.SUBMITTED to "Pothole"),
            "CE-2026-3002" to (ComplaintStatus.AI_DETECTION_COMPLETED to "Road Damage"),
            "CE-2026-3003" to (ComplaintStatus.UNDER_REVIEW to "Garbage"),
            "CE-2026-3004" to (ComplaintStatus.ASSIGNED to "Broken Streetlight"),
            "CE-2026-3005" to (ComplaintStatus.WORK_ASSIGNED to "Drainage Blockage"),
            "CE-2026-3006" to (ComplaintStatus.IN_PROGRESS to "Waterlogging"),
            "CE-2026-3007" to (ComplaintStatus.REPAIRED to "Pothole"),
            "CE-2026-3008" to (ComplaintStatus.CLOSED to "Garbage"),
        )
        val areas = listOf(
            "Erode Bus Stand", "Perundurai Road", "Mettur Road", "Surampatti",
            "Thindal", "Sathy Road", "Sampath Nagar", "Karungalpalayam",
        )
        stageList.forEachIndexed { idx, (code, pair) ->
            val (status, cat) = pair
            trackedRecords[code] = TrackedComplaint(
                id = code,
                complaintCode = code,
                category = cat,
                status = status.apiValue,
                area = areas[idx],
                district = "Erode",
                statusHistory = buildSeedHistoryUpTo(status, daysAgoStart = 10 - idx),
                completedAt = if (status.isResolved) isoDaysAgo(2) else null,
                updatedAt = isoDaysAgo(0, hoursAgo = (idx + 1) * 2),
                isOwner = true,
            )
        }

        // Extra statuses
        trackedRecords["CE-2026-3009"] = TrackedComplaint(
            id = "CE-2026-3009",
            complaintCode = "CE-2026-3009",
            category = "Pothole",
            status = ComplaintStatus.REOPENED.apiValue,
            area = "Erode Bus Stand",
            district = "Erode",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.REPAIRED, daysAgoStart = 12) +
                StatusHistoryItem(
                    status = ComplaintStatus.REOPENED.apiValue,
                    note = "Citizen reported the patch reopened after rain.",
                    timestamp = isoDaysAgo(0, hoursAgo = 5),
                    updatedBy = "Citizen",
                ),
            completedAt = isoDaysAgo(4),
            updatedAt = isoDaysAgo(0, hoursAgo = 5),
            isOwner = true,
        )
        trackedRecords["CE-2026-3010"] = TrackedComplaint(
            id = "CE-2026-3010",
            complaintCode = "CE-2026-3010",
            category = "Other",
            status = ComplaintStatus.REJECTED.apiValue,
            area = "Veerappanchatram",
            district = "Erode",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.UNDER_REVIEW, daysAgoStart = 6) +
                StatusHistoryItem(
                    status = ComplaintStatus.REJECTED.apiValue,
                    note = "Rejected: Private property maintenance outside municipal scope.",
                    timestamp = isoDaysAgo(2),
                    updatedBy = "Ward Officer",
                ),
            rejectionReason = "Reported spot is inside private gated premises outside municipal jurisdiction.",
            updatedAt = isoDaysAgo(2),
            isOwner = true,
        )
        // Repaired 22 days ago -> ineligible for reopen (> 15 day window)
        trackedRecords["CE-2026-3011"] = TrackedComplaint(
            id = "CE-2026-3011",
            complaintCode = "CE-2026-3011",
            category = "Road Damage",
            status = ComplaintStatus.CLOSED.apiValue,
            area = "Thindal",
            district = "Erode",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.CLOSED, daysAgoStart = 28),
            completedAt = isoDaysAgo(22),
            updatedAt = isoDaysAgo(22),
            isOwner = true,
        )

        // Cross-reference Module 2 sample complaints so tracking works from Home/List IDs too
        trackedRecords["CE-2026-1046"] = TrackedComplaint(
            id = "CE-2026-1046",
            complaintCode = "CE-2026-1046",
            category = "Pothole",
            status = ComplaintStatus.SUBMITTED.apiValue,
            area = "Indiranagar",
            district = "Bengaluru Urban",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.SUBMITTED, daysAgoStart = 1),
            updatedAt = isoDaysAgo(0, hoursAgo = 3),
            isOwner = true,
        )
        trackedRecords["CE-2026-1045"] = TrackedComplaint(
            id = "CE-2026-1045",
            complaintCode = "CE-2026-1045",
            category = "Garbage",
            status = ComplaintStatus.IN_PROGRESS.apiValue,
            area = "Ulsoor",
            district = "Bengaluru Urban",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.IN_PROGRESS, daysAgoStart = 4),
            updatedAt = isoDaysAgo(0, hoursAgo = 6),
            isOwner = true,
        )
        trackedRecords["CE-2026-1044"] = TrackedComplaint(
            id = "CE-2026-1044",
            complaintCode = "CE-2026-1044",
            category = "Broken Streetlight",
            status = ComplaintStatus.UNDER_REVIEW.apiValue,
            area = "Shanthinagar",
            district = "Bengaluru Urban",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.UNDER_REVIEW, daysAgoStart = 3),
            updatedAt = isoDaysAgo(1),
            isOwner = true,
        )
        trackedRecords["CE-2026-1043"] = TrackedComplaint(
            id = "CE-2026-1043",
            complaintCode = "CE-2026-1043",
            category = "Road Damage",
            status = ComplaintStatus.REPAIRED.apiValue,
            area = "Domlur",
            district = "Bengaluru Urban",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.REPAIRED, daysAgoStart = 7),
            completedAt = isoDaysAgo(3),
            updatedAt = isoDaysAgo(3),
            isOwner = true,
        )
        trackedRecords["CE-2026-1042"] = TrackedComplaint(
            id = "CE-2026-1042",
            complaintCode = "CE-2026-1042",
            category = "Drainage Blockage",
            status = ComplaintStatus.CLOSED.apiValue,
            area = "Vasanth Nagar",
            district = "Bengaluru Urban",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.CLOSED, daysAgoStart = 12),
            completedAt = isoDaysAgo(5),
            updatedAt = isoDaysAgo(5),
            isOwner = true,
        )
        trackedRecords["CE-2026-1041"] = TrackedComplaint(
            id = "CE-2026-1041",
            complaintCode = "CE-2026-1041",
            category = "Waterlogging",
            status = ComplaintStatus.WITHDRAWN.apiValue,
            area = "MG Road",
            district = "Bengaluru Urban",
            statusHistory = listOf(
                StatusHistoryItem(
                    status = ComplaintStatus.SUBMITTED.apiValue,
                    note = "Complaint submitted by citizen.",
                    timestamp = isoDaysAgo(14),
                    updatedBy = "Citizen",
                ),
                StatusHistoryItem(
                    status = ComplaintStatus.WITHDRAWN.apiValue,
                    note = "Withdrawn by citizen: Already reported by neighbor.",
                    timestamp = isoDaysAgo(14),
                    updatedBy = "Citizen",
                ),
            ),
            updatedAt = isoDaysAgo(14),
            isOwner = true,
        )
        // Public-only sample owned by another user (no PII)
        trackedRecords["CE-2026-2001"] = TrackedComplaint(
            id = "CE-2026-2001",
            complaintCode = "CE-2026-2001",
            category = "Pothole",
            status = ComplaintStatus.IN_PROGRESS.apiValue,
            area = "Erode Bus Stand",
            district = "Erode",
            statusHistory = buildSeedHistoryUpTo(ComplaintStatus.IN_PROGRESS, daysAgoStart = 5),
            updatedAt = isoDaysAgo(0, hoursAgo = 4),
            isOwner = false,
        )

        // Pre-seed 1 pending reopen request on CE-2026-3008 to demonstrate duplicate blocking
        reopenStore["CE-2026-3008"] = mutableListOf(
            ReopenRequest(
                id = "rop-3008-1",
                complaintId = "CE-2026-3008",
                reason = "Garbage piles reappeared at the same corner the morning after cleanup.",
                photoUrls = emptyList(),
                status = ReopenStatus.PENDING.apiValue,
                createdAt = isoDaysAgo(1),
            ),
        )

        // Seed 10 varied notifications for demo citizen u-citizen-1
        notificationStore["u-citizen-1"] = mutableListOf(
            AppNotification(
                id = "n-1",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3007",
                complaintCode = "CE-2026-3007",
                type = NotificationType.REPAIR_COMPLETED.apiValue,
                title = "Repair Completed",
                message = "Pothole at Sampath Nagar (CE-2026-3007) has been repaired. Tap to review or reopen within 15 days.",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 1),
            ),
            AppNotification(
                id = "n-2",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3006",
                complaintCode = "CE-2026-3006",
                type = NotificationType.STATUS_CHANGED.apiValue,
                title = "Repair in Progress",
                message = "A crew has started waterlogging drainage work on Sathy Road.",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 2),
            ),
            AppNotification(
                id = "n-3",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3009",
                complaintCode = "CE-2026-3009",
                type = NotificationType.REOPEN_UPDATE.apiValue,
                title = "Reopen Request Accepted",
                message = "CE-2026-3009 has been reopened and moved back to officer review.",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 5),
            ),
            AppNotification(
                id = "n-4",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3010",
                complaintCode = "CE-2026-3010",
                type = NotificationType.COMPLAINT_REJECTED.apiValue,
                title = "Complaint Rejected",
                message = "CE-2026-3010 was rejected: outside municipal road jurisdiction.",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 9),
            ),
            AppNotification(
                id = "n-5",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3005",
                complaintCode = "CE-2026-3005",
                type = NotificationType.STATUS_CHANGED.apiValue,
                title = "Work Assigned to Field Worker",
                message = "Field crew scheduled for Drainage Blockage at Thindal.",
                isRead = true,
                createdAt = isoDaysAgo(1, hoursAgo = 2),
            ),
            AppNotification(
                id = "n-6",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3004",
                complaintCode = "CE-2026-3004",
                type = NotificationType.STATUS_CHANGED.apiValue,
                title = "Assigned to Department",
                message = "Broken Streetlight report routed to Electrical Department.",
                isRead = true,
                createdAt = isoDaysAgo(1, hoursAgo = 8),
            ),
            AppNotification(
                id = "n-7",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3003",
                complaintCode = "CE-2026-3003",
                type = NotificationType.DEADLINE_ALERT.apiValue,
                title = "SLA Reminder (Preview)",
                message = "Placeholder alert: CE-2026-3003 review target is approaching.",
                isRead = true,
                createdAt = isoDaysAgo(2, hoursAgo = 4),
            ),
            AppNotification(
                id = "n-8",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3008",
                complaintCode = "CE-2026-3008",
                type = NotificationType.REOPEN_UPDATE.apiValue,
                title = "Reopen Request Submitted",
                message = "We received your reopen request for CE-2026-3008. Pending officer review.",
                isRead = true,
                createdAt = isoDaysAgo(2, hoursAgo = 10),
            ),
            AppNotification(
                id = "n-9",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3002",
                complaintCode = "CE-2026-3002",
                type = NotificationType.STATUS_CHANGED.apiValue,
                title = "AI Detection Completed",
                message = "Image verification completed for Road Damage at Perundurai Road.",
                isRead = true,
                createdAt = isoDaysAgo(3),
            ),
            AppNotification(
                id = "n-10",
                userId = "u-citizen-1",
                complaintId = "CE-2026-3001",
                complaintCode = "CE-2026-3001",
                type = NotificationType.STATUS_CHANGED.apiValue,
                title = "Complaint Submitted",
                message = "Your report CE-2026-3001 has been logged at Erode Bus Stand.",
                isRead = true,
                createdAt = isoDaysAgo(4),
            ),
        )

        // Separate alerts for Officer account (Module 5 types; keeps count = 2 for isolation test)
        notificationStore["u-officer-1"] = mutableListOf(
            AppNotification(
                id = "no-1",
                userId = "u-officer-1",
                complaintId = "CE-2026-5001",
                complaintCode = "CE-2026-5001",
                type = NotificationType.NEW_COMPLAINT.apiValue,
                title = "New Complaint in Queue",
                message = "CE-2026-5001 (Pothole, Erode Bus Stand) is ready for officer review.",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 1),
            ),
            AppNotification(
                id = "no-2",
                userId = "u-officer-1",
                complaintId = "CE-2026-5005",
                complaintCode = "CE-2026-5005",
                type = NotificationType.REROUTED_COMPLAINT.apiValue,
                title = "Complaint Rerouted to Roads",
                message = "CE-2026-5005 was rerouted to Roads & Bridges for review.",
                isRead = false,
                createdAt = isoDaysAgo(1),
            ),
        )

        // Module 7: Seed 3 worker notifications (task_assigned, deadline_alert, rework_needed)
        notificationStore["u-worker-1"] = mutableListOf(
            AppNotification(
                id = "nw-1",
                userId = "u-worker-1",
                complaintId = "WT-2026-4001",
                complaintCode = "CE-2026-2002",
                type = NotificationType.TASK_ASSIGNED.apiValue,
                title = "New Task Assigned",
                message = "High-priority pothole repair near Erode Central Bus Stand (WT-2026-4001).",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 1),
            ),
            AppNotification(
                id = "nw-2",
                userId = "u-worker-1",
                complaintId = "WT-2026-4005",
                complaintCode = "CE-2026-2031",
                type = NotificationType.REWORK_NEEDED.apiValue,
                title = "Rework Needed",
                message = "Officer requested rework on WT-2026-4005: after photo blurry and edge uneven.",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 3),
            ),
            AppNotification(
                id = "nw-3",
                userId = "u-worker-1",
                complaintId = "WT-2026-4002",
                complaintCode = "CE-2026-2012",
                type = NotificationType.DEADLINE_ALERT.apiValue,
                title = "Deadline Approaching",
                message = "Streetlight task WT-2026-4002 on Perundurai Road is due today.",
                isRead = false,
                createdAt = isoDaysAgo(0, hoursAgo = 5),
            ),
        )
    }

    override fun observeNotifications(userId: String): Flow<List<AppNotification>> =
        notificationDao.observeForUser(userId).map { list ->
            TrackingUtils.deduplicateNotifications(list.map { it.toModel() })
        }

    override fun observeUnreadCount(userId: String): Flow<Int> =
        notificationDao.observeUnreadCount(userId)

    override suspend fun trackComplaint(
        complaintCode: String,
    ): ApiResult<CachedTrackingResult<TrackedComplaint>> {
        ensureSeeded()
        val code = complaintCode.trim().uppercase(Locale.US)
        if (code.isEmpty()) {
            return ApiResult.Error(ApiErrorType.VALIDATION, "Please enter a complaint ID to track.")
        }
        val viewerId = tokenStorage.getUser()?.id.orEmpty()

        if (!networkUtils.isConnected()) {
            val cachedEntity = trackedDao.getByCode(code)
            val cached = cachedEntity?.toModel(historyAdapter)?.let { model ->
                if (cachedEntity.viewerUserId.isNotBlank() && cachedEntity.viewerUserId != viewerId) {
                    model.copy(isOwner = false)
                } else {
                    model
                }
            }
            return if (cached != null) {
                ApiResult.Success(
                    CachedTrackingResult(
                        data = cached,
                        fromCache = true,
                        offlineMessage = "You're offline. Showing last cached status.",
                    ),
                )
            } else {
                ApiResult.Error(ApiErrorType.NETWORK, "No internet connection and no cached status for $code.")
            }
        }

        delay(280)
        val record = trackedRecords[code]
            ?: return ApiResult.Error(
                ApiErrorType.NOT_FOUND,
                "No complaint found with ID \"$code\". Try CE-2026-3001 through CE-2026-3011.",
            )
        trackedDao.upsert(record.toEntity(viewerId, historyAdapter))
        return ApiResult.Success(CachedTrackingResult(data = record, fromCache = false))
    }

    override suspend fun refreshNotifications(
        unreadOnly: Boolean,
        page: Int,
        pageSize: Int,
    ): ApiResult<CachedTrackingResult<NotificationListResponse>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        if (!networkUtils.isConnected()) {
            val cached = notificationDao.getForUser(user.id).map { it.toModel() }
            return ApiResult.Success(
                CachedTrackingResult(
                    data = NotificationListResponse(
                        items = if (unreadOnly) cached.filter { !it.isRead } else cached,
                        page = 1,
                        pageSize = pageSize,
                        total = cached.size,
                        unreadCount = TrackingUtils.computeUnreadCount(cached),
                        hasMore = false,
                    ),
                    fromCache = true,
                    offlineMessage = "Offline: showing cached notifications.",
                ),
            )
        }

        delay(220)
        val list = notificationStore.getOrPut(user.id) { mutableListOf() }
        val deduped = TrackingUtils.deduplicateNotifications(list.toList())
        notificationDao.upsertAll(deduped.map { it.toEntity() })
        val filtered = if (unreadOnly) deduped.filter { !it.isRead } else deduped
        return ApiResult.Success(
            CachedTrackingResult(
                data = NotificationListResponse(
                    items = filtered,
                    page = page,
                    pageSize = pageSize,
                    total = deduped.size,
                    unreadCount = TrackingUtils.computeUnreadCount(deduped),
                    hasMore = false,
                ),
                fromCache = false,
            ),
        )
    }

    override suspend fun getUnreadCount(): ApiResult<Int> {
        ensureSeeded()
        val user = tokenStorage.getUser() ?: return ApiResult.Success(0)
        val list = notificationStore[user.id].orEmpty()
        return ApiResult.Success(TrackingUtils.computeUnreadCount(list))
    }

    override suspend fun markAsRead(notificationId: String): ApiResult<Unit> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Session expired.")
        notificationStore[user.id]?.let { list ->
            val idx = list.indexOfFirst { it.id == notificationId }
            if (idx != -1) list[idx] = list[idx].copy(isRead = true)
        }
        notificationDao.markRead(user.id, notificationId)
        return ApiResult.Success(Unit)
    }

    override suspend fun markAllAsRead(): ApiResult<Unit> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Session expired.")
        notificationStore[user.id]?.let { list ->
            for (i in list.indices) {
                list[i] = list[i].copy(isRead = true)
            }
        }
        notificationDao.markAllRead(user.id)
        return ApiResult.Success(Unit)
    }

    override suspend fun deleteNotification(notificationId: String): ApiResult<Unit> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Session expired.")
        notificationStore[user.id]?.removeAll { it.id == notificationId }
        notificationDao.deleteById(user.id, notificationId)
        return ApiResult.Success(Unit)
    }

    override suspend fun saveIncomingNotification(notification: AppNotification) {
        ensureSeeded()
        val user = tokenStorage.getUser() ?: return
        if (notification.userId.isNotBlank() && notification.userId != user.id) return
        val normalized = notification.copy(userId = user.id)
        val store = notificationStore.getOrPut(user.id) { mutableListOf() }
        val merged = TrackingUtils.deduplicateNotifications(listOf(normalized) + store)
        store.clear()
        store.addAll(merged)
        notificationDao.upsertAll(merged.map { it.toEntity() })
    }

    /**
     * Mock-backend helper used by [FakeOfficerRepository] to deliver cross-role alerts
     * (officer -> citizen or rerouted complaint -> receiving officer) into the recipient's
     * mock server inbox WITHOUT leaking into another logged-in user's local Room cache.
     */
    suspend fun enqueueServerNotification(notification: AppNotification) {
        ensureSeeded()
        val targetUserId = notification.userId
        if (targetUserId.isBlank()) return
        val normalized = notification.copy(userId = targetUserId)
        val store = notificationStore.getOrPut(targetUserId) { mutableListOf() }
        val merged = TrackingUtils.deduplicateNotifications(listOf(normalized) + store)
        store.clear()
        store.addAll(merged)
        if (tokenStorage.getUser()?.id == targetUserId) {
            notificationDao.upsertAll(merged.map { it.toEntity() })
        }
    }

    override suspend fun registerDeviceToken(token: String?): ApiResult<Unit> {
        val finalToken = token?.takeIf { it.isNotBlank() } ?: prefsStorage.getFcmToken()
            ?: return ApiResult.Success(Unit)
        prefsStorage.saveFcmToken(finalToken)
        return ApiResult.Success(Unit)
    }

    override suspend fun clearSessionDataAndUnregisterDevice() {
        prefsStorage.clearFcmToken()
        notificationDao.clearAll()
        trackedDao.clearAll()
        notificationHelper.clearAllOsNotifications()
    }

    override suspend fun submitReopenRequest(
        complaintId: String,
        reason: String,
        photos: List<LocalPhotoItem>,
    ): ApiResult<ReopenRequest> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Session expired.")
        val code = complaintId.uppercase(Locale.US)
        val record = trackedRecords[code]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $code not found.")

        val existing = reopenStore[code].orEmpty()
        val eligibility = TrackingUtils.checkReopenEligibility(
            status = record.complaintStatus,
            referenceTimestamp = record.completedAt ?: record.updatedAt,
            existingRequests = existing,
        )
        if (!eligibility.canReopen) {
            return ApiResult.Error(ApiErrorType.CONFLICT, eligibility.reason)
        }

        val err = TrackingUtils.validateReopenReason(reason)
        if (err != null) return ApiResult.Error(ApiErrorType.VALIDATION, err)

        delay(450)
        val request = ReopenRequest(
            id = "rop-${code}-${nextEventCounter++}",
            complaintId = code,
            reason = reason.trim(),
            photoUrls = photos.map { it.uriString },
            status = ReopenStatus.PENDING.apiValue,
            createdAt = nowFormatted(),
        )
        reopenStore.getOrPut(code) { mutableListOf() }.add(0, request)

        // Create matching in-app notification for the user
        val notif = AppNotification(
            id = "n-sim-${nextEventCounter++}",
            userId = user.id,
            complaintId = code,
            complaintCode = code,
            type = NotificationType.REOPEN_UPDATE.apiValue,
            title = "Reopen Request Submitted",
            message = "Your reopen request for $code is now pending officer review.",
            isRead = false,
            createdAt = nowFormatted(),
        )
        saveIncomingNotification(notif)
        notificationHelper.showLocalNotificationIfAllowed(notif, prefsStorage.getPreferences())
        return ApiResult.Success(request)
    }

    override suspend fun getReopenRequests(complaintId: String): ApiResult<List<ReopenRequest>> {
        ensureSeeded()
        val code = complaintId.uppercase(Locale.US)
        return ApiResult.Success(reopenStore[code].orEmpty())
    }

    /** Ensures a closed complaint exists in the mock tracking store so Module 11 disputes can submit a Module 8 reopen request. */
    fun ensureTrackedClosedForReopen(
        complaintCode: String,
        category: String,
        area: String,
        completedAtIso: String,
    ) {
        ensureSeeded()
        val code = complaintCode.trim().uppercase(Locale.US)
        if (!trackedRecords.containsKey(code)) {
            trackedRecords[code] = TrackedComplaint(
                id = code,
                complaintCode = code,
                category = category,
                status = ComplaintStatus.CLOSED.apiValue,
                area = area,
                completedAt = completedAtIso,
                updatedAt = completedAtIso,
                isOwner = true,
            )
        }
    }

    override suspend fun simulateStatusChange(complaintCode: String): ApiResult<TrackedComplaint> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in first.")
        val code = complaintCode.trim().uppercase(Locale.US)
        val current = trackedRecords[code]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $code not found.")

        val next = TrackingUtils.nextStageStatus(current.complaintStatus)
        val now = nowFormatted()
        val stageTitle = TrackingUtils.TRACKING_STAGES.firstOrNull { it.status == next }?.title ?: next.label
        val updatedHistory = current.statusHistory + StatusHistoryItem(
            status = next.apiValue,
            note = "Simulated update: $stageTitle",
            timestamp = now,
            updatedBy = "Debug Simulator",
        )
        val updated = current.copy(
            status = next.apiValue,
            statusHistory = updatedHistory,
            completedAt = if (next.isResolved && current.completedAt == null) now else current.completedAt,
            updatedAt = now,
        )
        trackedRecords[code] = updated
        trackedDao.upsert(updated.toEntity(user.id, historyAdapter))

        val type = if (next == ComplaintStatus.REPAIRED || next == ComplaintStatus.CLOSED) {
            NotificationType.REPAIR_COMPLETED
        } else {
            NotificationType.STATUS_CHANGED
        }
        val notif = AppNotification(
            id = "n-sim-${nextEventCounter++}",
            userId = user.id,
            complaintId = updated.id,
            complaintCode = updated.complaintCode,
            type = type.apiValue,
            title = stageTitle,
            message = "${updated.category} at ${updated.area} (${updated.complaintCode}) moved to $stageTitle.",
            isRead = false,
            createdAt = now,
        )
        saveIncomingNotification(notif)
        notificationHelper.showLocalNotificationIfAllowed(notif, prefsStorage.getPreferences())
        return ApiResult.Success(updated)
    }

    private fun buildSeedHistoryUpTo(
        target: ComplaintStatus,
        daysAgoStart: Int,
    ): List<StatusHistoryItem> {
        val targetIdx = TrackingUtils.stageIndexFor(target)
        return TrackingUtils.TRACKING_STAGES.take(targetIdx + 1).mapIndexed { idx, stage ->
            StatusHistoryItem(
                status = stage.status.apiValue,
                note = stage.description,
                timestamp = isoDaysAgo((daysAgoStart - idx).coerceAtLeast(0), hoursAgo = (targetIdx - idx) * 2),
                updatedBy = when (stage.status) {
                    ComplaintStatus.SUBMITTED -> "Citizen"
                    ComplaintStatus.AI_DETECTION_COMPLETED -> "CivicEye AI Pipeline"
                    ComplaintStatus.WORK_ASSIGNED, ComplaintStatus.IN_PROGRESS, ComplaintStatus.REPAIRED -> "Field Crew"
                    else -> "Ward Officer"
                },
            )
        }
    }

    private fun isoDaysAgo(daysAgo: Int, hoursAgo: Int = 0): String {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            add(Calendar.HOUR_OF_DAY, -hoursAgo)
        }
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(cal.time)
    }

    private fun nowFormatted(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
}
