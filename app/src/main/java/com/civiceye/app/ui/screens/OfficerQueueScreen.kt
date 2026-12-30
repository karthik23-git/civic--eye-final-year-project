package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.ComplaintQueueCard
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.OfficerQueueTab
import com.civiceye.app.viewmodel.OfficerQueueUiState

/**
 * Screen 1 (Officer): Smart Complaint Queue.
 * Tabs: "To review", "Assigned", "Rejected / Closed".
 * Includes search by complaint code, filter bottom sheet, sort dropdown, pagination,
 * pull-to-refresh, offline read-only banner, and empty state.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OfficerQueueScreen(
    uiState: OfficerQueueUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onTabSelected: (OfficerQueueTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (OfficerSortOption) -> Unit,
    onOpenFilters: () -> Unit,
    onDismissFilters: () -> Unit,
    onApplyFilters: (categoryId: String?, area: String?, needsManualReviewOnly: Boolean) -> Unit,
    onResetFilters: () -> Unit,
    onComplaintClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    Column(modifier = modifier.fillMaxSize().testTag("officer_queue_screen")) {
        PrimaryTabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
            OfficerQueueTab.entries.forEach { tab ->
                Tab(
                    selected = uiState.selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    text = { Text(tab.label, maxLines = 1) },
                    modifier = Modifier.testTag("officer_tab_${tab.name.lowercase()}"),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.offlineBanner != null) {
                StatusBanner(message = uiState.offlineBanner, type = BannerType.INFO)
            }
            if (uiState.errorMessage != null) {
                StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
            }

            OutlinedTextField(
                value = uiState.filters.search,
                onValueChange = onSearchChange,
                placeholder = { Text("Search complaint code or area") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.filters.search.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("officer_queue_search"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onOpenFilters,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("officer_open_filters_button"),
                ) {
                    Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    val count = uiState.filters.activeFilterCount
                    Text(if (count > 0) "Filters ($count)" else "Filters")
                }

                Box {
                    OutlinedButton(
                        onClick = { sortMenuExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("officer_sort_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(uiState.filters.sort.label)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        OfficerSortOption.entries.forEach { option ->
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
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                uiState.isLoading && uiState.items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CivicTealPrimary)
                    }
                }
                uiState.items.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inbox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "No complaints in this queue",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Try adjusting your search or filter settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(uiState.items, key = { it.id }) { item ->
                            ComplaintQueueCard(
                                complaint = item,
                                onClick = { onComplaintClick(item.id) },
                            )
                        }
                        if (uiState.hasMore) {
                            item("load_more") {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    enabled = !uiState.isLoadingMore,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("officer_load_more_button"),
                                ) {
                                    Text(if (uiState.isLoadingMore) "Loading…" else "Load more complaints")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var draftCategory by remember(uiState.filters.categoryId) { mutableStateOf(uiState.filters.categoryId) }
        var draftArea by remember(uiState.filters.area) { mutableStateOf(uiState.filters.area) }
        var draftManualOnly by remember(uiState.filters.needsManualReviewOnly) { mutableStateOf(uiState.filters.needsManualReviewOnly) }

        ModalBottomSheet(
            onDismissRequest = onDismissFilters,
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Filter Queue", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Needs manual review only", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Show low-confidence or mismatched AI flags", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = draftManualOnly,
                        onCheckedChange = { draftManualOnly = it },
                        modifier = Modifier.testTag("filter_manual_review_switch"),
                    )
                }

                Text("Category", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.categories.forEach { cat ->
                        FilterChip(
                            selected = draftCategory == cat.id,
                            onClick = { draftCategory = if (draftCategory == cat.id) null else cat.id },
                            label = { Text(cat.name) },
                        )
                    }
                }

                Text("Area", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.availableAreas.forEach { area ->
                        FilterChip(
                            selected = draftArea == area,
                            onClick = { draftArea = if (draftArea == area) null else area },
                            label = { Text(area) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        onClick = onResetFilters,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Reset")
                    }
                    Button(
                        onClick = { onApplyFilters(draftCategory, draftArea, draftManualOnly) },
                        colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("officer_apply_filters_button"),
                    ) {
                        Text("Apply Filters")
                    }
                }
            }
        }
    }
}
