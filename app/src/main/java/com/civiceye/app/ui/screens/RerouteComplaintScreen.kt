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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.Department
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.DepartmentPicker
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.OfficerReviewUiState

/**
 * Screen 5 (Officer): Reroute Complaint to another department with a mandatory reason.
 * Creates an immutable history record and notifies the receiving department.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RerouteComplaintScreen(
    complaintId: String,
    uiState: OfficerReviewUiState,
    onLoad: (String) -> Unit,
    onDepartmentSelected: (Department) -> Unit,
    onReasonChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCompleted: () -> Unit,
    onBackClick: () -> Unit,
) {
    LaunchedEffect(complaintId) {
        onLoad(complaintId)
    }
    LaunchedEffect(uiState.rerouteCompleted) {
        if (uiState.rerouteCompleted) onCompleted()
    }

    val currentDept = uiState.detail?.complaint?.departmentName.orEmpty()
    val currentDeptId = uiState.detail?.complaint?.departmentId.orEmpty()
    val otherDepartments = uiState.departments.filter { it.id != currentDeptId }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reroute Complaint") },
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
                .testTag("reroute_complaint_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.errorMessage != null) {
                StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
            }

            if (currentDept.isNotBlank()) {
                Text(
                    text = "Currently routed to: $currentDept",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            DepartmentPicker(
                departments = otherDepartments,
                selectedDepartmentId = uiState.rerouteDepartmentId,
                label = "Send to department",
                enabled = !uiState.isBusy && !uiState.isOffline,
                onDepartmentSelected = onDepartmentSelected,
            )

            OutlinedTextField(
                value = uiState.rerouteReason,
                onValueChange = onReasonChange,
                label = { Text("Reason for rerouting (required)") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reroute_reason_input"),
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onSubmit,
                enabled = !uiState.isBusy && !uiState.isOffline,
                colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("reroute_submit_button"),
            ) {
                Text(if (uiState.isBusy) "Rerouting…" else "Reroute Complaint")
            }
        }
    }
}
