package com.civiceye.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.civiceye.app.MainActivity
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.NotificationPreferences
import com.civiceye.app.data.models.NotificationType
import com.example.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages notification channels, lock-screen privacy (`VISIBILITY_PRIVATE`),
 * deep-link `PendingIntent`s to Complaint Details, and safe Android 13+ permission checks.
 */
@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Creates both required channels (safe to call repeatedly on app start). */
    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val updatesChannel = NotificationChannel(
            CHANNEL_COMPLAINT_UPDATES,
            "Complaint updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Status updates, rejections, and reopen notices for your civic reports."
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }

        val repairChannel = NotificationChannel(
            CHANNEL_REPAIR_COMPLETED,
            "Repair completed",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "High-priority alerts when a reported issue has been repaired."
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }

        manager.createNotificationChannel(updatesChannel)
        manager.createNotificationChannel(repairChannel)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    /**
     * Shows a local OS notification ONLY when the user enabled push + this category
     * and granted POST_NOTIFICATIONS on Android 13+.
     */
    fun showLocalNotificationIfAllowed(
        notification: AppNotification,
        prefs: NotificationPreferences,
        bypassPreferenceCheck: Boolean = false,
    ): Boolean {
        if (!bypassPreferenceCheck && !prefs.isTypeEnabled(notification.notificationType)) {
            return false
        }
        if (!hasNotificationPermission()) {
            return false
        }

        createChannels()

        val channelId = if (notification.notificationType == NotificationType.REPAIR_COMPLETED) {
            CHANNEL_REPAIR_COMPLETED
        } else {
            CHANNEL_COMPLAINT_UPDATES
        }

        val deepLinkIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_COMPLAINT_ID, notification.complaintId)
            putExtra(EXTRA_COMPLAINT_CODE, notification.complaintCode)
            putExtra(EXTRA_NOTIFICATION_ID, notification.id)
            if (notification.notificationType == NotificationType.TASK_ASSIGNED ||
                notification.notificationType == NotificationType.TASK_REASSIGNED ||
                notification.notificationType == NotificationType.DEADLINE_CHANGED ||
                notification.notificationType == NotificationType.REWORK_NEEDED ||
                notification.notificationType == NotificationType.TASK_VERIFIED ||
                notification.complaintId.startsWith("WT-")
            ) {
                putExtra(EXTRA_TASK_ID, notification.complaintId)
            }
            if (notification.notificationType == NotificationType.NEW_COMPLAINT ||
                notification.notificationType == NotificationType.REROUTED_COMPLAINT
            ) {
                putExtra(EXTRA_REVIEW_ID, notification.complaintId)
            }
            if (notification.notificationType == NotificationType.TASK_OVERDUE ||
                notification.notificationType == NotificationType.WORKER_ISSUE ||
                notification.notificationType == NotificationType.CRITICAL_COMPLAINT ||
                notification.notificationType == NotificationType.PRIORITY_RAISED ||
                notification.notificationType == NotificationType.DUPLICATE_SUGGESTED ||
                notification.notificationType == NotificationType.SUPPORTERS_MILESTONE ||
                notification.notificationType == NotificationType.VERIFICATION_WAITING ||
                notification.notificationType == NotificationType.REPAIR_DISPUTED
            ) {
                putExtra(EXTRA_OFFICER_COMPLAINT_ID, notification.complaintId)
            }
            if (notification.notificationType == NotificationType.REPORT_READY ||
                notification.notificationType == NotificationType.REPORT_FAILED ||
                notification.notificationType == NotificationType.SYSTEM_ALERT
            ) {
                putExtra(EXTRA_OPEN_REPORTS, true)
            }
        }
        val requestCode = notification.complaintCode.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Lock-screen privacy: public version displays ONLY the title, hiding message details.
        val publicVersion = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_civiceye)
            .setContentTitle(notification.title)
            .setContentText("Unlock to view complaint update.")
            .build()

        val built = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_civiceye)
            .setContentTitle(notification.title)
            .setContentText(notification.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.message))
            .setPriority(
                if (channelId == CHANNEL_REPAIR_COMPLETED) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                },
            )
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notification.id.hashCode(), built)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /** Removes all CivicEye notifications from the Android shade (called on logout). */
    fun clearAllOsNotifications() {
        NotificationManagerCompat.from(context).cancelAll()
    }

    companion object {
        const val CHANNEL_COMPLAINT_UPDATES = "complaint_updates"
        const val CHANNEL_REPAIR_COMPLETED = "repair_completed"
        const val EXTRA_COMPLAINT_ID = "extra_complaint_id"
        const val EXTRA_COMPLAINT_CODE = "extra_complaint_code"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_REVIEW_ID = "extra_review_id"
        const val EXTRA_OFFICER_COMPLAINT_ID = "extra_officer_complaint_id"
        const val EXTRA_OPEN_REPORTS = "extra_open_reports"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
