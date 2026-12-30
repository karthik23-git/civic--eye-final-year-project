package com.civiceye.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.civiceye.app.data.models.DuplicateCandidateStatus
import com.civiceye.app.ui.components.CompareView
import com.civiceye.app.ui.components.SimilarityBadge
import com.civiceye.app.viewmodel.DuplicateCompareViewModel
import kotlin.math.roundToInt

/**
 * Officer/Admin side-by-side comparison screen to Confirm Duplicate, Reject Suggestion
 * (with optional reason), or Choose Which Complaint Becomes Main.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateCompareScreen(
    candidateId: String,
    viewModel: DuplicateCompareViewModel,
    onNavigateBack: () -> Unit,
    onOpenComplaint: (String) -> Unit,
    onActionCompleted: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showRejectDialog by remember { mutableStateOf(false) }
    var rejectReason by remember { mutableStateOf("") }
    var zoomPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(candidateId) {
        viewModel.load(candidateId)
    }

    LaunchedEffect(state.actionCompleted) {
        if (state.actionCompleted) onActionCompleted()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compare Reports") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val cand = state.candidate
        when {
            state.isLoading && cand == null -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            cand == null -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(state.errorMessage ?: "Suggestion not found.")
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (cand.actionNeeded) {
                        Surface(
                            color = Color(0xFFFEE2E2),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFB91C1C).copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFB91C1C))
                                Text(
                                    text = cand.actionNeededReason ?: "Action needed: choose a new main complaint below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB91C1C),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    SimilarityBadge(
                        confidence = cand.confidence,
                        score = cand.score,
                        method = cand.detectionMethod,
                        demoMode = cand.demoMode,
                    )

                    Text(
                        text = buildString {
                            append("Distance ${cand.distanceM.roundToInt()} m")
                            append(" • ${if (cand.sameCategory) "Same category" else "Related category"}")
                            cand.imageSimilarity?.let { append(" • Photo match ${(it * 100).roundToInt()}%") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val left = cand.complaintSummary
                    val right = cand.matchedSummary
                    if (left != null && right != null) {
                        CompareView(
                            left = left,
                            right = right,
                            distanceM = cand.distanceM,
                            onZoomPhoto = { code, url -> zoomPhoto = code to url },
                        )
                    }

                    if (state.successMessage != null) {
                        Surface(
                            color = Color(0xFFE8F5E9),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("compare_success_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32))
                                Text(state.successMessage!!, color = Color(0xFF1B5E20), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (state.errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.errorMessage!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    val canAct = !state.fromCache &&
                        !state.isActionRunning &&
                        (cand.candidateStatus == DuplicateCandidateStatus.SUGGESTED ||
                            cand.candidateStatus == DuplicateCandidateStatus.AUTO_LINKED_PENDING)

                    if (canAct) {
                        Button(
                            onClick = { viewModel.confirm(cand.id) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirm_duplicate_button"),
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Confirm Duplicate (keep ${cand.matchedComplaintId} as main)")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.chooseMain(cand.id, cand.complaintId) },
                                modifier = Modifier.weight(1f).testTag("choose_left_main_button"),
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Keep A main")
                            }
                            OutlinedButton(
                                onClick = { viewModel.chooseMain(cand.id, cand.matchedComplaintId) },
                                modifier = Modifier.weight(1f).testTag("choose_right_main_button"),
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Keep B main")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                rejectReason = ""
                                showRejectDialog = true
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB45309)),
                            modifier = Modifier.fillMaxWidth().testTag("reject_duplicate_button"),
                        ) {
                            Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Not a Duplicate")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            onClick = { onOpenComplaint(cand.complaintId) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open ${cand.complaintId}")
                        }
                        TextButton(
                            onClick = { onOpenComplaint(cand.matchedComplaintId) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open ${cand.matchedComplaintId}")
                        }
                    }
                }
            }
        }
    }

    if (showRejectDialog) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Mark as separate issue") },
            text = {
                OutlinedTextField(
                    value = rejectReason,
                    onValueChange = { rejectReason = it },
                    label = { Text("Optional reason") },
                    modifier = Modifier.fillMaxWidth().testTag("reject_reason_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reject(candidateId, rejectReason.ifBlank { null })
                        showRejectDialog = false
                    },
                    modifier = Modifier.testTag("confirm_reject_button"),
                ) {
                    Text("Not a Duplicate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    zoomPhoto?.let { (code, url) ->
        AlertDialog(
            onDismissRequest = { zoomPhoto = null },
            title = { Text("Photo — $code") },
            text = {
                AsyncImage(
                    model = url,
                    contentDescription = "Zoomed photo for $code",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = { zoomPhoto = null }) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Close")
                }
            },
        )
    }
}
