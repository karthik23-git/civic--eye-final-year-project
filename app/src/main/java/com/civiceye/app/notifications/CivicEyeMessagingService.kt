package com.civiceye.app.notifications

import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.repository.TrackingRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles Firebase Cloud Messaging (FCM) push tokens and incoming payloads.
 *
 * - On new token: saves it locally and uploads to `/api/devices/register` ONLY if logged in;
 *   otherwise keeps it saved so [AuthViewModel] uploads it immediately after login.
 * - Handles BOTH notification and data payloads (`complaint_id`, `complaint_code`, `type`, `title`, `message`).
 * - Never crashes if `google-services.json` is missing (push simply stays disabled in mock mode).
 */
class CivicEyeMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface MessagingEntryPoint {
        fun trackingRepository(): TrackingRepository
        fun tokenStorage(): SecureTokenStorage
        fun prefsStorage(): NotificationPreferencesStorage
        fun notificationHelper(): NotificationHelper
    }

    private fun entryPoint(): MessagingEntryPoint =
        EntryPointAccessors.fromApplication(applicationContext, MessagingEntryPoint::class.java)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val deps = entryPoint()
        serviceScope.launch {
            deps.prefsStorage().saveFcmToken(token)
            if (deps.tokenStorage().getUser() != null) {
                deps.trackingRepository().registerDeviceToken(token)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val deps = entryPoint()
        val data = remoteMessage.data

        val complaintId = data["complaint_id"] ?: data["complaint_code"].orEmpty()
        val complaintCode = data["complaint_code"] ?: complaintId
        val type = data["type"] ?: "status_changed"
        val title = data["title"]
            ?: remoteMessage.notification?.title
            ?: "CivicEye Update"
        val message = data["message"]
            ?: remoteMessage.notification?.body
            ?: "Tap to view the latest complaint status."
        val targetUserId = data["user_id"].orEmpty()

        val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val notificationId = remoteMessage.messageId ?: "fcm-${complaintCode}-${type}-${now.hashCode()}"

        serviceScope.launch {
            val currentUser = deps.tokenStorage().getUser() ?: return@launch
            // Multi-account safety: never display or store alerts addressed to another user.
            if (targetUserId.isNotBlank() && targetUserId != currentUser.id) return@launch

            val notification = AppNotification(
                id = notificationId,
                userId = currentUser.id,
                complaintId = complaintId,
                complaintCode = complaintCode,
                type = type,
                title = title,
                message = message,
                isRead = false,
                createdAt = now,
            )

            deps.trackingRepository().saveIncomingNotification(notification)
            val prefs = deps.prefsStorage().getPreferences()
            deps.notificationHelper().showLocalNotificationIfAllowed(notification, prefs)
        }
    }
}
