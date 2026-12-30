package com.civiceye.app.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.viewmodel.AdminSystemSettingsViewModel

/** Screen 9: System Settings + links to existing Priority, Duplicate, and Verification settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSystemSettingsScreen(
    viewModel: AdminSystemSettingsViewModel,
    onOpenPrioritySettings: () -> Unit,
    onOpenDuplicateSettings: () -> Unit,
    onOpenVerificationSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    LaunchedEffect(state.message, state.errorMessage) {
        state.message?.let { snackbarHostState.showSnackbar(it) }
        state.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("System Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_settings_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }

            Text("Complaint Windows & Limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            NumericSettingField(
                label = "Reopen window (days, 1–60)",
                value = state.reopenDaysText,
                tag = "settings_reopen_days",
                onValueChange = { v -> viewModel.updateField { copy(reopenDaysText = v) } },
            )
            NumericSettingField(
                label = "Citizen confirmation window (days, 1–60)",
                value = state.confirmDaysText,
                tag = "settings_confirm_days",
                onValueChange = { v -> viewModel.updateField { copy(confirmDaysText = v) } },
            )
            NumericSettingField(
                label = "Critical overdue limit (hours, 4–72)",
                value = state.criticalHoursText,
                tag = "settings_critical_hours",
                onValueChange = { v -> viewModel.updateField { copy(criticalHoursText = v) } },
            )
            NumericSettingField(
                label = "High overdue limit (hours)",
                value = state.highHoursText,
                tag = "settings_high_hours",
                onValueChange = { v -> viewModel.updateField { copy(highHoursText = v) } },
            )
            NumericSettingField(
                label = "Medium overdue limit (hours)",
                value = state.mediumHoursText,
                tag = "settings_medium_hours",
                onValueChange = { v -> viewModel.updateField { copy(mediumHoursText = v) } },
            )
            NumericSettingField(
                label = "Report file expiry (days, 1–30)",
                value = state.expiryDaysText,
                tag = "settings_expiry_days",
                onValueChange = { v -> viewModel.updateField { copy(expiryDaysText = v) } },
            )

            Text(
                text = "Last updated by: ${state.settings.updatedByName}" +
                    if (state.settings.updatedAt.isNotBlank()) " · ${state.settings.updatedAt.take(16).replace("T", " ")}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.resetToDefaults() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_reset_defaults"),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Defaults")
                }
                Button(
                    onClick = { viewModel.save() },
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_save_button"),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Module Settings (linked)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            LinkedSettingRow(
                title = "AI Priority Settings",
                subtitle = "Factor weights and thresholds (Module 9)",
                icon = Icons.Rounded.AutoAwesome,
                tag = "link_priority_settings",
                onClick = onOpenPrioritySettings,
            )
            LinkedSettingRow(
                title = "Duplicate Detection Settings",
                subtitle = "Radius, time window and image matching (Module 10)",
                icon = Icons.Rounded.FilterNone,
                tag = "link_duplicate_settings",
                onClick = onOpenDuplicateSettings,
            )
            LinkedSettingRow(
                title = "Repair Verification Settings",
                subtitle = "Evidence requirements and AI check rules (Module 11)",
                icon = Icons.Rounded.Verified,
                tag = "link_verification_settings",
                onClick = onOpenVerificationSettings,
            )
        }
    }
}

@Composable
private fun NumericSettingField(
    label: String,
    value: String,
    tag: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> onValueChange(next.filter { it.isDigit() }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun LinkedSettingRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}
