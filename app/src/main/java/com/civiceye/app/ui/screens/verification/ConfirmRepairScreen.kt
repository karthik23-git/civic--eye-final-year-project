package com.civiceye.app.ui.screens.verification

import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.ui.components.BeforeAfterSlider
import com.civiceye.app.ui.components.ConfirmRepairForm
import com.civiceye.app.utils.VerificationRules
import com.civiceye.app.viewmodel.CitizenRepairViewModel
import java.io.File

/**
 * Citizen Screen 6: Privacy-safe before/after comparison + "Is the problem fixed?" form.
 * Supports offline queuing via Room/WorkManager ("Pending sync") and 0–3 optional photos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmRepairScreen(
    complaintId: String,
    viewModel: CitizenRepairViewModel,
    onBack: () -> Unit,
    onSubmitted: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var sliderPos by remember { mutableStateOf(0.5f) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(VerificationRules.MAX_CONFIRM_PHOTOS),
    ) { uris: List<Uri> ->
        uris.take(VerificationRules.MAX_CONFIRM_PHOTOS).forEachIndexed { idx, uri ->
            runCatching {
                val dest = File(context.cacheDir, "confirm_${System.currentTimeMillis()}_$idx.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                viewModel.addPhoto(dest.absolutePath)
            }
        }
    }

    LaunchedEffect(complaintId) {
        viewModel.load(complaintId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Confirm Repair") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("confirm_repair_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val repair = state.repair
        when {
            state.isLoading && repair == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            repair == null -> {
                Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = state.errorMessage ?: "Repair details not available.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = repair.complaintCode,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    BeforeAfterSlider(
                        beforeUrl = repair.beforePhotos.firstOrNull(),
                        afterUrl = repair.afterPhotos.firstOrNull(),
                        sliderPosition = sliderPos,
                        onSliderChange = { sliderPos = it },
                    )
                    ConfirmRepairForm(
                        answer = state.answer,
                        note = state.note,
                        photoPaths = state.photoPaths,
                        remainingDays = repair.remainingDays,
                        onSelectAnswer = viewModel::selectAnswer,
                        onNoteChange = viewModel::updateNote,
                        onAddPhotos = {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onRemovePhoto = viewModel::removePhoto,
                        onSubmit = { viewModel.submit(complaintId) { onSubmitted() } },
                        isSubmitting = state.isSubmitting,
                        errorMessage = state.errorMessage,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}
