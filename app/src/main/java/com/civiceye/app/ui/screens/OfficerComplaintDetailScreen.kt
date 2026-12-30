package com.civiceye.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.DeadlinePicker
import com.civiceye.app.ui.components.HistoryTimeline
import com.civiceye.app.ui.components.OfficerStatusChip
import com.civiceye.app.ui.components.OverdueLabel
import com.civiceye.app.ui.components.PriorityChip
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.ZoomablePhotoDialog
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.DashboardRules
import com.civiceye.app.viewmodel.OfficerComplaintDetailUiState
import com.example.BuildConfig

/**
 * Screen 3: Officer Complaint Details + Screen 6 Deadline & Priority edit dialogs.
 * Shows photos, AI result summary, current worker assignment (phone + Call dialer button for
 * same department), full immutable history, and status-appropriate action buttons.
 *
 * Hides citizen phone & email. Never allows closing/verifying repairs here (Module 11).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficerComplaintDetailScreen(
    complaintId: String,
    uiState: OfficerComplaintDetailUiState,
    onLoad: (String) -> Unit,
    onBack: () -> Unit,
    onAssignWorker: (String) -> Unit,
    onReassignWorker: (String) -> Unit,
    onOpenDeadlineDialog: () -> Unit,
    onDismissDeadlineDialog: () -> Unit,
    onSubmitDeadline: (Long, String) -> Unit,
    onOpenPriorityDialog: () -> Unit,
    onDismissPriorityDialog: () -> Unit,
    onSubmitPriority: (ManualPriority, String) -> Unit,
    onSimulateConflict: () -> Unit,
    onSimulateWorkerIssue: () -> Unit,
    prioritySection: @Composable () -> Unit = {},
    duplicateSection: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var zoomedUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(complaintId) {
        onLoad(complaintId)
    }

    val detail = uiState.detail
    val complaint = detail?.complaint

    // Screen 6: Deadline edit dialog (reason mandatory when extending)
    if (uiState.showDeadlineDialog && detail?.assignment != null) {
        val currentMillis = DashboardRules.parseIsoMillis(detail.assignment.deadline) ?: System.currentTimeMillis()
        var pickedMillis by remember { mutableLongStateOf(currentMillis.coerceAtLeast(System.currentTimeMillis() + 3_600_000L)) }
        var reason by remember { mutableStateOf("") }
        val isExtending = pickedMillis > currentMillis
        AlertDialog(
            onDismissRequest = onDismissDeadlineDialog,
            title = { Text("Change Deadline") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DeadlinePicker(
                        deadlineMillis = pickedMillis,
                        onDeadlineSelected = { pickedMillis = it },
                        label = "New deadline",
                        suggestedPriority = complaint?.manualPriority,
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (isExtending) "Reason (required when extending)" else "Reason (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSubmitDeadline(pickedMillis, reason) },
                    enabled = !uiState.isSubmitting && !uiState.isOffline,
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                ) { Text(if (uiState.isSubmitting) "Saving..." else "Save Deadline") }
            },
            dismissButton = { TextButton(onClick = onDismissDeadlineDialog) { Text("Cancel") } },
        )
    }

    // Screen 6: Priority edit dialog
    if (uiState.showPriorityDialog && detail?.assignment != null) {
        var pickedPriority by remember { mutableStateOf(complaint?.manualPriority ?: ManualPriority.MEDIUM) }
        var remarks by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissPriorityDialog,
            title = { Text("Change Priority") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ManualPriority.entries.forEach { p ->
                            FilterChip(
                                selected = pickedPriority == p,
                                onClick = { pickedPriority = p },
                                label = { Text(p.label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { remarks = it },
                        label = { Text("Remarks (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSubmitPriority(pickedPriority, remarks) },
                    enabled = !uiState.isSubmitting && !uiState.isOffline,
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                ) { Text(if (uiState.isSubmitting) "Saving..." else "Save Priority") }
            },
            dismissButton = { TextButton(onClick = onDismissPriorityDialog) { Text("Cancel") } },
        )
    }

    zoomedUrl?.let { url ->
        ZoomablePhotoDialog(imageModel = url, title = complaint?.complaintCode ?: "Photo", onDismiss = { zoomedUrl = null })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(complaint?.complaintCode ?: "Complaint Details") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (uiState.isLoading && complaint == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
            return@Scaffold
        }
        if (complaint == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(20.dp), contentAlignment = Alignment.Center) {
                StatusBanner(message = uiState.errorMessage ?: "Complaint not found.", type = BannerType.ERROR)
            }
            return@Scaffold
        }

        val canAssign = DashboardRules.canAssignFirstWorker(complaint.complaintStatus)
        val canEdit = DashboardRules.canEditAssignment(complaint.complaintStatus)

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("officer_complaint_detail_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.offlineBanner != null) StatusBanner(uiState.offlineBanner, BannerType.INFO)
            if (uiState.errorMessage != null) StatusBanner(uiState.errorMessage, BannerType.ERROR)
            if (uiState.successMessage != null) StatusBanner(uiState.successMessage, BannerType.SUCCESS)
            if (!complaint.latestWorkerIssue.isNullOrBlank()) {
                StatusBanner("Worker Issue: ${complaint.latestWorkerIssue}", BannerType.ERROR)
            }

            // Status, Priority, Overdue header
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OfficerStatusChip(complaint.complaintStatus)
                complaint.manualPriority?.let { PriorityChip(it) }
                if (complaint.isOverdue) OverdueLabel()
            }

            // Photo preview
            val photo = complaint.photoUrls.firstOrNull()
            if (photo != null) {
                AsyncImage(
                    model = photo,
                    contentDescription = "Complaint photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { zoomedUrl = photo },
                )
            }

            // Details card (NO citizen phone/email PII)
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${complaint.finalCategory} • ${complaint.area}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(complaint.description, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Department: ${complaint.departmentName} • AI: ${complaint.aiCategory ?: "none"} ${complaint.aiConfidence?.let { "(${(it * 100).toInt()}%)" }.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // TODO(Module 10 - Duplicate Detection): Show linked duplicate complaint IDs here.
                }
            }

            // Module 9: AI Priority Prediction section
            prioritySection()

            // Module 10: Duplicates group, affected citizens, link history, and Unlink
            duplicateSection()

            // Current Assignment Card
            if (detail.assignment != null) {
                val asg = detail.assignment
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Current Assignment", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            detail.worker?.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                                IconButton(
                                    onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) },
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = "Call ${asg.workerName}", tint = CivicTealPrimary)
                                }
                            }
                        }
                        Text("Worker: ${asg.workerName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Deadline: ${asg.deadline}", style = MaterialTheme.typography.bodySmall)
                        if (!asg.instructions.isNullOrBlank()) {
                            Text("Instructions: ${asg.instructions}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Status-gated action buttons
            if (canAssign) {
                Button(
                    onClick = { onAssignWorker(complaint.id) },
                    enabled = !uiState.isOffline && !uiState.isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("assign_worker_button"),
                ) {
                    Icon(Icons.Rounded.Engineering, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (uiState.isOffline) "Needs internet" else "Assign Worker")
                }
            }

            if (canEdit) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onReassignWorker(complaint.id) },
                        enabled = !uiState.isOffline && !uiState.isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reassign")
                    }
                    OutlinedButton(
                        onClick = onOpenDeadlineDialog,
                        enabled = !uiState.isOffline && !uiState.isSubmitting,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Deadline")
                    }
                }
                OutlinedButton(
                    onClick = onOpenPriorityDialog,
                    enabled = !uiState.isOffline && !uiState.isSubmitting,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.PriorityHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (uiState.isOffline) "Needs internet" else "Change Priority")
                }
            }

            // Immutable history timeline
            Text("History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            HistoryTimeline(items = detail.history)

            if (BuildConfig.USE_MOCK_API) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onSimulateConflict, modifier = Modifier.weight(1f)) { Text("Debug: 409 Conflict") }
                    TextButton(onClick = onSimulateWorkerIssue, modifier = Modifier.weight(1f)) { Text("Debug: Worker Issue") }
                }
            }
        }
    }
}
