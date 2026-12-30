package com.civiceye.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.ui.components.AppTextField
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.CitizenPriorityBadge
import com.civiceye.app.ui.components.PrimaryButton
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.StatusChip
import com.civiceye.app.ui.components.StatusTracker
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.TrackComplaintUiState
import com.example.BuildConfig

/**
 * Track Complaint screen (Module 8):
 * - Search by complaint ID (limited public view unless viewer owns it)
 * - Displays vertical 8-stage progress tracker with timestamps
 * - Auto-refreshes every 30 seconds while visible in the foreground, pausing on background/exit
 * - Offline banner when serving Room-cached data
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackComplaintScreen(
    uiState: TrackComplaintUiState,
    initialCode: String?,
    onQueryChange: (String) -> Unit,
    onSearch: (String?) -> Unit,
    onStartAutoRefresh: () -> Unit,
    onStopAutoRefresh: () -> Unit,
    onOpenDetails: (String) -> Unit,
    onSimulateStatusChange: () -> Unit,
    onBackClick: () -> Unit,
    priorityLevel: PriorityLevel? = null,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(initialCode) {
        if (!initialCode.isNullOrBlank()) {
            onSearch(initialCode)
        }
    }

    // Start/stop 30-second polling strictly with screen foreground lifecycle.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> onStartAutoRefresh()
                Lifecycle.Event.ON_PAUSE -> onStopAutoRefresh()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            onStopAutoRefresh()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("track_complaint_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(title = "Track Complaint", onBackClick = onBackClick)
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppTextField(
                            value = uiState.query,
                            onValueChange = onQueryChange,
                            label = "Complaint ID",
                            placeholder = "e.g. CE-2026-3006",
                            leadingIcon = Icons.Rounded.Search,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    onSearch(null)
                                },
                            ),
                            testTag = "track_search_input",
                        )
                        PrimaryButton(
                            text = "Track Status",
                            onClick = {
                                focusManager.clearFocus()
                                onSearch(null)
                            },
                            testTag = "track_search_button",
                        )

                        if (BuildConfig.USE_MOCK_API) {
                            Text(
                                text = "Quick test IDs (all 8 stages + extra):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf(
                                    "CE-2026-3001",
                                    "CE-2026-3003",
                                    "CE-2026-3006",
                                    "CE-2026-3007",
                                    "CE-2026-3009",
                                    "CE-2026-3010",
                                ).forEach { code ->
                                    AssistChip(
                                        onClick = {
                                            focusManager.clearFocus()
                                            onSearch(code)
                                        },
                                        label = { Text(code.removePrefix("CE-2026-")) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (!uiState.offlineMessage.isNullOrBlank()) {
                    StatusBanner(message = uiState.offlineMessage, type = BannerType.INFO)
                }
                if (!uiState.errorMessage.isNullOrBlank()) {
                    StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
                }
                if (!uiState.debugMessage.isNullOrBlank()) {
                    StatusBanner(message = uiState.debugMessage, type = BannerType.SUCCESS)
                }

                if (uiState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = CivicTealPrimary)
                    }
                }

                val tracked = uiState.tracked
                if (tracked != null) {
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tracked_result_card"),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tracked.complaintCode,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = CivicTealPrimary,
                                )
                                StatusChip(status = tracked.complaintStatus)
                            }
                            Text(
                                text = "${tracked.category} • ${tracked.area}${if (tracked.district.isNotBlank()) ", ${tracked.district}" else ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (!tracked.isOwner) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = CivicTealContainer.copy(alpha = 0.45f),
                                ) {
                                    Text(
                                        text = "Public tracking view — personal reporter details are hidden.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CivicTealPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            if (priorityLevel != null) {
                                CitizenPriorityBadge(level = priorityLevel)
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (uiState.isRefreshing) {
                                        "Refreshing status..."
                                    } else {
                                        "Auto-refreshes every 30s • Updated ${tracked.updatedAt}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            StatusTracker(
                                currentStatus = tracked.complaintStatus,
                                history = tracked.statusHistory,
                                rejectionReason = tracked.rejectionReason,
                            )

                            OutlinedButton(
                                onClick = { onOpenDetails(tracked.complaintCode) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("track_open_details_button"),
                            ) {
                                Text("Open Full Complaint Details")
                            }

                            if (BuildConfig.DEBUG && BuildConfig.USE_MOCK_API) {
                                OutlinedButton(
                                    onClick = onSimulateStatusChange,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("debug_simulate_status_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BugReport,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Debug: Simulate Next Status")
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}
