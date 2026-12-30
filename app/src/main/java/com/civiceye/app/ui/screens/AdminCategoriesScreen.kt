package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.Department
import com.civiceye.app.ui.components.DepartmentPicker
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.AdminCategoriesUiState

/**
 * Screen 7 (Admin only): Categories and Departments Management.
 * Supports listing, adding, editing category name & linked department, and activating/deactivating
 * categories. Categories used by existing complaints can never be deleted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCategoriesScreen(
    uiState: AdminCategoriesUiState,
    onAddClick: () -> Unit,
    onEditClick: (AdminCategory) -> Unit,
    onToggleActive: (AdminCategory) -> Unit,
    onNameChange: (String) -> Unit,
    onDepartmentSelected: (Department) -> Unit,
    onActiveDialogChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismissDialog: () -> Unit,
    onClearMessage: () -> Unit,
    onBackClick: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.message, uiState.errorMessage) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            onClearMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Categories & Departments") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = CivicTealPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("admin_add_category_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add category")
            }
        },
    ) { innerPadding ->
        if (uiState.isLoading && uiState.categories.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
            return@Scaffold
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("admin_categories_screen"),
        ) {
            if (uiState.errorMessage != null && !uiState.showEditDialog) {
                item("error") {
                    StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
                }
            }
            item("note") {
                Text(
                    text = "Categories used by complaints can be deactivated but never deleted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(uiState.categories, key = { it.id }) { cat ->
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth().testTag("admin_category_card_${cat.id}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Department: ${cat.departmentName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    color = if (cat.isActive) CivicTealContainer else Color(0xFFE5E7EB),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = if (cat.isActive) "Active" else "Inactive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cat.isActive) CivicTealPrimary else Color(0xFF374151),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = "${cat.complaintCount} complaints",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = cat.isActive,
                                onCheckedChange = { onToggleActive(cat) },
                            )
                            IconButton(
                                onClick = { onEditClick(cat) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${cat.name}")
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showEditDialog) {
        AlertDialog(
            onDismissRequest = onDismissDialog,
            title = { Text(if (uiState.editingCategoryId == null) "Add Category" else "Edit Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (uiState.errorMessage != null) {
                        StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
                    }
                    OutlinedTextField(
                        value = uiState.editName,
                        onValueChange = onNameChange,
                        label = { Text("Category name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_category_name_input"),
                    )
                    DepartmentPicker(
                        departments = uiState.departments,
                        selectedDepartmentId = uiState.editDepartmentId,
                        label = "Linked department",
                        onDepartmentSelected = onDepartmentSelected,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Active")
                        Switch(checked = uiState.editIsActive, onCheckedChange = onActiveDialogChange)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onSave,
                    enabled = !uiState.isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_save_category_button"),
                ) {
                    Text(if (uiState.isSaving) "Saving…" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDialog) { Text("Cancel") }
            },
        )
    }
}
