package com.civiceye.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.civiceye.app.data.models.AiVerdict
import com.civiceye.app.data.models.AiVerification
import com.civiceye.app.data.models.AiVerificationStatus
import com.civiceye.app.data.models.ChecklistItem
import com.civiceye.app.data.models.CitizenConfirmAnswer
import com.civiceye.app.data.models.CitizenRepairResponse
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.RepairEvidence
import com.civiceye.app.data.models.VerificationChecklistKey
import com.civiceye.app.data.models.VerificationQualityFlag
import com.civiceye.app.data.models.VerificationQueueItem
import com.civiceye.app.utils.VerificationRules
import kotlin.math.roundToInt

private val VerdictGreen = Color(0xFF1B7F5C)
private val VerdictGreenBg = Color(0xFFE4F4EE)
private val VerdictAmber = Color(0xFFB36A00)
private val VerdictAmberBg = Color(0xFFFFF3DF)
private val VerdictRed = Color(0xFFB3261E)
private val VerdictRedBg = Color(0xFFFCE8E6)

/** Color + icon + label verdict chip (never relies on color alone; never says "100%" or "Fixed"). */
@Composable
fun AiVerdictBadge(
    verdict: AiVerdict,
    demoMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, icon) = when (verdict) {
        AiVerdict.APPEARS_RESOLVED -> Triple(VerdictGreenBg, VerdictGreen, Icons.Rounded.CheckCircle)
        AiVerdict.PROBLEM_STILL_VISIBLE -> Triple(VerdictRedBg, VerdictRed, Icons.Rounded.Warning)
        AiVerdict.INCONCLUSIVE -> Triple(VerdictAmberBg, VerdictAmber, Icons.Rounded.Help)
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = bg,
            contentColor = fg,
            shape = RoundedCornerShape(999.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    text = verdict.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (demoMode) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = "Demo mode",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** Plain-word quality warning chips explaining why AI could not be confident. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QualityFlagChips(
    flags: List<VerificationQualityFlag>,
    modifier: Modifier = Modifier,
) {
    if (flags.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        flags.forEach { flag ->
            Surface(
                color = VerdictAmberBg,
                contentColor = VerdictAmber,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, VerdictAmber.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = flag.plainText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

/**
 * One-finger draggable Before / After photo slider with clear "Before" and "After" labels,
 * optional side-by-side comparison toggle, and tap-to-zoom hooks.
 */
@Composable
fun BeforeAfterSlider(
    beforeUrl: String?,
    afterUrl: String?,
    sliderPosition: Float,
    onSliderChange: (Float) -> Unit,
    onZoomPhoto: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var sideBySide by remember { mutableStateOf(false) }
    val clamped = sliderPosition.coerceIn(0.05f, 0.95f)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (sideBySide) "Side-by-side view" else "Drag handle to compare",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = { sideBySide = !sideBySide },
                modifier = Modifier.testTag("toggle_compare_mode"),
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (sideBySide) "Slider view" else "Side-by-side")
            }
        }

        if (sideBySide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ComparisonPhotoPane(
                    label = "Before",
                    url = beforeUrl,
                    isBefore = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { if (!beforeUrl.isNullOrBlank()) onZoomPhoto("Before photo", beforeUrl) },
                )
                ComparisonPhotoPane(
                    label = "After",
                    url = afterUrl,
                    isBefore = false,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { if (!afterUrl.isNullOrBlank()) onZoomPhoto("After photo", afterUrl) },
                )
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .testTag("before_after_slider")
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val next = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                            onSliderChange(next)
                        }
                    },
            ) {
                val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                val handleX = (widthPx * clamped).roundToInt()

                // Base layer: After photo (full width)
                ComparisonPhotoPane(
                    label = "After",
                    url = afterUrl,
                    isBefore = false,
                    showCornerLabel = false,
                    modifier = Modifier.fillMaxSize(),
                )

                // Clipped overlay: Before photo on left portion of slider
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(right = size.width * clamped) {
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    ComparisonPhotoPane(
                        label = "Before",
                        url = beforeUrl,
                        isBefore = true,
                        showCornerLabel = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Divider line & draggable circular handle
                Box(
                    modifier = Modifier
                        .offset { IntOffset(handleX - 1, 0) }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Color.White),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .offset { IntOffset(handleX - 24, 0) }
                        .align(Alignment.CenterStart)
                        .size(48.dp)
                        .clickable {
                            val next = if (clamped > 0.5f) 0.25f else 0.75f
                            onSliderChange(next)
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Drag to compare before and after photos",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // Persistent "Before" and "After" labels
                CornerPhotoLabel(
                    text = "Before",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clickable { if (!beforeUrl.isNullOrBlank()) onZoomPhoto("Before photo", beforeUrl) },
                )
                CornerPhotoLabel(
                    text = "After",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clickable { if (!afterUrl.isNullOrBlank()) onZoomPhoto("After photo", afterUrl) },
                )
            }
        }
    }
}

@Composable
private fun CornerPhotoLabel(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.Black.copy(alpha = 0.65f),
        contentColor = Color.White,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ComparisonPhotoPane(
    label: String,
    url: String?,
    isBefore: Boolean,
    showCornerLabel: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val isRealImage = !url.isNullOrBlank() && !url.startsWith("mock://")
    Box(modifier = modifier) {
        if (isRealImage) {
            AsyncImage(
                model = url,
                contentDescription = "$label repair photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val colors = if (isBefore) {
                listOf(Color(0xFF4F5D66), Color(0xFF7B4E3C))
            } else {
                listOf(Color(0xFF0B6E5F), Color(0xFF4C8E82))
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(colors)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (url.isNullOrBlank()) "No $label photo" else "$label photo preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                }
            }
        }
        if (showCornerLabel) {
            CornerPhotoLabel(
                text = label,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
        }
    }
}

/**
 * Officer-facing AI before/after opinion card.
 * Always displays the safety disclaimer and never claims "100%" or "Fixed".
 */
@Composable
fun AiVerificationCard(
    ai: AiVerification,
    evidence: RepairEvidence,
    minConfidence: Double = VerificationRules.defaultConfig().minAiConfidence,
    onRerun: () -> Unit,
    isRerunning: Boolean = false,
    isOffline: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val effective = VerificationRules.effectiveVerdict(ai, minConfidence)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "AI Comparison Opinion",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = ai.modelVersion,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when (ai.jobStatus) {
                AiVerificationStatus.PENDING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "AI comparison is still running. You can still inspect the photos yourself.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                AiVerificationStatus.FAILED -> {
                    Text(
                        text = "AI comparison could not complete. Please review the before and after photos manually or re-run.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VerdictAmber,
                    )
                }
                AiVerificationStatus.COMPLETED -> {
                    AiVerdictBadge(verdict = effective, demoMode = ai.demoMode)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = VerificationRules.formatConfidenceLabel(ai.confidence),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val matchPct = (ai.sameLocationScore * 100.0).toInt().coerceIn(0, 99)
                        Text(
                            text = "Location match: $matchPct%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (effective != ai.aiVerdict) {
                        Text(
                            text = "Downgraded to Inconclusive because of photo or GPS quality limits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VerdictAmber,
                        )
                    }
                    if (ai.residualDetections.isNotEmpty() && effective == AiVerdict.PROBLEM_STILL_VISIBLE) {
                        Surface(
                            color = VerdictRedBg,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "Possible remaining issue spotted on after photo (${ai.residualDetections.size} region(s)).",
                                style = MaterialTheme.typography.bodySmall,
                                color = VerdictRed,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }

            QualityFlagChips(flags = ai.parsedFlags)

            evidence.distanceFromSiteM?.let { dist ->
                Text(
                    text = "Worker completion GPS distance from complaint site: ${dist.roundToInt()} m",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Mandatory safety disclaimer
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "AI is an assistant. You make the final decision.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            OutlinedButton(
                onClick = onRerun,
                enabled = !isRerunning && !isOffline,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rerun_ai_button"),
            ) {
                if (isRerunning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isRerunning) "Re-running AI check..." else "Re-run AI check")
            }
        }
    }
}

/** 5-item officer verification checklist (`problem_fixed`..`photos_clear`). */
@Composable
fun VerificationChecklist(
    items: List<ChecklistItem>,
    onToggle: (String) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val labelByKey = remember { VerificationChecklistKey.entries.associateBy { it.apiKey } }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val doneCount = items.count { it.checked }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Verification Checklist",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "$doneCount / ${items.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(4.dp))
            items.forEach { item ->
                val meta = labelByKey[item.key]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = enabled) { onToggle(item.key) }
                        .padding(vertical = 4.dp)
                        .testTag("checklist_${item.key}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = item.checked,
                        onCheckedChange = if (enabled) { { onToggle(item.key) } } else null,
                    )
                    Text(
                        text = meta?.label ?: item.key,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Queue list card for Officer Screen 1 (`GET /api/officer/verifications`). */
@Composable
fun VerificationQueueCard(
    item: VerificationQueueItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("verification_card_${item.complaintCode}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (item.reopenedByCitizen) 1.5.dp else 1.dp,
            color = if (item.reopenedByCitizen) VerdictRed.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
        ),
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
                Text(
                    text = "${item.complaintCode} · ${item.category}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.reopenedByCitizen) {
                    Surface(color = VerdictRedBg, contentColor = VerdictRed, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            text = "Reopened",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                } else if (item.isOverdue) {
                    Surface(color = VerdictAmberBg, contentColor = VerdictAmber, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            text = "Overdue",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Text(
                text = "${item.area} · Worker: ${item.workerName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (item.isOverdue) VerdictAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Waiting for ${item.waitingHours} hours",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isOverdue) VerdictAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AiVerdictBadge(verdict = item.verdictEnum, demoMode = item.demoMode)
            QualityFlagChips(flags = item.parsedFlags)
        }
    }
}

/**
 * Confirmation modal before verifying and closing a complaint (Screen 3).
 * Forces explicit checkbox confirmation when AI flagged `problem_still_visible` or `gps_far`.
 */
@Composable
fun VerifyConfirmDialog(
    checklist: List<ChecklistItem>,
    showWarning: Boolean,
    warningText: String,
    onDismiss: () -> Unit,
    onConfirm: (officerCheckedPhotos: Boolean, remarks: String) -> Unit,
) {
    var checkedPhotos by remember { mutableStateOf(false) }
    var remarks by remember { mutableStateOf("") }
    val checkedCount = checklist.count { it.checked }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verify and close repair?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Checklist completed: $checkedCount of ${checklist.size} items.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (showWarning) {
                    Surface(
                        color = VerdictRedBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = warningText,
                                style = MaterialTheme.typography.bodySmall,
                                color = VerdictRed,
                                fontWeight = FontWeight.Medium,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { checkedPhotos = !checkedPhotos }
                                    .testTag("override_confirm_checkbox"),
                            ) {
                                Checkbox(checked = checkedPhotos, onCheckedChange = { checkedPhotos = it })
                                Text(
                                    text = "I have checked the photos myself",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Officer remarks (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(checkedPhotos, remarks) },
                enabled = !showWarning || checkedPhotos,
                modifier = Modifier.testTag("confirm_verify_close_button"),
            ) {
                Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Verify & Close")
            }
        },
    )
}

/** Citizen "Is the problem fixed?" form (reused in Screen 6). */
@Composable
fun ConfirmRepairForm(
    answer: CitizenConfirmAnswer?,
    note: String,
    photoPaths: List<String>,
    remainingDays: Int,
    onSelectAnswer: (CitizenConfirmAnswer) -> Unit,
    onNoteChange: (String) -> Unit,
    onAddPhotos: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onSubmit: () -> Unit,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Is the problem fixed?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (remainingDays > 0) {
            Text(
                text = "You have $remainingDays day(s) left to confirm or dispute this repair.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(
                selected = answer == CitizenConfirmAnswer.CONFIRMED,
                onClick = { onSelectAnswer(CitizenConfirmAnswer.CONFIRMED) },
                label = { Text("Yes, fixed") },
                leadingIcon = { Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("confirm_yes_chip"),
            )
            FilterChip(
                selected = answer == CitizenConfirmAnswer.NOT_FIXED,
                onClick = { onSelectAnswer(CitizenConfirmAnswer.NOT_FIXED) },
                label = { Text("No, still a problem") },
                leadingIcon = { Icon(Icons.Rounded.Warning, null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("confirm_no_chip"),
            )
        }

        OutlinedTextField(
            value = note,
            onValueChange = onNoteChange,
            label = {
                Text(
                    if (answer == CitizenConfirmAnswer.NOT_FIXED) {
                        "Tell us what is still broken (required)"
                    } else {
                        "Optional feedback"
                    },
                )
            },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_note_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Photos (${photoPaths.size}/${VerificationRules.MAX_CONFIRM_PHOTOS})",
                style = MaterialTheme.typography.labelMedium,
            )
            OutlinedButton(
                onClick = onAddPhotos,
                enabled = photoPaths.size < VerificationRules.MAX_CONFIRM_PHOTOS,
                modifier = Modifier.testTag("confirm_add_photo_button"),
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add photo")
            }
        }
        if (photoPaths.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photoPaths.forEach { path ->
                    Box(modifier = Modifier.size(64.dp)) {
                        AsyncImage(
                            model = path,
                            contentDescription = "Dispute attachment photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        IconButton(
                            onClick = { onRemovePhoto(path) },
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove photo",
                                tint = Color.White,
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                    .padding(2.dp)
                                    .size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        errorMessage?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = onSubmit,
            enabled = answer != null && !isSubmitting,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (answer == CitizenConfirmAnswer.NOT_FIXED) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("confirm_submit_button"),
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Text(
                    if (answer == CitizenConfirmAnswer.NOT_FIXED) {
                        "Report still not fixed"
                    } else {
                        "Submit confirmation"
                    },
                )
            }
        }
    }
}

/**
 * Privacy-safe citizen repair summary card embedded in `ComplaintDetailScreen`.
 * Shows NO worker PII and NO AI verdict/factors.
 */
@Composable
fun CitizenRepairSection(
    repair: CitizenRepairResponse,
    onOpenConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (repair.complaintStatus == ComplaintStatus.CLOSED) {
                            Icons.Rounded.Verified
                        } else {
                            Icons.Rounded.Build
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Repair Update",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (repair.confirmation?.pendingSync == true) {
                    Surface(color = VerdictAmberBg, contentColor = VerdictAmber, shape = RoundedCornerShape(999.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.CloudOff, null, modifier = Modifier.size(13.dp))
                            Text("Pending sync", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            when (repair.complaintStatus) {
                ComplaintStatus.REPAIRED -> {
                    Text(
                        text = "Repair completed, waiting for verification.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ComplaintStatus.CLOSED -> {
                    var pos by remember { mutableStateOf(0.5f) }
                    BeforeAfterSlider(
                        beforeUrl = repair.beforePhotos.firstOrNull(),
                        afterUrl = repair.afterPhotos.firstOrNull(),
                        sliderPosition = pos,
                        onSliderChange = { pos = it },
                    )
                    val existing = repair.confirmation
                    if (existing != null) {
                        Text(
                            text = if (existing.answerType == CitizenConfirmAnswer.CONFIRMED) {
                                "You confirmed this problem is fixed."
                            } else {
                                "You reported this problem is still not fixed."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    } else if (repair.canConfirm) {
                        Button(
                            onClick = onOpenConfirm,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_confirm_repair_button"),
                        ) {
                            Text("Is the problem fixed? (${repair.remainingDays}d left)")
                        }
                    }
                }
                ComplaintStatus.REOPENED -> {
                    Text(
                        text = "Your dispute was received and sent for officer re-review.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VerdictRed,
                    )
                }
                else -> {
                    Text(
                        text = "Repair photos will appear here once work is completed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
