package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.TaskCard
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.AssignedTasksUiState

/**
 * Screen 9 (Worker): Work History (read-only list of completed & closed tasks).
 * Tapping any item opens Task Details in read-only mode showing completion report + before/after photos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkHistoryScreen(
    uiState: AssignedTasksUiState,
    onLoad: () -> Unit,
    onRefresh: () -> Unit,
    onTaskClick: (String) -> Unit,
    verificationOutcomes: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        onLoad()
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("work_history_screen"),
    ) {
        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CivicTealPrimary)
                }
            }
            uiState.items.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "No completed tasks yet",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = "Tasks marked Repaired or Closed appear here with their photos and completion dates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!uiState.offlineBanner.isNullOrBlank()) {
                        item { StatusBanner(message = uiState.offlineBanner, type = BannerType.INFO) }
                    }
                    items(uiState.items, key = { it.id }) { task ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            verificationOutcomes[task.complaintCode]?.let { outcome ->
                                androidx.compose.material3.Surface(
                                    color = if (outcome == "Verified") {
                                        androidx.compose.ui.graphics.Color(0xFFE4F4EE)
                                    } else {
                                        androidx.compose.ui.graphics.Color(0xFFFCE8E6)
                                    },
                                    contentColor = if (outcome == "Verified") {
                                        androidx.compose.ui.graphics.Color(0xFF1B7F5C)
                                    } else {
                                        androidx.compose.ui.graphics.Color(0xFFB3261E)
                                    },
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = outcome,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            TaskCard(
                                task = task,
                                hasPendingSync = task.id in uiState.pendingTaskIds,
                                onClick = { onTaskClick(task.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}
