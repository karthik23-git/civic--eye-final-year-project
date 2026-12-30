package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.NotificationItem
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.NotificationsUiState

/**
 * Notification Centre (Module 8):
 * - Reactive Room-backed list strictly scoped to the signed-in user
 * - Unread dot, type icon, relative timestamp, swipe-to-delete
 * - Unread filter toggle, "Mark all as read", pull-to-refresh, empty & offline states
 * - Tapping any item marks it read and opens its complaint details screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCentreScreen(
    uiState: NotificationsUiState,
    hasNotificationPermission: Boolean,
    onBindAndLoad: () -> Unit,
    onRefresh: () -> Unit,
    onToggleUnreadOnly: (Boolean) -> Unit,
    onMarkAllRead: () -> Unit,
    onNotificationClick: (AppNotification) -> Unit,
    onDeleteNotification: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        onBindAndLoad()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("notification_centre_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(
                title = "Notifications",
                onBackClick = onBackClick,
                actions = {
                    if (uiState.unreadCount > 0) {
                        TextButton(
                            onClick = onMarkAllRead,
                            modifier = Modifier.testTag("mark_all_read_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = "Mark all as read",
                                tint = CivicTealPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = " Read all",
                                style = MaterialTheme.typography.labelMedium,
                                color = CivicTealPrimary,
                            )
                        }
                    }
                },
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
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!hasNotificationPermission) {
                    StatusBanner(
                        message = "Push notifications are disabled. You can still view all updates here or enable alerts in Android Settings.",
                        type = BannerType.INFO,
                    )
                }
                if (!uiState.offlineMessage.isNullOrBlank()) {
                    StatusBanner(message = uiState.offlineMessage, type = BannerType.INFO)
                }
                if (!uiState.errorMessage.isNullOrBlank()) {
                    StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = !uiState.unreadOnly,
                        onClick = { onToggleUnreadOnly(false) },
                        label = { Text("All") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CivicTealContainer,
                            selectedLabelColor = CivicTealPrimary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = uiState.unreadOnly,
                        onClick = { onToggleUnreadOnly(true) },
                        label = { Text("Unread (${uiState.unreadCount})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CivicTealContainer,
                            selectedLabelColor = CivicTealPrimary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
            ) {
                when {
                    uiState.isLoading && uiState.items.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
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
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp),
                            )
                            Text(
                                text = if (uiState.unreadOnly) {
                                    "You're all caught up!"
                                } else {
                                    "No notifications yet"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                            Text(
                                text = "Updates about your complaints will appear here. Swipe left on any alert to remove it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(uiState.items, key = { it.id }) { notification ->
                                NotificationItem(
                                    notification = notification,
                                    onClick = { onNotificationClick(notification) },
                                    onDelete = { onDeleteNotification(notification.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
