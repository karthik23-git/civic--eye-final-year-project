package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AssignmentLate
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.TaskPriority
import com.civiceye.app.data.models.TaskSortOption
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.TaskCard
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.AssignedTasksTab
import com.civiceye.app.viewmodel.AssignedTasksUiState

/**
 * Screen 2 (Worker): Assigned Tasks list.
 * Features New / In Progress / Completed tabs, complaint ID search, priority filter chips,
 * deadline vs. priority sorting, overdue red highlights, pull-to-refresh, and empty state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignedTasksScreen(
    uiState: AssignedTasksUiState,
    onLoad: () -> Unit,
    onRefresh: () -> Unit,
    onTabSelected: (AssignedTasksTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onPriorityFilterChange: (TaskPriority?) -> Unit,
    onSortChange: (TaskSortOption) -> Unit,
    onTaskClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onLoad()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("assigned_tasks_screen"),
    ) {
        PrimaryTabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
            AssignedTasksTab.entries.forEach { tab ->
                Tab(
                    selected = uiState.selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    text = {
                        Text(
                            text = tab.label,
                            fontWeight = if (uiState.selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    modifier = Modifier.testTag("tasks_tab_${tab.name.lowercase()}"),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search by complaint ID or area") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tasks_search_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = uiState.priorityFilter == null,
                            onClick = { onPriorityFilterChange(null) },
                            label = { Text("All") },
                        )
                    }
                    items(TaskPriority.entries) { priority ->
                        FilterChip(
                            selected = uiState.priorityFilter == priority,
                            onClick = {
                                onPriorityFilterChange(if (uiState.priorityFilter == priority) null else priority)
                            },
                            label = { Text(priority.label) },
                        )
                    }
                }
                Box {
                    TextButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (uiState.sortOption == TaskSortOption.DEADLINE) "Deadline" else "Priority",
                            color = CivicTealPrimary,
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        TaskSortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSortChange(option)
                                },
                            )
                        }
                    }
                }
            }

            if (!uiState.offlineBanner.isNullOrBlank()) {
                StatusBanner(message = uiState.offlineBanner, type = BannerType.INFO)
            }
            if (!uiState.errorMessage.isNullOrBlank()) {
                StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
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
                            imageVector = Icons.Rounded.AssignmentLate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = "No ${uiState.selectedTab.label.lowercase()} tasks",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        Text(
                            text = "Pull down to refresh or adjust your search/filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(uiState.items, key = { it.id }) { task ->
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
