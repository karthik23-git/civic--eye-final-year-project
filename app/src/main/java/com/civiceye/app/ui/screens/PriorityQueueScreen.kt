package com.civiceye.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityMethod
import com.civiceye.app.data.models.PriorityPredictionStatus
import com.civiceye.app.data.models.PriorityQueueItem
import com.civiceye.app.ui.components.PriorityLevelChip
import com.civiceye.app.ui.components.ScoreBar
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.PriorityQueueViewModel

/**
 * Module 9 Screen 1: Priority Queue (for Officer and Admin roles).
 * Sorted by score descending with level/category/area/status/"Needs confirmation" filters,
 * pull-to-refresh, pagination, and read-only offline Room cache banner.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PriorityQueueScreen(
    viewModel: PriorityQueueViewModel,
    onBack: () -> Unit,
    onOpenComplaint: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showFilterSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (state.items.isEmpty()) {
            viewModel.loadQueue(reset = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Priority Queue", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${state.total} complaints • sorted by score",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("priority_queue_filter_button"),
                    ) {
                        Icon(Icons.Rounded.FilterList, contentDescription = "Filter priority queue")
                    }
                    IconButton(onClick = { viewModel.loadQueue(reset = true, isRefresh = true) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh queue")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.isFromCache || state.offlineMessage != null) {
                Surface(
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Color(0xFF92400E), modifier = Modifier.size(18.dp))
                        Text(
                            text = state.offlineMessage ?: "Offline mode — showing cached priority queue (read-only).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF92400E),
                        )
                    }
                }
            }

            // Quick filter row (level chips + Needs confirmation)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.filters.needsConfirmationOnly,
                        onClick = {
                            viewModel.updateFilters { it.copy(needsConfirmationOnly = !it.needsConfirmationOnly) }
                        },
                        label = { Text("Needs confirmation") },
                        leadingIcon = if (state.filters.needsConfirmationOnly) {
                            { Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("filter_needs_confirmation"),
                    )
                }
                items(PriorityLevel.entries.reversed()) { level ->
                    val selected = state.filters.level == level.apiValue
                    FilterChip(
                        selected = selected,
                        onClick = {
                            viewModel.updateFilters {
                                it.copy(level = if (selected) null else level.apiValue)
                            }
                        },
                        label = { Text(level.label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("filter_level_${level.apiValue}"),
                    )
                }
                if (state.filters.activeCount > 0) {
                    item {
                        TextButton(
                            onClick = { viewModel.clearFilters() },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Clear (${state.filters.activeCount})")
                        }
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { viewModel.loadQueue(reset = true, isRefresh = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && state.items.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    state.errorMessage != null && state.items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(state.errorMessage ?: "Could not load queue.", color = MaterialTheme.colorScheme.error)
                                Button(
                                    onClick = { viewModel.loadQueue(reset = true) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text("Retry") }
                            }
                        }
                    }

                    state.items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = CivicTealPrimary,
                                    modifier = Modifier.size(40.dp),
                                )
                                Text(
                                    text = "No complaints match your filters",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (state.filters.activeCount > 0) {
                                    OutlinedButton(
                                        onClick = { viewModel.clearFilters() },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text("Clear filters") }
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("priority_queue_list"),
                        ) {
                            item {
                                Text(
                                    text = "AI suggestions help triage faster — human officers confirm or override every critical complaint.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            items(state.items, key = { it.complaintId }) { item ->
                                PriorityQueueRow(
                                    item = item,
                                    onClick = { onOpenComplaint(item.complaintId) },
                                )
                            }
                            if (state.hasMore) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (state.isLoadingMore) {
                                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                        } else {
                                            OutlinedButton(
                                                onClick = { viewModel.loadQueue(reset = false) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("priority_queue_load_more"),
                                            ) {
                                                Text("Load more (${state.items.size} of ${state.total})")
                                            }
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(24.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        val categories = remember {
            listOf("Pothole", "Road Damage", "Garbage", "Broken Streetlight", "Drainage Blockage", "Waterlogging")
        }
        val areas = remember {
            listOf("Central Bus Stand", "Anna Nagar", "Gandhi Puram", "RS Puram", "Peelamedu", "Saibaba Colony", "Race Course", "Ukkadam")
        }
        val statuses = remember {
            listOf("submitted", "ai_detection_completed", "under_review", "assigned", "work_assigned", "in_progress", "repaired")
        }
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Filter Priority Queue", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                Text("Category", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    categories.forEach { cat ->
                        val sel = state.filters.category == cat
                        FilterChip(
                            selected = sel,
                            onClick = { viewModel.updateFilters { it.copy(category = if (sel) null else cat) } },
                            label = { Text(cat) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Text("Area", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    areas.forEach { area ->
                        val sel = state.filters.area == area
                        FilterChip(
                            selected = sel,
                            onClick = { viewModel.updateFilters { it.copy(area = if (sel) null else area) } },
                            label = { Text(area) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Text("Status", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    statuses.forEach { st ->
                        val sel = state.filters.status == st
                        FilterChip(
                            selected = sel,
                            onClick = { viewModel.updateFilters { it.copy(status = if (sel) null else st) } },
                            label = { Text(st.replace('_', ' ').replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.clearFilters()
                            showFilterSheet = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) { Text("Clear all") }
                    Button(
                        onClick = { showFilterSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) { Text("Done") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PriorityQueueRow(
    item: PriorityQueueItem,
    onClick: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("priority_queue_item_${item.complaintId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = item.complaintCode,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (item.predStatus == PriorityPredictionStatus.PENDING) {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFEFF6FF)) {
                            Text(
                                text = "Calculating…",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1D4ED8),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    } else if (item.predStatus == PriorityPredictionStatus.FAILED) {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEE2E2)) {
                            Text(
                                text = "Unavailable",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB91C1C),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    } else {
                        PriorityLevelChip(level = item.priorityLevel)
                    }
                }
                Icon(Icons.Rounded.ArrowForward, contentDescription = "Open ${item.complaintCode}", tint = CivicTealPrimary)
            }

            if (item.predStatus == PriorityPredictionStatus.COMPLETED) {
                ScoreBar(score = item.score, level = item.priorityLevel, compact = true)
            }

            Text(
                text = item.topReason,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "${item.category} • ${item.area} • ${item.ageLabel} • ${item.complaintStatus.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (item.needsOfficerConfirmation) {
                    MiniTag("Needs confirmation", Color(0xFFFEE2E2), Color(0xFFB91C1C))
                } else if (item.overrideInfo != null) {
                    MiniTag("Overridden", Color(0xFFFEF3C7), Color(0xFF92400E))
                } else if (item.isConfirmed) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(14.dp))
                        Text("Confirmed", style = MaterialTheme.typography.labelSmall, color = Color(0xFF047857), fontWeight = FontWeight.SemiBold)
                    }
                }
                if (item.demoMode) {
                    MiniTag("Demo mode", Color(0xFFEDE9FE), Color(0xFF6D28D9))
                }
                if (item.priorityMethod == PriorityMethod.RULES) {
                    MiniTag("Rules-based", Color(0xFFE0F2FE), Color(0xFF0369A1))
                }
            }
        }
    }
}

@Composable
private fun MiniTag(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
