package com.civiceye.app.ui.screens.verification

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.AiVerdict
import com.civiceye.app.ui.components.VerificationQueueCard
import com.civiceye.app.viewmodel.VerificationQueueViewModel

/**
 * Officer Screen 1: Queue of complaints waiting for verification (`repaired` or citizen-disputed).
 * Supports AI verdict filters, overdue filter, sort order, pagination, and Room read-only offline banner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationQueueScreen(
    viewModel: VerificationQueueViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loadQueue(resetPage = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Repair Verifications")
                        Text(
                            text = "${state.dashboardStats.waitingForVerification} waiting · ${state.dashboardStats.reopenedAfterClose} reopened",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("verif_queue_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadQueue(resetPage = true) },
                        modifier = Modifier.testTag("verif_queue_refresh"),
                    ) {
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
            if (state.fromCache && state.offlineMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null)
                        Text(
                            text = state.offlineMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            // Verdict & overdue filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.filters.aiVerdict == null && !state.filters.overdueOnly,
                        onClick = { viewModel.resetFilters() },
                        label = { Text("All") },
                    )
                }
                item {
                    FilterChip(
                        selected = state.filters.overdueOnly,
                        onClick = {
                            viewModel.updateFilters(
                                state.filters.copy(overdueOnly = !state.filters.overdueOnly),
                            )
                        },
                        label = { Text("Overdue >24h") },
                    )
                }
                items(AiVerdict.entries) { verdict ->
                    FilterChip(
                        selected = state.filters.aiVerdict == verdict.apiValue,
                        onClick = {
                            val next = if (state.filters.aiVerdict == verdict.apiValue) null else verdict.apiValue
                            viewModel.updateFilters(state.filters.copy(aiVerdict = next))
                        },
                        label = { Text(verdict.label) },
                    )
                }
                item {
                    FilterChip(
                        selected = state.filters.sort == "ai_flagged",
                        onClick = {
                            val next = if (state.filters.sort == "ai_flagged") "waiting_desc" else "ai_flagged"
                            viewModel.updateFilters(state.filters.copy(sort = next))
                        },
                        label = { Text("Sort: Flagged first") },
                    )
                }
            }

            when {
                state.isLoading && state.items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.errorMessage != null && state.items.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(state.errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = { viewModel.loadQueue(resetPage = true) }) {
                                Text("Retry")
                            }
                        }
                    }
                }
                state.items.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "No repairs match your filters.",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            TextButton(onClick = { viewModel.resetFilters() }) {
                                Text("Clear filters")
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.items, key = { it.complaintId }) { item ->
                            VerificationQueueCard(
                                item = item,
                                onClick = { onOpenDetail(item.complaintId) },
                            )
                        }
                        if (state.hasMore) {
                            item {
                                OutlinedButton(
                                    onClick = { viewModel.loadQueue(resetPage = false) },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !state.isLoading,
                                ) {
                                    Text(if (state.isLoading) "Loading..." else "Load more")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
