package com.civiceye.app.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ComplaintHistoryItem
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.Department
import com.civiceye.app.data.models.OfficerComplaint
import com.civiceye.app.data.models.RejectionReason
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.OfficerRules

/**
 * Exact Module 5 status color palette:
 * submitted = blue, under_review = purple, assigned = teal, in_progress = orange,
 * repaired = green, closed = grey, rejected = dark red, withdrawn = grey red.
 */
fun officerStatusColors(status: ComplaintStatus): Pair<Color, Color> = when (status) {
    ComplaintStatus.SUBMITTED, ComplaintStatus.AI_DETECTION_COMPLETED ->
        Color(0xFFDBEAFE) to Color(0xFF1D4ED8) // blue
    ComplaintStatus.UNDER_REVIEW, ComplaintStatus.REOPENED ->
        Color(0xFFF3E8FF) to Color(0xFF7E22CE) // purple
    ComplaintStatus.ASSIGNED, ComplaintStatus.WORK_ASSIGNED ->
        CivicTealContainer to CivicTealPrimary // teal
    ComplaintStatus.IN_PROGRESS ->
        Color(0xFFFFEDD5) to Color(0xFFC2410C) // orange
    ComplaintStatus.REPAIRED ->
        Color(0xFFD1FAE5) to Color(0xFF047857) // green
    ComplaintStatus.CLOSED ->
        Color(0xFFE5E7EB) to Color(0xFF374151) // grey
    ComplaintStatus.REJECTED ->
        Color(0xFFFEE2E2) to Color(0xFF7F1D1D) // dark red
    ComplaintStatus.WITHDRAWN ->
        Color(0xFFF3E8E8) to Color(0xFF8C3B3B) // grey red
}

private val AmberBg = Color(0xFFFEF3C7)
private val AmberFg = Color(0xFF92400E)

@Composable
fun OfficerStatusChip(
    status: ComplaintStatus,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = officerStatusColors(status)
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun AmberFlagChip(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = AmberBg,
        border = BorderStroke(1.dp, AmberFg.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = AmberFg,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = AmberFg,
            )
        }
    }
}

