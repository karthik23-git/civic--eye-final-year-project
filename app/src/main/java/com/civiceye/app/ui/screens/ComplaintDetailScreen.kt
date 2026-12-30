package com.civiceye.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.civiceye.app.data.models.AiResultStatus
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.StatusHistoryItem
import com.civiceye.app.ui.components.AiResultSection
import com.civiceye.app.ui.components.AppTextField
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.CitizenPriorityBadge
import com.civiceye.app.ui.components.OsmMapPreview
import com.civiceye.app.ui.components.PrimaryButton
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.StatusChip
import com.civiceye.app.ui.components.StatusTracker
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.ComplaintDetailUiState
import com.example.BuildConfig
import java.util.Locale

/**
 * Complaint Details screen showing:
 * - Image carousel (`HorizontalPager` + Coil)
 * - Status badge, category, description
 * - OpenStreetMap (`osmdroid`) preview with pinned coordinates
 * - Status history timeline
 * - Edit and Withdraw buttons shown ONLY while status is "submitted"
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ComplaintDetailScreen(
    complaintId: String,
    uiState: ComplaintDetailUiState,
    onLoad: (String) -> Unit,
    onEditClick: (String) -> Unit,
    onOpenWithdrawDialog: () -> Unit,
    onDismissWithdrawDialog: () -> Unit,
    onWithdrawReasonChange: (String) -> Unit,
    onConfirmWithdraw: () -> Unit,
    onBackClick: () -> Unit,
    allowModify: Boolean = true,
    onReopenClick: (String) -> Unit = {},
    onStartAutoRefresh: (String) -> Unit = {},
    onStopAutoRefresh: () -> Unit = {},
    onSimulateNextStatus: (String) -> Unit = {},
    onRetryAiResult: (String) -> Unit = {},
    priorityLevel: PriorityLevel? = null,
    duplicateSection: @Composable () -> Unit = {},
    repairSection: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(complaintId) {
        onLoad(complaintId)
    }

    // 30-second auto-refresh ONLY while this screen is resumed in the foreground.
    DisposableEffect(lifecycleOwner, complaintId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> onStartAutoRefresh(complaintId)
                Lifecycle.Event.ON_PAUSE -> onStopAutoRefresh()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onStopAutoRefresh()
        }
    }

    if (uiState.showWithdrawDialog) {
        AlertDialog(
            onDismissRequest = { if (!uiState.isWithdrawing) onDismissWithdrawDialog() },
            title = { Text("Withdraw Complaint?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Please tell us why you want to withdraw this complaint. This action cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    AppTextField(
                        value = uiState.withdrawReason,
                        onValueChange = onWithdrawReasonChange,
                        label = "Reason for withdrawal",
                        placeholder = "e.g. Already repaired or duplicate report",
                        errorMessage = uiState.withdrawReasonError,
                        enabled = !uiState.isWithdrawing,
                        singleLine = false,
                        maxLines = 3,
                        testTag = "withdraw_reason_input",
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmWithdraw,
                    enabled = !uiState.isWithdrawing,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_withdraw_button"),
                ) {
                    if (uiState.isWithdrawing) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text("Confirm Withdraw")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissWithdrawDialog,
                    enabled = !uiState.isWithdrawing,
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("complaint_detail_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(
                title = "Complaint Details",
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { onLoad(complaintId) },
                        modifier = Modifier.testTag("detail_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh complaint details",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading && uiState.complaint == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = CivicTealPrimary)
                }
            }
            uiState.complaint == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StatusBanner(
                        message = uiState.errorMessage ?: "Complaint could not be loaded.",
                        type = BannerType.ERROR,
                    )
                }
            }
            else -> {
                val complaint = uiState.complaint
                val canModify = allowModify &&
                    !uiState.isTrackedFallback &&
                    complaint.citizenId.isNotBlank() &&
                    complaint.complaintStatus.canEdit

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 540.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (!uiState.offlineMessage.isNullOrBlank()) {
                            StatusBanner(message = uiState.offlineMessage, type = BannerType.INFO)
                        }
                        if (!uiState.debugMessage.isNullOrBlank()) {
                            StatusBanner(message = uiState.debugMessage, type = BannerType.SUCCESS)
                        }
                        if (!uiState.actionSuccess.isNullOrBlank()) {
                            StatusBanner(message = uiState.actionSuccess, type = BannerType.SUCCESS)
                        }
                        if (!uiState.errorMessage.isNullOrBlank()) {
                            StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
                        }

                        // Image Carousel
                        if (complaint.images.isNotEmpty()) {
                            val pagerState = rememberPagerState(pageCount = { complaint.images.size })
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxSize(),
                                ) { page ->
                                    AsyncImage(
                                        model = complaint.images[page].url,
                                        contentDescription = complaint.images[page].caption.ifBlank { "Complaint image" },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                if (complaint.images.size > 1) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 10.dp)
                                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        repeat(complaint.images.size) { index ->
                                            val active = pagerState.currentPage == index
                                            Box(
                                                modifier = Modifier
                                                    .size(if (active) 8.dp else 6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (active) Color.White else Color.White.copy(alpha = 0.5f),
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Summary & description card
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = complaint.id,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = CivicTealPrimary,
                                    )
                                    StatusChip(status = complaint.complaintStatus)
                                }
                                Text(
                                    text = complaint.categoryName,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = complaint.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Reported: ${complaint.createdAt}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!complaint.withdrawReason.isNullOrBlank()) {
                                    StatusBanner(
                                        message = "Withdrawn reason: ${complaint.withdrawReason}",
                                        type = BannerType.ERROR,
                                    )
                                }
                            }
                        }

                        // Module 9: Citizen-safe priority badge (final label only, no factors/score/ETA)
                        if (priorityLevel != null) {
                            CitizenPriorityBadge(level = priorityLevel)
                        }

                        // Module 3: AI Detection Result (Original vs Annotated, badges, mismatch note, pending poll)
                        AiResultSection(
                            aiResult = uiState.aiResult,
                            isLoading = uiState.isAiLoading,
                            errorMessage = uiState.aiErrorMessage,
                            pollingStopped = uiState.aiPollingStopped,
                            citizenCategoryId = complaint.categoryId,
                            citizenCategoryName = complaint.categoryName,
                            fallbackImageUrl = complaint.images.firstOrNull()?.url,
                            onRetry = { onRetryAiResult(complaint.id) },
                        )

                        // Module 10: Citizen-safe duplicate link banner & supporter count
                        duplicateSection()

                        // Module 11: Privacy-safe repair update & confirm/dispute entry point
                        repairSection()

                        // Edit / Withdraw buttons shown ONLY when status == "submitted"
                        if (canModify) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PrimaryButton(
                                    text = "Edit",
                                    leadingIcon = Icons.Rounded.Edit,
                                    onClick = { onEditClick(complaint.id) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "edit_complaint_button",
                                )
                                OutlinedButton(
                                    onClick = onOpenWithdrawDialog,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .testTag("withdraw_complaint_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Withdraw")
                                }
                            }
                        }

                        // Module 8: Reopen button (only when repaired/closed within 15 days) or pending request card.
                        val pendingReopen = uiState.pendingReopenRequest
                        val eligibility = uiState.reopenEligibility
                        if (allowModify && uiState.isOwner) {
                            when {
                                pendingReopen != null -> {
                                    ElevatedCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pending_reopen_banner"),
                                        shape = MaterialTheme.shapes.large,
                                        colors = CardDefaults.elevatedCardColors(
                                            containerColor = Color(0xFFF3E8FF),
                                        ),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = "Reopen Request Pending",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = Color(0xFF7E22CE),
                                            )
                                            Text(
                                                text = pendingReopen.reason,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "Submitted: ${pendingReopen.createdAt}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF6B21A8),
                                            )
                                        }
                                    }
                                }
                                eligibility?.canReopen == true -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        OutlinedButton(
                                            onClick = { onReopenClick(complaint.id) },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = Color(0xFF7E22CE),
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .testTag("reopen_complaint_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Replay,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Reopen complaint")
                                        }
                                        Text(
                                            text = eligibility.reason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 6.dp),
                                        )
                                    }
                                }
                                (complaint.complaintStatus == ComplaintStatus.REPAIRED ||
                                    complaint.complaintStatus == ComplaintStatus.CLOSED) &&
                                    eligibility != null -> {
                                    Text(
                                        text = eligibility.reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                        }

                        // Map card
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = CivicTealPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "Location",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                OsmMapPreview(
                                    latitude = complaint.location.latitude,
                                    longitude = complaint.location.longitude,
                                )
                                Text(
                                    text = complaint.location.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${complaint.location.area.ifBlank { complaint.location.district }}, ${complaint.location.district} • ${
                                        String.format(
                                            Locale.US,
                                            "%.5f, %.5f",
                                            complaint.location.latitude,
                                            complaint.location.longitude,
                                        )
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = {
                                        val lat = complaint.location.latitude
                                        val lng = complaint.location.longitude
                                        val navIntent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("google.navigation:q=$lat,$lng"),
                                        ).apply { setPackage("com.google.android.apps.maps") }
                                        val geoIntent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("geo:$lat,$lng?q=$lat,$lng"),
                                        )
                                        val browserIntent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=17/$lat/$lng"),
                                        )
                                        try {
                                            context.startActivity(navIntent)
                                        } catch (_: Exception) {
                                            try {
                                                context.startActivity(geoIntent)
                                            } catch (_: Exception) {
                                                context.startActivity(browserIntent)
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("open_in_maps_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Directions,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Open in Google Maps")
                                }
                            }
                        }

                        // Module 8: 8-stage Complaint Progress Tracker
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Progress Tracker (8 Stages)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (uiState.isRefreshing) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = CivicTealPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                val enrichedHistory = if (
                                    uiState.aiResult?.aiStatus == AiResultStatus.COMPLETED &&
                                    complaint.statusHistory.none { it.complaintStatus == ComplaintStatus.AI_DETECTION_COMPLETED }
                                ) {
                                    complaint.statusHistory + StatusHistoryItem(
                                        status = ComplaintStatus.AI_DETECTION_COMPLETED.apiValue,
                                        note = "AI detection finished (${uiState.aiResult.detectionCategory.label}).",
                                        timestamp = uiState.aiResult.createdAt,
                                        updatedBy = "CivicEye AI",
                                    )
                                } else {
                                    complaint.statusHistory
                                }
                                StatusTracker(
                                    currentStatus = complaint.complaintStatus,
                                    history = enrichedHistory,
                                    rejectionReason = complaint.rejectionReason,
                                )
                                if (BuildConfig.DEBUG && BuildConfig.USE_MOCK_API) {
                                    OutlinedButton(
                                        onClick = { onSimulateNextStatus(complaint.id) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("detail_simulate_status_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Simulate Next Status (Debug)")
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
