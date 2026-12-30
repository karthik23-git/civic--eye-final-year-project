package com.civiceye.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.civiceye.app.ui.components.AiPreviewCard
import com.civiceye.app.ui.components.AppTextField
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.CategoryCard
import com.civiceye.app.ui.components.ErrorText
import com.civiceye.app.ui.components.LoadingButton
import com.civiceye.app.ui.components.LocationPicker
import com.civiceye.app.ui.components.PermissionDialog
import com.civiceye.app.ui.components.PhotoPickerRow
import com.civiceye.app.ui.components.PrimaryButton
import com.civiceye.app.ui.components.SecondaryOutlinedButton
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.StatusChip
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.ui.theme.CivicSuccess
import com.civiceye.app.ui.theme.CivicSuccessContainer
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.AiUtils
import com.civiceye.app.utils.ComplaintValidators
import com.civiceye.app.utils.GeoUtils
import com.civiceye.app.viewmodel.ReportFormUiState
import java.io.File
import java.util.Locale

/**
 * Multi-step Complaint Wizard reused for BOTH:
 * - Report New Issue (4 steps + Success screen)
 * - Edit Complaint (status == "submitted")
 *
 * Runtime permissions (`CAMERA`, `ACCESS_FINE_LOCATION`) are requested only when needed,
 * with a short explanation before the system dialog and a Settings link if permanently denied.
 */
