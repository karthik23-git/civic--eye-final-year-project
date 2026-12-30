package com.civiceye.app.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.AuditLogItem
import com.civiceye.app.data.models.Permission
import com.civiceye.app.data.models.ReportRequest
import com.civiceye.app.data.models.ReportStatus
import com.civiceye.app.data.models.UserAccount
import com.civiceye.app.utils.AdminRules
import com.github.mikephil.charting.charts.HorizontalBarChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter

/** Clearly labels mock/demo figures so they are never mistaken for live city data. */
@Composable
fun DemoDataBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color(0xFFFFF3DF),
        contentColor = Color(0xFF9A5B00),
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = "Demo data",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Reusable KPI card for Admin Dashboard. */
@Composable
fun AdminSummaryCard(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    containerColor: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    SummaryCard(
        label = label,
        value = value,
        icon = icon,
        tint = tint,
        containerColor = containerColor,
        onClick = onClick,
        modifier = modifier,
    )
}

/** Reusable period selector strip (Today, 7d, 30d, 12m, Custom). */
@Composable
fun PeriodFilterBar(
    selected: AdminAnalyticsPeriod,
    onSelect: (AdminAnalyticsPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(AdminAnalyticsPeriod.entries) { period ->
            FilterChip(
                selected = selected == period,
                onClick = { onSelect(period) },
                label = { Text(period.label) },
                modifier = Modifier.testTag("period_chip_${period.apiValue}"),
            )
        }
    }
}

/** Card item for Admin User Management list. */
@Composable
fun UserListItem(
    user: UserAccount,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("admin_user_row_${user.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = user.fullName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = user.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoleBadge(role = user.userRole)
                    if (!user.departmentName.isNullOrBlank()) {
                        Text(
                            text = user.departmentName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (user.isActive) Color(0xFFE4F4EE) else Color(0xFFFCE8E6),
                contentColor = if (user.isActive) Color(0xFF1B7F5C) else Color(0xFFB3261E),
            ) {
                Text(
                    text = if (user.isActive) "Active" else "Inactive",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** Switch row for Roles & Permissions with locked indicator for mandatory Admin permissions. */
@Composable
fun PermissionSwitchRow(
    permission: Permission,
    checked: Boolean,
    locked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = permission.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (locked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Required for admin role",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    text = if (locked) "${permission.description} (Always kept on for Admin)" else permission.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onToggle,
                enabled = !locked,
                modifier = Modifier.testTag("perm_switch_${permission.key}"),
            )
        }
    }
}

/** MPAndroidChart horizontal bar chart with zero-data fallback and accessible text summary. */
@Composable
fun AnalyticsChart(
    title: String,
    summaryText: String,
    labels: List<String>,
    values: List<Float>,
    barColorHex: String = "#0B6E5F",
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (labels.isEmpty() || values.all { it <= 0f }) {
                Text(
                    text = "No data available for this selection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                val safeLabels = labels.map { if (it.length > 16) it.take(14) + "…" else it }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((safeLabels.size * 34).coerceIn(140, 260).dp),
                    factory = { ctx ->
                        HorizontalBarChart(ctx).apply {
                            description.isEnabled = false
                            axisRight.isEnabled = false
                            axisLeft.axisMinimum = 0f
                            xAxis.position = XAxis.XAxisPosition.BOTTOM
                            xAxis.granularity = 1f
                            xAxis.setDrawGridLines(false)
                            legend.isEnabled = false
                            setTouchEnabled(false)
                        }
                    },
                    update = { chart ->
                        val entries = values.mapIndexed { idx, v -> BarEntry(idx.toFloat(), v) }
                        val dataSet = BarDataSet(entries, title).apply {
                            color = AndroidColor.parseColor(barColorHex)
                            valueTextSize = 11f
                        }
                        chart.xAxis.valueFormatter = IndexAxisValueFormatter(safeLabels)
                        chart.data = BarData(dataSet).apply { barWidth = 0.6f }
                        chart.invalidate()
                    },
                )
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Report status chip: queued=grey, generating=blue, ready=green, failed=red (always icon + text). */
@Composable
fun ReportStatusChip(status: ReportStatus, modifier: Modifier = Modifier) {
    val (bg, fg, icon) = when (status) {
        ReportStatus.QUEUED -> Triple(Color(0xFFECEFF1), Color(0xFF455A64), Icons.Rounded.HourglassEmpty)
        ReportStatus.GENERATING -> Triple(Color(0xFFE3F2FD), Color(0xFF1565C0), Icons.Rounded.Sync)
        ReportStatus.READY -> Triple(Color(0xFFE4F4EE), Color(0xFF1B7F5C), Icons.Rounded.CheckCircle)
        ReportStatus.FAILED -> Triple(Color(0xFFFCE8E6), Color(0xFFB3261E), Icons.Rounded.ErrorOutline)
    }
    Surface(modifier = modifier, color = bg, contentColor = fg, shape = RoundedCornerShape(999.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(status.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Card displaying a requested PDF/Excel report with status, expiry, and action buttons. */
@Composable
fun ReportRequestCard(
    report: ReportRequest,
    isDownloading: Boolean,
    isDownloaded: Boolean,
    isOffline: Boolean,
    onDownload: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("report_card_${report.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.reportType.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${report.reportFormat.label} · Period: ${report.period} · Size: ${AdminRules.formatFileSize(report.fileSize)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ReportStatusChip(status = report.reportStatus)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "Created: ${report.createdAt.take(16).replace("T", " ")} · Expires: ${report.expiresAt.take(10)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (report.demoMode) {
                DemoDataBadge()
            }
            report.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            when (report.reportStatus) {
                ReportStatus.READY -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!isDownloaded) {
                            OutlinedButton(
                                onClick = onDownload,
                                enabled = !isDownloading && !isOffline,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_download_${report.id}"),
                            ) {
                                if (isDownloading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                Text("Download")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onOpen,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_open_${report.id}"),
                            ) {
                                Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open")
                            }
                            OutlinedButton(
                                onClick = onShare,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_share_${report.id}"),
                            ) {
                                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                        TextButton(
                            onClick = onDelete,
                            enabled = !isOffline,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("report_delete_${report.id}"),
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete report", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                ReportStatus.FAILED -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRetry,
                            enabled = !isOffline,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry")
                        }
                        TextButton(onClick = onDelete, enabled = !isOffline, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

/** Immutable audit log row card (tappable for old/new diff details). */
@Composable
fun AuditLogRow(
    item: AuditLogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("audit_row_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.action.replace("_", " ").replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = item.createdAt.take(16).replace("T", " "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${item.actorName} (${item.actorRole}) · ${item.entityType}: ${item.entityId}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
