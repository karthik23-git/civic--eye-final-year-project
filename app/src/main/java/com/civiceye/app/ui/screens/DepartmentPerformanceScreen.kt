package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.PerformanceRow
import com.civiceye.app.ui.components.SimpleBarChart
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.OfficerDashboardUiState

/**
 * Screen 7: Department Performance screen.
 * - Officers see their own department, month-by-month comparison, and worker-wise raw numbers.
 * - Admins see a department-wise comparison across all departments.
 * - Intentionally shows raw metrics only — never labels workers "good" or "bad".
 *
 * TODO(Module 12 - Admin Analytics & Reports): Add PDF / Excel export button here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentPerformanceScreen(
    role: UserRole,
    uiState: OfficerDashboardUiState,
    onBack: () -> Unit,
    onWorkerClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snap = uiState.snapshot

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (role == UserRole.ADMIN) "Department Comparison" else "Department Performance") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (uiState.isLoading && snap == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
            return@Scaffold
        }
        if (snap == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(20.dp), contentAlignment = Alignment.Center) {
                StatusBanner(uiState.errorMessage ?: "No performance data available.", BannerType.INFO)
            }
            return@Scaffold
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("department_performance_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.offlineBanner != null) StatusBanner(uiState.offlineBanner, BannerType.INFO)

            Text(
                text = if (role == UserRole.ADMIN) "All Departments" else "Department Summary",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            snap.performance.forEach { dept ->
                PerformanceRow(
                    title = dept.name,
                    subtitle = "${dept.total} total complaints",
                    resolved = dept.resolved,
                    pending = dept.pending,
                    overdue = dept.overdue,
                    avgHours = dept.avgResolutionHours,
                    resolutionRate = dept.resolutionRate,
                )
            }

            // Monthly comparison chart for primary department
            val primaryDept = snap.performance.firstOrNull()
            if (primaryDept != null && primaryDept.monthly.isNotEmpty()) {
                SimpleBarChart(
                    title = "${primaryDept.name} — Resolved by Month",
                    items = primaryDept.monthly.map { it.month to it.resolved },
                    barColorHex = "#0B6E5F",
                )
                primaryDept.monthly.forEach { m ->
                    PerformanceRow(
                        title = m.month,
                        subtitle = "Monthly metrics",
                        resolved = m.resolved,
                        pending = 0,
                        overdue = m.overdue,
                        avgHours = m.avgResolutionHours,
                        resolutionRate = m.resolutionRate,
                    )
                }
            }

            Text(
                text = "Worker-wise Counts (raw numbers only)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (uiState.workers.isEmpty()) {
                Text("No worker records available.", style = MaterialTheme.typography.bodySmall)
            } else {
                uiState.workers.forEach { w ->
                    PerformanceRow(
                        title = w.name,
                        subtitle = "${w.departmentName} • ${if (w.isAvailable) "Available" else "Unavailable"}",
                        resolved = w.completedCount,
                        pending = w.activeTaskCount,
                        overdue = w.overdueCount,
                        avgHours = w.avgCompletionHours,
                        onClick = { onWorkerClick(w.id) },
                    )
                }
            }
        }
    }
}