@Composable
fun ReportComplaintScreen(
    uiState: ReportFormUiState,
    defaultDistrict: String,
    editingComplaintId: String?,
    onInitNew: (String) -> Unit,
    onInitEdit: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onAddPhotos: (List<Uri>) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onCreateCameraFile: () -> File,
    onFetchLocation: () -> Unit,
    onPinMoved: (Double, Double) -> Unit,
    onAddressChange: (String) -> Unit,
    onAreaChange: (String) -> Unit,
    onDistrictChange: (String) -> Unit,
    onNextStep: () -> Unit,
    onBackStep: () -> Unit,
    onJumpToStep: (Int) -> Unit,
    onSubmit: () -> Unit,
    onTrackComplaint: (String) -> Unit,
    onDoneHome: () -> Unit,
    onExit: () -> Unit,
    onShouldPromptNotifications: suspend () -> Boolean = { false },
    onMarkNotificationPermissionPrompted: () -> Unit = {},
    onRetryAiPreview: (String) -> Unit = {},
    onUseAiSuggestion: (String) -> Unit = {},
    onKeepCategoryChoice: () -> Unit = {},
    duplicateCheckSection: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity

    var showCameraScreen by remember { mutableStateOf(false) }
    var activeCameraFile by remember { mutableStateOf<File?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    var showCameraRationale by remember { mutableStateOf(false) }
    var showCameraSettingsDialog by remember { mutableStateOf(false) }
    var showLocationRationale by remember { mutableStateOf(false) }
    var showLocationSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(editingComplaintId) {
        if (editingComplaintId != null) {
            onInitEdit(editingComplaintId)
        } else {
            onInitNew(defaultDistrict)
        }
    }

    // Zero-permission Android Photo Picker (up to 5 photos).
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(ComplaintValidators.MAX_PHOTOS),
    ) { uris ->
        if (uris.isNotEmpty()) onAddPhotos(uris)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            activeCameraFile = onCreateCameraFile()
            cameraError = null
            showCameraScreen = true
        } else {
            val permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            if (permanentlyDenied) {
                showCameraSettingsDialog = true
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onFetchLocation()
        } else {
            val permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                )
            if (permanentlyDenied) {
                showLocationSettingsDialog = true
            }
        }
    }

    fun requestCameraWithRationale() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            activeCameraFile = onCreateCameraFile()
            cameraError = null
            showCameraScreen = true
        } else {
            showCameraRationale = true
        }
    }

    fun requestLocationWithRationale() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onFetchLocation()
        } else {
            showLocationRationale = true
        }
    }

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    fun openLocationSettings() {
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    // Intercept system back inside CameraX or wizard steps.
    BackHandler(enabled = showCameraScreen) {
        showCameraScreen = false
    }
    BackHandler(enabled = !showCameraScreen && uiState.submittedComplaintId == null && uiState.currentStep > 1) {
        onBackStep()
    }

    if (showCameraRationale) {
        PermissionDialog(
            title = "Camera Permission Needed",
            message = "CivicEye needs camera access so you can capture a clear photo of the civic issue directly inside the report.",
            confirmText = "Allow Camera",
            onConfirm = {
                showCameraRationale = false
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onDismiss = { showCameraRationale = false },
        )
    }

    if (showCameraSettingsDialog) {
        PermissionDialog(
            title = "Camera Permission Disabled",
            message = "Camera permission was permanently denied. Open App Settings to enable it, or use the Gallery button to pick a photo.",
            confirmText = "Open Settings",
            onConfirm = {
                showCameraSettingsDialog = false
                openAppSettings()
            },
            onDismiss = { showCameraSettingsDialog = false },
        )
    }

    if (showLocationRationale) {
        PermissionDialog(
            title = "Location Permission Needed",
            message = "CivicEye uses your device GPS to pin the exact issue location on the map. You can also place the pin manually.",
            confirmText = "Allow Location",
            onConfirm = {
                showLocationRationale = false
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            },
            onDismiss = { showLocationRationale = false },
        )
    }

    if (showLocationSettingsDialog) {
        PermissionDialog(
            title = "Location Permission Disabled",
            message = "Location permission was permanently denied. Enable it in App Settings or drag the pin on the map manually.",
            confirmText = "Open Settings",
            onConfirm = {
                showLocationSettingsDialog = false
                openAppSettings()
            },
            onDismiss = { showLocationSettingsDialog = false },
        )
    }

    if (showCameraScreen && activeCameraFile != null) {
        CameraCaptureScreen(
            outputFile = activeCameraFile!!,
            onPhotoCaptured = { uri ->
                showCameraScreen = false
                onAddPhotos(listOf(uri))
            },
            onError = { msg ->
                showCameraScreen = false
                cameraError = msg
            },
            onClose = { showCameraScreen = false },
        )
        return
    }

    val submittedId = uiState.submittedComplaintId
    if (submittedId != null) {
        ReportSuccessScreen(
            complaintId = submittedId,
            isEditMode = uiState.isEditMode,
            onShouldPromptNotifications = onShouldPromptNotifications,
            onMarkNotificationPermissionPrompted = onMarkNotificationPermissionPrompted,
            onTrackClick = { onTrackComplaint(submittedId) },
            onHomeClick = onDoneHome,
        )
        return
    }

    val stepTitle = when (uiState.currentStep) {
        1 -> "Choose Category"
        2 -> "Details & Photos"
        3 -> "Pin Location"
        else -> "Review & Submit"
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("report_complaint_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(
                title = if (uiState.isEditMode) "Edit Complaint" else "Report an Issue",
                onBackClick = {
                    if (uiState.currentStep > 1) onBackStep() else onExit()
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Wizard step progress header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Step ${uiState.currentStep} of 4 • $stepTitle",
                        style = MaterialTheme.typography.labelLarge,
                        color = CivicTealPrimary,
                    )
                    Text(
                        text = "${uiState.currentStep * 25}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { uiState.currentStep / 4f },
                    color = CivicTealPrimary,
                    trackColor = CivicTealContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (uiState.currentStep) {
                    1 -> StepCategoryContent(
                        uiState = uiState,
                        onSelectCategory = onSelectCategory,
                    )
                    2 -> StepDetailsPhotosContent(
                        uiState = uiState,
                        cameraError = cameraError,
                        onDescriptionChange = onDescriptionChange,
                        onTakePhotoClick = ::requestCameraWithRationale,
                        onPickGalleryClick = {
                            cameraError = null
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onRemovePhoto = onRemovePhoto,
                        onRetryAiPreview = onRetryAiPreview,
                        onUseAiSuggestion = onUseAiSuggestion,
                        onKeepCategoryChoice = onKeepCategoryChoice,
                    )
                    3 -> StepLocationContent(
                        uiState = uiState,
                        onUseCurrentLocation = ::requestLocationWithRationale,
                        onPinMoved = onPinMoved,
                        onOpenLocationSettings = ::openLocationSettings,
                        onAddressChange = onAddressChange,
                        onAreaChange = onAreaChange,
                        onDistrictChange = onDistrictChange,
                    )
                    else -> {
                        duplicateCheckSection()
                        StepReviewContent(
                            uiState = uiState,
                            onJumpToStep = onJumpToStep,
                        )
                    }
                }
            }

            // Bottom wizard action buttons
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (uiState.currentStep > 1) {
                        SecondaryOutlinedButton(
                            text = "Back",
                            onClick = onBackStep,
                            enabled = !uiState.isSubmitting,
                            modifier = Modifier.weight(0.4f),
                        )
                    }
                    if (uiState.currentStep < 4) {
                        PrimaryButton(
                            text = "Continue",
                            onClick = onNextStep,
                            enabled = !uiState.isCompressingPhoto && !uiState.isFetchingLocation,
                            modifier = Modifier.weight(1f),
                            testTag = "wizard_next_button",
                        )
                    } else {
                        LoadingButton(
                            text = if (uiState.isEditMode) "Save Changes" else "Submit Complaint",
                            loadingText = if (uiState.isEditMode) "Saving..." else "Uploading...",
                            isLoading = uiState.isSubmitting,
                            onClick = onSubmit,
                            modifier = Modifier.weight(1f),
                            testTag = "wizard_submit_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepCategoryContent(
    uiState: ReportFormUiState,
    onSelectCategory: (String) -> Unit,
) {
    Text(
        text = "What type of issue are you reporting?",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = "Select the category that best matches what you see.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!uiState.categoryError.isNullOrBlank()) {
        ErrorText(message = uiState.categoryError)
    }

    if (uiState.isLoadingCategories && uiState.categories.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = CivicTealPrimary)
        }
    } else {
        // 2-column icon grid
        val rows = uiState.categories.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowItems.forEach { category ->
                        CategoryCard(
                            category = category,
                            selected = uiState.selectedCategoryId == category.id,
                            onClick = { onSelectCategory(category.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StepDetailsPhotosContent(
    uiState: ReportFormUiState,
    cameraError: String?,
    onDescriptionChange: (String) -> Unit,
    onTakePhotoClick: () -> Unit,
    onPickGalleryClick: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onRetryAiPreview: (String) -> Unit,
    onUseAiSuggestion: (String) -> Unit,
    onKeepCategoryChoice: () -> Unit,
) {
    Text(
        text = "Describe the issue & add photos",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )

    AppTextField(
        value = uiState.description,
        onValueChange = onDescriptionChange,
        label = "Description (min 10 characters)",
        placeholder = "Describe size, severity, and any nearby landmark...",
        errorMessage = uiState.descriptionError,
        singleLine = false,
        maxLines = 5,
        testTag = "report_description_input",
    )
    Text(
        text = "${uiState.description.trim().length} / ${ComplaintValidators.MAX_DESCRIPTION_LENGTH} characters",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(4.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (uiState.isEditMode) "Attached Photos (read-only on edit)" else "Photos (${uiState.photos.size}/${ComplaintValidators.MAX_PHOTOS})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }

    if (!uiState.isEditMode) {
        // Concise one-line privacy reminder requested by Module 3.
        Text(
            text = "Your photo is checked by AI to suggest a category. Avoid including faces and number plates.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("ai_privacy_notice"),
        )
    }

    PhotoPickerRow(
        photos = uiState.photos,
        maxPhotos = ComplaintValidators.MAX_PHOTOS,
        isCompressing = uiState.isCompressingPhoto,
        readOnly = uiState.isEditMode,
        onTakePhotoClick = onTakePhotoClick,
        onPickGalleryClick = onPickGalleryClick,
        onRemovePhoto = onRemovePhoto,
    )

    val combinedPhotoError = cameraError ?: uiState.photoError
    if (!combinedPhotoError.isNullOrBlank()) {
        StatusBanner(message = combinedPhotoError, type = BannerType.ERROR)
    }

    // Module 3: Optional non-blocking AI Detection Preview for each attached photo.
    if (!uiState.isEditMode && uiState.photos.isNotEmpty()) {
        val bestPhotoId = uiState.bestAiPreview?.first
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            uiState.photos.forEachIndexed { index, photo ->
                val previewState = uiState.photoPreviews[photo.id]
                if (previewState != null) {
                    AiPreviewCard(
                        photo = photo,
                        photoIndex = index,
                        state = previewState,
                        isBestSuggestion = photo.id == bestPhotoId,
                        citizenCategoryId = uiState.selectedCategoryId,
                        decision = uiState.aiSuggestionDecision,
                        onRetry = { onRetryAiPreview(photo.id) },
                        onUseSuggestion = onUseAiSuggestion,
                        onKeepChoice = onKeepCategoryChoice,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepLocationContent(
    uiState: ReportFormUiState,
    onUseCurrentLocation: () -> Unit,
    onPinMoved: (Double, Double) -> Unit,
    onOpenLocationSettings: () -> Unit,
    onAddressChange: (String) -> Unit,
    onAreaChange: (String) -> Unit,
    onDistrictChange: (String) -> Unit,
) {
    Text(
        text = "Pin the exact location",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = "Use GPS or drag/tap the OpenStreetMap pin to adjust the spot.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (uiState.gpsDisabledNotice) {
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "GPS is turned off on your device. Turn it on for accurate detection, or place the pin manually on the map.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                OutlinedButton(
                    onClick = onOpenLocationSettings,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Turn on Location")
                }
            }
        }
    }

    LocationPicker(
        latitude = uiState.latitude,
        longitude = uiState.longitude,
        isFetchingLocation = uiState.isFetchingLocation,
        isGeocoding = uiState.isGeocoding,
        onUseCurrentLocation = onUseCurrentLocation,
        onPinMoved = onPinMoved,
    )

    if (uiState.latitude != null && uiState.longitude != null) {
        Text(
            text = "Coordinates: ${String.format(Locale.US, "%.5f, %.5f", uiState.latitude, uiState.longitude)}",
            style = MaterialTheme.typography.labelSmall,
            color = CivicTealPrimary,
        )
    }

    if (!uiState.locationError.isNullOrBlank()) {
        ErrorText(message = uiState.locationError)
    }

    AppTextField(
        value = uiState.address,
        onValueChange = onAddressChange,
        label = "Address / Landmark",
        placeholder = "Street name, landmark, or coordinates",
        leadingIcon = Icons.Rounded.LocationOn,
        singleLine = false,
        maxLines = 2,
        testTag = "report_address_input",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppTextField(
            value = uiState.area,
            onValueChange = onAreaChange,
            label = "Area / Ward",
            modifier = Modifier.weight(1f),
            testTag = "report_area_input",
        )
        AppTextField(
            value = uiState.district,
            onValueChange = onDistrictChange,
            label = "District",
            modifier = Modifier.weight(1f),
            testTag = "report_district_input",
        )
    }

    // Module 4: Non-blocking nearby public complaints preview (info only, no personal data).
    // TODO(Module 10 - Duplicates): Connect this list to duplicate confirmation flow.
    if (uiState.isLoadingNearby) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = CivicTealPrimary)
            Text(
                text = "Checking for nearby reported issues (500 m)...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else if (uiState.nearbyComplaints.isNotEmpty()) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("nearby_complaints_card"),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.elevatedCardColors(
                containerColor = CivicTealContainer.copy(alpha = 0.4f),
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${uiState.nearbyComplaints.size} similar issue${if (uiState.nearbyComplaints.size == 1) "" else "s"} reported nearby",
                    style = MaterialTheme.typography.titleSmall,
                    color = CivicTealPrimary,
                )
                Text(
                    text = "For awareness only — you can still submit your report.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                uiState.nearbyComplaints.take(4).forEach { nearby ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${nearby.category} • ${nearby.area}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val distLabel = nearby.distanceMeters?.let { GeoUtils.formatDistance(it) }
                                if (distLabel != null) {
                                    Text(
                                        text = "$distLabel away • ${nearby.complaintCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusChip(status = nearby.complaintStatus)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepReviewContent(
    uiState: ReportFormUiState,
    onJumpToStep: (Int) -> Unit,
) {
    Text(
        text = if (uiState.isEditMode) "Review your changes" else "Review before submitting",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )

    if (!uiState.submitError.isNullOrBlank()) {
        StatusBanner(message = uiState.submitError, type = BannerType.ERROR)
    }

    ReviewSectionCard(
        title = "Category",
        onEditClick = { onJumpToStep(1) },
    ) {
        Text(
            text = uiState.selectedCategory?.name ?: "Not selected",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }

    ReviewSectionCard(
        title = "Description & Photos (${uiState.photos.size})",
        onEditClick = { onJumpToStep(2) },
    ) {
        Text(
            text = uiState.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (uiState.photos.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.photos, key = { it.id }) { photo ->
                    AsyncImage(
                        model = photo.uriString,
                        contentDescription = "Review photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
            }
        }
    }

    ReviewSectionCard(
        title = "Location",
        onEditClick = { onJumpToStep(3) },
    ) {
        Text(
            text = uiState.address.ifBlank { "Coordinates only" },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = listOfNotNull(
                uiState.area.takeIf { it.isNotBlank() },
                uiState.district.takeIf { it.isNotBlank() },
            ).joinToString(", "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (uiState.latitude != null && uiState.longitude != null) {
            Text(
                text = String.format(Locale.US, "%.5f, %.5f", uiState.latitude, uiState.longitude),
                style = MaterialTheme.typography.labelSmall,
                color = CivicTealPrimary,
            )
        }
    }

    // Module 3: Brief non-blocking AI check summary on the Review step.
    if (!uiState.isEditMode) {
        val best = uiState.bestAiPreview?.second
        val note = if (best != null) {
            val label = AiUtils.categoryLabel(best.detectedCategory)
            val pct = AiUtils.formatConfidencePercent(best.confidence)
            val suffix = if (best.demoMode) " (demo mode)" else ""
            "AI preview detected: $label ($pct)$suffix. Final AI verification runs after submission."
        } else {
            "Submitted photos will be checked by AI after submission to help officers review faster."
        }
        StatusBanner(message = note, type = BannerType.INFO)
    }
}

@Composable
private fun ReviewSectionCard(
    title: String,
    onEditClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = CivicTealPrimary,
                )
                TextButton(onClick = onEditClick) {
                    Text("Edit")
                }
            }
            content()
        }
    }
}

@Composable
private fun ReportSuccessScreen(
    complaintId: String,
    isEditMode: Boolean,
    onShouldPromptNotifications: suspend () -> Boolean,
    onMarkNotificationPermissionPrompted: () -> Unit,
    onTrackClick: () -> Unit,
    onHomeClick: () -> Unit,
) {
    var showNotifRationale by remember { mutableStateOf(false) }
    var notifDeniedBanner by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            notifDeniedBanner = true
        }
    }

    // Android 13+: ask for notification permission with a short explanation ONLY after first complaint.
    LaunchedEffect(complaintId, isEditMode) {
        if (!isEditMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (onShouldPromptNotifications()) {
                showNotifRationale = true
            }
        }
    }

    if (showNotifRationale && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PermissionDialog(
            title = "Stay Updated on Your Report",
            message = "Allow notifications so CivicEye can alert you when officers review your issue or repairs are completed. You can change this anytime in Profile.",
            confirmText = "Allow Alerts",
            onConfirm = {
                showNotifRationale = false
                onMarkNotificationPermissionPrompted()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onDismiss = {
                showNotifRationale = false
                onMarkNotificationPermissionPrompted()
                notifDeniedBanner = true
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("report_success_screen"),
    ) { innerPadding ->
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = CivicSuccessContainer,
                        modifier = Modifier.size(76.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Success",
                                tint = CivicSuccess,
                                modifier = Modifier.size(42.dp),
                            )
                        }
                    }

                    Text(
                        text = if (isEditMode) "Complaint Updated" else "Complaint Submitted!",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CivicTealContainer,
                    ) {
                        Text(
                            text = "ID: $complaintId",
                            style = MaterialTheme.typography.titleMedium,
                            color = CivicTealPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    Text(
                        text = if (isEditMode) {
                            "Your changes have been saved successfully."
                        } else {
                            "Thank you for helping improve your neighborhood. You can track status updates anytime."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    if (notifDeniedBanner) {
                        StatusBanner(
                            message = "Notifications are off — you can still see all updates inside the app's Notification Centre.",
                            type = BannerType.INFO,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    PrimaryButton(
                        text = "Track complaint",
                        onClick = onTrackClick,
                        testTag = "track_complaint_button",
                    )
                    SecondaryOutlinedButton(
                        text = "Back to Home",
                        onClick = onHomeClick,
                    )
                }
            }
        }
    }
}
