package com.civiceye.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.civiceye.app.data.models.AiDetection
import com.civiceye.app.data.models.AiDetectionCategory
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.AiResultStatus
import com.civiceye.app.data.models.AiSuggestionDecision
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.PhotoPreviewState
import com.civiceye.app.data.models.PredictionPreview
import com.civiceye.app.ui.theme.CivicAmber
import com.civiceye.app.ui.theme.CivicAmberContainer
import com.civiceye.app.ui.theme.CivicError
import com.civiceye.app.ui.theme.CivicErrorContainer
import com.civiceye.app.ui.theme.CivicSuccess
import com.civiceye.app.ui.theme.CivicSuccessContainer
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.AiUtils
import com.civiceye.app.utils.ConfidenceLevel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Distinct, accessible bounding-box colors per detection category (never red-only).
 */
fun detectionBoxColor(categoryKey: String?): Color = when (AiDetectionCategory.fromApiKey(categoryKey)) {
    AiDetectionCategory.POTHOLE -> Color(0xFF2563EB)            // Blue
    AiDetectionCategory.ROAD_DAMAGE -> Color(0xFFEA580C)        // Deep Orange
    AiDetectionCategory.GARBAGE -> Color(0xFF059669)            // Emerald Green
    AiDetectionCategory.BROKEN_STREETLIGHT -> Color(0xFFD97706) // Amber
    AiDetectionCategory.DRAINAGE_BLOCKAGE -> Color(0xFF7C3AED)  // Purple
    AiDetectionCategory.WATERLOGGING -> Color(0xFF0891B2)       // Cyan Teal
    AiDetectionCategory.UNKNOWN -> Color(0xFF64748B)            // Slate Grey
}

/**
 * Prominent pill badge shown whenever `demoMode == true` so mock/demo AI output
 * is unmistakably labeled and never mistaken for a real production model result.
 */
@Composable
fun DemoModeBadge(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("demo_mode_badge"),
        shape = CircleShape,
        color = CivicAmberContainer,
        border = BorderStroke(1.dp, CivicAmber.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Science,
                contentDescription = "Demo mode indicator",
                tint = CivicAmber,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "Demo mode",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = CivicAmber,
            )
        }
    }
}

/** Badge flagging low-confidence or ambiguous detections for human officer review. */
@Composable
fun NeedsReviewBadge(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("needs_manual_review_badge"),
        shape = CircleShape,
        color = Color(0xFFFFEDD5),
        border = BorderStroke(1.dp, Color(0xFFC2410C).copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Visibility,
                contentDescription = "Needs manual review",
                tint = Color(0xFFC2410C),
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "Needs manual review",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color(0xFFC2410C),
            )
        }
    }
}

/**
 * Displays confidence BOTH as a readable percentage + tier label AND as a color-coded bar:
 * - 70% or more: Green
 * - 50% to 70%: Orange
 * - Below 50%: Red (or Grey when unknown / nothing detected)
 */
@Composable
fun ConfidenceBar(
    confidence: Float,
    isUnknown: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val clamped = confidence.coerceIn(0f, 1f)
    val level = AiUtils.confidenceLevel(clamped)
    val percentText = AiUtils.formatConfidencePercent(clamped)

    val (barColor, trackColor, textColor) = when {
        isUnknown -> Triple(Color(0xFF64748B), Color(0xFFE2E8F0), Color(0xFF475569))
        level == ConfidenceLevel.HIGH -> Triple(CivicSuccess, CivicSuccessContainer, CivicSuccess)
        level == ConfidenceLevel.MEDIUM -> Triple(Color(0xFFEA580C), Color(0xFFFFEDD5), Color(0xFFC2410C))
        else -> Triple(CivicError, CivicErrorContainer, CivicError)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Confidence",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "$percentText • ${if (isUnknown) "Low" else level.label}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
            )
        }
        LinearProgressIndicator(
            progress = { clamped },
            color = barColor,
            trackColor = trackColor,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .testTag("ai_confidence_bar"),
        )
    }
}

