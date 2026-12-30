package com.civiceye.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.civiceye.app.data.models.NotificationPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.notificationPrefsDataStore by preferencesDataStore(name = "civic_eye_notification_prefs")

/**
 * Stores non-sensitive client preferences for notifications:
 * - Push master toggle & per-type toggles
 * - Pending FCM token (registered with backend once logged in)
 * - Whether POST_NOTIFICATIONS has already been requested after first complaint submission
 */
@Singleton
class NotificationPreferencesStorage @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val PUSH_ENABLED = booleanPreferencesKey("push_enabled")
        val STATUS_CHANGED = booleanPreferencesKey("status_changed")
        val REPAIR_COMPLETED = booleanPreferencesKey("repair_completed")
        val COMPLAINT_REJECTED = booleanPreferencesKey("complaint_rejected")
        val REOPEN_UPDATE = booleanPreferencesKey("reopen_update")
        val DEADLINE_ALERT = booleanPreferencesKey("deadline_alert")
        val FCM_TOKEN = stringPreferencesKey("fcm_token")
        val PROMPTED_NOTIF_PERMISSION = booleanPreferencesKey("prompted_notif_permission")
    }

    val preferencesFlow: Flow<NotificationPreferences> = context.notificationPrefsDataStore.data.map { prefs ->
        NotificationPreferences(
            pushEnabled = prefs[Keys.PUSH_ENABLED] ?: true,
            statusChangedEnabled = prefs[Keys.STATUS_CHANGED] ?: true,
            repairCompletedEnabled = prefs[Keys.REPAIR_COMPLETED] ?: true,
            complaintRejectedEnabled = prefs[Keys.COMPLAINT_REJECTED] ?: true,
            reopenUpdateEnabled = prefs[Keys.REOPEN_UPDATE] ?: true,
            deadlineAlertEnabled = prefs[Keys.DEADLINE_ALERT] ?: true,
        )
    }

    suspend fun getPreferences(): NotificationPreferences = preferencesFlow.first()

    suspend fun updatePreferences(update: NotificationPreferences) {
        context.notificationPrefsDataStore.edit { prefs ->
            prefs[Keys.PUSH_ENABLED] = update.pushEnabled
            prefs[Keys.STATUS_CHANGED] = update.statusChangedEnabled
            prefs[Keys.REPAIR_COMPLETED] = update.repairCompletedEnabled
            prefs[Keys.COMPLAINT_REJECTED] = update.complaintRejectedEnabled
            prefs[Keys.REOPEN_UPDATE] = update.reopenUpdateEnabled
            prefs[Keys.DEADLINE_ALERT] = update.deadlineAlertEnabled
        }
    }

    suspend fun saveFcmToken(token: String) {
        context.notificationPrefsDataStore.edit { prefs ->
            prefs[Keys.FCM_TOKEN] = token
        }
    }

    suspend fun getFcmToken(): String? {
        return context.notificationPrefsDataStore.data.first()[Keys.FCM_TOKEN]?.takeIf { it.isNotBlank() }
    }

    suspend fun clearFcmToken() {
        context.notificationPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.FCM_TOKEN)
        }
    }

    suspend fun hasPromptedNotificationPermission(): Boolean {
        return context.notificationPrefsDataStore.data.first()[Keys.PROMPTED_NOTIF_PERMISSION] ?: false
    }

    suspend fun markNotificationPermissionPrompted() {
        context.notificationPrefsDataStore.edit { prefs ->
            prefs[Keys.PROMPTED_NOTIF_PERMISSION] = true
        }
    }
}
