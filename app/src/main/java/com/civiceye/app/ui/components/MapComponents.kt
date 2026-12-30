package com.civiceye.app.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.civiceye.app.data.models.AreaStat
import com.civiceye.app.data.models.Category
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Generates crisp status-colored osmdroid map pin drawables and cluster badges.
 * Colors follow the Module 4 spec:
 * submitted = blue, in progress = orange, repaired = green, closed = grey.
 */
object StatusMarker {
    fun colorIntForStatus(status: ComplaintStatus): Int = when (status) {
        ComplaintStatus.SUBMITTED -> AndroidColor.parseColor("#1D4ED8") // Blue
        ComplaintStatus.AI_DETECTION_COMPLETED -> AndroidColor.parseColor("#0369A1")
        ComplaintStatus.UNDER_REVIEW -> AndroidColor.parseColor("#6D28D9")
        ComplaintStatus.ASSIGNED,
        ComplaintStatus.WORK_ASSIGNED,
        ComplaintStatus.IN_PROGRESS,
        -> AndroidColor.parseColor("#C2410C") // Orange
        ComplaintStatus.REPAIRED -> AndroidColor.parseColor("#047857") // Green
        ComplaintStatus.CLOSED -> AndroidColor.parseColor("#4B5563") // Grey
        ComplaintStatus.WITHDRAWN -> AndroidColor.parseColor("#B91C1C") // Red
        ComplaintStatus.REOPENED -> AndroidColor.parseColor("#7E22CE") // Purple
        ComplaintStatus.REJECTED -> AndroidColor.parseColor("#7F1D1D") // Dark Red
    }

    fun colorIntForPriority(priority: String?): Int? = when (priority?.lowercase()) {
        "critical" -> AndroidColor.parseColor("#B91C1C") // Red
        "high" -> AndroidColor.parseColor("#EA580C") // Orange
        "medium" -> AndroidColor.parseColor("#D97706") // Amber
        else -> null
    }

    fun createPinDrawable(
        resources: Resources,
        status: ComplaintStatus,
        priority: String? = null,
    ): Drawable {
        val density = resources.displayMetrics.density
        val width = (34f * density).toInt()
        val height = (44f * density).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = width / 2f
        val circleRadius = 13f * density
        val cy = circleRadius + 2f * density

        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorIntForPriority(priority) ?: colorIntForStatus(status)
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
        }

        // Teardrop tail
        val tail = Path().apply {
            moveTo(cx - circleRadius * 0.65f, cy + circleRadius * 0.55f)
            lineTo(cx, height - 2f * density)
            lineTo(cx + circleRadius * 0.65f, cy + circleRadius * 0.55f)
            close()
        }
        canvas.drawPath(tail, pinPaint)
        canvas.drawCircle(cx, cy, circleRadius, pinPaint)
        canvas.drawCircle(cx, cy, circleRadius, strokePaint)

        // Inner white dot for instant scannability
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, 4.5f * density, dotPaint)

        return BitmapDrawable(resources, bitmap)
    }

    fun createClusterIcon(resources: Resources, colorHex: String = "#0B6E5F"): Bitmap {
        val density = resources.displayMetrics.density
        val size = (44f * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = size / 2f

        val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor(colorHex)
            alpha = 65
        }
        val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor(colorHex)
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }

        canvas.drawCircle(cx, cx, size / 2f - 1f, outer)
        canvas.drawCircle(cx, cx, size * 0.36f, inner)
        canvas.drawCircle(cx, cx, size * 0.36f, border)
        return bitmap
    }

    fun createHotspotLabelBitmap(resources: Resources, count: Int): Drawable {
        val density = resources.displayMetrics.density
        val size = (36f * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = size / 2f

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#DC2626")
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 13f * density
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawCircle(cx, cx, size * 0.44f, bg)
        canvas.drawCircle(cx, cx, size * 0.44f, border)
        val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(count.toString(), cx, cx - yOffset, textPaint)
        return BitmapDrawable(resources, bitmap)
    }
}

