package com.civiceye.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.ReportFormat
import com.civiceye.app.data.models.ReportRequest
import com.civiceye.app.data.models.ReportType
import com.civiceye.app.ui.components.ReportRequestCard
import com.civiceye.app.utils.AdminRules
import com.civiceye.app.utils.ReportFileHelper
import com.civiceye.app.viewmodel.AdminReportsViewModel
import kotlinx.coroutines.launch

/** Screen 7: Backend PDF/Excel Reports — create, poll, download, open, share with warning, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminReportsScreen(
    viewModel: AdminReportsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showCreateDialog by remember { mutableStateOf(false) }
    var shareWarningReport by remember { mutableStateOf<ReportRequest?>(null) }
    var deleteConfirmReport by remember { mutableStateOf<ReportRequest?>(null) }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopPolling() }
    }

    LaunchedEffect(state.message, state.errorMessage) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reports") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_reports_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.load() }, modifier = Modifier.testTag("admin_reports_refresh")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh reports")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("admin_reports_create_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Request new report")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (state.fromCache && !state.offlineMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    color = Color(0xFFFFF3DF),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Color(0xFF9A5B00), modifier = Modifier.size(18.dp))
                        Text(state.offlineMessage!!, style = MaterialTheme.typography.bodySmall, color = Color(0xFF9A5B00))
                    }
                }
            }

            if (state.pollingTimedOut) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    color = Color(0xFFE3F2FD),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.HourglassEmpty, contentDescription = null, tint = Color(0xFF1565C0), modifier = Modifier.size(18.dp))
                        Text(
                            text = "Still generating, check later. Pull refresh anytime to check progress.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF1565C0),
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.isLoading && state.reports.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    state.reports.isEmpty() -> {
                        Text(
                            text = "No reports requested yet. Tap + to request a PDF or Excel report.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.reports, key = { it.id }) { report ->
                                val localFile = state.downloadedFiles[report.id]
                                    ?: ReportFileHelper.reportFile(context, report.id, report.reportFormat).takeIf { it.exists() }
                                ReportRequestCard(
                                    report = report,
                                    isDownloading = report.id in state.downloadingIds,
                                    isDownloaded = localFile != null,
                                    isOffline = state.fromCache,
                                    onDownload = { viewModel.download(report) },
                                    onOpen = {
                                        if (localFile != null) {
                                            val opened = ReportFileHelper.openWithExternalApp(context, localFile, report.reportFormat)
                                            if (!opened) {
                                                scope.launch {
                                                    val action = snackbarHostState.showSnackbar(
                                                        message = "No ${report.reportFormat.label} viewer app found on this device.",
                                                        actionLabel = "Share",
                                                    )
                                                    if (action == SnackbarResult.ActionPerformed) {
                                                        shareWarningReport = report
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onShare = { shareWarningReport = report },
                                    onDelete = { deleteConfirmReport = report },
                                    onRetry = {
                                        viewModel.createReport(
                                            type = report.reportType,
                                            format = report.reportFormat,
                                            period = AdminAnalyticsPeriod.fromApiValue(report.period),
                                            customFrom = report.filters["date_from"],
                                            customTo = report.filters["date_to"],
                                            filters = report.filters,
                                            onCreated = {},
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateReportDialog(
            isCreating = state.isCreating,
            onDismiss = { showCreateDialog = false },
            onSubmit = { type, format, period, from, to ->
                viewModel.createReport(
                    type = type,
                    format = format,
                    period = period,
                    customFrom = from,
                    customTo = to,
                    filters = emptyMap(),
                    onCreated = { showCreateDialog = false },
                )
            },
        )
    }

    shareWarningReport?.let { report ->
        AlertDialog(
            onDismissRequest = { shareWarningReport = null },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFF9A5B00)) },
            title = { Text("Share report externally?") },
            text = {
                Text(
                    "Reports exclude citizen emails and phone numbers, but may contain civic locations, complaint codes, and worker counts. Share only with authorized colleagues.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val file = state.downloadedFiles[report.id]
                            ?: ReportFileHelper.reportFile(context, report.id, report.reportFormat)
                        ReportFileHelper.shareReport(context, file, report.reportFormat, report.reportType.label)
                        shareWarningReport = null
                    },
                    modifier = Modifier.testTag("admin_report_confirm_share"),
                ) {
                    Text("Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { shareWarningReport = null }) { Text("Cancel") }
            },
        )
    }

    deleteConfirmReport?.let { report ->
        AlertDialog(
            onDismissRequest = { deleteConfirmReport = null },
            title = { Text("Delete report?") },
            text = {
                Text("This deletes \"${report.reportType.label}\" from the list and removes any downloaded copy from this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.delete(report.id)
                        deleteConfirmReport = null
                    },
                    modifier = Modifier.testTag("admin_report_confirm_delete"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmReport = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CreateReportDialog(
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (ReportType, ReportFormat, AdminAnalyticsPeriod, String?, String?) -> Unit,
) {
    var selectedType by remember { mutableStateOf(ReportType.MONTHLY_SUMMARY) }
    var selectedFormat by remember { mutableStateOf(ReportFormat.PDF) }
    var selectedPeriod by remember { mutableStateOf(AdminAnalyticsPeriod.DAYS_30) }
    var customFrom by remember { mutableStateOf("") }
    var customTo by remember { mutableStateOf("") }

    val dateError = AdminRules.validateReportRequest(selectedPeriod, customFrom, customTo)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request Report") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Report type", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ReportType.entries) { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) },
                            modifier = Modifier.testTag("report_type_${type.apiValue}"),
                        )
                    }
                }

                Text("Format", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.label) },
                            modifier = Modifier.testTag("report_format_${fmt.apiValue}"),
                        )
                    }
                }

                Text("Period", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AdminAnalyticsPeriod.entries) { p ->
                        FilterChip(
                            selected = selectedPeriod == p,
                            onClick = { selectedPeriod = p },
                            label = { Text(p.label) },
                            modifier = Modifier.testTag("report_period_${p.apiValue}"),
                        )
                    }
                }

                if (selectedPeriod == AdminAnalyticsPeriod.CUSTOM) {
                    OutlinedTextField(
                        value = customFrom,
                        onValueChange = { customFrom = it },
                        label = { Text("Start date (yyyy-MM-dd)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("report_custom_from"),
                    )
                    OutlinedTextField(
                        value = customTo,
                        onValueChange = { customTo = it },
                        label = { Text("End date (yyyy-MM-dd)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("report_custom_to"),
                    )
                    if (dateError != null) {
                        Text(dateError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Included content", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(selectedType.previewSummary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        selectedType,
                        selectedFormat,
                        selectedPeriod,
                        customFrom.takeIf { selectedPeriod == AdminAnalyticsPeriod.CUSTOM },
                        customTo.takeIf { selectedPeriod == AdminAnalyticsPeriod.CUSTOM },
                    )
                },
                enabled = !isCreating && dateError == null,
                modifier = Modifier.testTag("report_generate_button"),
            ) {
                if (isCreating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text("Generate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
