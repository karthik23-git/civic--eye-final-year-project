package com.civiceye.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.ReopenStatus
import com.civiceye.app.data.models.StatusHistoryItem
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.StepVisualState
import com.civiceye.app.utils.TrackingUtils

/**
 * Vertical 8-stage progress tracker reused on Track Complaint and Complaint Details screens.
 * - Completed steps: teal circle with checkmark + date/time
 * - Current step: highlighted teal ring + bold label
 * - Future steps: muted grey circle
 */
@Composable
fun StatusTracker(
    currentStatus: ComplaintStatus,
    history: List<StatusHistoryItem>,
    rejectionReason: String? = null,
    modifier: Modifier = Modifier,
) {
    val steps = TrackingUtils.buildTrackingSteps(currentStatus, history)

    Column(modifier = modifier.fillMaxWidth()) {
        if (currentStatus == ComplaintStatus.REOPENED) {
            StatusBanner(
                message = "This complaint was reopened and returned to Under Officer Review.",
                type = BannerType.INFO,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        if (currentStatus == ComplaintStatus.REJECTED) {
            StatusBanner(
                message = rejectionReason?.takeIf { it.isNotBlank() }?.let {
                    "Rejected: $it"
                } ?: "This complaint was rejected by the reviewing officer.",
                type = BannerType.ERROR,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        if (currentStatus == ComplaintStatus.WITHDRAWN) {
            StatusBanner(
                message = "This complaint was withdrawn by the citizen.",
                type = BannerType.ERROR,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }

        steps.forEachIndexed { index, step ->
            val isLast = index == steps.lastIndex
            val circleColor = when (step.state) {
                StepVisualState.COMPLETED -> CivicTealPrimary
                StepVisualState.CURRENT -> CivicTealContainer
                StepVisualState.UPCOMING -> MaterialTheme.colorScheme.surfaceVariant
            }
            val lineColor = if (step.state == StepVisualState.COMPLETED) {
                CivicTealPrimary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
            val titleColor = when (step.state) {
                StepVisualState.COMPLETED, StepVisualState.CURRENT -> MaterialTheme.colorScheme.onSurface
                StepVisualState.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(30.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(circleColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (step.state) {
                            StepVisualState.COMPLETED -> {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Completed",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            StepVisualState.CURRENT -> {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(CivicTealPrimary),
                                )
                            }
                            StepVisualState.UPCOMING -> {
                                Text(
                                    text = step.stage.stepNumber.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (!isLast) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(42.dp)
                                .background(lineColor),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (step.state == StepVisualState.CURRENT) {
                        CivicTealContainer.copy(alpha = 0.5f)
                    } else {
                        Color.Transparent
                    },
                    border = if (step.state == StepVisualState.CURRENT) {
                        BorderStroke(1.dp, CivicTealPrimary.copy(alpha = 0.4f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (isLast) 0.dp else 10.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (step.state == StepVisualState.CURRENT) 10.dp else 0.dp,
                            vertical = if (step.state == StepVisualState.CURRENT) 8.dp else 2.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${step.stage.stepNumber}. ${step.stage.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (step.state != StepVisualState.UPCOMING) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                                color = titleColor,
                                modifier = Modifier.weight(1f),
                            )
                            if (step.state == StepVisualState.CURRENT) {
                                Surface(shape = CircleShape, color = CivicTealPrimary) {
                                    Text(
                                        text = "Current",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        if (!step.timestamp.isNullOrBlank()) {
                            Text(
                                text = step.timestamp,
                                style = MaterialTheme.typography.labelSmall,
                                color = CivicTealPrimary,
                            )
                        } else if (step.state == StepVisualState.UPCOMING) {
                            Text(
                                text = "Pending",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            )
                        }

                        if (!step.note.isNullOrBlank() && step.state != StepVisualState.UPCOMING) {
                            Text(
                                text = step.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Bell icon with red unread count badge for top bars of Home screens. */
@Composable
fun UnreadBadge(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag("top_bar_notifications_button"),
    ) {
        Box {
            Icon(
                imageVector = if (unreadCount > 0) {
                    Icons.Rounded.Notifications
                } else {
                    Icons.Rounded.NotificationsNone
                },
                contentDescription = if (unreadCount > 0) {
                    "Notifications, $unreadCount unread"
                } else {
                    "Notifications"
                },
                tint = MaterialTheme.colorScheme.onBackground,
            )
            if (unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-4).dp)
                        .size(if (unreadCount > 9) 19.dp else 16.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Notification list row with swipe-to-delete, unread dot, type icon, and relative timestamp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationItem(
    notification: AppNotification,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else {
                false
            }
        },
    )

    val (iconVector, iconBg, iconTint) = when (notification.notificationType) {
        NotificationType.REPAIR_COMPLETED -> Triple(
            Icons.Rounded.CheckCircle,
            Color(0xFFD1FAE5),
            Color(0xFF047857),
        )
        NotificationType.COMPLAINT_REJECTED -> Triple(
            Icons.Rounded.Block,
            Color(0xFFFECACA),
            Color(0xFF7F1D1D),
        )
        NotificationType.REOPEN_UPDATE -> Triple(
            Icons.Rounded.Replay,
            Color(0xFFF3E8FF),
            Color(0xFF7E22CE),
        )
        NotificationType.DEADLINE_ALERT -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFFEDD5),
            Color(0xFFC2410C),
        )
        NotificationType.TASK_ASSIGNED -> Triple(
            Icons.Rounded.Update,
            Color(0xFFDBEAFE),
            Color(0xFF1D4ED8),
        )
        NotificationType.TASK_REASSIGNED -> Triple(
            Icons.Rounded.Replay,
            Color(0xFFFEF3C7),
            Color(0xFF92400E),
        )
        NotificationType.DEADLINE_CHANGED -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFDBEAFE),
            Color(0xFF1D4ED8),
        )
        NotificationType.TASK_OVERDUE -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFEE2E2),
            Color(0xFFB91C1C),
        )
        NotificationType.WORKER_ISSUE -> Triple(
            Icons.Rounded.Block,
            Color(0xFFFFEDD5),
            Color(0xFFC2410C),
        )
        NotificationType.REWORK_NEEDED -> Triple(
            Icons.Rounded.Block,
            Color(0xFFFECACA),
            Color(0xFF7F1D1D),
        )
        NotificationType.NEW_COMPLAINT -> Triple(
            Icons.Rounded.Notifications,
            Color(0xFFDBEAFE),
            Color(0xFF1D4ED8),
        )
        NotificationType.REROUTED_COMPLAINT -> Triple(
            Icons.Rounded.Replay,
            Color(0xFFFEF3C7),
            Color(0xFF92400E),
        )
        NotificationType.CRITICAL_COMPLAINT -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFEE2E2),
            Color(0xFFB91C1C),
        )
        NotificationType.PRIORITY_RAISED -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFFEDD5),
            Color(0xFFC2410C),
        )
        NotificationType.DUPLICATE_SUGGESTED -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFFF7E6),
            Color(0xFFB45309),
        )
        NotificationType.REPORT_LINKED -> Triple(
            Icons.Rounded.Update,
            CivicTealContainer,
            CivicTealPrimary,
        )
        NotificationType.SUPPORTERS_MILESTONE -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFE0F2FE),
            Color(0xFF0369A1),
        )
        NotificationType.VERIFICATION_WAITING -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFE4F4EE),
            Color(0xFF0B6E5F),
        )
        NotificationType.REPAIR_DISPUTED -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFCE8E6),
            Color(0xFFB3261E),
        )
        NotificationType.TASK_VERIFIED -> Triple(
            Icons.Rounded.Update,
            Color(0xFFE4F4EE),
            Color(0xFF1B7F5C),
        )
        NotificationType.REPAIR_CONFIRM_REQUEST -> Triple(
            Icons.Rounded.Update,
            Color(0xFFFFF3DF),
            Color(0xFFB36A00),
        )
        NotificationType.CONFIRM_REMINDER -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFFF3DF),
            Color(0xFFB36A00),
        )
        NotificationType.REPORT_READY -> Triple(
            Icons.Rounded.CheckCircle,
            Color(0xFFE4F4EE),
            Color(0xFF1B7F5C),
        )
        NotificationType.REPORT_FAILED -> Triple(
            Icons.Rounded.Block,
            Color(0xFFFCE8E6),
            Color(0xFFB3261E),
        )
        NotificationType.SYSTEM_ALERT -> Triple(
            Icons.Rounded.Alarm,
            Color(0xFFFFF3DF),
            Color(0xFF9A5B00),
        )
        NotificationType.STATUS_CHANGED -> Triple(
            Icons.Rounded.Update,
            CivicTealContainer,
            CivicTealPrimary,
        )
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFDC2626))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete notification",
                    tint = Color.White,
                )
            }
        },
        modifier = modifier,
    ) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .testTag("notification_item_${notification.id}"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = if (notification.isRead) {
                    MaterialTheme.colorScheme.surface
                } else {
                    CivicTealContainer.copy(alpha = 0.28f)
                },
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (notification.isRead) 0.5.dp else 1.5.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = notification.notificationType.label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = notification.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (notification.isRead) FontWeight.Medium else FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!notification.isRead) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(CivicTealPrimary),
                            )
                        }
                    }

                    Text(
                        text = notification.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = notification.complaintCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = CivicTealPrimary,
                        )
                        Text(
                            text = TrackingUtils.formatRelativeTime(notification.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable Reopen Complaint form (reason >= 10 chars + 0..3 optional photos).
 * Displays existing pending request instead of the form to prevent duplicates.
 */
@Composable
fun ReopenForm(
    reason: String,
    reasonError: String?,
    photos: List<LocalPhotoItem>,
    isCompressingPhoto: Boolean,
    isSubmitting: Boolean,
    submitError: String?,
    existingPending: ReopenRequest?,
    onReasonChange: (String) -> Unit,
    onTakePhotoClick: () -> Unit,
    onPickGalleryClick: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (existingPending != null) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = Color(0xFFF3E8FF),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Reopen Request Already Pending",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFF7E22CE),
                    )
                    Text(
                        text = existingPending.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Submitted: ${existingPending.createdAt} • Status: ${existingPending.reopenStatus.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF6B21A8),
                    )
                }
            }
            return
        }

        if (!submitError.isNullOrBlank()) {
            StatusBanner(message = submitError, type = BannerType.ERROR)
        }

        AppTextField(
            value = reason,
            onValueChange = onReasonChange,
            label = "Why does this need reopening? (min 10 chars)",
            placeholder = "Describe how the issue still persists or reappeared...",
            errorMessage = reasonError,
            enabled = !isSubmitting,
            singleLine = false,
            maxLines = 5,
            testTag = "reopen_reason_input",
        )
        Text(
            text = "${reason.trim().length} / 500 characters",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
            text = "Optional Photos (${photos.size}/${TrackingUtils.MAX_REOPEN_PHOTOS})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        PhotoPickerRow(
            photos = photos,
            maxPhotos = TrackingUtils.MAX_REOPEN_PHOTOS,
            isCompressing = isCompressingPhoto,
            readOnly = isSubmitting,
            onTakePhotoClick = onTakePhotoClick,
            onPickGalleryClick = onPickGalleryClick,
            onRemovePhoto = onRemovePhoto,
        )

        LoadingButton(
            text = "Submit Reopen Request",
            loadingText = "Submitting...",
            isLoading = isSubmitting,
            enabled = !isCompressingPhoto,
            onClick = onSubmit,
            testTag = "reopen_submit_button",
        )
    }
}
