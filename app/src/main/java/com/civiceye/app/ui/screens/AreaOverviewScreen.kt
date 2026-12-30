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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.civiceye.app.ui.components.AppTextField
import com.civiceye.app.ui.components.AreaListItem
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.AreaOverviewUiState

/**
 * Officer & Admin Area Overview screen showing sorted complaint counts by neighborhood/area.
 * Tapping an area opens the Complaint Map filtered to that area.
 */
@Composable
fun AreaOverviewScreen(
    uiState: AreaOverviewUiState,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onAreaClick: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("area_overview_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(
                title = "Area Overview",
                onBackClick = onBackClick,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = "Search area",
                        placeholder = "e.g. Erode Bus Stand, Perundurai",
                        leadingIcon = Icons.Rounded.Search,
                        modifier = Modifier.weight(1f),
                        testTag = "area_search_input",
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("area_refresh_button"),
                    ) {
                        if (uiState.isRefreshing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = CivicTealPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh areas",
                                tint = CivicTealPrimary,
                            )
                        }
                    }
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                    StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
                }

                Text(
                    text = "Sorted by highest complaint count • Tap an area to view on map",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when {
                uiState.isLoading && uiState.allAreas.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = CivicTealPrimary)
                    }
                }
                uiState.filteredAreas.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (uiState.searchQuery.isBlank()) {
                                "No area statistics available yet."
                            } else {
                                "No areas match \"${uiState.searchQuery}\"."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 560.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(uiState.filteredAreas, key = { it.area }) { stat ->
                            AreaListItem(
                                stat = stat,
                                onClick = { onAreaClick(stat.area) },
                            )
                        }
                    }
                }
            }
        }
    }
}
