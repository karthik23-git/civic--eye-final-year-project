package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.ComplaintSummaryCard
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.MyComplaintsUiState

/**
 * My Complaints screen with:
 * - Search by complaint ID (or category)
 * - Status filter chips
 * - Pull-to-refresh
 * - Pagination ("Load more")
 * - Friendly empty & error states
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyComplaintsScreen(
    uiState: MyComplaintsUiState,
    onLoadInitial: () -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onStatusSelected: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onComplaintClick: (String) -> Unit,
    supportedComplaintIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        onLoadInitial()
    }

    val filterOptions: List<Pair<String?, String>> = listOf(
        null to "All",
        ComplaintStatus.SUBMITTED.apiValue to "Submitted",
        ComplaintStatus.UNDER_REVIEW.apiValue to "Under Review",
        ComplaintStatus.IN_PROGRESS.apiValue to "In Progress",
        ComplaintStatus.REPAIRED.apiValue to "Repaired",
        ComplaintStatus.CLOSED.apiValue to "Closed",
        ComplaintStatus.WITHDRAWN.apiValue to "Withdrawn",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("my_complaints_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search by complaint ID (e.g. CE-2026-1046)") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = CivicTealPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("complaints_search_input"),
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filterOptions) { (statusKey, label) ->
                    val isSelected = uiState.selectedStatus == statusKey
                    FilterChip(
                        selected = isSelected,
                        onClick = { onStatusSelected(statusKey) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CivicTealContainer,
                            selectedLabelColor = CivicTealPrimary,
                        ),
                    )
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 540.dp),
        ) {
            when {
                uiState.isLoading && uiState.items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CivicTealPrimary)
                    }
                }
                uiState.items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Inbox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(52.dp),
                            )
                            Text(
                                text = "No complaints found",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (uiState.searchQuery.isNotBlank() || uiState.selectedStatus != null) {
                                    "Try clearing your search or choosing another status filter."
                                } else {
                                    "Complaints you report will appear here."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(uiState.items, key = { it.id }) { complaint ->
                            ComplaintSummaryCard(
                                complaint = complaint,
                                isSupported = complaint.id in supportedComplaintIds,
                                onClick = { onComplaintClick(complaint.id) },
                            )
                        }

                        if (uiState.hasMore) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    enabled = !uiState.isLoadingMore,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("load_more_complaints_button"),
                                ) {
                                    if (uiState.isLoadingMore) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Text("Load more complaints")
                                    }
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(12.dp)) }
                    }
                }
            }
        }
    }
}