/**
 * Reusable image + fractional bounding-box overlay component.
 *
 * Uses [BoxWithConstraints] + [AiUtils.scaleBoundingBox] so boxes and labels scale
 * accurately to any screen width, phone density, or tablet split-screen size.
 * Loads images with Coil [SubcomposeAsyncImage] showing loading & error placeholders.
 */
@Composable
fun BoxOverlay(
    imageModel: Any?,
    detections: List<AiDetection>,
    contentDescription: String,
    showBoxes: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag("ai_box_overlay"),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        SubcomposeAsyncImage(
            model = imageModel,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = CivicTealPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
            error = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = "Image unavailable",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Image preview unavailable",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )

        if (showBoxes && detections.isNotEmpty() && widthPx > 0f && heightPx > 0f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 3.dp.toPx()
                val radius = 6.dp.toPx()
                detections.forEach { det ->
                    val rect = AiUtils.scaleBoundingBox(det.boundingBox, size.width, size.height)
                    val color = detectionBoxColor(det.label)
                    // Translucent fill improves visibility on busy road photos.
                    drawRoundRect(
                        color = color.copy(alpha = 0.14f),
                        topLeft = Offset(rect.left, rect.top),
                        size = Size(rect.width, rect.height),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(rect.left, rect.top),
                        size = Size(rect.width, rect.height),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = strokeWidth),
                    )
                }
            }

            // Crisp readable pill labels anchored above (or inside top edge of) each box.
            detections.forEach { det ->
                val rect = AiUtils.scaleBoundingBox(det.boundingBox, widthPx, heightPx)
                val labelText = "${AiUtils.categoryLabel(det.label)} ${AiUtils.formatConfidencePercent(det.confidence)}"
                val pillColor = detectionBoxColor(det.label)
                val topOffsetPx = (rect.top - with(density) { 22.dp.toPx() })
                    .coerceAtLeast(with(density) { 4.dp.toPx() })
                    .roundToInt()
                val leftOffsetPx = rect.left
                    .coerceIn(with(density) { 4.dp.toPx() }, (widthPx - with(density) { 120.dp.toPx() }).coerceAtLeast(4f))
                    .roundToInt()

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = pillColor,
                    modifier = Modifier.offset { IntOffset(leftOffsetPx, topOffsetPx) },
                ) {
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/** Smooth animated shimmer placeholder used while AI inference is running/pending. */
@Composable
fun AiShimmerPlaceholder(
    message: String,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "ai_shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_shift",
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFE2ECEA),
            Color(0xFFF3F8F7),
            Color(0xFFE2ECEA),
        ),
        start = Offset(shift - 300f, 0f),
        end = Offset(shift, 0f),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_pending_shimmer"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                color = CivicTealPrimary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = CivicTealPrimary,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(brush),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(brush),
        )
    }
}

/**
 * "AI Detection Preview" card shown in Step 2 of the Report New Issue wizard.
 *
 * - Never changes the citizen's selected category automatically.
 * - Shows a clear "Demo mode" badge whenever `demoMode == true`.
 * - Non-blocking: on offline, timeout (> 15 s), or error, offers Retry and lets the user continue.
 */
