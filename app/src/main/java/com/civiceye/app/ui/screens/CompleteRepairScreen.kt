package com.civiceye.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.BeforeAfterView
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.WorkerOutlinedButton
import com.civiceye.app.ui.components.WorkerPrimaryButton
import com.civiceye.app.ui.components.ZoomablePhotoDialog
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.GeoUtils
import com.civiceye.app.utils.WorkerRules
import com.civiceye.app.viewmodel.TaskDetailUiState

/**
 * Screen 7 (Worker): Complete Repair (Work Completion Report).
 * Enforces:
 * - >= 1 before photo AND >= 1 after photo
 * - Repair description >= 10 characters
 * - Confirmation checkbox checked
 * - Haversine 100 m distance warning ("You seem to be away from the site") with explicit override
 * - Double-submit protection and success confirmation with task code
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompleteRepairScreen(
    taskId: String,
    uiState: TaskDetailUiState,
    onLoad: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onMaterialsChange: (String) -> Unit,
    onConfirmCheckedChange: (Boolean) -> Unit,
    onFetchLocation: () -> Unit,
    onAddPhotosClick: () -> Unit,
    onAttemptSubmit: () -> Unit,
    onConfirmSubmitAwayFromSite: () -> Unit,
    onDismissFarWarning: () -> Unit,
    onDoneToHome: () -> Unit,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    var zoomedPhoto by remember { mutableStateOf<RepairPhoto?>(null) }

    LaunchedEffect(taskId) {
        onLoad(taskId)
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) onFetchLocation()
    }

    zoomedPhoto?.let { photo ->
        ZoomablePhotoDialog(
            imageModel = photo.localPath?.let { "file://$it" } ?: photo.url,
            title = "${photo.repairImageType.label} Photo",
            subtitle = photo.capturedAt,
            onDismiss = { zoomedPhoto = null },
        )
    }

    // Distance > 100 m warning dialog (warning for officer, never silent block)
    if (uiState.showFarFromSiteWarning) {
        val dist = uiState.distanceFromSiteMeters ?: 0.0
        AlertDialog(
            onDismissRequest = onDismissFarWarning,
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFFB45309)) },
            title = { Text("You seem to be away from the site") },
            text = {
                Text(
                    "Your current GPS position is ${GeoUtils.formatDistance(dist)} from the complaint site (over 100 m). " +
                        "You can continue, and this distance will be shared with the reviewing officer.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmSubmitAwayFromSite,
                    modifier = Modifier.testTag("confirm_far_submit_button"),
                ) {
                    Text("Continue & Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissFarWarning) {
                    Text("Cancel")
                }
            },
        )
    }

    if (uiState.gpsDisabled) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("GPS is turned off") },
            text = { Text("Turn on location so we can record your distance from the repair site.") },
            confirmButton = {
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = onFetchLocation) { Text("Retry") }
            },
        )
    }

    val detail = uiState.detail
    val task = detail?.task

    // Success screen after submission
    if (uiState.completedReport != null && task != null) {
        Scaffold { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(28.dp)
                    .testTag("complete_repair_success"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = CivicTealPrimary,
                    modifier = Modifier.size(72.dp),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Repair Submitted!",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Task ${task.id} (${task.complaintCode}) is now waiting for officer verification.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                uiState.completedReport.distanceFromSiteMeters?.let { dist ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Recorded distance from site: ${GeoUtils.formatDistance(dist)}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(modifier = Modifier.height(28.dp))
                WorkerPrimaryButton(
                    text = "Back to Worker Home",
                    onClick = onDoneToHome,
                    testTag = "complete_success_home_button",
                )
            }
        }
        return
    }

    val beforeCount = detail?.beforePhotos?.size ?: 0
    val afterCount = detail?.afterPhotos?.size ?: 0
    val descError = if (uiState.repairDescription.isNotEmpty()) {
        WorkerRules.validateRepairDescription(uiState.repairDescription)
    } else null
    val canSubmit = task != null && WorkerRules.canSubmitCompletion(
        status = task.taskStatus,
        beforePhotoCount = beforeCount,
        afterPhotoCount = afterCount,
        description = uiState.repairDescription,
        confirmed = uiState.confirmCompleted,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Complete Repair") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("complete_repair_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!uiState.errorMessage.isNullOrBlank()) {
                item { StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR) }
            }

            // Side-by-side Before/After review
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Before & After Photos",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        BeforeAfterView(
                            beforePhotos = detail?.beforePhotos.orEmpty(),
                            afterPhotos = detail?.afterPhotos.orEmpty(),
                            onPhotoClick = { zoomedPhoto = it },
                        )
                        if (beforeCount < 1 || afterCount < 1) {
                            StatusBanner(
                                message = "At least 1 Before photo and 1 After photo are required before completing.",
                                type = BannerType.ERROR,
                            )
                        }
                        WorkerOutlinedButton(
                            text = "Manage Evidence Photos",
                            icon = Icons.Rounded.AddAPhoto,
                            onClick = onAddPhotosClick,
                        )
                    }
                }
            }

            // Completion form
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = uiState.repairDescription,
                            onValueChange = onDescriptionChange,
                            label = { Text("Repair description *") },
                            placeholder = { Text("Describe what work was completed (min 10 chars)") },
                            supportingText = {
                                Text(descError ?: "${uiState.repairDescription.trim().length} characters")
                            },
                            isError = descError != null,
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("repair_description_input"),
                        )

                        OutlinedTextField(
                            value = uiState.materialsUsed,
                            onValueChange = onMaterialsChange,
                            label = { Text("Materials used (optional)") },
                            placeholder = { Text("e.g., Cold-mix asphalt 25 kg, gravel") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // GPS Distance check chip
                        val dist = uiState.distanceFromSiteMeters
                        val isFar = dist != null && dist > WorkerRules.SITE_DISTANCE_WARNING_METERS
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isFar) Color(0xFFFEF3C7) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = when {
                                        dist == null -> "GPS not checked yet"
                                        isFar -> "Away from site (${GeoUtils.formatDistance(dist)})"
                                        else -> "On site (${GeoUtils.formatDistance(dist)})"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isFar) Color(0xFF92400E) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onFetchLocation) {
                                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(if (uiState.isFetchingLocation) " Checking" else " Check GPS")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = uiState.confirmCompleted,
                                onCheckedChange = onConfirmCheckedChange,
                                modifier = Modifier.testTag("confirm_repair_checkbox"),
                            )
                            Text(
                                text = "I confirm the repair is completed",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                }
            }

            item {
                WorkerPrimaryButton(
                    text = if (uiState.isSubmittingCompletion) "Submitting..." else "Submit Completion Report",
                    icon = Icons.Rounded.CheckCircle,
                    enabled = canSubmit,
                    isLoading = uiState.isSubmittingCompletion,
                    onClick = onAttemptSubmit,
                    testTag = "submit_completion_button",
                )
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