/**
 * Reusable queue list card for Screen 1 (Complaint Queue).
 * Displays complaint code, category, area, time, status chip, and amber AI flags.
 * Never shows citizen phone or email.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComplaintQueueCard(
    complaint: OfficerComplaint,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mismatch = OfficerRules.isCategoryMismatch(complaint.citizenCategory, complaint.aiCategory)

    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("officer_queue_card_${complaint.complaintCode}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = complaint.complaintCode,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                OfficerStatusChip(status = complaint.complaintStatus)
            }

            Text(
                text = complaint.finalCategory,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = complaint.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (complaint.needsManualReview || mismatch) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (complaint.needsManualReview) {
                        AmberFlagChip(label = "Needs manual review")
                    }
                    if (mismatch) {
                        AmberFlagChip(label = "Category mismatch")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = complaint.area,
                        style = MaterialTheme.typography.labelMedium,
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
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = complaint.createdAt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Side-by-side comparison of "Citizen's category" vs "AI category" (with confidence bar),
 * plus a dropdown for selecting the officer's **Final category** (never overwrites citizen input).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryCompareRow(
    citizenCategory: String,
    aiCategory: String?,
    aiConfidence: Float?,
    needsManualReview: Boolean,
    categories: List<AdminCategory>,
    selectedFinalCategoryId: String,
    enabled: Boolean,
    onFinalCategorySelected: (AdminCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedCategory = categories.firstOrNull { it.id == selectedFinalCategoryId }
    val mismatch = OfficerRules.isCategoryMismatch(citizenCategory, aiCategory)
    val confPct = ((aiConfidence ?: 0f) * 100).toInt().coerceIn(0, 100)
    val confColor = when {
        aiCategory.isNullOrBlank() || aiCategory.equals("unknown", true) -> Color(0xFF6B7280)
        confPct >= 70 -> Color(0xFF047857)
        confPct >= 50 -> Color(0xFFC2410C)
        else -> Color(0xFF991B1B)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Citizen's original category (read-only!)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Citizen's category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = citizenCategory,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // AI prediction (advisory only — human decides!)
            Surface(
                color = if (mismatch || needsManualReview) AmberBg.copy(alpha = 0.55f) else CivicTealContainer.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = confColor)
                        Text("AI category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = aiCategory?.replace('_', ' ')?.replaceFirstChar { it.uppercaseChar() } ?: "Not available",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (aiConfidence != null) {
                        LinearProgressIndicator(
                            progress = { aiConfidence.coerceIn(0f, 1f) },
                            color = confColor,
                            trackColor = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                        Text(
                            text = "$confPct% confidence",
                            style = MaterialTheme.typography.labelSmall,
                            color = confColor,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        if (mismatch || needsManualReview) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (needsManualReview) AmberFlagChip("Needs manual review")
                if (mismatch) AmberFlagChip("Category mismatch")
            }
        }

        // Final category dropdown (updating this auto-updates department!)
        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = { if (enabled) expanded = !expanded },
        ) {
            OutlinedTextField(
                value = selectedCategory?.name ?: "Choose final category",
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                label = { Text("Final category (human decision)") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = enabled)
                    .testTag("final_category_dropdown"),
            )
            ExposedDropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false },
            ) {
                categories.filter { it.isActive || it.id == selectedFinalCategoryId }.forEach { cat ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(cat.name, fontWeight = FontWeight.Medium)
                                if (cat.departmentName.isNotBlank()) {
                                    Text(
                                        text = "Default dept: ${cat.departmentName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onFinalCategorySelected(cat)
                        },
                    )
                }
            }
        }
    }
}

/** Reusable dropdown selector for choosing a department (auto-filled on review, excluded current on reroute). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentPicker(
    departments: List<Department>,
    selectedDepartmentId: String,
    label: String = "Department",
    enabled: Boolean = true,
    onDepartmentSelected: (Department) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = departments.firstOrNull { it.id == selectedDepartmentId }

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = !expanded },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selected?.name ?: "Select department",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .testTag("department_picker"),
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
        ) {
            departments.forEach { dept ->
                DropdownMenuItem(
                    text = { Text(dept.name) },
                    onClick = {
                        expanded = false
                        onDepartmentSelected(dept)
                    },
                )
            }
        }
    }
}

/** Reusable radio picker listing all 6 exact [RejectionReason] keys. */
@Composable
fun RejectReasonPicker(
    selectedReason: RejectionReason?,
    onSelect: (RejectionReason) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RejectionReason.entries.forEach { reason ->
            val isSelected = selectedReason == reason
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) Color(0xFFFEE2E2).copy(alpha = 0.65f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) Color(0xFF7F1D1D) else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onSelect(reason) }
                    .testTag("reject_reason_${reason.apiValue}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = isSelected, onClick = { onSelect(reason) })
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = reason.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** Immutable audit timeline showing who performed each review action, role, old->new status, remarks, and time. */
@Composable
fun HistoryTimeline(
    items: List<ComplaintHistoryItem>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Text(
            text = "No history entries yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            val toStatus = ComplaintStatus.fromApiValue(item.toStatus)
            val (_, dotColor) = officerStatusColors(toStatus)
            val isLast = index == items.lastIndex

            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(24.dp),
                ) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(dotColor, CircleShape),
                    )
                    if (!isLast) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(64.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (isLast) 0.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.action,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = item.createdAt,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${item.changedByName} (${item.changedByRole.replaceFirstChar { it.uppercaseChar() }})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val fromLabel = item.fromStatus?.let { ComplaintStatus.fromApiValue(it).label }
                    Text(
                        text = if (fromLabel != null) "$fromLabel → ${toStatus.label}" else "→ ${toStatus.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!item.remarks.isNullOrBlank()) {
                        Text(
                            text = item.remarks,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Sticky bottom action bar for Officer Review screen.
 * Buttons are disabled while an action runs (double-tap guard), when offline ("Needs internet"),
 * or when status disallows actions (e.g., withdrawn / rejected / closed).
 */
@Composable
fun ReviewActionBar(
    canApprove: Boolean,
    canReject: Boolean,
    canReroute: Boolean,
    isBusy: Boolean,
    isOffline: Boolean,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    onRerouteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            if (isOffline) {
                Text(
                    text = "Needs internet to approve, reject, or reroute.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF92400E),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Button(
                onClick = onApproveClick,
                enabled = canApprove && !isBusy && !isOffline,
                colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("officer_approve_button"),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isBusy) "Saving…" else "Approve and route")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onRejectClick,
                    enabled = canReject && !isBusy && !isOffline,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF7F1D1D)),
                    border = BorderStroke(1.dp, if (canReject && !isOffline) Color(0xFF7F1D1D) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("officer_reject_button"),
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reject")
                }
                OutlinedButton(
                    onClick = onRerouteClick,
                    enabled = canReroute && !isBusy && !isOffline,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("officer_reroute_button"),
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reroute")
                }
            }
        }
    }
}
