package com.civiceye.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.civiceye.app.data.models.RepairImageType
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.EvidencePhotoRow
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.WorkerOutlinedButton
import com.civiceye.app.ui.components.WorkerPrimaryButton
import com.civiceye.app.ui.components.ZoomablePhotoDialog
import com.civiceye.app.utils.WorkerRules
import com.civiceye.app.viewmodel.TaskDetailUiState
import java.io.File
import java.util.Locale

/**
 * Screen 6 (Worker): Upload Repair Evidence.
 * Separate **Before** and **After** photo sections supporting CameraX and Android Photo Picker,
 * EXIF rotation + 1600px/JPEG-80 compression (via ImageCompressor), GPS + timestamp stamps,
 * clear **Camera** vs **Gallery** source badges, and offline WorkManager upload queue badges.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadEvidenceScreen(
    taskId: String,
    uiState: TaskDetailUiState,
    onLoad: (String) -> Unit,
    onCreateCameraFile: () -> File,
    onAddPhoto: (Uri, RepairImageType, Boolean) -> Unit,
    onRemovePhoto: (RepairPhoto) -> Unit,
    onFetchLocation: () -> Unit,
    onDoneClick: () -> Unit,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    var activeCameraType by remember { mutableStateOf<RepairImageType?>(null) }
    var activeCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingGalleryType by remember { mutableStateOf<RepairImageType?>(null) }
    var showCameraRationale by remember { mutableStateOf<RepairImageType?>(null) }
    var zoomedPhoto by remember { mutableStateOf<RepairPhoto?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val target = showCameraRationale
        showCameraRationale = null
        if (granted && target != null) {
            activeCameraFile = onCreateCameraFile()
            activeCameraType = target
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val target = pendingGalleryType
        pendingGalleryType = null
        if (uri != null && target != null) {
            onAddPhoto(uri, target, true)
        }
    }

    LaunchedEffect(taskId) {
        onLoad(taskId)
        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasLocation) onFetchLocation()
    }

    // Show full-screen CameraX capture overlay
    val cameraType = activeCameraType
    val cameraFile = activeCameraFile
    if (cameraType != null && cameraFile != null) {
        CameraCaptureScreen(
            outputFile = cameraFile,
            onPhotoCaptured = { uri ->
                activeCameraType = null
                activeCameraFile = null
                onAddPhoto(uri, cameraType, false)
            },
            onError = {
                activeCameraType = null
                activeCameraFile = null
            },
            onClose = {
                activeCameraType = null
                activeCameraFile = null
            },
        )
        return
    }

    zoomedPhoto?.let { photo ->
        ZoomablePhotoDialog(
            imageModel = photo.localPath?.let { "file://$it" } ?: photo.url,
            title = "${photo.repairImageType.label} Photo (${if (photo.isFromGallery) "Gallery" else "Camera"})",
            subtitle = photo.capturedAt,
            onDismiss = { zoomedPhoto = null },
        )
    }

    showCameraRationale?.let { type ->
        AlertDialog(
            onDismissRequest = { showCameraRationale = null },
            title = { Text("Camera permission needed") },
            text = { Text("CivicEye uses the camera to capture live ${type.label.lowercase()} repair evidence photos.") },
            confirmButton = {
                TextButton(onClick = {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }) { Text("Allow Camera") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCameraRationale = null
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    )
                }) { Text("Open Settings") }
            },
        )
    }

    val detail = uiState.detail
    val status = detail?.task?.taskStatus ?: WorkTaskStatus.WORK_ASSIGNED

    fun requestCameraFor(type: RepairImageType) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            activeCameraFile = onCreateCameraFile()
            activeCameraType = type
        } else {
            showCameraRationale = type
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Repair Evidence") },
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
                .testTag("upload_evidence_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                StatusBanner(
                    message = "Photos are compressed automatically (max 1600px, JPEG 80%, <= 5 MB) and queued safely if you are offline. GPS and time stamps are reviewed by the officer.",
                    type = BannerType.INFO,
                )
            }

            if (uiState.isCompressingPhoto) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Processing and saving photo...", style = MaterialTheme.typography.labelMedium)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (!uiState.photoError.isNullOrBlank()) {
                item { StatusBanner(message = uiState.photoError, type = BannerType.ERROR) }
            }
            if (!uiState.infoMessage.isNullOrBlank()) {
                item { StatusBanner(message = uiState.infoMessage, type = BannerType.SUCCESS) }
            }

            // GPS stamp indicator
            item {
                val gpsText = if (uiState.workerLat != null && uiState.workerLng != null) {
                    String.format(Locale.US, "GPS stamp active: %.4f, %.4f", uiState.workerLat, uiState.workerLng)
                } else {
                    "GPS stamp unavailable — tap Refresh GPS"
                }
                WorkerOutlinedButton(
                    text = gpsText,
                    icon = Icons.Rounded.MyLocation,
                    onClick = onFetchLocation,
                )
            }

            // BEFORE PHOTOS
            item {
                EvidenceSectionCard(
                    title = "Before Photos (${detail?.beforePhotos?.size ?: 0}/${WorkerRules.MAX_EVIDENCE_PHOTOS_PER_TYPE})",
                    subtitle = "Capture before starting the repair so officers can verify the original issue.",
                    photos = detail?.beforePhotos.orEmpty(),
                    enabled = WorkerRules.canAddBeforePhotos(status) &&
                        (detail?.beforePhotos?.size ?: 0) < WorkerRules.MAX_EVIDENCE_PHOTOS_PER_TYPE,
                    cameraLabel = "Take Before Photo",
                    galleryLabel = "Pick from Gallery",
                    onCameraClick = { requestCameraFor(RepairImageType.BEFORE) },
                    onGalleryClick = {
                        pendingGalleryType = RepairImageType.BEFORE
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onPhotoClick = { zoomedPhoto = it },
                    onRemovePhoto = if (status.isActive) onRemovePhoto else null,
                )
            }

            // AFTER PHOTOS
            item {
                EvidenceSectionCard(
                    title = "After Photos (${detail?.afterPhotos?.size ?: 0}/${WorkerRules.MAX_EVIDENCE_PHOTOS_PER_TYPE})",
                    subtitle = "Take a fresh photo after completing the repair (gallery picks are clearly labeled).",
                    photos = detail?.afterPhotos.orEmpty(),
                    enabled = WorkerRules.canAddAfterPhotos(status) &&
                        (detail?.afterPhotos?.size ?: 0) < WorkerRules.MAX_EVIDENCE_PHOTOS_PER_TYPE,
                    lockedNotice = if (!WorkerRules.canAddAfterPhotos(status)) {
                        "Start work first before adding After repair photos."
                    } else null,
                    cameraLabel = "Take After Photo (Camera)",
                    galleryLabel = "Pick from Gallery",
                    onCameraClick = { requestCameraFor(RepairImageType.AFTER) },
                    onGalleryClick = {
                        pendingGalleryType = RepairImageType.AFTER
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onPhotoClick = { zoomedPhoto = it },
                    onRemovePhoto = if (status.isActive) onRemovePhoto else null,
                )
            }

            item {
                WorkerPrimaryButton(
                    text = "Done",
                    onClick = onDoneClick,
                    testTag = "evidence_done_button",
                )
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun EvidenceSectionCard(
    title: String,
    subtitle: String,
    photos: List<RepairPhoto>,
    enabled: Boolean,
    lockedNotice: String? = null,
    cameraLabel: String,
    galleryLabel: String,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onPhotoClick: (RepairPhoto) -> Unit,
    onRemovePhoto: ((RepairPhoto) -> Unit)?,
) {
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
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!lockedNotice.isNullOrBlank()) {
                StatusBanner(message = lockedNotice, type = BannerType.INFO)
            }
            if (photos.isNotEmpty()) {
                EvidencePhotoRow(
                    photos = photos,
                    onPhotoClick = onPhotoClick,
                    onRemovePhoto = onRemovePhoto,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WorkerPrimaryButton(
                    text = cameraLabel,
                    icon = Icons.Rounded.CameraAlt,
                    enabled = enabled,
                    onClick = onCameraClick,
                    modifier = Modifier.weight(1f),
                )
            }
            WorkerOutlinedButton(
                text = galleryLabel,
                icon = Icons.Rounded.PhotoLibrary,
                enabled = enabled,
                onClick = onGalleryClick,
            )
        }
    }
}
