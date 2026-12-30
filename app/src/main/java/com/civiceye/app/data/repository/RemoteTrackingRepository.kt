package com.civiceye.app.data.repository

import com.civiceye.app.data.api.TrackingApiService
import com.civiceye.app.data.local.NotificationDao
import com.civiceye.app.data.local.NotificationEntity
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.TrackedComplaintDao
import com.civiceye.app.data.local.TrackedComplaintEntity
import com.civiceye.app.data.models.ApiErrorResponse
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.DeviceToken
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.NotificationListResponse
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.StatusHistoryItem
import com.civiceye.app.data.models.TrackedComplaint
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.TrackingUtils
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production implementation for Module 8 connecting Retrofit `/api` endpoints to the Room cache.
 * Falls back cleanly to cached Room records when offline so users still see saved status & alerts.
 */
@Singleton
class RemoteTrackingRepository @Inject constructor(
    private val api: TrackingApiService,
    private val notificationDao: NotificationDao,
    private val trackedDao: TrackedComplaintDao,
    private val tokenStorage: SecureTokenStorage,
    private val prefsStorage: NotificationPreferencesStorage,
    private val notificationHelper: NotificationHelper,
    private val networkUtils: NetworkUtils,
    moshi: Moshi,
) : TrackingRepository {

    private val errorAdapter: JsonAdapter<ApiErrorResponse> =
        moshi.adapter(ApiErrorResponse::class.java)
    private val historyAdapter: JsonAdapter<List<StatusHistoryItem>> =
        moshi.adapter(Types.newParameterizedType(List::class.java, StatusHistoryItem::class.java))

    override fun observeNotifications(userId: String): Flow<List<AppNotification>> =
        notificationDao.observeForUser(userId).map { list ->
            TrackingUtils.deduplicateNotifications(list.map { it.toModel() })
        }

    override fun observeUnreadCount(userId: String): Flow<Int> =
        notificationDao.observeUnreadCount(userId)

    override suspend fun trackComplaint(
        complaintCode: String,
    ): ApiResult<CachedTrackingResult<TrackedComplaint>> {
        val code = complaintCode.trim().uppercase(Locale.US)
        if (code.isEmpty()) {
            return ApiResult.Error(ApiErrorType.VALIDATION, "Please enter a complaint ID to track.")
        }
        val viewerId = tokenStorage.getUser()?.id.orEmpty()

        if (!networkUtils.isConnected()) {
            val cached = readCachedTrackedForViewer(code, viewerId)
            return if (cached != null) {
                ApiResult.Success(
                    CachedTrackingResult(
                        data = cached,
                        fromCache = true,
                        offlineMessage = "You're offline. Showing last saved status.",
                    ),
                )
            } else {
                ApiResult.Error(
                    ApiErrorType.NETWORK,
                    "No internet connection and no saved tracking data for $code.",
                )
            }
        }

        return try {
            val remote = api.trackComplaint(code)
            trackedDao.upsert(remote.toEntity(viewerId, historyAdapter))
            ApiResult.Success(CachedTrackingResult(data = remote, fromCache = false))
        } catch (e: HttpException) {
            if (e.code() == 404) {
                ApiResult.Error(ApiErrorType.NOT_FOUND, "No complaint found with ID \"$code\". Please check and try again.")
            } else {
                ApiResult.Error(mapHttpErrorType(e.code()), parseHttpErrorMessage(e))
            }
        } catch (_: IOException) {
            val cached = readCachedTrackedForViewer(code, viewerId)
            if (cached != null) {
                ApiResult.Success(
                    CachedTrackingResult(
                        data = cached,
                        fromCache = true,
                        offlineMessage = "Connection interrupted. Showing last saved status.",
                    ),
                )
            } else {
                ApiResult.Error(ApiErrorType.NETWORK, "Unable to reach server. Please check your internet connection.")
            }
        }
    }

    private suspend fun readCachedTrackedForViewer(code: String, viewerId: String): TrackedComplaint? {
        val entity = trackedDao.getByCode(code) ?: return null
        val model = entity.toModel(historyAdapter)
        return if (entity.viewerUserId.isNotBlank() && entity.viewerUserId != viewerId) {
            model.copy(isOwner = false)
        } else {
            model
        }
    }

    override suspend fun refreshNotifications(
        unreadOnly: Boolean,
        page: Int,
        pageSize: Int,
    ): ApiResult<CachedTrackingResult<NotificationListResponse>> {
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        if (!networkUtils.isConnected()) {
            val cached = notificationDao.getForUser(user.id).map { it.toModel() }
            val filtered = if (unreadOnly) cached.filter { !it.isRead } else cached
            return ApiResult.Success(
                CachedTrackingResult(
                    data = NotificationListResponse(
                        items = filtered,
                        page = 1,
                        pageSize = pageSize,
                        total = filtered.size,
                        unreadCount = TrackingUtils.computeUnreadCount(cached),
                        hasMore = false,
                    ),
                    fromCache = true,
                    offlineMessage = "Offline: showing cached notifications.",
                ),
            )
        }

        return try {
            val remote = api.getNotifications(unreadOnly = unreadOnly, page = page, pageSize = pageSize)
            val deduped = TrackingUtils.deduplicateNotifications(remote.items)
            notificationDao.upsertAll(deduped.map { it.copy(userId = user.id).toEntity() })
            ApiResult.Success(CachedTrackingResult(data = remote.copy(items = deduped), fromCache = false))
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseHttpErrorMessage(e))
        } catch (_: IOException) {
            val cached = notificationDao.getForUser(user.id).map { it.toModel() }
            ApiResult.Success(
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
                    offlineMessage = "Connection lost: showing cached notifications.",
                ),
            )
        }
    }

    override suspend fun getUnreadCount(): ApiResult<Int> {
        val user = tokenStorage.getUser() ?: return ApiResult.Success(0)
        return try {
            ApiResult.Success(api.getUnreadCount().unreadCount)
        } catch (_: Exception) {
            val cached = notificationDao.getForUser(user.id).map { it.toModel() }
            ApiResult.Success(TrackingUtils.computeUnreadCount(cached))
        }
    }

    override suspend fun markAsRead(notificationId: String): ApiResult<Unit> {
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Session expired.")
        notificationDao.markRead(user.id, notificationId)
        return try {
            api.markNotificationRead(notificationId)
            ApiResult.Success(Unit)
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseHttpErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Success(Unit) // Keep optimistic local read state until next sync
        }
    }

    override suspend fun markAllAsRead(): ApiResult<Unit> {
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Session expired.")
        notificationDao.markAllRead(user.id)
        return try {
            api.markAllNotificationsRead()
            ApiResult.Success(Unit)
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseHttpErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Success(Unit)
        }
    }

    override suspend fun deleteNotification(notificationId: String): ApiResult<Unit> {
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Session expired.")
        notificationDao.deleteById(user.id, notificationId)
        return try {
            api.deleteNotification(notificationId)
            ApiResult.Success(Unit)
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseHttpErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Success(Unit)
        }
    }

    override suspend fun saveIncomingNotification(notification: AppNotification) {
        val currentUser = tokenStorage.getUser() ?: return
        if (notification.userId.isNotBlank() && notification.userId != currentUser.id) return
        val normalized = notification.copy(userId = currentUser.id)
        val existing = notificationDao.getForUser(currentUser.id).map { it.toModel() }
        val deduped = TrackingUtils.deduplicateNotifications(listOf(normalized) + existing)
        if (deduped.any { it.id == normalized.id }) {
            notificationDao.upsert(normalized.toEntity())
        }
    }

    override suspend fun registerDeviceToken(token: String?): ApiResult<Unit> {
        val finalToken = token?.takeIf { it.isNotBlank() } ?: prefsStorage.getFcmToken()
            ?: return ApiResult.Success(Unit)
        prefsStorage.saveFcmToken(finalToken)
        // Only send to backend when authenticated; otherwise keep saved until login.
        if (tokenStorage.getUser() == null) return ApiResult.Success(Unit)

        return try {
            api.registerDeviceToken(
                DeviceToken(
                    token = finalToken,
                    platform = "android",
                    lastUpdated = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()),
                ),
            )
            ApiResult.Success(Unit)
        } catch (_: Exception) {
            ApiResult.Success(Unit) // Retry on next login/token refresh
        }
    }

    override suspend fun clearSessionDataAndUnregisterDevice() {
        val savedToken = prefsStorage.getFcmToken()
        if (!savedToken.isNullOrBlank()) {
            try {
                api.deleteDeviceToken(savedToken)
            } catch (_: Exception) {
                // Best-effort server cleanup
            }
        }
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
        return try {
            val reasonPart = reason.trim().toRequestBody("text/plain".toMediaType())
            val imageParts = photos.mapNotNull { photo ->
                val path = photo.filePath ?: return@mapNotNull null
                val file = File(path)
                if (!file.exists()) return@mapNotNull null
                MultipartBody.Part.createFormData(
                    "images",
                    file.name,
                    file.asRequestBody(photo.mimeType.toMediaType()),
                )
            }
            ApiResult.Success(api.submitReopenRequest(complaintId, reasonPart, imageParts))
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseHttpErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "No internet connection. Please try again when online.")
        }
    }

    override suspend fun getReopenRequests(complaintId: String): ApiResult<List<ReopenRequest>> {
        return try {
            ApiResult.Success(api.getReopenRequests(complaintId))
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseHttpErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Success(emptyList())
        }
    }

    override suspend fun simulateStatusChange(complaintCode: String): ApiResult<TrackedComplaint> {
        return ApiResult.Error(
            ApiErrorType.VALIDATION,
            "Status simulation is available only in mock mode (USE_MOCK_API = true).",
        )
    }

    private fun mapHttpErrorType(code: Int): ApiErrorType = when (code) {
        401 -> ApiErrorType.UNAUTHORIZED
        404 -> ApiErrorType.NOT_FOUND
        409 -> ApiErrorType.CONFLICT
        400, 422 -> ApiErrorType.VALIDATION
        in 500..599 -> ApiErrorType.SERVER
        else -> ApiErrorType.UNKNOWN
    }

    private fun parseHttpErrorMessage(e: HttpException): String {
        val raw = try {
            e.response()?.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        val parsed = raw?.let {
            try {
                val body = errorAdapter.fromJson(it)
                body?.detail ?: body?.message
            } catch (_: Exception) {
                null
            }
        }
        return parsed?.takeIf { it.isNotBlank() } ?: "Server error (${e.code()}). Please try again."
    }
}

