package com.civiceye.app

import android.app.Application
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.notifications.NotificationSyncWorker
import dagger.hilt.android.HiltAndroidApp
import org.osmdroid.config.Configuration
import java.io.File
import javax.inject.Inject

/**
 * Application entry point that initializes Hilt DI, configures osmdroid's app-private tile cache,
 * creates notification channels, and schedules periodic WorkManager backup sync.
 */
@HiltAndroidApp
class CivicEyeApp : Application() {

    @Inject
    lateinit var notificationHelper: NotificationHelper

    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().apply {
            userAgentValue = "$packageName/1.0"
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        notificationHelper.createChannels()
        NotificationSyncWorker.schedulePeriodicSync(this)
    }
}
