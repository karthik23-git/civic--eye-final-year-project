package com.civiceye.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.civiceye.app.data.models.WorkerIssueReason
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.WorkerOutlinedButton
import com.civiceye.app.ui.components.WorkerPrimaryButton
import com.civiceye.app.viewmodel.TaskDetailUiState
import java.io.File

/**
 * Screen 8 (Worker): Report an Issue on a task.
 * Task status does NOT change — an officer is notified (Module 6 integration point).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportTaskIssueScreen(
    taskId: String,
    uiState: TaskDetailUiState,
    onLoad: (String) -> Unit,
    onReasonChange: (WorkerIssueReason) -> Unit,
    onRemarksChange: (String) -> Unit,
    onCreateCameraFile: () -> File,
    onAttachPhoto: (Uri) -> Unit,
    onRemovePhoto: () -> Unit,
    onSubmit: () -> Unit,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    var cameraFile by remember { mutableStateOf<File?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) cameraFile = onCreateCameraFile()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onAttachPhoto(uri)
    }

    LaunchedEffect(taskId) {
        onLoad(taskId)
    }

    cameraFile?.let { file ->
        CameraCaptureScreen(
            outputFile = file,
            onPhotoCaptured = { uri ->
                cameraFile = null
                onAttachPhoto(uri)
            },
            onError = { cameraFile = null },
            onClose = { cameraFile = null },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Report an Issue") },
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
                .testTag("report_task_issue_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                StatusBanner(
                    message = "Reporting a blocker notifies the assigning officer. The task status stays unchanged.",
                    type = BannerType.INFO,
                )
            }
            if (!uiState.errorMessage.isNullOrBlank()) {
                item { StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR) }
            }
            if (!uiState.issueSubmittedMessage.isNullOrBlank()) {
                item { StatusBanner(message = uiState.issueSubmittedMessage, type = BannerType.SUCCESS) }
            }

            item {
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Select Reason",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        WorkerIssueReason.entries.forEach { reason ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onReasonChange(reason) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = uiState.issueReason == reason,
                                    onClick = { onReasonChange(reason) },
                                )
                                Text(text = reason.label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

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
                            value = uiState.issueRemarks,
                            onValueChange = onRemarksChange,
                            label = { Text("Remarks *") },
                            placeholder = { Text("Explain what assistance or material is needed") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("issue_remarks_input"),
                        )

                        uiState.issuePhoto?.let { photo ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AsyncImage(
                                    model = photo.uriString,
                                    contentDescription = "Attached issue photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                WorkerOutlinedButton(
                                    text = "Remove Photo",
                                    contentColor = MaterialTheme.colorScheme.error,
                                    onClick = onRemovePhoto,
                                )
                            }
                        } ?: Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            WorkerOutlinedButton(
                                text = "Camera",
                                icon = Icons.Rounded.CameraAlt,
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        cameraFile = onCreateCameraFile()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            WorkerOutlinedButton(
                                text = "Gallery",
                                icon = Icons.Rounded.PhotoLibrary,
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item {
                WorkerPrimaryButton(
                    text = if (uiState.isSubmittingIssue) "Sending..." else "Send Issue to Officer",
                    icon = Icons.Rounded.ReportProblem,
                    containerColor = Color(0xFFB45309),
                    isLoading = uiState.isSubmittingIssue,
                    onClick = onSubmit,
                    testTag = "submit_issue_button",
                )
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
