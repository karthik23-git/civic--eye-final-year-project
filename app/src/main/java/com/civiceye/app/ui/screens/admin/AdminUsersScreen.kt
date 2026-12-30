package com.civiceye.app.ui.screens.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.CreateUserRequest
import com.civiceye.app.data.models.UserAccount
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.ui.components.UserListItem
import com.civiceye.app.viewmodel.AdminUsersViewModel

/**
 * Module 12 Screen 2: Admin User Management.
 * Supports search, role & active filters, add officer/worker, user detail dialog,
 * activate/deactivate with mandatory reason, and one-time temporary password reset with copy button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminUsersScreen(
    viewModel: AdminUsersViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedUser by remember { mutableStateOf<UserAccount?>(null) }
    var deactivateReason by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.load(resetPage = true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("User Management") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_users_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("admin_add_user_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add user")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.search,
                onValueChange = viewModel::updateSearch,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("Search name, email, or phone") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("admin_users_search"),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(selected = state.roleFilter == null, onClick = { viewModel.selectRole(null) }, label = { Text("All roles") })
                }
                items(UserRole.entries) { role ->
                    FilterChip(
                        selected = state.roleFilter == role.apiValue,
                        onClick = { viewModel.selectRole(if (state.roleFilter == role.apiValue) null else role.apiValue) },
                        label = { Text(role.displayName) },
                    )
                }
                item {
                    FilterChip(
                        selected = state.activeFilter == false,
                        onClick = { viewModel.selectActive(if (state.activeFilter == false) null else false) },
                        label = { Text("Inactive") },
                    )
                }
            }

            state.errorMessage?.let {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(it, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                }
            }
            state.message?.let {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(it, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                }
            }

            if (state.isLoading && state.users.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.users, key = { it.id }) { u ->
                        UserListItem(
                            user = u,
                            onClick = {
                                deactivateReason = ""
                                selectedUser = u
                            },
                        )
                    }
                    if (state.hasMore) {
                        item {
                            OutlinedButton(onClick = { viewModel.load(resetPage = false) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Load more")
                            }
                        }
                    }
                }
            }
        }
    }

    // One-time temporary password dialog (never stored in app)
    state.resetResult?.let { res ->
        AlertDialog(
            onDismissRequest = viewModel::clearResetResult,
            title = { Text("Temporary Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Shown once only. The user must change this password at next login.", style = MaterialTheme.typography.bodySmall)
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(res.temporaryPassword, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Temp Password", res.temporaryPassword))
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy temporary password")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = viewModel::clearResetResult) { Text("Done") }
            },
        )
    }

    // User detail / status / reset password dialog
    selectedUser?.let { u ->
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text(u.fullName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${u.email} · ${u.phone}", style = MaterialTheme.typography.bodySmall)
                    Text("Role: ${u.userRole.displayName} · Status: ${if (u.isActive) "Active" else "Inactive"}", style = MaterialTheme.typography.bodySmall)
                    u.departmentName?.let { Text("Department: $it", style = MaterialTheme.typography.bodySmall) }
                    OutlinedTextField(
                        value = deactivateReason,
                        onValueChange = { deactivateReason = it },
                        label = { Text("Reason for status change (min 5 chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            viewModel.resetPassword(u.id)
                            selectedUser = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Reset Password")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedUser = null }) { Text("Close") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setUserStatus(u.id, !u.isActive, deactivateReason) {
                            selectedUser = null
                        }
                    },
                ) {
                    Text(if (u.isActive) "Deactivate" else "Activate")
                }
            },
        )
    }

    // Create officer/worker dialog
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var tempPass by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(UserRole.OFFICER) }
        var deptId by remember { mutableStateOf(state.departments.firstOrNull()?.id.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Add Officer / Worker") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Full name") }, singleLine = true)
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("Phone (10 digits)") }, singleLine = true)
                    OutlinedTextField(tempPass, { tempPass = it }, label = { Text("Temporary password (8+ chars)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = role == UserRole.OFFICER, onClick = { role = UserRole.OFFICER }, label = { Text("Officer") })
                        FilterChip(selected = role == UserRole.WORKER, onClick = { role = UserRole.WORKER }, label = { Text("Worker") })
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.departments) { d ->
                            FilterChip(selected = deptId == d.id, onClick = { deptId = d.id }, label = { Text(d.name) })
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    enabled = !state.isSubmitting,
                    onClick = {
                        viewModel.createUser(
                            CreateUserRequest(name, email, phone, role.apiValue, deptId.ifBlank { null }, tempPass),
                        ) { showCreateDialog = false }
                    },
                ) { Text("Create") }
            },
        )
    }
}
