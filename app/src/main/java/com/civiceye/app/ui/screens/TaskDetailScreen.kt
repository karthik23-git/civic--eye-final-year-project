package com.civiceye.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.SyncState
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.BeforeAfterView
import com.civiceye.app.ui.components.ConfidenceBar
import com.civiceye.app.ui.components.DeadlineLabel
import com.civiceye.app.ui.components.DemoModeBadge
import com.civiceye.app.ui.components.PriorityChip
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.SyncStatusBadge
import com.civiceye.app.ui.components.WorkerOutlinedButton
import com.civiceye.app.ui.components.WorkerPrimaryButton
import com.civiceye.app.ui.components.WorkerStatusChip
import com.civiceye.app.ui.components.ZoomablePhotoDialog
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.AiUtils
import com.civiceye.app.utils.GeoUtils
import com.civiceye.app.utils.WorkerRules
import com.civiceye.app.viewmodel.TaskDetailUiState
import com.example.BuildConfig

/**
 * Screen 3 (Worker): Task Details + Screen 5 (Start Work confirm dialog).
 * Displays citizen problem photos (carousel + pinch zoom), dismissible road-work safety reminder,
 * read-only AI summary, rework reason banner if rejected, timeline, and status-driven 56dp actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    taskId: String,
    uiState: TaskDetailUiState,
    onLoad: (String) -> Unit,
    onDismissSafety: () -> Unit,
    onNavigateClick: () -> Unit,
    onOpenStartDialog: () -> Unit,
    onDismissStartDialog: () -> Unit,
    onStartRemarksChange: (String) -> Unit,
    onConfirmStartWork: () -> Unit,
    onAddPhotosClick: () -> Unit,
    onCompleteRepairClick: () -> Unit,
    onReportIssueClick: () -> Unit,
    onSimulateConflict: () -> Unit,
    onBackClick: () -> Unit,
) {
    var zoomedImage by remember { mutableStateOf<Triple<Any, String, String?>?>(null) }

    LaunchedEffect(taskId) {
        onLoad(taskId)
    }

    zoomedImage?.let { (model, title, subtitle) ->
        ZoomablePhotoDialog(
            imageModel = model,
            title = title,
            subtitle = subtitle,
            onDismiss = { zoomedImage = null },
        )
    }

    // Screen 5: Start Work confirm dialog with optional remarks
    if (uiState.showStartDialog) {
        AlertDialog(
            onDismissRequest = onDismissStartDialog,
            title = { Text("Start work on this task?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your start timestamp will be saved and the status moves from New to In Progress. Make sure before photos are captured.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = uiState.startRemarks,
                        onValueChange = onStartRemarksChange,
                        label = { Text("Remarks (optional)") },
                        placeholder = { Text("e.g., Barricaded lane and began inspection") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_work_remarks_input"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmStartWork,
                    enabled = !uiState.isStartingWork,
                    modifier = Modifier.testTag("confirm_start_work_button"),
                ) {
                    Text(if (uiState.isStartingWork) "Starting..." else "Start Work")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissStartDialog) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.detail?.task?.complaintCode ?: "Task Details") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val detail = uiState.detail
        when {
            uiState.isLoading && detail == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = CivicTealPrimary)
                }
            }
            detail == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StatusBanner(
                        message = uiState.errorMessage ?: "Task could not be loaded.",
                        type = BannerType.ERROR,
                    )
                }
            }
            else -> {
                val task = detail.task
                val status = task.taskStatus
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .testTag("task_detail_screen"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!uiState.offlineBanner.isNullOrBlank()) {
                        item { StatusBanner(message = uiState.offlineBanner, type = BannerType.INFO) }
                    }
                    if (!uiState.infoMessage.isNullOrBlank()) {
                        item { StatusBanner(message = uiState.infoMessage, type = BannerType.SUCCESS) }
                    }
                    if (!uiState.errorMessage.isNullOrBlank()) {
                        item { StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR) }
                    }

                    // Short dismissible road-work safety reminder
                    if (uiState.showSafetyReminder && status.isActive) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFEF3C7),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HealthAndSafety,
                                        contentDescription = null,
                                        tint = Color(0xFF92400E),
                                    )
                                    Text(
                                        text = "Road safety: Wear a reflective safety vest and set up traffic cones before working.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = Color(0xFF78350F),
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = onDismissSafety) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss safety reminder",
                                            tint = Color(0xFF92400E),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rework reason banner (Module 11 placeholder)
                    if (status == WorkTaskStatus.REJECTED_BY_OFFICER && !task.reworkReason.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFECACA),
                                border = BorderStroke(1.dp, Color(0xFF991B1B)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = Color(0xFF7F1D1D),
                                        )
                                        Text(
                                            text = "Rework needed (Officer note)",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color(0xFF7F1D1D),
                                        )
                                    }
                                    Text(
                                        text = task.reworkReason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF7F1D1D),
                                    )
                                    Text(
                                        text = "Upload new after photos and submit the repair again.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFF7F1D1D),
                                    )
                                }
                            }
                        }
                    }

                    // Citizen problem photo carousel with tap-to-zoom
                    if (task.problemPhotos.isNotEmpty()) {
                        item {
                            val pagerState = rememberPagerState(pageCount = { task.problemPhotos.size })
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(16.dp)),
                                ) { page ->
                                    val url = task.problemPhotos[page]
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable {
                                                zoomedImage = Triple(url, "Citizen Photo ${page + 1}", task.address)
                                            },
                                    ) {
                                        AsyncImage(
                                            model = url,
                                            contentDescription = "Citizen problem photo ${page + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.6f),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(10.dp),
                                        ) {
                                            Text(
                                                text = "Tap to zoom · ${page + 1}/${task.problemPhotos.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Task summary card
                    item {
                        ElevatedCard(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    WorkerStatusChip(status = status)
                                    if (uiState.hasPendingSync) {
                                        SyncStatusBadge(syncState = SyncState.PENDING_SYNC)
                                    }
                                }
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = task.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PriorityChip(priority = task.taskPriority)
                                    DeadlineLabel(deadline = task.deadline, status = status)
                                }
                                HorizontalDivider()
                                DetailRow("Category", task.category)
                                DetailRow("Address", task.address)
                                DetailRow("Area", task.area)
                                DetailRow("Assigned by", task.assignedBy)
                                DetailRow("Assigned at", task.assignedAt)
                            }
                        }
                    }

                    // Read-only AI result summary (Module 3 reuse)
                    uiState.aiResult?.let { ai ->
                        item {
                            ReadOnlyAiSummaryCard(aiResult = ai)
                        }
                    }

                    // Existing Before/After evidence preview if any
                    if (detail.beforePhotos.isNotEmpty() || detail.afterPhotos.isNotEmpty()) {
                        item {
                            ElevatedCard(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Repair Evidence",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                    BeforeAfterView(
                                        beforePhotos = detail.beforePhotos,
                                        afterPhotos = detail.afterPhotos,
                                        onPhotoClick = { photo ->
                                            val model = photo.localPath?.let { "file://$it" } ?: photo.url
                                            zoomedImage = Triple(model, "${photo.repairImageType.label} Photo", photo.capturedAt)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Completed report summary (read-only for Repaired / Closed)
                    detail.report?.let { report ->
                        item {
                            ElevatedCard(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Submitted Completion Report",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                    DetailRow("Completed", report.workCompletedAt.orEmpty())
                                    DetailRow("Work done", report.repairDescription)
                                    if (!report.materialsUsed.isNullOrBlank()) {
                                        DetailRow("Materials", report.materialsUsed)
                                    }
                                    report.distanceFromSiteMeters?.let { dist ->
                                        DetailRow("Site distance", GeoUtils.formatDistance(dist))
                                    }
                                }
                            }
                        }
                    }

                    // Status-dependent glove-friendly 56dp action buttons
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            WorkerOutlinedButton(
                                text = "Navigate to Site",
                                icon = Icons.Rounded.Navigation,
                                onClick = onNavigateClick,
                                testTag = "task_navigate_button",
                            )
                            if (WorkerRules.canStartWork(status)) {
                                WorkerPrimaryButton(
                                    text = "Start Work",
                                    icon = Icons.Rounded.PlayArrow,
                                    onClick = onOpenStartDialog,
                                    testTag = "task_start_work_button",
                                )
                            }
                            if (WorkerRules.canAddBeforePhotos(status) || WorkerRules.canAddAfterPhotos(status)) {
                                WorkerOutlinedButton(
                                    text = "Add Photos (Before: ${detail.beforePhotos.size}, After: ${detail.afterPhotos.size})",
                                    icon = Icons.Rounded.AddAPhoto,
                                    onClick = onAddPhotosClick,
                                    testTag = "task_add_photos_button",
                                )
                            }
                            if (WorkerRules.canOpenCompleteRepair(status)) {
                                WorkerPrimaryButton(
                                    text = if (status == WorkTaskStatus.REJECTED_BY_OFFICER) {
                                        "Resubmit Repair"
                                    } else {
                                        "Complete Repair"
                                    },
                                    icon = Icons.Rounded.CheckCircle,
                                    onClick = onCompleteRepairClick,
                                    containerColor = if (status == WorkTaskStatus.REJECTED_BY_OFFICER) {
                                        Color(0xFF991B1B)
                                    } else {
                                        CivicTealPrimary
                                    },
                                    testTag = "task_complete_repair_button",
                                )
                            }
                            if (status.isActive) {
                                WorkerOutlinedButton(
                                    text = "Report an Issue",
                                    icon = Icons.Rounded.ReportProblem,
                                    contentColor = Color(0xFFB45309),
                                    onClick = onReportIssueClick,
                                    testTag = "task_report_issue_button",
                                )
                            }
                            if (BuildConfig.USE_MOCK_API && BuildConfig.DEBUG && status.isActive) {
                                TextButton(
                                    onClick = onSimulateConflict,
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) {
                                    Text("Debug: Simulate Officer Conflict (409)")
                                }
                            }
                        }
                    }

                    // Work updates timeline
                    if (detail.updates.isNotEmpty()) {
                        item {
                            ElevatedCard(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Work Updates",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                    detail.updates.forEach { upd ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 6.dp)
                                                    .size(8.dp)
                                                    .background(CivicTealPrimary, CircleShape),
                                            )
                                            Column {
                                                Text(
                                                    text = WorkTaskStatus.fromApiValue(upd.status).label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                )
                                                if (!upd.remarks.isNullOrBlank()) {
                                                    Text(
                                                        text = upd.remarks,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Text(
                                                    text = upd.createdAt,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ReadOnlyAiSummaryCard(aiResult: AiResult) {
    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = CivicTealContainer.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CivicTealPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "AI Summary (Read-only)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CivicTealPrimary,
                    )
                }
                if (aiResult.demoMode) DemoModeBadge()
            }
            Text(
                text = "Detected: ${AiUtils.categoryLabel(aiResult.detectedCategory)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            ConfidenceBar(
                confidence = aiResult.confidence,
                isUnknown = AiUtils.isNothingDetected(aiResult.detectedCategory, aiResult.detections.size),
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
