package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.User
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.TaskCard
import com.civiceye.app.ui.components.WorkerOutlinedButton
import com.civiceye.app.ui.components.WorkerPrimaryButton
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.WorkerHomeUiState

/**
 * Screen 1 (Worker): Field Worker Home Dashboard.
 * Displays 4 summary cards (New, In progress, Completed today, Overdue),
 * pending offline sync banner, and Today's Tasks sorted by earliest deadline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkerHomeScreen(
    user: User,
    uiState: WorkerHomeUiState,
    onLoadHome: () -> Unit,
    onRefresh: () -> Unit,
    onSyncNow: () -> Unit,
    onTaskClick: (String) -> Unit,
    onViewAllTasks: () -> Unit,
    onViewHistory: () -> Unit,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        onLoadHome()
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("worker_home_screen"),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Hello, ${user.fullName.substringBefore(" ")}",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Field Worker · ${user.district}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!uiState.offlineBanner.isNullOrBlank()) {
                item {
                    StatusBanner(message = uiState.offlineBanner, type = BannerType.INFO)
                }
            }

            if (uiState.pendingSyncCount > 0) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    tint = Color(0xFF92400E),
                                )
                                Text(
                                    text = "${uiState.pendingSyncCount} update(s) waiting to sync",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFF92400E),
                                )
                            }
                            TextButton(onClick = onSyncNow) {
                                Text("Sync now", color = Color(0xFF92400E), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 2x2 Summary Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryStatCard(
                            label = "New",
                            count = uiState.summary.newCount,
                            bg = Color(0xFFDBEAFE),
                            fg = Color(0xFF1D4ED8),
                            icon = Icons.Rounded.Assignment,
                            onClick = onViewAllTasks,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryStatCard(
                            label = "In Progress",
                            count = uiState.summary.inProgressCount,
                            bg = Color(0xFFFFEDD5),
                            fg = Color(0xFFC2410C),
                            icon = Icons.Rounded.Construction,
                            onClick = onViewAllTasks,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryStatCard(
                            label = "Completed Today",
                            count = uiState.summary.completedTodayCount,
                            bg = Color(0xFFD1FAE5),
                            fg = Color(0xFF047857),
                            icon = Icons.Rounded.CheckCircle,
                            onClick = onViewHistory,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryStatCard(
                            label = "Overdue",
                            count = uiState.summary.overdueCount,
                            bg = Color(0xFFFEE2E2),
                            fg = Color(0xFFB91C1C),
                            icon = Icons.Rounded.Warning,
                            onClick = onViewAllTasks,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Quick Actions (glove-friendly 56dp height)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WorkerPrimaryButton(
                        text = "View Assigned Tasks",
                        icon = Icons.Rounded.Assignment,
                        onClick = onViewAllTasks,
                        testTag = "worker_open_tasks_button",
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WorkerOutlinedButton(
                            text = "Map",
                            icon = Icons.Rounded.Map,
                            onClick = onOpenMap,
                            modifier = Modifier.weight(1f),
                        )
                        WorkerOutlinedButton(
                            text = "History",
                            icon = Icons.Rounded.History,
                            onClick = onViewHistory,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Today's Tasks header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Today's Tasks",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    TextButton(onClick = onViewAllTasks) {
                        Text("See all", color = CivicTealPrimary)
                    }
                }
            }

            if (uiState.todaysTasks.isEmpty() && !uiState.isLoading) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = CivicTealPrimary,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = "All caught up for today",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "No urgent or overdue tasks left. Check Assigned Tasks for upcoming work.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(uiState.todaysTasks, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        hasPendingSync = task.id in uiState.pendingTaskIds,
                        onClick = { onTaskClick(task.id) },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    count: Int,
    bg: Color,
    fg: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bg,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.padding(10.dp),
                )
            }
            Column {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
