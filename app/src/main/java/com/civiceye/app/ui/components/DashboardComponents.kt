package com.civiceye.app.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.civiceye.app.data.models.DashboardComplaint
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.TrendPoint
import com.civiceye.app.data.models.Worker
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.DashboardRules
import com.civiceye.app.utils.GeoUtils
import com.github.mikephil.charting.charts.HorizontalBarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import java.util.Calendar
import java.util.Locale

// ---- Priority Colors (always paired with icon + text) ----

fun priorityColors(priority: ManualPriority): Triple<Color, Color, ImageVector> = when (priority) {
    ManualPriority.LOW -> Triple(Color(0xFFE2E8F0), Color(0xFF475569), Icons.Rounded.RemoveCircleOutline) // Grey blue
    ManualPriority.MEDIUM -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), Icons.Rounded.Schedule) // Amber
    ManualPriority.HIGH -> Triple(Color(0xFFFFEDD5), Color(0xFFC2410C), Icons.Rounded.PriorityHigh) // Orange
    ManualPriority.CRITICAL -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), Icons.Rounded.ErrorOutline) // Red
}

/** Accessible priority badge: icon + text + color (never color alone). */
@Composable
fun PriorityChip(
    priority: ManualPriority,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, icon) = priorityColors(priority)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(
                text = priority.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Red overdue badge with clock icon. */
@Composable
fun OverdueLabel(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFFEE2E2),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = Color(0xFFB91C1C),
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Overdue",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB91C1C),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Reusable KPI card for Officer Dashboard (total, waiting, in progress, verification, overdue, critical). */
@Composable
fun SummaryCard(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    containerColor: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .heightIn(min = 96.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * MPAndroidChart line chart comparing Received vs. Resolved complaints.
 * Always includes a readable text summary and handles zero-data gracefully.
 */
@Composable
fun TrendChart(
    points: List<TrendPoint>,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Received vs Resolved Trend",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            val totalReceived = points.sumOf { it.received }
            val totalResolved = points.sumOf { it.resolved }
            if (points.isEmpty() || (totalReceived == 0 && totalResolved == 0)) {
                Text(
                    text = "No trend data for this period yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    factory = { ctx ->
                        LineChart(ctx).apply {
                            description.isEnabled = false
                            axisRight.isEnabled = false
                            xAxis.position = XAxis.XAxisPosition.BOTTOM
                            xAxis.granularity = 1f
                            xAxis.setDrawGridLines(false)
                            axisLeft.axisMinimum = 0f
                            legend.isEnabled = true
                            setTouchEnabled(true)
                            setPinchZoom(false)
                        }
                    },
                    update = { chart ->
                        val labels = points.map { it.date }
                        val receivedEntries = points.mapIndexed { i, p -> Entry(i.toFloat(), p.received.toFloat()) }
                        val resolvedEntries = points.mapIndexed { i, p -> Entry(i.toFloat(), p.resolved.toFloat()) }

                        val receivedSet = LineDataSet(receivedEntries, "Received").apply {
                            color = AndroidColor.parseColor("#D97706")
                            setCircleColor(AndroidColor.parseColor("#D97706"))
                            lineWidth = 2.6f
                            circleRadius = 4f
                            setDrawValues(false)
                            mode = LineDataSet.Mode.CUBIC_BEZIER
                        }
                        val resolvedSet = LineDataSet(resolvedEntries, "Resolved").apply {
                            color = AndroidColor.parseColor("#0B6E5F")
                            setCircleColor(AndroidColor.parseColor("#0B6E5F"))
                            lineWidth = 2.6f
                            circleRadius = 4f
                            setDrawValues(false)
                            mode = LineDataSet.Mode.CUBIC_BEZIER
                        }
                        chart.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
                        chart.data = LineData(receivedSet, resolvedSet)
                        chart.invalidate()
                    },
                )
                Text(
                    text = "Summary: $totalReceived received and $totalResolved resolved across ${points.size} intervals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * MPAndroidChart horizontal bar chart reused for Category breakdown and Top 5 Areas.
 * Truncates long area labels cleanly on the axis and prints full names in the text summary.
 */
@Composable
fun SimpleBarChart(
    title: String,
    items: List<Pair<String, Int>>,
    barColorHex: String = "#0B6E5F",
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val total = items.sumOf { it.second }
            if (items.isEmpty() || total == 0) {
                Text(
                    text = "No data available for this period.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                val ordered = items.reversed()
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((ordered.size * 38 + 56).coerceIn(140, 260).dp),
                    factory = { ctx ->
                        HorizontalBarChart(ctx).apply {
                            description.isEnabled = false
                            axisRight.isEnabled = false
                            axisLeft.axisMinimum = 0f
                            xAxis.position = XAxis.XAxisPosition.BOTTOM
                            xAxis.granularity = 1f
                            xAxis.setDrawGridLines(false)
                            legend.isEnabled = false
                            setFitBars(true)
                        }
                    },
                    update = { chart ->
                        val shortLabels = ordered.map { (name, _) ->
                            if (name.length > 16) name.take(14) + "…" else name
                        }
                        val entries = ordered.mapIndexed { idx, (_, count) ->
                            BarEntry(idx.toFloat(), count.toFloat())
                        }
                        val dataSet = BarDataSet(entries, title).apply {
                            color = AndroidColor.parseColor(barColorHex)
                            valueTextSize = 11f
                        }
                        chart.xAxis.valueFormatter = IndexAxisValueFormatter(shortLabels)
                        chart.xAxis.labelCount = shortLabels.size
                        chart.data = BarData(dataSet).apply { barWidth = 0.6f }
                        chart.invalidate()
                    },
                )
                // Accessible full-name text summary
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items.forEach { (name, count) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Selectable worker row showing raw counts (NO "good"/"bad" ranking labels),
 * optional distance from complaint, non-blocking workload warning, and same-dept Call button.
 */
@Composable
fun WorkerPickerItem(
    worker: Worker,
    selected: Boolean,
    complaintLat: Double? = null,
    complaintLng: Double? = null,
    showCallButton: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val warning = DashboardRules.workloadWarning(worker)
    val distanceText = if (complaintLat != null && complaintLng != null && worker.lastLat != null && worker.lastLng != null) {
        val m = GeoUtils.distanceMeters(complaintLat, complaintLng, worker.lastLat, worker.lastLng)
        GeoUtils.formatDistance(m) + " away"
    } else {
        null
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) CivicTealContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) CivicTealPrimary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) CivicTealPrimary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = worker.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = buildString {
                            append(if (worker.isAvailable) "Available" else "Unavailable")
                            if (distanceText != null) append(" • $distanceText")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (worker.isAvailable) Color(0xFF047857) else Color(0xFFB45309),
                    )
                }
                if (showCallButton && !worker.phone.isNullOrBlank()) {
                    IconButton(
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${worker.phone}"))
                            context.startActivity(dial)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Call ${worker.name}",
                            tint = CivicTealPrimary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CountMiniPill("Active: ${worker.activeTaskCount}", Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                CountMiniPill("Done: ${worker.completedCount}", Color(0xFFECFDF5), Color(0xFF047857))
                if (worker.overdueCount > 0) {
                    CountMiniPill("Overdue: ${worker.overdueCount}", Color(0xFFFEE2E2), Color(0xFFB91C1C))
                }
            }

            if (warning != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB45309),
                    )
                }
            }
        }
    }
}

@Composable
private fun CountMiniPill(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Date + Time picker control with optional priority-based default shortcut. */
@Composable
fun DeadlinePicker(
    deadlineMillis: Long,
    onDeadlineSelected: (Long) -> Unit,
    label: String = "Deadline (must be in the future)",
    suggestedPriority: ManualPriority? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val formatted = DashboardRules.formatIso(deadlineMillis)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        OutlinedButton(
            onClick = {
                val cal = Calendar.getInstance().apply { timeInMillis = deadlineMillis }
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                val picked = Calendar.getInstance().apply {
                                    set(year, month, day, hour, minute, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                onDeadlineSelected(picked.timeInMillis)
                            },
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            true,
                        ).show()
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH),
                ).show()
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(formatted, fontWeight = FontWeight.SemiBold)
        }
        if (suggestedPriority != null) {
            TextButton(
                onClick = { onDeadlineSelected(DashboardRules.defaultDeadlineMillis(suggestedPriority)) },
            ) {
                Text(
                    "Use ${suggestedPriority.label} default (+${suggestedPriority.defaultDeadlineHours / 24} day(s))",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** "Needs attention" card listing overdue tasks and critical complaints. */
@Composable
fun AttentionList(
    items: List<DashboardComplaint>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Needs Attention (${items.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (items.isEmpty()) {
                Text(
                    text = "No overdue or critical complaints right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                items.take(6).forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onItemClick(item.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = item.complaintCode,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (item.isOverdue) OverdueLabel()
                                    item.manualPriority?.let { PriorityChip(it) }
                                }
                                Text(
                                    text = "${item.finalCategory} • ${item.area}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!item.workerName.isNullOrBlank()) {
                                    Text(
                                        text = "Worker: ${item.workerName} • Due: ${item.deadline ?: "—"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Icon(Icons.Rounded.ArrowForward, contentDescription = "Open complaint", tint = CivicTealPrimary)
                        }
                    }
                }
            }
        }
    }
}

/** Raw metric row for Department Performance & Worker stats (no subjective labels). */
@Composable
fun PerformanceRow(
    title: String,
    subtitle: String,
    resolved: Int,
    pending: Int,
    overdue: Int,
    avgHours: Double? = null,
    resolutionRate: Double? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (resolutionRate != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = CivicTealContainer) {
                        Text(
                            text = String.format(Locale.US, "%.0f%% rate", resolutionRate),
                            style = MaterialTheme.typography.labelSmall,
                            color = CivicTealPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricCell("Resolved", resolved.toString())
                MetricCell("Pending", pending.toString())
                MetricCell("Overdue", overdue.toString(), highlightRed = overdue > 0)
                if (avgHours != null) {
                    MetricCell("Avg Time", String.format(Locale.US, "%.1fh", avgHours))
                }
            }
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, highlightRed: Boolean = false) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (highlightRed) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurface,
        )
    }
}
