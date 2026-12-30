package com.civiceye.app.data.repository

import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.NotificationListResponse
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.TrackedComplaint
import kotlinx.coroutines.flow.Flow

/** Result wrapper telling the UI whether data came fresh from API or Room offline cache. */
data class CachedTrackingResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
)

/**
 * Abstraction for Module 8 tracking, Room-backed notifications, FCM device tokens, and reopen requests.
 * Hilt binds [FakeTrackingRepository] or [RemoteTrackingRepository] via `BuildConfig.USE_MOCK_API`.
 */
interface TrackingRepository {
    /** Reactive notification list strictly scoped to the currently logged-in user. */
    fun observeNotifications(userId: String): Flow<List<AppNotification>>

    /** Reactive unread count strictly scoped to the currently logged-in user. */
    fun observeUnreadCount(userId: String): Flow<Int>

    /** Tracks by complaint code (limited public view unless viewer owns it), caching in Room. */
    suspend fun trackComplaint(complaintCode: String): ApiResult<CachedTrackingResult<TrackedComplaint>>

    /** Refreshes notifications from API/mock into Room cache. */
    suspend fun refreshNotifications(
        unreadOnly: Boolean = false,
        page: Int = 1,
        pageSize: Int = 30,
    ): ApiResult<CachedTrackingResult<NotificationListResponse>>

    suspend fun getUnreadCount(): ApiResult<Int>

    suspend fun markAsRead(notificationId: String): ApiResult<Unit>

    suspend fun markAllAsRead(): ApiResult<Unit>

    suspend fun deleteNotification(notificationId: String): ApiResult<Unit>

    /** Persists a push/in-app notification locally (deduplicated by event key). */
    suspend fun saveIncomingNotification(notification: AppNotification)

    /** Uploads the FCM token after login or token refresh (queues locally if logged out). */
    suspend fun registerDeviceToken(token: String? = null): ApiResult<Unit>

    /** Deletes device token on server, clears Room caches, and cancels OS notifications on logout. */
    suspend fun clearSessionDataAndUnregisterDevice()

    suspend fun submitReopenRequest(
        complaintId: String,
        reason: String,
        photos: List<LocalPhotoItem>,
    ): ApiResult<ReopenRequest>

    suspend fun getReopenRequests(complaintId: String): ApiResult<List<ReopenRequest>>

    /**
     * Debug / mock helper allowing testers to advance a complaint's status and generate
     * a matching status notification without a backend server.
     */
    suspend fun simulateStatusChange(complaintCode: String): ApiResult<TrackedComplaint>
}
