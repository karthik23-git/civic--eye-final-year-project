package com.civiceye.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.SyncState
import com.civiceye.app.data.models.TaskPriority
import com.civiceye.app.data.models.WorkTask
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.WorkerRules
import java.util.Locale

/**
 * Exact Module 7 status colors (high-contrast for outdoor sunlight):
 * - New = blue
 * - In Progress = orange
 * - Waiting for verification = purple
 * - Rework needed = dark red
 * - Closed = grey
 */
fun workerStatusColors(status: WorkTaskStatus): Pair<Color, Color> = when (status) {
    WorkTaskStatus.WORK_ASSIGNED -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8) // Blue
    WorkTaskStatus.IN_PROGRESS -> Color(0xFFFFEDD5) to Color(0xFFC2410C) // Orange
    WorkTaskStatus.REPAIRED -> Color(0xFFEDE9FE) to Color(0xFF6D28D9) // Purple
    WorkTaskStatus.REJECTED_BY_OFFICER -> Color(0xFFFECACA) to Color(0xFF7F1D1D) // Dark red
    WorkTaskStatus.CLOSED -> Color(0xFFE5E7EB) to Color(0xFF4B5563) // Grey
}

fun priorityColors(priority: TaskPriority): Pair<Color, Color> = when (priority) {
    TaskPriority.HIGH -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
    TaskPriority.MEDIUM -> Color(0xFFFEF3C7) to Color(0xFF92400E)
    TaskPriority.LOW -> Color(0xFFD1FAE5) to Color(0xFF065F46)
}

/** Glove-friendly 56dp primary action button with high contrast. */
@Composable
fun WorkerPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    containerColor: Color = CivicTealPrimary,
    testTag: String? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                color = Color.White,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Glove-friendly 56dp secondary outlined button. */
@Composable
fun WorkerOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentColor: Color = CivicTealPrimary,
    testTag: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, contentColor.copy(alpha = if (enabled) 0.8f else 0.35f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Color-coded worker task status pill. */
@Composable
fun WorkerStatusChip(
    status: WorkTaskStatus,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = workerStatusColors(status)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

/** Priority chip (High / Medium / Low). Hidden gracefully when priority is null. */
@Composable
fun PriorityChip(
    priority: TaskPriority?,
    modifier: Modifier = Modifier,
) {
    if (priority == null) return
    val (bg, fg) = priorityColors(priority)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
    ) {
        Text(
            text = "${priority.label} Priority",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

/** Deadline label highlighting overdue active tasks in high-contrast red. */
@Composable
fun DeadlineLabel(
    deadline: String,
    status: WorkTaskStatus,
    modifier: Modifier = Modifier,
) {
    val overdue = WorkerRules.isTaskOverdue(deadline, status)
    val label = WorkerRules.formatDeadlineLabel(deadline, status)
    val fg = if (overdue) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (overdue) Color(0xFFFEE2E2) else Color.Transparent

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (overdue) 8.dp else 0.dp,
                vertical = if (overdue) 4.dp else 0.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (overdue) Icons.Rounded.Warning else Icons.Rounded.Schedule,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (overdue) FontWeight.Bold else FontWeight.Medium,
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Compact sync indicator shown on tasks/photos with queued WorkManager actions. */
@Composable
fun SyncStatusBadge(
    syncState: SyncState,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, icon) = when (syncState) {
        SyncState.PENDING_SYNC -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), Icons.Rounded.CloudOff)
        SyncState.UPLOADING -> Triple(Color(0xFFDBEAFE), Color(0xFF1D4ED8), Icons.Rounded.CloudSync)
        SyncState.FAILED -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), Icons.Rounded.ErrorOutline)
        SyncState.SYNCED -> Triple(Color(0xFFD1FAE5), Color(0xFF047857), Icons.Rounded.CloudDone)
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(
                text = syncState.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

/**
 * Reusable high-contrast card displaying a worker's assigned task.
 * Shows task code, title, area, status chip, priority chip, overdue deadline, and pending-sync badge.
 */
@Composable
fun TaskCard(
    task: WorkTask,
    hasPendingSync: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val overdue = WorkerRules.isTaskOverdue(task.deadline, task.taskStatus)
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CivicTealContainer,
                    ) {
                        Text(
                            text = task.complaintCode,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CivicTealPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (hasPendingSync) {
                        SyncStatusBadge(syncState = SyncState.PENDING_SYNC)
                    }
                }
                WorkerStatusChip(status = task.taskStatus)
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "${task.category} · ${task.area}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (task.taskStatus == WorkTaskStatus.REJECTED_BY_OFFICER && !task.reworkReason.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEE2E2),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Rework: ${task.reworkReason}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = Color(0xFF7F1D1D),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PriorityChip(priority = task.taskPriority)
                DeadlineLabel(
                    deadline = task.deadline,
                    status = task.taskStatus,
                    modifier = if (overdue) Modifier else Modifier,
                )
            }
        }
    }
}