internal fun NotificationEntity.toModel(): AppNotification = AppNotification(
    id = id,
    userId = userId,
    complaintId = complaintId,
    complaintCode = complaintCode,
    type = type,
    title = title,
    message = message,
    isRead = isRead,
    createdAt = createdAt,
)

internal fun AppNotification.toEntity(): NotificationEntity = NotificationEntity(
    id = id,
    userId = userId,
    complaintId = complaintId,
    complaintCode = complaintCode,
    type = type,
    title = title,
    message = message,
    isRead = isRead,
    createdAt = createdAt,
)

internal fun TrackedComplaint.toEntity(
    viewerUserId: String,
    historyAdapter: JsonAdapter<List<StatusHistoryItem>>,
): TrackedComplaintEntity = TrackedComplaintEntity(
    complaintCode = complaintCode.uppercase(Locale.US),
    id = id,
    category = category,
    status = status,
    area = area,
    district = district,
    statusHistoryJson = historyAdapter.toJson(statusHistory),
    rejectionReason = rejectionReason,
    completedAt = completedAt,
    updatedAt = updatedAt,
    isOwner = isOwner,
    viewerUserId = viewerUserId,
)

internal fun TrackedComplaintEntity.toModel(
    historyAdapter: JsonAdapter<List<StatusHistoryItem>>,
): TrackedComplaint {
    val parsedHistory = try {
        historyAdapter.fromJson(statusHistoryJson).orEmpty()
    } catch (_: Exception) {
        emptyList()
    }
    return TrackedComplaint(
        id = id,
        complaintCode = complaintCode,
        category = category,
        status = status,
        area = area,
        district = district,
        statusHistory = parsedHistory,
        rejectionReason = rejectionReason,
        completedAt = completedAt,
        updatedAt = updatedAt,
        isOwner = isOwner,
    )
}