@Composable
fun AiPreviewCard(
    photo: LocalPhotoItem,
    photoIndex: Int,
    state: PhotoPreviewState,
    isBestSuggestion: Boolean,
    citizenCategoryId: String?,
    decision: AiSuggestionDecision,
    onRetry: () -> Unit,
    onUseSuggestion: (String) -> Unit,
    onKeepChoice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_preview_card_${photo.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Card header row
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
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CivicTealPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isBestSuggestion) "AI Detection Preview • Best" else "AI Detection Preview • Photo ${photoIndex + 1}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (state is PhotoPreviewState.Success && state.preview.demoMode) {
                    DemoModeBadge()
                }
            }

            when (state) {
                is PhotoPreviewState.Loading -> {
                    AiShimmerPlaceholder(message = "Checking photo with AI (optional)...")
                }

                is PhotoPreviewState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (state.isOffline) Icons.Rounded.WifiOff else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ai_preview_retry_${photo.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry AI Check")
                    }
                }

                is PhotoPreviewState.Success -> {
                    val preview = state.preview
                    val category = preview.detectionCategory
                    val nothingDetected = AiUtils.isNothingDetected(
                        preview.detectedCategory,
                        preview.detections.size,
                    )
                    val decodedBase64 = remember(preview.annotatedImageBase64) {
                        AiUtils.decodeBase64Image(preview.annotatedImageBase64)
                    }
                    // Prefer backend annotated image (URL or base64); otherwise draw boxes over the local photo.
                    val hasServerAnnotated = !preview.annotatedImageUrl.isNullOrBlank() || decodedBase64 != null
                    val imageModel: Any = preview.annotatedImageUrl?.takeIf { it.isNotBlank() }
                        ?: decodedBase64
                        ?: photo.uriString

                    BoxOverlay(
                        imageModel = imageModel,
                        detections = preview.detections,
                        showBoxes = !hasServerAnnotated,
                        contentDescription = "AI detection preview for photo ${photoIndex + 1}",
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = detectionBoxColor(category.apiKey).copy(alpha = 0.14f),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (nothingDetected) Icons.Rounded.HelpOutline else categoryIconFor(category.iconKey),
                                    contentDescription = category.label,
                                    tint = detectionBoxColor(category.apiKey),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (nothingDetected) {
                                Text(
                                    text = "No clear road issue found — you can still submit normally.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    ConfidenceBar(
                        confidence = preview.confidence,
                        isUnknown = nothingDetected,
                    )

                    if (preview.needsManualReview) {
                        NeedsReviewBadge()
                    }

                    // Show suggestion buttons on the highest-confidence usable result only.
                    val suggestedCategoryId = AiUtils.categoryIdForDetection(preview.detectedCategory)
                    if (isBestSuggestion && suggestedCategoryId != null) {
                        val differs = AiUtils.doesAiDifferFromCitizen(preview.detectedCategory, citizenCategoryId)
                        when (decision) {
                            AiSuggestionDecision.ACCEPTED -> {
                                StatusBanner(
                                    message = "Using AI suggestion: ${category.label}.",
                                    type = BannerType.SUCCESS,
                                )
                            }
                            AiSuggestionDecision.KEPT_OWN -> {
                                StatusBanner(
                                    message = "Keeping your chosen category. An officer can review the AI suggestion later.",
                                    type = BannerType.INFO,
                                )
                            }
                            AiSuggestionDecision.NONE -> {
                                if (differs) {
                                    Text(
                                        text = "AI suggests ${category.label}, which differs from your Step 1 choice. Your choice stays unchanged unless you tap below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = { onUseSuggestion(suggestedCategoryId) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("ai_use_suggestion_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Use AI suggestion",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onKeepChoice,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("ai_keep_choice_button"),
                                    ) {
                                        Text(
                                            text = "Keep my choice",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * "AI Detection Result" section rendered on Complaint Details (Module 2 + Module 3).
 *
 * Supports:
 * - Pending state (shimmer + "AI is checking your photo") with 10s polling notice
 * - Failed state ("AI check failed, an officer will review it") + Retry button
 * - Nothing detected ("No problem detected, an officer will review it")
 * - Completed state with Original / Annotated toggle + swipeable pager,
 *   category, confidence bar, model version, Demo mode / Needs manual review badges,
 *   and mismatch notice when AI disagrees with citizen's chosen category.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AiResultSection(
    aiResult: AiResult?,
    isLoading: Boolean,
    errorMessage: String?,
    pollingStopped: Boolean,
    citizenCategoryId: String,
    citizenCategoryName: String,
    fallbackImageUrl: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_result_section"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Section header + Demo Mode badge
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
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CivicTealPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "AI Detection Result",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (aiResult?.demoMode == true) {
                    DemoModeBadge()
                }
            }

            when {
                isLoading && aiResult == null -> {
                    AiShimmerPlaceholder(message = "Loading AI detection result...")
                }

                aiResult == null && !errorMessage.isNullOrBlank() -> {
                    StatusBanner(message = errorMessage, type = BannerType.INFO)
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ai_result_retry_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry AI Status")
                    }
                }

                aiResult == null -> {
                    Text(
                        text = "AI detection details will appear once analysis starts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                aiResult.aiStatus == AiResultStatus.PENDING -> {
                    AiShimmerPlaceholder(
                        message = if (pollingStopped) {
                            "AI check is taking longer than expected. Refresh to check again."
                        } else {
                            "AI is checking your photo..."
                        },
                    )
                    if (pollingStopped) {
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ai_result_retry_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check Again")
                        }
                    } else {
                        Text(
                            text = "Auto-checking every 10 seconds (up to 2 minutes).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                aiResult.aiStatus == AiResultStatus.FAILED -> {
                    StatusBanner(
                        message = "AI check failed, an officer will review it.",
                        type = BannerType.ERROR,
                    )
                    Text(
                        text = "Model: ${aiResult.modelVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ai_result_retry_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }
                }

                else -> {
                    val nothingDetected = AiUtils.isNothingDetected(
                        aiResult.detectedCategory,
                        aiResult.detections.size,
                    )
                    val category = aiResult.detectionCategory

                    // Badges row
                    if (aiResult.needsManualReview) {
                        NeedsReviewBadge()
                    }

                    // Original vs Annotated toggle + swipeable pager
                    val hasImage = !fallbackImageUrl.isNullOrBlank() || !aiResult.annotatedImageUrl.isNullOrBlank()
                    if (hasImage) {
                        val pagerState = rememberPagerState(pageCount = { 2 })
                        val scope = rememberCoroutineScope()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CivicTealContainer.copy(alpha = 0.45f))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("Original", "Annotated").forEachIndexed { idx, label ->
                                val active = pagerState.currentPage == idx
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) CivicTealPrimary else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                        }
                                        .testTag("ai_image_tab_${label.lowercase()}"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) Color.White else CivicTealPrimary,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxWidth(),
                        ) { page ->
                            if (page == 0) {
                                BoxOverlay(
                                    imageModel = fallbackImageUrl ?: aiResult.annotatedImageUrl,
                                    detections = emptyList(),
                                    showBoxes = false,
                                    contentDescription = "Original complaint photo",
                                )
                            } else {
                                val serverAnnotated = aiResult.annotatedImageUrl?.takeIf { it.isNotBlank() }
                                BoxOverlay(
                                    imageModel = serverAnnotated ?: fallbackImageUrl,
                                    detections = aiResult.detections,
                                    showBoxes = serverAnnotated == null,
                                    contentDescription = "AI annotated complaint photo",
                                )
                            }
                        }
                    }

                    if (nothingDetected) {
                        StatusBanner(
                            message = "No problem detected, an officer will review it.",
                            type = BannerType.INFO,
                        )
                    }

                    // Detected category + icon
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = detectionBoxColor(category.apiKey).copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (nothingDetected) Icons.Rounded.HelpOutline else categoryIconFor(category.iconKey),
                                    contentDescription = category.label,
                                    tint = detectionBoxColor(category.apiKey),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Detected category",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    ConfidenceBar(
                        confidence = aiResult.confidence,
                        isUnknown = nothingDetected,
                    )

                    // Show both categories if AI disagrees with citizen's chosen category.
                    val differs = AiUtils.doesAiDifferFromCitizen(aiResult.detectedCategory, citizenCategoryId)
                    if (differs) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CivicAmberContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_mismatch_notice"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = CivicAmber,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Category difference detected",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = CivicAmber,
                                    )
                                    Text(
                                        text = "Citizen selected: $citizenCategoryName • AI detected: ${category.label}. An officer will review it.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF78350F),
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Model: ${aiResult.modelVersion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (aiResult.createdAt.isNotBlank()) {
                            Text(
                                text = aiResult.createdAt,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
