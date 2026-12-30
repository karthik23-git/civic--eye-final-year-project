package com.civiceye.app.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.civiceye.app.data.models.ComplaintDuplicatesResponse
import com.civiceye.app.data.models.DuplicateCandidate
import com.civiceye.app.data.models.DuplicateComplaintSnapshot
import com.civiceye.app.data.models.DuplicateConfig
import com.civiceye.app.data.models.DuplicateConfidenceLevel
import com.civiceye.app.data.models.DuplicateMethod
import com.civiceye.app.data.models.LinkHistoryAction
import com.civiceye.app.data.models.LinkHistoryItem
import com.civiceye.app.data.models.PublicDuplicateMatch
import com.civiceye.app.utils.DuplicateRules
import com.civiceye.app.utils.GeoUtils
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.Locale
import kotlin.math.roundToInt

// Color tokens adhering strictly to Module 10 semantics (never red certainty).
private val PossibleBlue = Color(0xFF4F6D7A)
private val PossibleBlueBg = Color(0xFFEDF2F4)
private val LikelyAmber = Color(0xFFB45309)
private val LikelyAmberBg = Color(0xFFFFF7E6)
private val VeryLikelyOrange = Color(0xFFC2410C)
private val VeryLikelyOrangeBg = Color(0xFFFFEDE5)
private val ActionNeededRed = Color(0xFFB91C1C)
private val ActionNeededRedBg = Color(0xFFFEE2E2)
private val DemoPurple = Color(0xFF5B21B6)
private val DemoPurpleBg = Color(0xFFF3E8FF)

/** Color, container color, and icon mapping for [DuplicateConfidenceLevel]. */
data class ConfidenceVisual(
    val color: Color,
    val containerColor: Color,
    val icon: ImageVector,
    val label: String,
)

fun confidenceVisual(level: DuplicateConfidenceLevel): ConfidenceVisual = when (level) {
    DuplicateConfidenceLevel.LOW -> ConfidenceVisual(
        color = PossibleBlue,
        containerColor = PossibleBlueBg,
        icon = Icons.Default.Info,
        label = level.label,
    )
    DuplicateConfidenceLevel.MEDIUM -> ConfidenceVisual(
        color = LikelyAmber,
        containerColor = LikelyAmberBg,
        icon = Icons.Default.ContentCopy,
        label = level.label,
    )
    DuplicateConfidenceLevel.HIGH -> ConfidenceVisual(
        color = VeryLikelyOrange,
        containerColor = VeryLikelyOrangeBg,
        icon = Icons.Default.Warning,
        label = level.label,
    )
}

/**
 * Reusable confidence badge combining icon + color + non-certain text label,
 * method tag ("Rules-based" or "GPS + Image"), and optional "Demo mode" indicator.
 * Never claims certainty (no "100%").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimilarityBadge(
    confidence: DuplicateConfidenceLevel,
    score: Int? = null,
    method: DuplicateMethod = DuplicateMethod.GPS_RULES,
    demoMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val vis = confidenceVisual(confidence)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            color = vis.containerColor,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, vis.color.copy(alpha = 0.25f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = vis.icon,
                    contentDescription = null,
                    tint = vis.color,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (score != null) "${vis.label} (${score.coerceIn(0, 99)})" else vis.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = vis.color,
                )
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                text = method.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            )
        }
        if (demoMode) {
            Surface(
                color = DemoPurpleBg,
                shape = RoundedCornerShape(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = DemoPurple,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "Demo mode",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = DemoPurple,
                    )
                }
            }
        }
    }
}

/** Displays "12 citizens affected" or linked-reports chip with clear icon. */
@Composable
fun SupporterCount(
    count: Int,
    isLinkedLabel: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val label = when {
        isLinkedLabel -> if (count == 1) "1 linked report" else "$count linked reports"
        count == 1 -> "1 citizen affected"
        else -> "$count citizens affected"
    }
    val icon = if (isLinkedLabel) Icons.Default.Link else Icons.Default.Group
    val fg = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
    }
}

