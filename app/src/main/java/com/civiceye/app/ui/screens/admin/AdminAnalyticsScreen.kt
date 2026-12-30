package com.civiceye.app.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.AiPerformanceStats
import com.civiceye.app.ui.components.AdminSummaryCard
import com.civiceye.app.ui.components.AnalyticsChart
import com.civiceye.app.ui.components.DemoDataBadge
import com.civiceye.app.ui.components.PeriodFilterBar
import com.civiceye.app.utils.AdminRules
import com.civiceye.app.viewmodel.AdminDashboardViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val analyticsTabs = listOf("Overview", "Areas", "Departments", "Categories", "Time", "AI")

/** Screen 6: Analytics with 6 tabs (Overview, Areas + Map link, Departments, Categories, Time, AI). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAnalyticsScreen(
    viewModel: AdminDashboardViewModel,
    onOpenMapForArea: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCustomRangeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (state.summary == null) {
            viewModel.loadAll()
        }
    }

    val updatedText = remember(state.updatedAtMillis, state.summary?.updatedAt) {
        when {
            state.updatedAtMillis > 0L ->
                SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(state.updatedAtMillis))
            !state.summary?.updatedAt.isNullOrBlank() ->
                state.summary!!.updatedAt.take(16).replace("T", " ")
            else -> "Just now"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analytics") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_analytics_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadAll() },
                        modifier = Modifier.testTag("admin_analytics_refresh"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh analytics")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            PeriodFilterBar(
                selected = state.query.period,
                onSelect = { period ->
                    if (period == AdminAnalyticsPeriod.CUSTOM) {
                        showCustomRangeDialog = true
                    } else {
                        viewModel.loadAll(period)
                    }
                },
                modifier = Modifier.padding(top = 6.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Updated: $updatedText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.summary?.demoMode == true || state.aiPerformance?.demoMode == true) {
                    DemoDataBadge()
                }
            }

            if (state.fromCache && !state.offlineMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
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

            ScrollableTabRow(
                selectedTabIndex = state.selectedTab,
                edgePadding = 12.dp,
            ) {
                analyticsTabs.forEachIndexed { index, title ->
                    Tab(
                        selected = state.selectedTab == index,
                        onClick = { viewModel.selectTab(index) },
                        text = { Text(title) },
                        modifier = Modifier.testTag("admin_analytics_tab_${title.lowercase()}"),
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.isLoading && state.summary == null) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else {
                    when (state.selectedTab) {
                        0 -> OverviewTab(state)
                        1 -> AreasTab(state, onOpenMapForArea)
                        2 -> DepartmentsTab(state)
                        3 -> CategoriesTab(state)
                        4 -> ResolutionTimeTab(state)
                        5 -> AiPerformanceTab(state.aiPerformance)
                    }
                }
            }
        }
    }

    if (showCustomRangeDialog) {
        CustomDateRangeDialog(
            initialFrom = state.query.dateFrom.orEmpty(),
            initialTo = state.query.dateTo.orEmpty(),
            onDismiss = { showCustomRangeDialog = false },
            onApply = { from, to ->
                viewModel.applyCustomRange(from, to)
                showCustomRangeDialog = false
            },
        )
    }
}

@Composable
private fun OverviewTab(state: com.civiceye.app.viewmodel.AdminAnalyticsUiState) {
    val s = state.summary
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (s != null) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminSummaryCard("Total", s.totalComplaints.toString(), Icons.Rounded.Assessment, Color(0xFF0B6E5F), Color(0xFFE4F4EE), modifier = Modifier.weight(1f))
                    AdminSummaryCard("Resolved", s.resolved.toString(), Icons.Rounded.CheckCircle, Color(0xFF1B7F5C), Color(0xFFE4F4EE), modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminSummaryCard("Pending", s.pending.toString(), Icons.Rounded.PendingActions, Color(0xFF1565C0), Color(0xFFE3F2FD), modifier = Modifier.weight(1f))
                    AdminSummaryCard("Overdue", s.overdue.toString(), Icons.Rounded.Schedule, Color(0xFFB3261E), Color(0xFFFCE8E6), modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminSummaryCard("Critical", s.critical.toString(), Icons.Rounded.PriorityHigh, Color(0xFF9A5B00), Color(0xFFFFF3DF), modifier = Modifier.weight(1f))
                    AdminSummaryCard("Reopened", s.reopened.toString(), Icons.Rounded.Replay, Color(0xFF6A1B9A), Color(0xFFF3E5F5), modifier = Modifier.weight(1f))
                }
            }
        }
        item {
            AnalyticsChart(
                title = "Complaints Received Trend",
                summaryText = "Plain monthly/period received counts from backend.",
                labels = state.trend.map { it.date },
                values = state.trend.map { it.received.toFloat() },
            )
        }
        item {
            AnalyticsChart(
                title = "Complaints Resolved Trend",
                summaryText = "Plain resolved counts over the selected period.",
                labels = state.trend.map { it.date },
                values = state.trend.map { it.resolved.toFloat() },
                barColorHex = "#1B7F5C",
            )
        }
    }
}

@Composable
private fun AreasTab(
    state: com.civiceye.app.viewmodel.AdminAnalyticsUiState,
    onOpenMapForArea: (String) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AnalyticsChart(
                title = "Complaints by Area",
                summaryText = "Total complaints reported per civic area.",
                labels = state.byArea.map { it.area },
                values = state.byArea.map { it.total.toFloat() },
            )
        }
        items(state.byArea, key = { it.area }) { item ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.area, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Total: ${item.total} · Resolved: ${item.resolved} · Pending: ${item.pending}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { onOpenMapForArea(item.area) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_area_map_${item.area.lowercase().replace(" ", "_")}"),
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Map")
                    }
                }
            }
        }
    }
}

@Composable
private fun DepartmentsTab(state: com.civiceye.app.viewmodel.AdminAnalyticsUiState) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AnalyticsChart(
                title = "Volume by Department",
                summaryText = "Plain complaint totals without rankings.",
                labels = state.byDepartment.map { it.name },
                values = state.byDepartment.map { it.total.toFloat() },
            )
        }
        items(state.byDepartment, key = { it.departmentId }) { dept ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(dept.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Total: ${dept.total} · Resolved: ${dept.resolved} · Overdue: ${dept.overdue}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Avg resolution: ${String.format("%.1f", dept.avgResolutionHours)} hrs · Workers: ${dept.workerCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoriesTab(state: com.civiceye.app.viewmodel.AdminAnalyticsUiState) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AnalyticsChart(
                title = "Complaints by Category",
                summaryText = "Plain total counts across active civic categories.",
                labels = state.byCategory.map { it.category },
                values = state.byCategory.map { it.total.toFloat() },
            )
        }
        items(state.byCategory, key = { it.category }) { cat ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(cat.category, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Total: ${cat.total} · Resolved: ${cat.resolved}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResolutionTimeTab(state: com.civiceye.app.viewmodel.AdminAnalyticsUiState) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "Definition: Average elapsed hours from complaint creation (submitted) until officer verification and closure (closed).",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        item {
            AnalyticsChart(
                title = "Average Resolution Hours",
                summaryText = "Average hours from submitted to closed.",
                labels = state.resolutionTime.map { it.label },
                values = state.resolutionTime.map { it.avgHours.toFloat() },
                barColorHex = "#1565C0",
            )
        }
        items(state.resolutionTime, key = { it.label }) { bucket ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(bucket.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${String.format("%.1f", bucket.avgHours)} hrs (${bucket.count} closed)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiPerformanceTab(stats: AiPerformanceStats?) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Based on officer decisions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "Counts below compare AI suggestions with officer actions. They are not independent accuracy benchmarks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        if (stats == null) {
            item { Text("No AI decision stats available yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item {
                AiMetricCard(
                    title = "Image Detection Review Rate",
                    detail = "Sent for manual review: ${stats.detectionManualReviewCount} of ${stats.detectionTotalCount}",
                )
            }
            item {
                AiMetricCard(
                    title = "Category Decisions",
                    detail = "Confirmed: ${stats.categoryConfirmedCount} · Overridden by officer: ${stats.categoryOverrideCount}",
                )
            }
            item {
                AiMetricCard(
                    title = "Priority Decisions",
                    detail = "Confirmed: ${stats.priorityConfirmedCount} · Overridden by officer: ${stats.priorityOverrideCount}",
                )
            }
            item {
                AiMetricCard(
                    title = "Duplicate Suggestions",
                    detail = "Confirmed: ${stats.duplicateConfirmedCount} · Rejected: ${stats.duplicateRejectedCount}",
                )
            }
            item {
                AiMetricCard(
                    title = "Repair Verification Opinions",
                    detail = "Agreed with officer: ${stats.verificationAgreedCount} · Disagreed: ${stats.verificationDisagreedCount}",
                )
            }
        }
    }
}

@Composable
private fun AiMetricCard(title: String, detail: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CustomDateRangeDialog(
    initialFrom: String,
    initialTo: String,
    onDismiss: () -> Unit,
    onApply: (String, String) -> Unit,
) {
    var from by remember { mutableStateOf(initialFrom) }
    var to by remember { mutableStateOf(initialTo) }
    val error = AdminRules.validateReportRequest(AdminAnalyticsPeriod.CUSTOM, from, to)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Date Range") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = from,
                    onValueChange = { from = it },
                    label = { Text("Start date (yyyy-MM-dd)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_date_from"),
                )
                OutlinedTextField(
                    value = to,
                    onValueChange = { to = it },
                    label = { Text("End date (yyyy-MM-dd)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_date_to"),
                )
                if (error != null && (from.isNotBlank() || to.isNotBlank())) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(from.trim(), to.trim()) },
                enabled = error == null,
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
