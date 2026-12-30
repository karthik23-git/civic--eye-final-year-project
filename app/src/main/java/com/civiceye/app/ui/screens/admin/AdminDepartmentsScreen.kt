package com.civiceye.app.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.AdminDepartment
import com.civiceye.app.utils.AdminRules
import com.civiceye.app.viewmodel.AdminDepartmentsViewModel

/** Screen 3: Department Management — add, edit, and safely deactivate departments. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDepartmentsScreen(
    viewModel: AdminDepartmentsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingDept by remember { mutableStateOf<AdminDepartment?>(null) }
    var statusTarget by remember { mutableStateOf<AdminDepartment?>(null) }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    LaunchedEffect(state.message, state.errorMessage) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Departments") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_depts_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.load() }, modifier = Modifier.testTag("admin_depts_refresh")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh departments")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("admin_depts_add_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add department")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                state.isLoading && state.departments.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                state.departments.isEmpty() -> {
                    Text(
                        text = "No departments found.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.departments, key = { it.id }) { dept ->
                            AdminDepartmentCard(
                                department = dept,
                                onEdit = { editingDept = dept },
                                onToggleStatus = { statusTarget = dept },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        DepartmentFormDialog(
            title = "Add Department",
            initialName = "",
            initialDescription = "",
            confirmLabel = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc ->
                viewModel.create(name, desc)
                showCreateDialog = false
            },
        )
    }

    editingDept?.let { dept ->
        DepartmentFormDialog(
            title = "Edit Department",
            initialName = dept.name,
            initialDescription = dept.description,
            confirmLabel = "Save",
            onDismiss = { editingDept = null },
            onConfirm = { name, desc ->
                viewModel.update(dept.id, name, desc)
                editingDept = null
            },
        )
    }

    statusTarget?.let { dept ->
        val deactivate = dept.isActive
        val blockedReason = if (deactivate) {
            AdminRules.validateDepartmentDeactivation(dept.openComplaintCount)
        } else {
            null
        }
        AlertDialog(
            onDismissRequest = { statusTarget = null },
            title = {
                Text(if (deactivate) "Deactivate ${dept.name}?" else "Reactivate ${dept.name}?")
            },
            text = {
                Text(
                    blockedReason ?: if (deactivate) {
                        "No open complaints remain. Deactivating hides this department from new assignments."
                    } else {
                        "Reactivating allows officers and complaints to be routed here again."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setStatus(dept.id, !dept.isActive)
                        statusTarget = null
                    },
                    enabled = blockedReason == null,
                    modifier = Modifier.testTag("admin_dept_confirm_status"),
                ) {
                    Text(if (deactivate) "Deactivate" else "Reactivate")
                }
            },
            dismissButton = {
                TextButton(onClick = { statusTarget = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun AdminDepartmentCard(
    department: AdminDepartment,
    onEdit: () -> Unit,
    onToggleStatus: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_dept_card_${department.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Business,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = department.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (department.isActive) Color(0xFFE4F4EE) else Color(0xFFFCE8E6),
                    contentColor = if (department.isActive) Color(0xFF1B7F5C) else Color(0xFFB3261E),
                ) {
                    Text(
                        text = if (department.isActive) "Active" else "Inactive",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            if (department.description.isNotBlank()) {
                Text(
                    text = department.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatChip("Officers", department.officerCount)
                StatChip("Workers", department.workerCount)
                StatChip("Total", department.complaintCount)
                StatChip(
                    "Open",
                    department.openComplaintCount,
                    highlight = department.openComplaintCount > 0,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_dept_edit_${department.id}"),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
                OutlinedButton(
                    onClick = onToggleStatus,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_dept_status_${department.id}"),
                ) {
                    Icon(
                        imageVector = if (department.isActive) Icons.Rounded.Block else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (department.isActive) "Deactivate" else "Reactivate")
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: Int, highlight: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) Color(0xFFFFF3DF) else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (highlight) Color(0xFF9A5B00) else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DepartmentFormDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    val valid = name.trim().length >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Department name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_dept_name_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("admin_dept_desc_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), description.trim()) },
                enabled = valid,
                modifier = Modifier.testTag("admin_dept_save_button"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
