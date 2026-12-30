package com.civiceye.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.DashboardPeriod
import com.civiceye.app.data.models.PriorityRecommendation
import com.civiceye.app.data.models.User
import com.civiceye.app.ui.components.AttentionList
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.RecommendationCard
import com.civiceye.app.ui.components.SimpleBarChart
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.SummaryCard
import com.civiceye.app.ui.components.TrendChart
import com.civiceye.app.ui.theme.CivicTealDark
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.OfficerDashboardUiState

/**
 * Screen 1: Government Officer Dashboard (replaces placeholder Officer Home).
 * Shows period selector, KPI summary cards, MPAndroidChart trend & bar charts with
 * text summaries, Needs Attention list, and shortcuts to all Module 5 & 6 workflows.
 *
 * TODO(Module 9 - AI Priority): Show AI-predicted critical alerts badge.
 * TODO(Module 10 - Duplicate Detection): Surface suspected duplicate clusters count.
 * TODO(Module 11 - Repair Verification): Open verification queue directly from card.
 * TODO(Module 12 - Reports): Export PDF/Excel dashboard reports.
 */
@Composable
fun OfficerDashboardScreen(
    user: User,
    uiState: OfficerDashboardUiState,
    onSelectPeriod: (DashboardPeriod) -> Unit,
    onApplyCustomRange: (String, String) -> Unit,
    onRefresh: () -> Unit,
    onOpenAllComplaints: (status: String?, overdueOnly: Boolean?, priority: String?) -> Unit,
    onOpenComplaintDetail: (String) -> Unit,
    onOpenWorkers: () -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenReviewQueue: () -> Unit,
    onOpenMap: () -> Unit,
    recommendations: List<PriorityRecommendation> = emptyList(),
    predictedCriticalCount: Int? = null,
    onOpenPriorityQueue: (() -> Unit)? = null,
    duplicateStats: com.civiceye.app.data.models.DuplicateDashboardStats? = null,
    onOpenDuplicateQueue: (() -> Unit)? = null,
    verificationStats: com.civiceye.app.data.models.VerificationDashboardStats? = null,
    onOpenVerificationQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var showCustomDialog by remember { mutableStateOf(false) }

    if (showCustomDialog) {
        var from by remember { mutableStateOf(uiState.customDateFrom.ifBlank { "2026-12-01" }) }
        var to by remember { mutableStateOf(uiState.customDateTo.ifBlank { "2026-12-25" }) }
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text("Custom Date Range") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = from,
                        onValueChange = { from = it },
                        label = { Text("From (yyyy-MM-dd)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = to,
                        onValueChange = { to = it },
                        label = { Text("To (yyyy-MM-dd)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCustomDialog = false
                        onApplyCustomRange(from, to)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("officer_dashboard_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Welcome Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(listOf(CivicTealPrimary, CivicTealDark)),
                    shape = RoundedCornerShape(20.dp),
                )
                .padding(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Officer Dashboard",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${user.fullName} • Roads & Bridges",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                }
                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh dashboard", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (uiState.offlineBanner != null) {
            StatusBanner(message = uiState.offlineBanner, type = BannerType.INFO)
        }
        if (uiState.errorMessage != null) {
            StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
        }

        // Period Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DashboardPeriod.entries.forEach { period ->
                FilterChip(
                    selected = uiState.period == period,
                    onClick = {
                        if (period == DashboardPeriod.CUSTOM) showCustomDialog = true
                        else onSelectPeriod(period)
                    },
                    label = { Text(period.label) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("period_chip_${period.apiValue}"),
                )
            }
        }

        if (uiState.isLoading && uiState.snapshot == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
        } else {
            val snap = uiState.snapshot
            if (snap != null) {
                val sum = snap.summary
                // 6 Summary KPI Cards (2 columns x 3 rows)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryCard(
                        label = "Total",
                        value = sum.total.toString(),
                        icon = Icons.Rounded.Inbox,
                        tint = CivicTealPrimary,
                        containerColor = Color(0xFFE6F4F1),
                        onClick = { onOpenAllComplaints(null, null, null) },
                        modifier = Modifier.weight(1f),
                    )
                    SummaryCard(
                        label = "Waiting to Assign",
                        value = sum.assignedWaiting.toString(),
                        icon = Icons.Rounded.HourglassTop,
                        tint = Color(0xFF1D4ED8),
                        containerColor = Color(0xFFDBEAFE),
                        onClick = { onOpenAllComplaints("assigned", null, null) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryCard(
                        label = "In Progress",
                        value = (sum.workAssigned + sum.inProgress).toString(),
                        icon = Icons.Rounded.Build,
                        tint = Color(0xFFC2410C),
                        containerColor = Color(0xFFFFEDD5),
                        onClick = { onOpenAllComplaints("work_assigned,in_progress", null, null) },
                        modifier = Modifier.weight(1f),
                    )
                    SummaryCard(
                        label = "Waiting Verification",
                        value = sum.repairedWaitingVerification.toString(),
                        icon = Icons.Rounded.AssignmentTurnedIn,
                        tint = Color(0xFF047857),
                        containerColor = Color(0xFFD1FAE5),
                        onClick = { onOpenAllComplaints("repaired", null, null) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryCard(
                        label = "Overdue",
                        value = sum.overdue.toString(),
                        icon = Icons.Rounded.Schedule,
                        tint = Color(0xFFB91C1C),
                        containerColor = Color(0xFFFEE2E2),
                        onClick = { onOpenAllComplaints(null, true, null) },
                        modifier = Modifier.weight(1f),
                    )
                    SummaryCard(
                        label = if (predictedCriticalCount != null) "Critical (AI: $predictedCriticalCount)" else "Critical",
                        value = (predictedCriticalCount ?: sum.critical).toString(),
                        icon = Icons.Rounded.ErrorOutline,
                        tint = Color(0xFF991B1B),
                        containerColor = Color(0xFFFECACA),
                        onClick = { onOpenPriorityQueue?.invoke() ?: onOpenAllComplaints(null, null, "critical") },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (duplicateStats != null && onOpenDuplicateQueue != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummaryCard(
                            label = if (duplicateStats.actionNeededCount > 0) "Duplicates (${duplicateStats.actionNeededCount} urgent)" else "Duplicates to Review",
                            value = duplicateStats.duplicatesToReview.toString(),
                            icon = Icons.Rounded.Inbox,
                            tint = Color(0xFFC2410C),
                            containerColor = Color(0xFFFFEDE5),
                            onClick = onOpenDuplicateQueue,
                            modifier = Modifier.weight(1f).testTag("dashboard_duplicates_review_card"),
                        )
                        SummaryCard(
                            label = "Total Linked Reports",
                            value = duplicateStats.totalLinkedReports.toString(),
                            icon = Icons.Rounded.AssignmentTurnedIn,
                            tint = CivicTealPrimary,
                            containerColor = Color(0xFFE6F4F1),
                            onClick = onOpenDuplicateQueue,
                            modifier = Modifier.weight(1f).testTag("dashboard_linked_reports_card"),
                        )
                    }
                }
                if (verificationStats != null && onOpenVerificationQueue != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummaryCard(
                            label = "Waiting for Verification",
                            value = verificationStats.waitingForVerification.toString(),
                            icon = Icons.Rounded.AssignmentTurnedIn,
                            tint = CivicTealPrimary,
                            containerColor = Color(0xFFE4F4EE),
                            onClick = onOpenVerificationQueue,
                            modifier = Modifier.weight(1f).testTag("dashboard_verification_waiting_card"),
                        )
                        val avgLabel = if (verificationStats.avgVerifyHours > 0) {
                            "${verificationStats.avgVerifyHours.toInt()}h avg"
                        } else {
                            "—"
                        }
                        SummaryCard(
                            label = "Reopened after close ($avgLabel)",
                            value = verificationStats.reopenedAfterClose.toString(),
                            icon = Icons.Rounded.ErrorOutline,
                            tint = Color(0xFFB3261E),
                            containerColor = Color(0xFFFCE8E6),
                            onClick = onOpenVerificationQueue,
                            modifier = Modifier.weight(1f).testTag("dashboard_verification_reopened_card"),
                        )
                    }
                }

                // Quick Navigation Actions
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpenAllComplaints(null, null, null) },
                        colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_all_complaints_button"),
                    ) {
                        Icon(Icons.Rounded.Assignment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Complaints")
                    }
                    OutlinedButton(
                        onClick = onOpenWorkers,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_workers_button"),
                    ) {
                        Icon(Icons.Rounded.Engineering, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Workers")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenPerformance,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_performance_button"),
                    ) {
                        Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Performance")
                    }
                    OutlinedButton(
                        onClick = onOpenReviewQueue,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_review_queue_button"),
                    ) {
                        Text("Review Queue")
                    }
                }

                if (onOpenPriorityQueue != null) {
                    Button(
                        onClick = onOpenPriorityQueue,
                        colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_priority_queue_button"),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open AI Priority Queue")
                    }

                    RecommendationCard(
                        recommendations = recommendations,
                        onItemClick = onOpenComplaintDetail,
                        onViewAllClick = onOpenPriorityQueue,
                    )
                }

                // Needs Attention list (overdue + critical)
                AttentionList(
                    items = snap.attentionItems,
                    onItemClick = onOpenComplaintDetail,
                )

                // MPAndroidChart Trend Line Chart
                TrendChart(points = snap.trend)

                // MPAndroidChart Bar Charts (Category + Top 5 Areas)
                SimpleBarChart(
                    title = "By Category",
                    items = snap.byCategory.map { it.category to it.total },
                    barColorHex = "#0B6E5F",
                )
                SimpleBarChart(
                    title = "Top 5 Areas",
                    items = snap.byArea.map { it.area to it.total },
                    barColorHex = "#D97706",
                )

                OutlinedButton(
                    onClick = onOpenMap,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Priority & Overdue Map")
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
