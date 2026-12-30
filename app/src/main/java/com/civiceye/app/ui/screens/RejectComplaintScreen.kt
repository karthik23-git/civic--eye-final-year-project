package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.RejectionReason
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.RejectReasonPicker
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.viewmodel.OfficerReviewUiState

/**
 * Screen 4 (Officer): Reject Complaint.
 * Requires a rejection reason key; remarks are mandatory when reason is "other".
 * Shows a clear warning confirmation dialog that the citizen will be notified with the reason.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RejectComplaintScreen(
    complaintId: String,
    uiState: OfficerReviewUiState,
    onLoad: (String) -> Unit,
    onReasonSelected: (RejectionReason) -> Unit,
    onRemarksChange: (String) -> Unit,
    onSubmitClick: () -> Unit,
    onConfirmReject: () -> Unit,
    onDismissConfirm: () -> Unit,
    onCompleted: () -> Unit,
    onBackClick: () -> Unit,
) {
    LaunchedEffect(complaintId) {
        onLoad(complaintId)
    }
    LaunchedEffect(uiState.rejectCompleted) {
        if (uiState.rejectCompleted) onCompleted()
    }

    val remarksRequired = uiState.rejectReason == RejectionReason.OTHER

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reject Complaint") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("reject_complaint_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StatusBanner(
                message = "The citizen will receive a notification explaining this rejection reason.",
                type = BannerType.INFO,
            )

            if (uiState.errorMessage != null) {
                StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
            }

            Text(
                text = "Select a rejection reason (required)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            RejectReasonPicker(
                selectedReason = uiState.rejectReason,
                onSelect = onReasonSelected,
            )

            OutlinedTextField(
                value = uiState.rejectRemarks,
                onValueChange = onRemarksChange,
                label = { Text(if (remarksRequired) "Remarks (required for 'Other')" else "Remarks (optional)") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reject_remarks_input"),
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onSubmitClick,
                enabled = !uiState.isBusy && !uiState.isOffline,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D), contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("reject_submit_button"),
            ) {
                Text(if (uiState.isBusy) "Rejecting…" else "Reject Complaint")
            }
        }
    }

    if (uiState.showRejectConfirmDialog) {
        AlertDialog(
            onDismissRequest = onDismissConfirm,
            title = { Text("Confirm Rejection") },
            text = {
                Text(
                    "Are you sure? The citizen will be notified with the reason '${uiState.rejectReason?.label}'. A rejected complaint can only be reopened if the citizen submits a new reopen request.",
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmReject,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D), contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_reject_button"),
                ) {
                    Text("Yes, Reject")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissConfirm) {
                    Text("Cancel")
                }
            },
        )
    }
}
