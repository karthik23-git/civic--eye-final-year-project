package com.civiceye.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.DashboardComplaint
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.data.repository.DashboardComplaintFilters
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.OfficerStatusChip
import com.civiceye.app.ui.components.OverdueLabel
import com.civiceye.app.ui.components.PriorityChip
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.DashboardRules
import com.civiceye.app.viewmodel.OfficerAllComplaintsUiState

/**
 * Screen 2: Department All Complaints list with priority/worker chips, red overdue badge,
 * full filter sheet, search, sort, pagination, and multi-select bulk-assign (up to 20).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficerAllComplaintsScreen(
    uiState: OfficerAllComplaintsUiState,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (OfficerSortOption) -> Unit,
    onOpenFilters: () -> Unit,
    onDismissFilters: () -> Unit,
    onApplyFilters: (DashboardComplaintFilters) -> Unit,
    onResetFilters: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleSelectMode: (Boolean) -> Unit,
    onToggleSelected: (DashboardComplaint) -> Unit,
    onClearSelection: () -> Unit,
    onBulkAssign: (List<String>) -> Unit,
    onComplaintClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.showFilterSheet) {
        DashboardFilterSheet(
            current = uiState.filters,
            workers = uiState.workers,
            onApply = onApplyFilters,
            onReset = onResetFilters,
            onDismiss = onDismissFilters,
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (uiState.isSelectionMode) "${uiState.selectedIds.size} selected (max ${DashboardRules.MAX_BULK_ASSIGN})"
                        else "Department Complaints (${uiState.total})",
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (uiState.isSelectionMode) onClearSelection() else onBack() }) {
                        Icon(
                            if (uiState.isSelectionMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onToggleSelectMode(!uiState.isSelectionMode) }) {
                        Icon(
                            Icons.Rounded.GroupAdd,
                            contentDescription = "Toggle bulk assign selection",
                            tint = if (uiState.isSelectionMode) CivicTealPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (uiState.selectedIds.isNotEmpty()) {
                Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onClearSelection,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Clear") }
                        Button(
                            onClick = { onBulkAssign(uiState.selectedIds.toList()) },
                            enabled = !uiState.isOffline,
                            colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("bulk_assign_button"),
                        ) {
                            Text(if (uiState.isOffline) "Needs internet" else "Assign ${uiState.selectedIds.size} to Worker")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("officer_all_complaints_screen"),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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
                    placeholder = { Text("Search code, area, category, worker") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = uiState.filters.activeCount > 0,
                        onClick = onOpenFilters,
                        leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = {
                            Text(if (uiState.filters.activeCount > 0) "Filters (${uiState.filters.activeCount})" else "Filters")
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    OfficerSortOption.entries.forEach { sort ->
                        FilterChip(
                            selected = uiState.filters.sort == sort,
                            onClick = { onSortChange(sort) },
                            label = { Text(sort.label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            if (uiState.isLoading && uiState.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CivicTealPrimary)
                }
            } else if (uiState.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No complaints match these filters.", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onResetFilters) { Text("Reset filters") }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.items, key = { it.id }) { item ->
                        val selectable = DashboardRules.canAssignFirstWorker(item.complaintStatus)
                        val isSelected = item.id in uiState.selectedIds
                        DashboardComplaintCard(
                            item = item,
                            showCheckbox = uiState.isSelectionMode && selectable,
                            isSelected = isSelected,
                            onClick = {
                                if (uiState.isSelectionMode && selectable) onToggleSelected(item)
                                else onComplaintClick(item.id)
                            },
                        )
                    }
                    if (uiState.hasMore) {
                        item {
                            OutlinedButton(
                                onClick = onLoadMore,
                                enabled = !uiState.isLoadingMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(if (uiState.isLoadingMore) "Loading..." else "Load more")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardComplaintCard(
    item: DashboardComplaint,
    showCheckbox: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isSelected) CivicTealContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showCheckbox) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = if (isSelected) "Selected" else "Select",
                        tint = CivicTealPrimary,
                    )
                }
                Text(
                    text = item.complaintCode,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                OfficerStatusChip(status = item.complaintStatus)
            }
            Text(
                text = "${item.finalCategory} • ${item.area}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item.manualPriority?.let { PriorityChip(it) }
                if (item.isOverdue) OverdueLabel()
                if (!item.workerName.isNullOrBlank()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFF1F5F9), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color(0xFF334155))
                            Text(item.workerName, style = MaterialTheme.typography.labelSmall, color = Color(0xFF334155))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardFilterSheet(
    current: DashboardComplaintFilters,
    workers: List<com.civiceye.app.data.models.Worker>,
    onApply: (DashboardComplaintFilters) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var status by remember { mutableStateOf(current.status) }
    var priority by remember { mutableStateOf(current.priority) }
    var overdueOnly by remember { mutableStateOf(current.overdueOnly == true) }
    var workerId by remember { mutableStateOf(current.workerId) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Filter Complaints", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            Text("Status", style = MaterialTheme.typography.labelLarge)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("assigned" to "Waiting", "work_assigned" to "Assigned", "in_progress" to "In Progress", "repaired" to "Verification", "closed" to "Closed").forEach { (key, label) ->
                    FilterChip(
                        selected = status == key,
                        onClick = { status = if (status == key) null else key },
                        label = { Text(label) },
                    )
                }
            }

            Text("Priority", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ManualPriority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p.apiValue,
                        onClick = { priority = if (priority == p.apiValue) null else p.apiValue },
                        label = { Text(p.label) },
                    )
                }
            }

            FilterChip(
                selected = overdueOnly,
                onClick = { overdueOnly = !overdueOnly },
                label = { Text("Overdue only") },
            )

            if (workers.isNotEmpty()) {
                Text("Worker", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    workers.forEach { w ->
                        FilterChip(
                            selected = workerId == w.id,
                            onClick = { workerId = if (workerId == w.id) null else w.id },
                            label = { Text(w.name) },
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text("Reset")
                }
                Button(
                    onClick = {
                        onApply(
                            current.copy(
                                status = status,
                                priority = priority,
                                overdueOnly = if (overdueOnly) true else null,
                                workerId = workerId,
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Apply") }
            }
            Spacer(modifier = Modifier.heightIn(min = 16.dp))
        }
    }
}
