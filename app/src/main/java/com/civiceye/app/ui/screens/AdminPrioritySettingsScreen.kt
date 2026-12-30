package com.civiceye.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.ui.components.PriorityLevelChip
import com.civiceye.app.ui.components.WeightEditor
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.PriorityRules
import com.civiceye.app.viewmodel.AdminPrioritySettingsViewModel

/**
 * Module 9 Screen 7: Admin Priority Settings & Override Audit (Admin role only).
 * Allows editing factor weights (must total 100), score thresholds (strictly ordered),
 * resetting to defaults, and reviewing read-only override counts per officer and reason.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPrioritySettingsScreen(
    viewModel: AdminPrioritySettingsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Priority Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.resetToDefault() },
                        modifier = Modifier.testTag("reset_priority_defaults_button"),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset to defaults")
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading && state.overrides.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Privacy & Fairness policy note
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CivicTealContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, CivicTealPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Rounded.Policy, contentDescription = null, tint = CivicTealPrimary)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Fairness & Privacy Policy",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CivicTealPrimary,
                            )
                            Text(
                                text = "Priority only uses problem condition, road/location type, and complaint count. It never uses citizen personal details (name, gender, religion, caste, income, phone) or area wealth/social status.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            // Live weight total pill + feedback banners
            item {
                val totalOk = state.totalWeight == PriorityRules.TOTAL_WEIGHT_REQUIRED
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (totalOk) Color(0xFFECFDF5) else Color(0xFFFEE2E2),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Factor weight total",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (totalOk) Color(0xFF047857) else Color(0xFFB91C1C),
                        )
                        Text(
                            text = "${state.totalWeight} / ${PriorityRules.TOTAL_WEIGHT_REQUIRED}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (totalOk) Color(0xFF047857) else Color(0xFFB91C1C),
                            modifier = Modifier.testTag("weight_total_text"),
                        )
                    }
                }
            }

            state.validationError?.let { err ->
                item {
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFEE2E2), modifier = Modifier.fillMaxWidth()) {
                        Text(err, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }
            }

            state.errorMessage?.let { err ->
                item {
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFEE2E2), modifier = Modifier.fillMaxWidth()) {
                        Text(err, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }
            }

            state.saveSuccessMessage?.let { msg ->
                item {
                    Surface(shape = RoundedCornerShape(10.dp), color = CivicTealContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(msg, color = CivicTealPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp))
                    }
                }
            }

            item {
                Text(
                    text = "Factor Weights (must total 100)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            items(state.config.factors, key = { it.key }) { factor ->
                WeightEditor(
                    factor = factor,
                    onChange = { newPoints -> viewModel.updateFactorWeight(factor.key, newPoints) },
                )
            }

            // Threshold editors
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Score Thresholds (0–100)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Low is anything below Medium. Thresholds must stay strictly ordered: Medium < High < Critical.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ThresholdRow(
                            label = "Medium starts at",
                            value = state.config.thresholds.mediumMin,
                            onChange = { viewModel.updateThresholds(mediumMin = it) },
                        )
                        ThresholdRow(
                            label = "High starts at",
                            value = state.config.thresholds.highMin,
                            onChange = { viewModel.updateThresholds(highMin = it) },
                        )
                        ThresholdRow(
                            label = "Critical starts at",
                            value = state.config.thresholds.criticalMin,
                            onChange = { viewModel.updateThresholds(criticalMin = it) },
                        )
                    }
                }
            }

            // Save & Reset actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.resetToDefault() },
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset")
                    }
                    Button(
                        onClick = { viewModel.save() },
                        enabled = !state.isSaving && state.validationError == null,
                        colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_priority_config_button"),
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                    }
                }
                Text(
                    text = "Last updated by ${state.config.updatedByName}${if (state.config.updatedAt.isNotBlank()) " on ${state.config.updatedAt}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            // Read-only Overrides Audit Review
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = CivicTealPrimary)
                    Text(
                        text = "Override Audit Log (${state.overrides.items.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (state.overrides.byOfficer.isNotEmpty() || state.overrides.byReason.isNotEmpty()) {
                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.overrides.byOfficer.isNotEmpty()) {
                                Text("Overrides by officer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                state.overrides.byOfficer.forEach { stat ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(stat.label, style = MaterialTheme.typography.bodySmall)
                                        Text("${stat.count}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (state.overrides.byReason.isNotEmpty()) {
                                HorizontalDivider()
                                Text("Overrides by reason", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                state.overrides.byReason.forEach { stat ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(stat.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                        Text("${stat.count}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(state.overrides.items) { ov ->
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(ov.complaintId, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PriorityLevelChip(level = ov.oldPriorityLevel)
                                Text("→", style = MaterialTheme.typography.labelSmall)
                                PriorityLevelChip(level = ov.newPriorityLevel)
                            }
                        }
                        Text(ov.reason, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "By ${ov.changedByName} • ${ov.createdAt}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ThresholdRow(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (value > 1) onChange(value - 1) }, enabled = value > 1) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label")
            }
            Text("$value", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
            IconButton(onClick = { if (value < 100) onChange(value + 1) }, enabled = value < 100) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label")
            }
        }
    }
}
