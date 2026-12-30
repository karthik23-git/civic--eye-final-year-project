package com.civiceye.app.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.PriorityFactor
import com.civiceye.app.data.models.PriorityFactorWeight
import com.civiceye.app.data.models.PriorityHistoryEntry
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityMethod
import com.civiceye.app.data.models.PriorityPrediction
import com.civiceye.app.data.models.PriorityPredictionStatus
import com.civiceye.app.data.models.PriorityRecommendation
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.PriorityRules

/** Accessible color + icon mapping for Module 9 [PriorityLevel]. */
fun priorityLevelColors(level: PriorityLevel): Triple<Color, Color, ImageVector> = when (level) {
    PriorityLevel.LOW -> Triple(Color(0xFFE2E8F0), Color(0xFF475569), Icons.Rounded.RemoveCircleOutline) // Grey blue
    PriorityLevel.MEDIUM -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), Icons.Rounded.Schedule) // Amber
    PriorityLevel.HIGH -> Triple(Color(0xFFFFEDD5), Color(0xFFC2410C), Icons.Rounded.PriorityHigh) // Orange
    PriorityLevel.CRITICAL -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), Icons.Rounded.ErrorOutline) // Red
}

/** Accessible chip showing icon + text + color (never color alone). */
@Composable
fun PriorityLevelChip(
    level: PriorityLevel,
    modifier: Modifier = Modifier,
    showCitizenText: Boolean = false,
) {
    val (bg, fg, icon) = priorityLevelColors(level)
    val label = if (showCitizenText) PriorityRules.citizenLabel(level) else level.label
    Surface(
        modifier = modifier.semantics { contentDescription = "Priority level: $label" },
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
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Citizen-facing badge showing ONLY the final priority level label (e.g., "High priority").
 * Safety/privacy rule: Never shows score, factors, method, model version, override remarks,
 * or any promise of repair completion time.
 */
@Composable
fun CitizenPriorityBadge(
    level: PriorityLevel,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("citizen_priority_badge"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = CivicTealPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Assigned priority",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            PriorityLevelChip(level = level, showCitizenText = true)
        }
    }
}

/** Horizontal score progress bar with numeric score (0-100). */
@Composable
fun ScoreBar(
    score: Int,
    level: PriorityLevel,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val clamped = score.coerceIn(0, 100)
    val (_, fg, _) = priorityLevelColors(level)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Priority score",
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "$clamped / 100",
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 7.dp else 10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped / 100f)
                    .height(if (compact) 7.dp else 10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(fg),
            )
        }
    }
}

