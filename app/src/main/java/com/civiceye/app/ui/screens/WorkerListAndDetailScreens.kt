package com.civiceye.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.OfficerStatusChip
import com.civiceye.app.ui.components.OverdueLabel
import com.civiceye.app.ui.components.PerformanceRow
import com.civiceye.app.ui.components.PriorityChip
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.WorkerPickerItem
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.WorkersUiState

/** Screen 5a: Field Worker List (availability filter, search, phone Call button, raw counts). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkerListScreen(
    uiState: WorkersUiState,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleAvailable: (Boolean) -> Unit,
    onWorkerClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Field Workers (${uiState.workers.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("worker_list_screen"),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uiState.offlineBanner != null) StatusBanner(uiState.offlineBanner, BannerType.INFO)
                if (uiState.errorMessage != null) StatusBanner(uiState.errorMessage, BannerType.ERROR)
                OutlinedTextField(
                    value = uiState.search,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search worker name") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                FilterChip(
                    selected = uiState.availableOnly,
                    onClick = { onToggleAvailable(!uiState.availableOnly) },
                    label = { Text("Available only") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            if (uiState.isLoading && uiState.workers.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CivicTealPrimary)
                }
            } else if (uiState.workers.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("No workers match this filter.", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.workers, key = { it.id }) { worker ->
                        WorkerPickerItem(
                            worker = worker,
                            selected = false,
                            onClick = { onWorkerClick(worker.id) },
                        )
                    }
                }
            }
        }
    }
}

/** Screen 5b: Field Worker Details (raw metrics, Call button, current & completed tasks). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkerDetailScreen(
    workerId: String,
    uiState: WorkersUiState,
    onLoad: (String) -> Unit,
    onBack: () -> Unit,
    onComplaintClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(workerId) { onLoad(workerId) }

    val detail = uiState.selectedDetail
    val worker = detail?.worker

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(worker?.name ?: "Worker Details") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (uiState.isLoading && worker == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
            return@Scaffold
        }
        if (worker == null || detail == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(20.dp), contentAlignment = Alignment.Center) {
                StatusBanner(uiState.errorMessage ?: "Worker not found.", BannerType.ERROR)
            }
            return@Scaffold
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("worker_detail_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.offlineBanner != null) StatusBanner(uiState.offlineBanner, BannerType.INFO)

            PerformanceRow(
                title = worker.name,
                subtitle = "${worker.departmentName} • ${if (worker.isAvailable) "Available" else "Unavailable"}",
                resolved = worker.completedCount,
                pending = worker.activeTaskCount,
                overdue = worker.overdueCount,
                avgHours = worker.avgCompletionHours,
            )

            if (!worker.phone.isNullOrBlank()) {
                Button(
                    onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${worker.phone}"))) },
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null)
                    Text("  Call ${worker.phone}")
                }
            }

            Text("Current Tasks (${detail.currentTasks.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (detail.currentTasks.isEmpty()) {
                Text("No active tasks.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                detail.currentTasks.forEach { task ->
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth().clickable { onComplaintClick(task.id) },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(task.complaintCode, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                OfficerStatusChip(task.complaintStatus)
                                if (task.isOverdue) OverdueLabel()
                                task.manualPriority?.let { PriorityChip(it) }
                            }
                            Text("${task.finalCategory} • ${task.area} • Due: ${task.deadline ?: "—"}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Text("Completed Tasks (${detail.completedTasks.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            detail.completedTasks.forEach { task ->
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth().clickable { onComplaintClick(task.id) },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${task.complaintCode} • ${task.finalCategory}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text("${task.area} • ${task.complaintStatus.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
