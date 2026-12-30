package com.civiceye.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.ui.navigation.CivicEyeNavGraph
import com.civiceye.app.ui.theme.CivicEyeTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single-activity host for CivicEye Compose UI.
 * Extracts push notification & `civiceye://complaint/{code}` deep links on both cold start and warm tap.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var pendingDeepLinkCode by mutableStateOf<String?>(null)
    private var pendingDeepLinkTaskId by mutableStateOf<String?>(null)
    private var pendingDeepLinkReviewId by mutableStateOf<String?>(null)
    private var pendingDeepLinkOfficerComplaintId by mutableStateOf<String?>(null)
    private var pendingDeepLinkOpenReports by mutableStateOf(false)
    private var pendingDeepLinkNotifId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLink(intent)
        setContent {
            CivicEyeTheme {
                CivicEyeNavGraph(
                    deepLinkComplaintCode = pendingDeepLinkCode,
                    deepLinkTaskId = pendingDeepLinkTaskId,
                    deepLinkReviewId = pendingDeepLinkReviewId,
                    deepLinkOfficerComplaintId = pendingDeepLinkOfficerComplaintId,
                    deepLinkOpenReports = pendingDeepLinkOpenReports,
                    deepLinkNotificationId = pendingDeepLinkNotifId,
                    onDeepLinkConsumed = {
                        pendingDeepLinkCode = null
                        pendingDeepLinkTaskId = null
                        pendingDeepLinkReviewId = null
                        pendingDeepLinkOfficerComplaintId = null
                        pendingDeepLinkOpenReports = false
                        pendingDeepLinkNotifId = null
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        if (intent == null) return
        val openReportsExtra = intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_REPORTS, false)
        val openReportsUri = intent.data?.let { it.scheme == "civiceye" && it.host == "reports" } == true
        if (openReportsExtra || openReportsUri) {
            pendingDeepLinkOpenReports = true
            pendingDeepLinkNotifId = intent.getStringExtra(NotificationHelper.EXTRA_NOTIFICATION_ID)
            return
        }
        val extraTaskId = intent.getStringExtra(NotificationHelper.EXTRA_TASK_ID)?.takeIf { it.isNotBlank() }
        val uriTaskId = intent.data?.takeIf {
            it.scheme == "civiceye" && it.host == "task"
        }?.lastPathSegment?.takeIf { it.isNotBlank() }
        val targetTaskId = extraTaskId ?: uriTaskId
        if (!targetTaskId.isNullOrBlank()) {
            pendingDeepLinkTaskId = targetTaskId
            pendingDeepLinkNotifId = intent.getStringExtra(NotificationHelper.EXTRA_NOTIFICATION_ID)
            return
        }

        val extraReviewId = intent.getStringExtra(NotificationHelper.EXTRA_REVIEW_ID)?.takeIf { it.isNotBlank() }
        val uriReviewId = intent.data?.takeIf {
            it.scheme == "civiceye" && it.host == "review"
        }?.lastPathSegment?.takeIf { it.isNotBlank() }
        val targetReviewId = extraReviewId ?: uriReviewId
        if (!targetReviewId.isNullOrBlank()) {
            pendingDeepLinkReviewId = targetReviewId
            pendingDeepLinkNotifId = intent.getStringExtra(NotificationHelper.EXTRA_NOTIFICATION_ID)
            return
        }

        val extraOfficerId = intent.getStringExtra(NotificationHelper.EXTRA_OFFICER_COMPLAINT_ID)?.takeIf { it.isNotBlank() }
        val uriOfficerId = intent.data?.takeIf {
            it.scheme == "civiceye" && it.host == "dashboard"
        }?.lastPathSegment?.takeIf { it.isNotBlank() }
        val targetOfficerId = extraOfficerId ?: uriOfficerId
        if (!targetOfficerId.isNullOrBlank()) {
            pendingDeepLinkOfficerComplaintId = targetOfficerId
            pendingDeepLinkNotifId = intent.getStringExtra(NotificationHelper.EXTRA_NOTIFICATION_ID)
            return
        }

        val extraCode = intent.getStringExtra(NotificationHelper.EXTRA_COMPLAINT_CODE)
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra(NotificationHelper.EXTRA_COMPLAINT_ID)?.takeIf { it.isNotBlank() }
        val uriCode = intent.data?.takeIf {
            it.scheme == "civiceye" && it.host == "complaint"
        }?.lastPathSegment?.takeIf { it.isNotBlank() }

        val targetCode = extraCode ?: uriCode
        if (!targetCode.isNullOrBlank()) {
            pendingDeepLinkCode = targetCode
            pendingDeepLinkNotifId = intent.getStringExtra(NotificationHelper.EXTRA_NOTIFICATION_ID)
        }
    }
}
