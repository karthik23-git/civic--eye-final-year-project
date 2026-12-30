package com.civiceye.app.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.User
import com.civiceye.app.ui.components.AdminSummaryCard
import com.civiceye.app.ui.components.AnalyticsChart
import com.civiceye.app.ui.components.DemoDataBadge
import com.civiceye.app.ui.components.PeriodFilterBar
import com.civiceye.app.ui.components.TrendChart
import com.civiceye.app.ui.theme.CivicTealDark
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.AdminDashboardViewModel

/**
 * Module 12 Screen 1: Admin Dashboard (replaces placeholder Admin Home).
 * Shows period selector, complaint & user KPIs, trend chart, department comparison,
 * top 5 areas, and shortcuts to all Admin screens + existing Module 5/9/10/11 settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardScreen(
    user: User,
    viewModel: AdminDashboardViewModel,
    onOpenUsers: () -> Unit,
    onOpenDepartments: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (state.summary == null) viewModel.loadAll()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("admin_dashboard_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Hero Header
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(listOf(CivicTealPrimary, CivicTealDark)),
                    shape = RoundedCornerShape(20.dp),
                )
                .padding(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Admin Dashboard", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("${user.fullName} · Municipal HQ", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.88f))
                    if (state.summary?.demoMode == true) {
                        Spacer(Modifier.height(2.dp))
                        DemoDataBadge()
                    }
                }
                IconButton(onClick = { viewModel.loadAll() }, modifier = Modifier.testTag("admin_dashboard_refresh")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh dashboard", tint = Color.White)
                }
            }
        }

        if (state.fromCache && state.offlineMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CloudOff, contentDescription = null)
                    Text(state.offlineMessage.orEmpty(), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        PeriodFilterBar(
            selected = state.query.period,
            onSelect = { viewModel.loadAll(it) },
        )

        if (state.isLoading && state.summary == null) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
        } else {
            val s = state.summary
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (s != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdminSummaryCard("Total Complaints", "${s.totalComplaints}", Icons.Rounded.Inbox, CivicTealPrimary, Color(0xFFE4F4EE), onOpenQueue, Modifier.weight(1f))
                        AdminSummaryCard("Resolved", "${s.resolved}", Icons.Rounded.AssignmentTurnedIn, Color(0xFF1B7F5C), Color(0xFFE4F4EE), onOpenAnalytics, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdminSummaryCard("Pending", "${s.pending}", Icons.Rounded.Schedule, Color(0xFFB36A00), Color(0xFFFFF3DF), onOpenQueue, Modifier.weight(1f))
                        AdminSummaryCard("Critical", "${s.critical}", Icons.Rounded.ErrorOutline, Color(0xFFB3261E), Color(0xFFFCE8E6), onOpenQueue, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdminSummaryCard("Overdue", "${s.overdue}", Icons.Rounded.Schedule, Color(0xFFC2410C), Color(0xFFFFEDE5), onOpenAnalytics, Modifier.weight(1f))
                        AdminSummaryCard("Avg Resolution", "${s.averageResolutionHours}h", Icons.Rounded.BarChart, Color(0xFF1565C0), Color(0xFFE3F2FD), onOpenAnalytics, Modifier.weight(1f))
                    }

                    // Users summary strip
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Users Summary (${s.activeUsers}/${s.totalUsers} active)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MiniCount("Citizens", s.citizens)
                                MiniCount("Officers", s.officers)
                                MiniCount("Workers", s.workers)
                                MiniCount("Admins", s.admins)
                            }
                        }
                    }
                }

                // Shortcuts grid
                Text("Admin Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShortcutChip("Users", Icons.Rounded.Group, "admin_shortcut_users", onOpenUsers)
                    ShortcutChip("Departments", Icons.Rounded.Business, "admin_shortcut_departments", onOpenDepartments)
                    ShortcutChip("Categories", Icons.Rounded.Category, "admin_shortcut_categories", onOpenCategories)
                    ShortcutChip("Permissions", Icons.Rounded.Security, "admin_shortcut_permissions", onOpenPermissions)
                    ShortcutChip("Analytics", Icons.Rounded.BarChart, "admin_shortcut_analytics", onOpenAnalytics)
                    ShortcutChip("Reports", Icons.Rounded.Assessment, "admin_shortcut_reports", onOpenReports)
                    ShortcutChip("Audit Log", Icons.Rounded.History, "admin_shortcut_audit", onOpenAuditLog)
                    ShortcutChip("Settings", Icons.Rounded.Settings, "admin_shortcut_settings", onOpenSystemSettings)
                }

                TrendChart(points = state.trend)

                AnalyticsChart(
                    title = "Department Comparison",
                    summaryText = state.byDepartment.joinToString(" · ") { "${it.name}: ${it.total} (${it.resolved} resolved)" },
                    labels = state.byDepartment.map { it.name },
                    values = state.byDepartment.map { it.total.toFloat() },
                )

                val top5Areas = state.byArea.take(5)
                AnalyticsChart(
                    title = "Top 5 Areas",
                    summaryText = top5Areas.joinToString(" · ") { "${it.area}: ${it.total}" },
                    labels = top5Areas.map { it.area },
                    values = top5Areas.map { it.total.toFloat() },
                    barColorHex = "#D97706",
                )

                Text(
                    text = "Definitions: Average resolution time = complaint created to closed.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MiniCount(label: String, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$count", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ShortcutChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag(tag),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        Text(label)
    }
}
