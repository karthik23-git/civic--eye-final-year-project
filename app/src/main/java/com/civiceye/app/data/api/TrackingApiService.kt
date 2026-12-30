package com.civiceye.app.data.api

import com.civiceye.app.data.models.DeviceToken
import com.civiceye.app.data.models.NotificationListResponse
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.TrackedComplaint
import com.civiceye.app.data.models.UnreadCountResponse
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract for Module 8: Complaint Tracking & Notifications.
 * All paths are relative to `BuildConfig.API_BASE_URL` (prefix `/api/`).
 */
interface TrackingApiService {
    @GET("complaints/track/{complaint_code}")
    suspend fun trackComplaint(
        @Path("complaint_code") complaintCode: String,
    ): TrackedComplaint

    @GET("notifications")
    suspend fun getNotifications(
        @Query("unread_only") unreadOnly: Boolean = false,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 20,
    ): NotificationListResponse

    @GET("notifications/unread-count")
    suspend fun getUnreadCount(): UnreadCountResponse

    @PATCH("notifications/{id}/read")
    suspend fun markNotificationRead(
        @Path("id") id: String,
    )

    @PATCH("notifications/read-all")
    suspend fun markAllNotificationsRead()

    @DELETE("notifications/{id}")
    suspend fun deleteNotification(
        @Path("id") id: String,
    )

    @POST("devices/register")
    suspend fun registerDeviceToken(
        @Body body: DeviceToken,
    )

    @DELETE("devices/{token}")
    suspend fun deleteDeviceToken(
        @Path("token") token: String,
    )

    @Multipart
    @POST("complaints/{id}/reopen")
    suspend fun submitReopenRequest(
        @Path("id") complaintId: String,
        @Part("reason") reason: RequestBody,
        @Part images: List<MultipartBody.Part>,
    ): ReopenRequest

    @GET("complaints/{id}/reopen-requests")
    suspend fun getReopenRequests(
        @Path("id") complaintId: String,
    ): List<ReopenRequest>
}
