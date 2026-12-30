package com.civiceye.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.Permission
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.ui.components.PermissionSwitchRow
import com.civiceye.app.utils.AdminRules
import com.civiceye.app.viewmodel.AdminPermissionsViewModel

/** Screen 5: Roles & Permissions — locked mandatory admin rights + warning on removal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPermissionsScreen(
    viewModel: AdminPermissionsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingRemoval by remember { mutableStateOf<Permission?>(null) }

    LaunchedEffect(Unit) {
        viewModel.load(state.selectedRole)
    }

    LaunchedEffect(state.message, state.errorMessage) {
        state.message?.let { snackbarHostState.showSnackbar(it) }
        state.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Roles & Permissions") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_perms_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.load(state.selectedRole) },
                        modifier = Modifier.testTag("admin_perms_refresh"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh permissions")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    listOf(UserRole.ADMIN, UserRole.OFFICER, UserRole.WORKER, UserRole.CITIZEN),
                ) { role ->
                    FilterChip(
                        selected = state.selectedRole == role,
                        onClick = { viewModel.load(role) },
                        label = { Text(role.displayName) },
                        modifier = Modifier.testTag("admin_perm_role_${role.apiValue}"),
                    )
                }
            }

            if (state.selectedRole == UserRole.ADMIN) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Manage Users and Edit System Settings stay locked on for Admin to prevent lockouts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.isLoading && state.allPermissions.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.allPermissions, key = { it.key }) { permission ->
                                val locked = AdminRules.isPermissionLocked(state.selectedRole, permission.key)
                                val checked = locked || permission.key in state.enabledKeys
                                PermissionSwitchRow(
                                    permission = permission,
                                    checked = checked,
                                    locked = locked,
                                    onToggle = { nextChecked ->
                                        if (!nextChecked) {
                                            pendingRemoval = permission
                                        } else {
                                            viewModel.togglePermission(permission.key, true)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRemoval?.let { perm ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text("Remove permission?") },
            text = {
                Text(
                    "Removing \"${perm.label}\" from ${state.selectedRole.displayName} takes effect immediately for all accounts with this role and will be recorded in the Audit Log.",
                    fontWeight = FontWeight.Normal,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.togglePermission(perm.key, false)
                        pendingRemoval = null
                    },
                    modifier = Modifier.testTag("admin_perm_confirm_remove"),
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}
