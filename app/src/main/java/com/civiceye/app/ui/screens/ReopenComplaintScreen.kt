package com.civiceye.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.civiceye.app.ui.components.PermissionDialog
import com.civiceye.app.ui.components.PrimaryButton
import com.civiceye.app.ui.components.ReopenForm
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.ui.theme.CivicSuccess
import com.civiceye.app.ui.theme.CivicSuccessContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.TrackingUtils
import com.civiceye.app.viewmodel.ReopenComplaintUiState
import java.io.File

/**
 * Screen for submitting a complaint reopen request (only for `repaired`/`closed` within 15 days).
 * Uses zero-permission Android Photo Picker for gallery images and CameraX for live photos.
 */
@Composable
fun ReopenComplaintScreen(
    complaintId: String,
    uiState: ReopenComplaintUiState,
    onLoad: (String) -> Unit,
    onReasonChange: (String) -> Unit,
    onAddPhotos: (List<Uri>) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onCreateCameraFile: () -> File,
    onSubmit: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showCameraScreen by remember { mutableStateOf(false) }
    var activeCameraFile by remember { mutableStateOf<File?>(null) }
    var showCameraRationale by remember { mutableStateOf(false) }

    LaunchedEffect(complaintId) {
        onLoad(complaintId)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(TrackingUtils.MAX_REOPEN_PHOTOS),
    ) { uris ->
        if (uris.isNotEmpty()) onAddPhotos(uris)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            activeCameraFile = onCreateCameraFile()
            showCameraScreen = true
        }
    }

    fun requestCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            activeCameraFile = onCreateCameraFile()
            showCameraScreen = true
        } else {
            showCameraRationale = true
        }
    }

    BackHandler(enabled = showCameraScreen) {
        showCameraScreen = false
    }

    if (showCameraRationale) {
        PermissionDialog(
            title = "Camera Permission Needed",
            message = "CivicEye needs camera access so you can show the unresolved issue.",
            confirmText = "Allow Camera",
            onConfirm = {
                showCameraRationale = false
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onDismiss = { showCameraRationale = false },
        )
    }

    if (showCameraScreen && activeCameraFile != null) {
        CameraCaptureScreen(
            outputFile = activeCameraFile!!,
            onPhotoCaptured = { uri ->
                showCameraScreen = false
                onAddPhotos(listOf(uri))
            },
            onError = { showCameraScreen = false },
            onClose = { showCameraScreen = false },
        )
        return
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("reopen_complaint_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(title = "Reopen Complaint", onBackClick = onBackClick)
        },
    ) { innerPadding ->
        if (uiState.submittedSuccess != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = CivicSuccessContainer,
                            modifier = Modifier.size(68.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Submitted",
                                    tint = CivicSuccess,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }
                        Text(
                            text = "Reopen Request Sent",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Request ${uiState.submittedSuccess.id} for $complaintId is now pending officer review.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        PrimaryButton(text = "Back to Complaint", onClick = onBackClick)
                    }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Complaint $complaintId",
                    style = MaterialTheme.typography.titleMedium,
                    color = CivicTealPrimary,
                )
                Text(
                    text = "If the issue was not fixed properly or came back within 15 days, explain what happened and optionally attach up to 3 photos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (uiState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = CivicTealPrimary)
                    }
                } else {
                    ReopenForm(
                        reason = uiState.reason,
                        reasonError = uiState.reasonError,
                        photos = uiState.photos,
                        isCompressingPhoto = uiState.isCompressingPhoto,
                        isSubmitting = uiState.isSubmitting,
                        submitError = uiState.errorMessage,
                        existingPending = uiState.existingPending,
                        onReasonChange = onReasonChange,
                        onTakePhotoClick = ::requestCamera,
                        onPickGalleryClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onRemovePhoto = onRemovePhoto,
                        onSubmit = onSubmit,
                    )
                }
            }
        }
    }
}