/**
 * Horizontal evidence photo row showing thumbnail, timestamp, GPS stamp,
 * clear **Camera** vs **Gallery** source badge, sync state, and optional remove button.
 */
@Composable
fun EvidencePhotoRow(
    photos: List<RepairPhoto>,
    onPhotoClick: (RepairPhoto) -> Unit,
    onRemovePhoto: ((RepairPhoto) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (photos.isEmpty()) return
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(photos, key = { it.id }) { photo ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .width(170.dp)
                    .clickable { onPhotoClick(photo) },
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        AsyncImage(
                            model = photo.localPath?.let { "file://$it" } ?: photo.url,
                            contentDescription = "${photo.repairImageType.label} evidence photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Clear Camera vs Gallery source badge required by spec
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.68f),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = if (photo.isFromGallery) Icons.Rounded.PhotoLibrary else Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = if (photo.isFromGallery) "Gallery" else "Camera",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                        if (onRemovePhoto != null) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp),
                            ) {
                                IconButton(
                                    onClick = { onRemovePhoto(photo) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = photo.capturedAt,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (photo.latitude != null && photo.longitude != null) {
                            Text(
                                text = String.format(Locale.US, "%.4f, %.4f", photo.latitude, photo.longitude),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                text = "GPS unavailable",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SyncStatusBadge(syncState = photo.syncStatus)
                    }
                }
            }
        }
    }
}

/** Side-by-side Before / After photo review used in Complete Repair and Work History. */
@Composable
fun BeforeAfterView(
    beforePhotos: List<RepairPhoto>,
    afterPhotos: List<RepairPhoto>,
    onPhotoClick: (RepairPhoto) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BeforeAfterTile(
            label = "BEFORE (${beforePhotos.size})",
            photo = beforePhotos.firstOrNull(),
            badgeColor = Color(0xFFDBEAFE),
            badgeTextColor = Color(0xFF1D4ED8),
            onPhotoClick = onPhotoClick,
            modifier = Modifier.weight(1f),
        )
        BeforeAfterTile(
            label = "AFTER (${afterPhotos.size})",
            photo = afterPhotos.lastOrNull(),
            badgeColor = Color(0xFFD1FAE5),
            badgeTextColor = Color(0xFF047857),
            onPhotoClick = onPhotoClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BeforeAfterTile(
    label: String,
    photo: RepairPhoto?,
    badgeColor: Color,
    badgeTextColor: Color,
    onPhotoClick: (RepairPhoto) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .let { if (photo != null) it.clickable { onPhotoClick(photo) } else it },
                contentAlignment = Alignment.Center,
            ) {
                if (photo != null) {
                    AsyncImage(
                        model = photo.localPath?.let { "file://$it" } ?: photo.url,
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = "Missing",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = badgeColor,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                if (photo != null && photo.isFromGallery) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = "Gallery",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (photo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = photo.capturedAt.substringAfter(" ", photo.capturedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (photo.syncStatus == SyncState.SYNCED) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Synced",
                            tint = Color(0xFF047857),
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = photo.syncStatus.label,
                            tint = Color(0xFF92400E),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Fullscreen pinch-to-zoom dialog for inspecting citizen problem photos and evidence photos. */
@Composable
fun ZoomablePhotoDialog(
    imageModel: Any,
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale > 1f) offset + pan else Offset.Zero
                    }
                },
        ) {
            AsyncImage(
                model = imageModel,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close viewer",
                        tint = Color.White,
                    )
                }
            }
            Text(
                text = "Pinch to zoom",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
