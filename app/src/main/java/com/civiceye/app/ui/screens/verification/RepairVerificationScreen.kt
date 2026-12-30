package com.civiceye.app.ui.screens.verification

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.civiceye.app.data.models.AiVerdict
import com.civiceye.app.data.models.RepairEvidence
import com.civiceye.app.data.models.VerificationDecisionType
import com.civiceye.app.ui.components.AiVerificationCard
import com.civiceye.app.ui.components.BeforeAfterSlider
import com.civiceye.app.ui.components.VerificationChecklist
import com.civiceye.app.ui.components.VerifyConfirmDialog
import com.civiceye.app.utils.VerificationRules
import com.civiceye.app.viewmodel.RepairVerificationViewModel
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.roundToInt

/**
 * Officer Screens 2 & 3: Full repair verification inspection screen with Before/After slider,
 * original problem photos, mini osmdroid map with distance line, AI opinion card, spoof/edit
 * disclaimer, site inspection toggle, 5-item checklist, immutable history, and Verify / Rework CTAs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepairVerificationScreen(
    complaintId: String,
    viewModel: RepairVerificationViewModel,
    onBack: () -> Unit,
    onOpenRework: (String) -> Unit,
    onVerifiedSuccess: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showConfirmDialog by remember { mutableStateOf(false) }
    var zoomedPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(complaintId) {
        viewModel.load(complaintId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.detail?.complaintCode ?: "Verify Repair") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("repair_verif_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val detail = state.detail
        when {
            state.isLoading && detail == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            detail == null -> {
                Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = state.errorMessage ?: "Verification record not found.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            else -> {
                val evidenceError = VerificationRules.validateVerifyEvidence(detail.evidence)
                val showOverrideWarning = VerificationRules.requiresManualOverrideWarning(
                    detail.aiVerification,
                    detail.evidence,
                )
                val warningText = buildString {
                    if (detail.aiVerification.aiVerdict == AiVerdict.PROBLEM_STILL_VISIBLE) {
                        append("AI flagged that the problem may still be visible. ")
                    }
                    if (detail.evidence.distanceFromSiteM != null && detail.evidence.distanceFromSiteM > VerificationRules.defaultConfig().locationRadiusM) {
                        append("Worker completion GPS is ${detail.evidence.distanceFromSiteM.roundToInt()} m away from the complaint site. ")
                    }
                    append("Please confirm you personally inspected the photos before closing.")
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (state.fromCache && state.offlineMessage != null) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.CloudOff, contentDescription = null)
                                    Text(state.offlineMessage.orEmpty(), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    // Header summary
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "${detail.category} · ${detail.area}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Department: ${detail.department}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Worker: ${detail.workerName} · Prior rework count: ${detail.workerReworkCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Citizen dispute banner if reopened
                    detail.citizenConfirmation?.let { conf ->
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error)
                                        Text(
                                            text = "Citizen Response: ${conf.answerType.label}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    conf.note?.let {
                                        Text(text = it, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }

                    // Before / After Slider
                    item {
                        BeforeAfterSlider(
                            beforeUrl = detail.evidence.beforePhotos.firstOrNull(),
                            afterUrl = detail.evidence.afterPhotos.firstOrNull(),
                            sliderPosition = state.sliderPosition,
                            onSliderChange = viewModel::updateSliderPosition,
                            onZoomPhoto = { title, url -> zoomedPhoto = title to url },
                        )
                    }

                    // Original citizen photos & annotated Module 3 image
                    if (detail.evidence.problemPhotos.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Original citizen report photos",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(detail.evidence.problemPhotos) { url ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier
                                                .size(88.dp)
                                                .clickable { zoomedPhoto = "Citizen photo" to url },
                                        ) {
                                            if (url.startsWith("mock://")) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Rounded.PhotoCamera, null)
                                                }
                                            } else {
                                                AsyncImage(
                                                    model = url,
                                                    contentDescription = "Original complaint photo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // AI Comparison Opinion Card
                    item {
                        AiVerificationCard(
                            ai = detail.aiVerification,
                            evidence = detail.evidence,
                            onRerun = viewModel::rerunAi,
                            isRerunning = state.isRerunningAi,
                            isOffline = state.fromCache,
                        )
                    }

                    // Photo authenticity / spoof disclaimer
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Note: Phone GPS and photo metadata can be altered on rooted or edited devices. Mark for a site inspection if anything looks unusual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    // Mini osmdroid map showing complaint pin, completion pin & distance line
                    item {
                        VerificationLocationMap(evidence = detail.evidence)
                    }

                    // Worker completion report
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Worker Completion Report",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = detail.evidence.repairDescription.ifBlank { "No report submitted." },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                detail.evidence.materialsUsed?.let {
                                    Text(
                                        text = "Materials: $it",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // Mark for physical site inspection toggle
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Mark for site inspection",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "Flag this complaint for a physical spot check.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.markSiteInspection,
                                    onCheckedChange = viewModel::toggleSiteInspection,
                                    enabled = !state.fromCache,
                                    modifier = Modifier.testTag("site_inspection_switch"),
                                )
                            }
                        }
                    }

                    // 5-item verification checklist
                    item {
                        VerificationChecklist(
                            items = state.checklist,
                            onToggle = viewModel::toggleChecklist,
                            enabled = !state.fromCache,
                        )
                    }

                    // Error banner if any
                    state.errorMessage?.let { err ->
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = err,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    // Primary action buttons
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onOpenRework(detail.complaintId) },
                                enabled = !state.fromCache && !state.isSubmitting,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("send_back_rework_button"),
                            ) {
                                Text("Send Back")
                            }
                            Button(
                                onClick = { showConfirmDialog = true },
                                enabled = !state.fromCache && !state.isSubmitting && evidenceError == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("verify_and_close_button"),
                            ) {
                                Icon(Icons.Rounded.Verified, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Verify & Close")
                            }
                        }
                        if (evidenceError != null) {
                            Text(
                                text = evidenceError,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }

                    // Immutable audit history
                    if (detail.history.isNotEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = "Verification History",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    detail.history.forEach { row ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                                    RoundedCornerShape(10.dp),
                                                )
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = if (row.decisionType == VerificationDecisionType.VERIFIED) {
                                                    "Verified by ${row.decidedByName}"
                                                } else {
                                                    "Rework requested by ${row.decidedByName}"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            row.reason?.let {
                                                Text(it, style = MaterialTheme.typography.bodySmall)
                                            }
                                            row.aiVerdictAtDecision?.let {
                                                Text(
                                                    text = "AI opinion at time: ${AiVerdict.fromApiValue(it).label}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TODO(Module 12 - Admin Analytics): Link to verification SLA & agreement report export.
                    item { Spacer(Modifier.height(16.dp)) }
                }

                if (showConfirmDialog) {
                    VerifyConfirmDialog(
                        checklist = state.checklist,
                        showWarning = showOverrideWarning,
                        warningText = warningText,
                        onDismiss = { showConfirmDialog = false },
                        onConfirm = { checkedPhotos, remarks ->
                            showConfirmDialog = false
                            viewModel.verifyAndClose(checkedPhotos, remarks, onVerifiedSuccess)
                        },
                    )
                }

                zoomedPhoto?.let { (title, url) ->
                    Dialog(onDismissRequest = { zoomedPhoto = null }) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(title, style = MaterialTheme.typography.titleSmall)
                                    IconButton(onClick = { zoomedPhoto = null }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                                    }
                                }
                                if (url.startsWith("mock://")) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(280.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("Sample mock photo preview")
                                    }
                                } else {
                                    AsyncImage(
                                        model = url,
                                        contentDescription = title,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(340.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerificationLocationMap(evidence: RepairEvidence) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Site vs Completion Location",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val distText = evidence.distanceFromSiteM?.let { "${it.roundToInt()} m apart" } ?: "GPS missing"
                Text(
                    text = distText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (evidence.completionLatitude == null || evidence.completionLongitude == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.LocationOff, null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        text = "No completion GPS recorded on worker's photo.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            val sitePoint = GeoPoint(evidence.complaintLatitude, evidence.complaintLongitude)
            val compPoint = if (evidence.completionLatitude != null && evidence.completionLongitude != null) {
                GeoPoint(evidence.completionLatitude, evidence.completionLongitude)
            } else {
                null
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(12.dp)),
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(17.0)
                        controller.setCenter(sitePoint)
                    }
                },
                update = { map ->
                    map.overlays.clear()
                    val siteMarker = Marker(map).apply {
                        position = sitePoint
                        title = "Complaint site"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    map.overlays.add(siteMarker)
                    if (compPoint != null) {
                        val compMarker = Marker(map).apply {
                            position = compPoint
                            title = "Worker completion"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        val line = Polyline(map).apply {
                            setPoints(listOf(sitePoint, compPoint))
                            outlinePaint.color = android.graphics.Color.parseColor("#0B6E5F")
                            outlinePaint.strokeWidth = 6f
                        }
                        map.overlays.add(line)
                        map.overlays.add(compMarker)
                    }
                    map.controller.setCenter(sitePoint)
                    map.invalidate()
                },
            )
        }
    }
}