/** Compact legend explaining marker colors on the Complaint Map screen. */
@Composable
fun MapLegendRow(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(color = Color(0xFF1D4ED8), label = "Submitted")
            LegendDot(color = Color(0xFFC2410C), label = "In Progress")
            LegendDot(color = Color(0xFF047857), label = "Repaired")
            LegendDot(color = Color(0xFF4B5563), label = "Closed")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Modal bottom sheet for filtering map complaints by category, status, area, and date range.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MapFilterSheet(
    currentFilters: MapFilterState,
    categories: List<Category>,
    areas: List<AreaStat>,
    onApply: (MapFilterState) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var categoryId by remember(currentFilters) { mutableStateOf(currentFilters.categoryId) }
    var status by remember(currentFilters) { mutableStateOf(currentFilters.status) }
    var area by remember(currentFilters) { mutableStateOf(currentFilters.area) }
    var dateFrom by remember(currentFilters) { mutableStateOf(currentFilters.dateFrom) }
    var dateTo by remember(currentFilters) { mutableStateOf(currentFilters.dateTo) }

    val statusOptions = listOf(
        ComplaintStatus.SUBMITTED,
        ComplaintStatus.UNDER_REVIEW,
        ComplaintStatus.IN_PROGRESS,
        ComplaintStatus.REPAIRED,
        ComplaintStatus.CLOSED,
    )

    val todayIso = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
    }
    val last7Iso = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -7) }.let {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it.time)
        }
    }
    val last30Iso = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -30) }.let {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it.time)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Filter Map Complaints",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Category
            Text(
                text = "Category",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MapSelectableChip(
                    label = "All",
                    selected = categoryId == null,
                    onClick = { categoryId = null },
                )
                categories.forEach { cat ->
                    MapSelectableChip(
                        label = cat.name,
                        selected = categoryId == cat.id,
                        onClick = { categoryId = if (categoryId == cat.id) null else cat.id },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Status
            Text(
                text = "Status",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MapSelectableChip(
                    label = "All",
                    selected = status == null,
                    onClick = { status = null },
                )
                statusOptions.forEach { st ->
                    MapSelectableChip(
                        label = st.label,
                        selected = status == st.apiValue,
                        onClick = { status = if (status == st.apiValue) null else st.apiValue },
                    )
                }
            }

            // Area
            if (areas.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    text = "Area",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MapSelectableChip(
                        label = "All Areas",
                        selected = area == null,
                        onClick = { area = null },
                    )
                    areas.forEach { stat ->
                        MapSelectableChip(
                            label = "${stat.area} (${stat.total})",
                            selected = area.equals(stat.area, ignoreCase = true),
                            onClick = {
                                area = if (area.equals(stat.area, ignoreCase = true)) null else stat.area
                            },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Date range presets
            Text(
                text = "Date Range",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MapSelectableChip(
                    label = "All time",
                    selected = dateFrom == null && dateTo == null,
                    onClick = {
                        dateFrom = null
                        dateTo = null
                    },
                )
                MapSelectableChip(
                    label = "Last 7 days",
                    selected = dateFrom == last7Iso,
                    onClick = {
                        dateFrom = last7Iso
                        dateTo = todayIso
                    },
                )
                MapSelectableChip(
                    label = "Last 30 days",
                    selected = dateFrom == last30Iso,
                    onClick = {
                        dateFrom = last30Iso
                        dateTo = todayIso
                    },
                )
            }

            // TODO(Module 6 - Priority Engine): Add priority chip filter here.

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryOutlinedButton(
                    text = "Reset",
                    onClick = onReset,
                    modifier = Modifier.weight(0.42f),
                )
                PrimaryButton(
                    text = "Apply Filters",
                    onClick = {
                        onApply(
                            MapFilterState(
                                categoryId = categoryId,
                                status = status,
                                area = area,
                                dateFrom = dateFrom,
                                dateTo = dateTo,
                            ),
                        )
                    },
                    modifier = Modifier.weight(0.58f),
                    testTag = "map_apply_filters_button",
                )
            }
        }
    }
}

@Composable
private fun MapSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CivicTealContainer,
            selectedLabelColor = CivicTealPrimary,
        ),
        modifier = Modifier.heightIn(min = 40.dp),
    )
}

/**
 * Privacy-safe complaint preview bottom sheet opened when tapping a map marker.
 * Displays ONLY non-PII summary fields: code, category, status, area, date, and thumbnail.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComplaintPreviewSheet(
    complaint: MapComplaint,
    onViewDetails: (MapComplaint) -> Unit,
    onDismiss: () -> Unit,
    duplicateGroup: com.civiceye.app.data.models.MapDuplicateGroupInfo? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("map_complaint_preview_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!complaint.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = complaint.thumbnailUrl,
                            contentDescription = "${complaint.category} photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Map,
                            contentDescription = null,
                            tint = CivicTealPrimary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = complaint.complaintCode,
                            style = MaterialTheme.typography.titleMedium,
                            color = CivicTealPrimary,
                        )
                        StatusChip(status = complaint.complaintStatus)
                    }

                    Text(
                        text = complaint.category,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "${complaint.area}, ${complaint.district}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = complaint.createdAt,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (duplicateGroup != null && duplicateGroup.memberIds.size > 1) {
                Surface(
                    color = CivicTealContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "x${duplicateGroup.memberIds.size} linked reports • ${duplicateGroup.affectedCount} citizens affected",
                            style = MaterialTheme.typography.labelMedium,
                            color = CivicTealPrimary,
                        )
                        Text(
                            text = "Main: ${duplicateGroup.mainComplaintId} • Includes: ${duplicateGroup.memberIds.filter { it != duplicateGroup.mainComplaintId }.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            PrimaryButton(
                text = "View details",
                onClick = { onViewDetails(complaint) },
                testTag = "map_preview_view_details_button",
            )
        }
    }
}

/** Reusable Area Overview card for Officers and Admins. */
@Composable
fun AreaListItem(
    stat: AreaStat,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("area_item_${stat.area}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = CivicTealPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stat.area,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AreaCountPill(
                        label = "Total ${stat.total}",
                        containerColor = CivicTealContainer,
                        contentColor = CivicTealPrimary,
                    )
                    AreaCountPill(
                        label = "Pending ${stat.pending}",
                        containerColor = Color(0xFFFFEDD5),
                        contentColor = Color(0xFFC2410C),
                    )
                    AreaCountPill(
                        label = "Resolved ${stat.resolved}",
                        containerColor = Color(0xFFD1FAE5),
                        contentColor = Color(0xFF047857),
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open ${stat.area} on map",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AreaCountPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}
