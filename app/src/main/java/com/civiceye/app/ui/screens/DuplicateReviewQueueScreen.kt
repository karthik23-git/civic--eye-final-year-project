package com.civiceye.app.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.DuplicateConfidenceLevel
import com.civiceye.app.ui.components.DuplicateCard
import com.civiceye.app.viewmodel.DuplicateQueueViewModel

/**
 * Officer/Admin screen listing suggested duplicate pairs sorted by score descending,
 * with status & confidence filters, Room offline banner, and pagination.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateReviewQueueScreen(
    viewModel: DuplicateQueueViewModel,
    onNavigateBack: () -> Unit,
    onOpenCompare: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refresh(resetPage = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Duplicate Review Queue", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${state.total} pairs • ${state.dashboardStats.totalLinkedReports} linked reports",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh(resetPage = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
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
            if (state.fromCache && state.offlineMessage != null) {
                Surface(
                    color = Color(0xFFFFF7E6),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                        Text(state.offlineMessage!!, style = MaterialTheme.typography.bodySmall, color = Color(0xFFB45309))
                    }
                }
            }

            // Status filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val statusOptions = listOf(
                    "suggested" to "Needs Review",
                    "confirmed" to "Confirmed",
                    "rejected" to "Rejected",
                    "" to "All",
                )
                statusOptions.forEach { (key, label) ->
                    val selected = (state.filters.status.orEmpty()) == key
                    FilterChip(
                        selected = selected,
                        onClick = {
                            viewModel.updateFilters(state.filters.copy(status = key.ifBlank { null }))
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("dup_filter_status_${key.ifBlank { "all" }}"),
                    )
                }
            }

            // Confidence filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.filters.confidenceLevel.isNullOrBlank(),
                    onClick = { viewModel.updateFilters(state.filters.copy(confidenceLevel = null)) },
                    label = { Text("All confidence") },
                )
                DuplicateConfidenceLevel.entries.forEach { level ->
                    val selected = state.filters.confidenceLevel == level.apiValue
                    FilterChip(
                        selected = selected,
                        onClick = {
                            viewModel.updateFilters(
                                state.filters.copy(confidenceLevel = if (selected) null else level.apiValue),
                            )
                        },
                        label = { Text(level.shortLabel) },
                        modifier = Modifier.testTag("dup_filter_conf_${level.apiValue}"),
                    )
                }
            }

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = state.errorMessage ?: "No duplicate pairs match these filters.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize().testTag("duplicate_queue_list"),
                    ) {
                        items(state.items, key = { it.id }) { candidate ->
                            DuplicateCard(
                                candidate = candidate,
                                onClick = { onOpenCompare(candidate.id) },
                            )
                        }
                        if (state.hasMore) {
                            item {
                                OutlinedButton(
                                    onClick = { viewModel.loadMore() },
                                    enabled = !state.isLoadingMore,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (state.isLoadingMore) "Loading..." else "Load more")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
