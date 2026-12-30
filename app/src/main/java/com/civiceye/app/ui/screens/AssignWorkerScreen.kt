package com.civiceye.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.DeadlinePicker
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.WorkerPickerItem
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.DashboardRules
import com.civiceye.app.viewmodel.AssignWorkerUiState

/**
 * Screen 4: Assign Worker (single or bulk up to 20) and Reassign Worker (mandatory reason).
 * Shows non-blocking workload/unavailability warnings and distance from complaint location.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignWorkerScreen(
    complaintId: String?,
    bulkIds: List<String>,
    reassign: Boolean,
    uiState: AssignWorkerUiState,
    onLoadSingle: (String, Boolean) -> Unit,
    onLoadBulk: (List<String>) -> Unit,
    onSelectWorker: (String) -> Unit,
    onSelectPriority: (ManualPriority) -> Unit,
    onSelectDeadline: (Long) -> Unit,
    onInstructionsChange: (String) -> Unit,
    onReassignReasonChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    linkedParentMainId: String? = null,
    linkedMemberCodes: List<String> = emptyList(),
    onOpenMainComplaint: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(complaintId, bulkIds, reassign) {
        if (bulkIds.isNotEmpty()) {
            onLoadBulk(bulkIds)
        } else if (!complaintId.isNullOrBlank()) {
            onLoadSingle(complaintId, reassign)
        }
    }

    val title = when {
        reassign -> "Reassign Worker"
        bulkIds.isNotEmpty() -> "Bulk Assign (${bulkIds.size})"
        else -> "Assign Field Worker"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                val blockedByLinked = !linkedParentMainId.isNullOrBlank()
                Button(
                    onClick = onConfirm,
                    enabled = !blockedByLinked && !uiState.isSubmitting && !uiState.isOffline && uiState.selectedWorkerId != null,
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_assign_worker_button"),
                ) {
                    Text(
                        when {
                            blockedByLinked -> "Assign on main complaint $linkedParentMainId"
                            uiState.isOffline -> "Needs internet"
                            uiState.isSubmitting -> "Saving..."
                            reassign -> "Confirm Reassignment"
                            bulkIds.isNotEmpty() -> "Assign ${bulkIds.size} Complaints"
                            else -> "Confirm Assignment"
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
            return@Scaffold
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("assign_worker_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.isOffline) {
                StatusBanner("Offline — Needs internet to assign or reassign tasks.", BannerType.INFO)
            }
            if (uiState.errorMessage != null) {
                StatusBanner(uiState.errorMessage, BannerType.ERROR)
            }
            if (!linkedParentMainId.isNullOrBlank()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "This complaint is linked to $linkedParentMainId",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            "To avoid sending two workers to the same issue, assign the field worker on the main complaint instead.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (onOpenMainComplaint != null) {
                            OutlinedButton(onClick = { onOpenMainComplaint(linkedParentMainId) }) {
                                Text("Open $linkedParentMainId")
                            }
                        }
                    }
                }
            } else if (linkedMemberCodes.size > 1) {
                StatusBanner(
                    "Main complaint for ${linkedMemberCodes.size} linked reports: ${linkedMemberCodes.joinToString(", ")}. Assigning one worker updates all linked reports.",
                    BannerType.INFO,
                )
            }

            // Summary card
            uiState.complaint?.let { c ->
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(c.complaintCode, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${c.finalCategory} • ${c.area}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } ?: if (bulkIds.isNotEmpty()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${bulkIds.size} complaints selected", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("All selected complaints will receive the same worker, priority, and deadline.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else Unit

            if (!reassign) {
                Text("Priority (preselected from AI prediction, editable)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ManualPriority.entries.forEach { p ->
                        FilterChip(
                            selected = uiState.priority == p,
                            onClick = { onSelectPriority(p) },
                            label = { Text(p.label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                DeadlinePicker(
                    deadlineMillis = uiState.deadlineMillis,
                    onDeadlineSelected = onSelectDeadline,
                    suggestedPriority = uiState.priority,
                )
            }

            Text("Select Field Worker", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val availableWorkers = uiState.workers.filter { !reassign || it.id != uiState.currentWorkerId }
            if (availableWorkers.isEmpty()) {
                Text("No available workers in your department right now.", style = MaterialTheme.typography.bodyMedium)
            } else {
                availableWorkers.forEach { worker ->
                    WorkerPickerItem(
                        worker = worker,
                        selected = uiState.selectedWorkerId == worker.id,
                        complaintLat = uiState.complaint?.latitude,
                        complaintLng = uiState.complaint?.longitude,
                        onClick = { onSelectWorker(worker.id) },
                    )
                }
            }

            // Show non-blocking warning banner when selected worker is busy (>=5 tasks) or unavailable
            uiState.workers.firstOrNull { it.id == uiState.selectedWorkerId }?.let { chosen ->
                DashboardRules.workloadWarning(chosen)?.let { warning ->
                    StatusBanner("Warning (not blocked): $warning", BannerType.INFO)
                }
            }

            if (reassign) {
                OutlinedTextField(
                    value = uiState.reassignReason,
                    onValueChange = onReassignReasonChange,
                    label = { Text("Reason for reassigning (required)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = uiState.instructions,
                    onValueChange = onInstructionsChange,
                    label = { Text("Instructions for worker (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(modifier = Modifier.heightIn(min = 8.dp))
        }
    }
}