/** Queue card displaying both candidate complaints, distance, time gap, image match, and status. */
@Composable
fun DuplicateCard(
    candidate: DuplicateCandidate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val left = candidate.complaintSummary
    val right = candidate.matchedSummary
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("duplicate_card_${candidate.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (candidate.actionNeeded) {
            BorderStroke(1.5.dp, ActionNeededRed.copy(alpha = 0.6f))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        },
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (candidate.actionNeeded) {
                Surface(
                    color = ActionNeededRedBg,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Action needed",
                            tint = ActionNeededRed,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Action needed — ${candidate.actionNeededReason ?: "Choose a new main complaint"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ActionNeededRed,
                        )
                    }
                }
            }

            SimilarityBadge(
                confidence = candidate.confidence,
                score = candidate.score,
                method = candidate.detectionMethod,
                demoMode = candidate.demoMode,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniComplaintTile(
                    title = left?.complaintCode ?: candidate.complaintId,
                    category = left?.category ?: "Report",
                    area = left?.area.orEmpty(),
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = "Compared with",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                MiniComplaintTile(
                    title = right?.complaintCode ?: candidate.matchedComplaintId,
                    category = right?.category ?: "Match",
                    area = right?.area.orEmpty(),
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetricInline(Icons.Default.LocationOn, "${candidate.distanceM.roundToInt()} m apart")
                MetricInline(Icons.Default.Schedule, formatHoursGap(candidate.timeGapHours))
                if (candidate.imageSimilarity != null) {
                    MetricInline(
                        Icons.Default.Image,
                        "${(candidate.imageSimilarity * 100).roundToInt()}% photo match",
                    )
                } else {
                    MetricInline(Icons.Default.CallSplit, if (candidate.sameCategory) "Same category" else "Related category")
                }
            }
        }
    }
}