/** Expandable "Why this priority?" list showing every factor as "Label: value, +X of Y". */
@Composable
fun FactorList(
    factors: List<PriorityFactor>,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("why_priority_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = CivicTealPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Why this priority? (${factors.size} factors)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse factors" else "Expand factors",
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider()
                    factors.forEach { factor ->
                        val ratio = if (factor.maxPoints > 0) (factor.points.toFloat() / factor.maxPoints).coerceIn(0f, 1f) else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${factor.label}: ${factor.valueText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "+${factor.points} of ${factor.maxPoints}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CivicTealPrimary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(CivicTealPrimary),
                                )
                            }
                        }
                    }
                    Text(
                        text = "Fairness note: Only issue condition, road/location type, and complaint count are used. Citizen personal details and area wealth are never used.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Confirmation & override dialog allowing an officer to change the predicted priority level.
 * Requires a mandatory reason (>= 10 characters) and includes an explicit confirm step.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverridePriorityDialog(
    currentLevel: PriorityLevel,
    isSubmitting: Boolean,
    errorText: String?,
    onDismiss: () -> Unit,
    onSubmit: (PriorityLevel, String) -> Unit,
) {
    var selectedLevel by remember { mutableStateOf(currentLevel) }
    var reason by remember { mutableStateOf("") }
    var confirmStep by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (confirmStep) "Confirm priority override" else "Override priority",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!confirmStep) {
                    Text(
                        text = "Select the final priority level and explain why you are overriding the recommendation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PriorityLevel.entries.forEach { level ->
                            val (_, fg, icon) = priorityLevelColors(level)
                            FilterChip(
                                selected = selectedLevel == level,
                                onClick = { selectedLevel = level },
                                label = { Text(level.label) },
                                leadingIcon = {
                                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("override_level_${level.apiValue}"),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = {
                            reason = it
                            localError = null
                        },
                        label = { Text("Reason (min ${PriorityRules.MIN_OVERRIDE_REASON_LENGTH} characters)") },
                        placeholder = { Text("e.g., Site inspection confirmed wider hazard near bus stop") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("override_reason_input"),
                        isError = localError != null || errorText != null,
                        supportingText = {
                            val msg = localError ?: errorText
                            if (msg != null) {
                                Text(msg, color = MaterialTheme.colorScheme.error)
                            } else {
                                Text("${reason.trim().length} / ${PriorityRules.MIN_OVERRIDE_REASON_LENGTH}+ chars")
                            }
                        },
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Change: ${currentLevel.label} → ${selectedLevel.label}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Reason: ${reason.trim()}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "This decision will be recorded in the complaint's priority audit history.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF92400E),
                            )
                        }
                    }
                    if (errorText != null) {
                        Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val validation = PriorityRules.validateOverride(reason)
                    if (validation != null) {
                        localError = validation
                        confirmStep = false
                    } else if (!confirmStep) {
                        confirmStep = true
                    } else {
                        onSubmit(selectedLevel, reason.trim())
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("override_confirm_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text(if (confirmStep) "Save override" else "Continue")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = {
                    if (confirmStep) confirmStep = false else onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(if (confirmStep) "Back" else "Cancel")
            }
        },
    )
}

/** Top 5 "Recommended to handle first" card embedded on the Officer Dashboard. */
@Composable
fun RecommendationCard(
    recommendations: List<PriorityRecommendation>,
    onItemClick: (String) -> Unit,
    onViewAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("recommended_first_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CivicTealPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Recommended to handle first",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onViewAllClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_priority_queue_link"),
                ) {
                    Text("View queue")
                }
            }

            Text(
                text = "Suggestions only — officers confirm or override every priority.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (recommendations.isEmpty()) {
                Text(
                    text = "No priority recommendations available yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                recommendations.take(5).forEach { rec ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onItemClick(rec.complaintId) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = rec.complaintCode,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    PriorityLevelChip(level = rec.priorityLevel)
                                    Text(
                                        text = "Score ${rec.score}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = rec.shortReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${rec.category} • ${rec.area}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (rec.needsOfficerConfirmation) {
                                    Text(
                                        text = "Needs officer confirmation",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB91C1C),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowForward,
                                contentDescription = "Open ${rec.complaintCode}",
                                tint = CivicTealPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Stepper/editor card for one factor weight in Admin Priority Settings. */
@Composable
fun WeightEditor(
    factor: PriorityFactorWeight,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = factor.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (factor.isPlaceholder) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFE0F2FE)) {
                            Text(
                                text = "Future",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF0369A1),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = factor.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { if (factor.maxPoints > 0) onChange(factor.maxPoints - 1) },
                    enabled = factor.maxPoints > 0,
                    modifier = Modifier.testTag("weight_minus_${factor.key}"),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease ${factor.label}")
                }
                Text(
                    text = "${factor.maxPoints}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                IconButton(
                    onClick = { if (factor.maxPoints < 100) onChange(factor.maxPoints + 1) },
                    enabled = factor.maxPoints < 100,
                    modifier = Modifier.testTag("weight_plus_${factor.key}"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase ${factor.label}")
                }
            }
        }
    }
}

/**
 * Full officer-facing AI Priority Prediction card reused across Module 5 (Officer Review)
 * and Module 6 (Officer Complaint Details).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfficerPrioritySection(
    prediction: PriorityPrediction?,
    history: List<PriorityHistoryEntry>,
    isLoading: Boolean,
    isActionInProgress: Boolean,
    isFromCache: Boolean,
    offlineMessage: String?,
    errorMessage: String?,
    actionFeedback: String?,
    onConfirm: () -> Unit,
    onOverride: (PriorityLevel, String) -> Unit,
    onRetry: () -> Unit,
    onSimulateRecalculate: (() -> Unit)? = null,
    onSimulateConflict: (() -> Unit)? = null,
    onClearError: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showOverrideDialog by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("officer_priority_section"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CivicTealPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "AI Priority Prediction",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(onClick = onRetry, enabled = !isLoading && !isActionInProgress) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh priority")
                }
            }

            if (isFromCache || offlineMessage != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Color(0xFF92400E), modifier = Modifier.size(18.dp))
                        Text(
                            text = offlineMessage ?: "Showing cached priority (offline). Needs internet to confirm or override.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF92400E),
                        )
                    }
                }
            }

            if (actionFeedback != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CivicTealContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = actionFeedback,
                        style = MaterialTheme.typography.bodySmall,
                        color = CivicTealPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEE2E2),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB91C1C),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onClearError) { Text("Dismiss") }
                    }
                }
            }

            when {
                isLoading && prediction == null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("Loading priority prediction…", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                prediction == null -> {
                    Text(
                        text = "Priority unavailable, set it manually when assigning a worker.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Retry priority check")
                    }
                }

                prediction.predictionStatus == PriorityPredictionStatus.PENDING -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Column {
                                Text(
                                    text = "Priority is being calculated",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8),
                                )
                                Text(
                                    text = "Checking severity, location type, and nearby reports automatically…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF1E40AF),
                                )
                            }
                        }
                    }
                }

                prediction.predictionStatus == PriorityPredictionStatus.FAILED -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEE2E2),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFB91C1C))
                                Text(
                                    text = "Priority unavailable, set it manually",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB91C1C),
                                )
                            }
                            Text(
                                text = "You can still assign a worker and pick priority manually, or override below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7F1D1D),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onRetry,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text("Retry") }
                                if (!isFromCache) {
                                    Button(
                                        onClick = { showOverrideDialog = true },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text("Set manually") }
                                }
                            }
                        }
                    }
                }

                else -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PriorityLevelChip(level = prediction.effectiveLevel)
                        if (prediction.demoMode) {
                            LabelBadge(text = "Demo mode", bg = Color(0xFFEDE9FE), fg = Color(0xFF6D28D9))
                        }
                        if (prediction.priorityMethod == PriorityMethod.RULES) {
                            LabelBadge(text = "Rules-based", bg = Color(0xFFE0F2FE), fg = Color(0xFF0369A1))
                        }
                        if (prediction.modelVersion.isNotBlank()) {
                            LabelBadge(text = prediction.modelVersion, bg = MaterialTheme.colorScheme.surfaceVariant, fg = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    ScoreBar(score = prediction.score, level = prediction.effectiveLevel)

                    if (prediction.topReason.isNotBlank()) {
                        Text(
                            text = "Top reason: ${prediction.topReason}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    if (prediction.needsOfficerConfirmation) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEE2E2),
                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFB91C1C), modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Officer confirmation required — recommendation only. Never auto-assigns, closes, or rejects.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB91C1C),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    if (prediction.overrideInfo != null) {
                        val ov = prediction.overrideInfo
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = "Overridden by ${ov.changedByName}: ${ov.oldPriorityLevel.label} → ${ov.newPriorityLevel.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E),
                                )
                                Text(
                                    text = "Reason: ${ov.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF78350F),
                                )
                            }
                        }
                    } else if (prediction.isConfirmed) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(18.dp))
                            Text(
                                text = "Confirmed by ${prediction.confirmedByName ?: "officer"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF047857),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    prediction.suggestedChange?.let { suggestion ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFE0F2FE),
                            border = BorderStroke(1.dp, Color(0xFF0284C7)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Suggested update: ${suggestion.level.label} (Score ${suggestion.suggestedScore})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0369A1),
                                )
                                Text(
                                    text = "${suggestion.reason} Your previous override was kept.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF0C4A6E),
                                )
                            }
                        }
                    }

                    if (prediction.factors.isNotEmpty()) {
                        FactorList(factors = prediction.factors)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onConfirm,
                            enabled = !isFromCache && !isActionInProgress && (!prediction.isConfirmed || prediction.needsOfficerConfirmation),
                            colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("confirm_priority_button"),
                        ) {
                            if (isActionInProgress) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isFromCache) "Needs internet" else if (prediction.isConfirmed && !prediction.needsOfficerConfirmation) "Confirmed" else "Confirm")
                            }
                        }
                        OutlinedButton(
                            onClick = { showOverrideDialog = true },
                            enabled = !isFromCache && !isActionInProgress,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("override_priority_button"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isFromCache) "Needs internet" else "Override")
                        }
                    }

                    if (onSimulateRecalculate != null || onSimulateConflict != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            onSimulateRecalculate?.let {
                                TextButton(onClick = it, enabled = !isActionInProgress && !isFromCache) {
                                    Text("Demo: Recalculate", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            onSimulateConflict?.let {
                                TextButton(onClick = it, enabled = !isActionInProgress && !isFromCache) {
                                    Text("Demo: Test 409 conflict", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (history.isNotEmpty()) {
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = CivicTealPrimary, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Priority history",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            history.take(5).forEach { entry ->
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "${entry.action} • ${entry.changedBy}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${entry.note} (${entry.createdAt})",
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
    }

    if (showOverrideDialog && prediction != null) {
        OverridePriorityDialog(
            currentLevel = prediction.effectiveLevel,
            isSubmitting = isActionInProgress,
            errorText = errorMessage,
            onDismiss = { showOverrideDialog = false },
            onSubmit = { newLevel, reason ->
                showOverrideDialog = false
                onOverride(newLevel, reason)
            },
        )
    }
}

@Composable
private fun LabelBadge(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}
