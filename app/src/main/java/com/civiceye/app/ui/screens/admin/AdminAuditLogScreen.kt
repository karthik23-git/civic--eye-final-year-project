package com.civiceye.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civiceye.app.data.models.AuditLogItem
import com.civiceye.app.ui.components.AuditLogRow
import com.civiceye.app.viewmodel.AdminAuditLogViewModel

private val auditEntityFilters = listOf(
    null to "All",
    "user" to "Users",
    "department" to "Departments",
    "permission" to "Permissions",
    "report" to "Reports",
    "settings" to "Settings",
)

/** Screen 8: Immutable searchable Audit Log (no edit or delete actions). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAuditLogScreen(
    viewModel: AdminAuditLogViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedItem by remember { mutableStateOf<AuditLogItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.load(resetPage = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Audit Log") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_audit_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.load(resetPage = true) },
                        modifier = Modifier.testTag("admin_audit_refresh"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh audit log")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.actorSearch,
                onValueChange = { viewModel.updateSearch(it) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text("Search by actor name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("admin_audit_search"),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(auditEntityFilters) { (entityKey, label) ->
                    FilterChip(
                        selected = state.entityFilter == entityKey,
                        onClick = { viewModel.selectEntity(entityKey) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("admin_audit_filter_${entityKey ?: "all"}"),
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.isLoading && state.items.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    state.errorMessage != null && state.items.isEmpty() -> {
                        Text(
                            text = state.errorMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                    state.items.isEmpty() -> {
                        Text(
                            text = "No audit log entries match your filter.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.items, key = { it.id }) { item ->
                                AuditLogRow(
                                    item = item,
                                    onClick = { selectedItem = item },
                                )
                            }
                            if (state.hasMore) {
                                item {
                                    OutlinedButton(
                                        onClick = { viewModel.load(resetPage = false) },
                                        enabled = !state.isLoading,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_audit_load_more"),
                                    ) {
                                        Text(if (state.isLoading) "Loading..." else "Load more")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedItem?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedItem = null },
            title = {
                Text(item.action.replace("_", " ").replaceFirstChar { it.uppercase() })
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("Actor", "${item.actorName} (${item.actorRole})")
                    DetailRow("Entity", "${item.entityType}: ${item.entityId}")
                    DetailRow("Timestamp", item.createdAt.replace("T", " ").take(19))
                    item.ipAddress?.let { DetailRow("IP address", it) }
                    item.oldValue?.let { DetailRow("Previous value", it) }
                    item.newValue?.let { DetailRow("New value", it) }
                    Text(
                        text = "Audit records are read-only and cannot be edited or deleted.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedItem = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