@Composable
private fun MiniComplaintTile(
    title: String,
    category: String,
    area: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = category,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (area.isNotBlank()) {
                Text(
                    text = area,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MetricInline(icon: ImageVector, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Side-by-side comparison showing photos (tap to zoom), descriptions, AI categories,
 * reported times, and an embedded `osmdroid` map with both pins connected by a distance line.
 */
@Composable
fun CompareView(
    left: DuplicateComplaintSnapshot,
    right: DuplicateComplaintSnapshot,
    distanceM: Double,
    onZoomPhoto: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CompareColumnCard(
                header = "Report A",
                snapshot = left,
                onZoomPhoto = onZoomPhoto,
                modifier = Modifier.weight(1f),
            )
            CompareColumnCard(
                header = "Report B",
                snapshot = right,
                onZoomPhoto = onZoomPhoto,
                modifier = Modifier.weight(1f),
            )
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pin Comparison Map",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = GeoUtils.formatDistance(distanceM) + " apart",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                TwoPinOsmdroidMap(
                    left = left,
                    right = right,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            }
        }
    }
}

@Composable
private fun CompareColumnCard(
    header: String,
    snapshot: DuplicateComplaintSnapshot,
    onZoomPhoto: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = header,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = snapshot.complaintCode,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val photo = snapshot.photoUrl
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = !photo.isNullOrBlank()) {
                        if (!photo.isNullOrBlank()) onZoomPhoto(snapshot.complaintCode, photo)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (!photo.isNullOrBlank()) {
                    AsyncImage(
                        model = photo,
                        contentDescription = "Photo for ${snapshot.complaintCode}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = "No photo preview",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = "Photo preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    text = snapshot.aiCategory?.replace("_", " ")?.replaceFirstChar { it.uppercase() }
                        ?: snapshot.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = snapshot.description.ifBlank { "No description provided." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "${snapshot.area} • ${snapshot.createdAt.take(10)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = snapshot.complaintStatus.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TwoPinOsmdroidMap(
    left: DuplicateComplaintSnapshot,
    right: DuplicateComplaintSnapshot,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mapView = remember {
        Configuration.getInstance().userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(18.0)
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { mv ->
            mv.overlays.clear()
            val p1 = GeoPoint(left.latitude, left.longitude)
            val p2 = GeoPoint(right.latitude, right.longitude)
            val line = Polyline().apply {
                addPoint(p1)
                addPoint(p2)
                outlinePaint.color = AndroidColor.parseColor("#0B6E5F")
                outlinePaint.strokeWidth = 6f
            }
            mv.overlays.add(line)
            mv.overlays.add(
                Marker(mv).apply {
                    position = p1
                    title = "A: ${left.complaintCode}"
                    snippet = left.category
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                },
            )
            mv.overlays.add(
                Marker(mv).apply {
                    position = p2
                    title = "B: ${right.complaintCode}"
                    snippet = right.category
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                },
            )
            val midLat = (p1.latitude + p2.latitude) / 2.0
            val midLon = (p1.longitude + p2.longitude) / 2.0
            mv.controller.setCenter(GeoPoint(midLat, midLon))
            mv.invalidate()
        },
    )
}

/** Public-safe card shown inside the Citizen Report Wizard ("Similar issue already reported"). */
@Composable
fun PublicDuplicateMatchCard(
    match: PublicDuplicateMatch,
    onSameIssue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("public_match_${match.complaintCode}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${match.complaintCode} • ${match.category}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${match.area} • ${match.distanceM.roundToInt()} m away • ${match.complaintStatus.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SimilarityBadge(
                confidence = match.confidence,
                method = match.detectionMethod,
                demoMode = match.demoMode,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SupporterCount(count = match.supporterCount)
                Button(
                    onClick = onSameIssue,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("same_issue_btn_${match.complaintCode}"),
                ) {
                    Icon(Icons.Default.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("This is the same issue")
                }
            }
        }
    }
}

/** Immutable audit timeline for link/unlink/reject/support actions. */
@Composable
fun LinkHistoryTimeline(
    items: List<LinkHistoryItem>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Link History",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (items.isEmpty()) {
            Text(
                text = "No duplicate link actions recorded yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            items.forEach { item ->
                val (icon, tint) = when (item.actionType) {
                    LinkHistoryAction.LINKED -> Icons.Default.Link to MaterialTheme.colorScheme.primary
                    LinkHistoryAction.UNLINKED -> Icons.Default.LinkOff to ActionNeededRed
                    LinkHistoryAction.REJECTED_SUGGESTION -> Icons.Default.CallSplit to LikelyAmber
                    LinkHistoryAction.SUPPORT_ADDED -> Icons.Default.ThumbUp to Color(0xFF0E7490)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(tint.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.actionType.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tint,
                        )
                        Text(
                            text = item.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${item.byName} (${item.byRole}) • ${item.createdAt.take(16).replace("T", " ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Citizen-safe duplicate banner showing ONLY the main complaint link and total supporter count. */
@Composable
fun CitizenDuplicateBanner(
    response: ComplaintDuplicatesResponse,
    onOpenMain: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!response.isLinkedToMain && response.supporterCount <= 1) return
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("citizen_duplicate_banner"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (response.isLinkedToMain) Icons.Default.Link else Icons.Default.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (response.isLinkedToMain) {
                            "Linked to ${response.mainComplaintId}"
                        } else {
                            "Community issue report"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                SupporterCount(count = response.affectedCount)
            }
            if (response.isLinkedToMain) {
                Text(
                    text = "Updates and resolution progress follow the main complaint ${response.mainComplaintId}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { onOpenMain(response.mainComplaintId) },
                    modifier = Modifier.testTag("open_main_complaint_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Track ${response.mainComplaintId}")
                }
            }
        }
    }
}

/** Officer-only Duplicates section with group members, affected count, Unlink dialog, and audit trail. */
@Composable
fun OfficerDuplicatesSection(
    response: ComplaintDuplicatesResponse,
    onUnlinkConfirmed: (complaintId: String, reason: String) -> Unit,
    onOpenMain: (String) -> Unit,
    onOpenCompare: ((String) -> Unit)? = null,
    isBusy: Boolean = false,
    isOffline: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var unlinkTargetId by remember { mutableStateOf<String?>(null) }
    var unlinkReason by remember { mutableStateOf("") }
    var unlinkError by remember { mutableStateOf<String?>(null) }

    val group = response.group
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("officer_duplicates_section"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Duplicates",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                SupporterCount(count = response.affectedCount)
            }

            if (response.isLinkedToMain) {
                Surface(
                    color = LikelyAmberBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Linked to main complaint ${response.mainComplaintId}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = LikelyAmber,
                        )
                        Text(
                            text = "Assign field workers on the main complaint so progress updates all linked reports together.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onOpenMain(response.mainComplaintId) }) {
                                Text("Open ${response.mainComplaintId}")
                            }
                            if (!isOffline) {
                                TextButton(
                                    onClick = {
                                        unlinkTargetId = response.complaintId
                                        unlinkReason = ""
                                        unlinkError = null
                                    },
                                    enabled = !isBusy,
                                ) {
                                    Text("Unlink", color = ActionNeededRed)
                                }
                            }
                        }
                    }
                }
            }

            if (group != null && group.members.size > 1) {
                if (group.needsNewMain) {
                    Surface(
                        color = ActionNeededRedBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = group.needsNewMainReason ?: "Main complaint was closed/withdrawn. Please choose a new main complaint.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ActionNeededRed,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                Text(
                    text = "Linked group (${group.linkedCount} linked • ${group.affectedCount} citizens affected)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                group.members.forEach { member ->
                    val isMain = member.id == group.mainComplaintId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isMain) "${member.complaintCode} (Main)" else member.complaintCode,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isMain) FontWeight.Bold else FontWeight.Medium,
                            )
                            Text(
                                text = "${member.category} • ${member.complaintStatus.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!isMain && !isOffline) {
                            TextButton(
                                onClick = {
                                    unlinkTargetId = member.id
                                    unlinkReason = ""
                                    unlinkError = null
                                },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("unlink_btn_${member.id}"),
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, tint = ActionNeededRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Unlink", color = ActionNeededRed)
                            }
                        }
                    }
                }
            }

            if (onOpenCompare != null) {
                val pending = response.candidates.firstOrNull {
                    it.status == "suggested" || it.status == "auto_linked_pending"
                }
                if (pending != null) {
                    OutlinedButton(
                        onClick = { onOpenCompare(pending.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Review suggested match (${pending.confidence.label})")
                    }
                }
            }

            LinkHistoryTimeline(items = response.linkHistory)
        }
    }

    if (unlinkTargetId != null) {
        val target = unlinkTargetId!!
        AlertDialog(
            onDismissRequest = { unlinkTargetId = null },
            title = { Text("Unlink $target") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This report will become a separate complaint again. Please provide a reason (at least ${DuplicateRules.MIN_UNLINK_REASON_LENGTH} characters).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = unlinkReason,
                        onValueChange = {
                            unlinkReason = it
                            unlinkError = null
                        },
                        label = { Text("Reason for unlinking") },
                        isError = unlinkError != null,
                        supportingText = unlinkError?.let { err -> { Text(err) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unlink_reason_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val err = DuplicateRules.validateUnlinkReason(unlinkReason)
                        if (err != null) {
                            unlinkError = err
                        } else {
                            onUnlinkConfirmed(target, unlinkReason.trim())
                            unlinkTargetId = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ActionNeededRed),
                    modifier = Modifier.testTag("confirm_unlink_button"),
                ) {
                    Text("Unlink")
                }
            },
            dismissButton = {
                TextButton(onClick = { unlinkTargetId = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

/**
 * Admin-only configuration editor for duplicate detection thresholds, search radius,
 * time window, and image weight, plus read-only confirmed vs rejected summary.
 */
@Composable
fun DuplicateConfigEditor(
    config: DuplicateConfig,
    validationError: String?,
    isSaving: Boolean,
    onChange: (DuplicateConfig) -> Unit,
    onReset: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Read-only confirmed vs rejected summary
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                SummaryStat("Confirmed Links", config.confirmedCount.toString(), MaterialTheme.colorScheme.primary)
                SummaryStat("Rejected Suggestions", config.rejectedCount.toString(), LikelyAmber)
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SliderSettingRow(
                    title = "Search Radius",
                    valueLabel = "${config.radiusM} m",
                    value = config.radiusM.toFloat(),
                    range = DuplicateRules.MIN_RADIUS_M.toFloat()..DuplicateRules.MAX_RADIUS_M.toFloat(),
                    onValueChange = { onChange(config.copy(radiusM = it.roundToInt())) },
                    tag = "slider_radius",
                )
                SliderSettingRow(
                    title = "Time Window",
                    valueLabel = "${config.timeWindowDays} days",
                    value = config.timeWindowDays.toFloat(),
                    range = DuplicateRules.MIN_TIME_WINDOW_DAYS.toFloat()..DuplicateRules.MAX_TIME_WINDOW_DAYS.toFloat(),
                    onValueChange = { onChange(config.copy(timeWindowDays = it.roundToInt())) },
                    tag = "slider_window",
                )
                SliderSettingRow(
                    title = "Likely Duplicate Threshold",
                    valueLabel = "${config.thresholds.likelyMin} / 100",
                    value = config.thresholds.likelyMin.toFloat(),
                    range = 20f..90f,
                    onValueChange = {
                        onChange(config.copy(thresholds = config.thresholds.copy(likelyMin = it.roundToInt())))
                    },
                    tag = "slider_likely",
                )
                SliderSettingRow(
                    title = "Very Likely Threshold",
                    valueLabel = "${config.thresholds.veryLikelyMin} / 100",
                    value = config.thresholds.veryLikelyMin.toFloat(),
                    range = 30f..99f,
                    onValueChange = {
                        onChange(config.copy(thresholds = config.thresholds.copy(veryLikelyMin = it.roundToInt())))
                    },
                    tag = "slider_very_likely",
                )
                SliderSettingRow(
                    title = "Image Similarity Weight",
                    valueLabel = "${config.imageWeightPercent}%",
                    value = config.imageWeightPercent.toFloat(),
                    range = 0f..60f,
                    onValueChange = { onChange(config.copy(imageWeightPercent = it.roundToInt())) },
                    tag = "slider_image_weight",
                )

                Text(
                    text = "Tip: Image similarity is capped at 60% so GPS, category, and timing always contribute.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (validationError != null) {
                    Surface(
                        color = ActionNeededRedBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = ActionNeededRed,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onReset,
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reset_duplicate_config_button"),
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset")
                    }
                    Button(
                        onClick = onSave,
                        enabled = !isSaving && validationError == null,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("save_duplicate_config_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSaving) "Saving..." else "Save Settings")
                    }
                }
            }
        }

        if (config.updatedByName.isNotBlank()) {
            Text(
                text = "Last updated by ${config.updatedByName}" +
                    if (config.updatedAt.isNotBlank()) " • ${config.updatedAt.take(10)}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SliderSettingRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(
                valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(tag),
        )
    }
}

private fun formatHoursGap(hours: Double): String {
    return if (hours < 24.0) {
        "${hours.roundToInt()}h apart"
    } else {
        String.format(Locale.US, "%.1fd apart", hours / 24.0)
    }
}
