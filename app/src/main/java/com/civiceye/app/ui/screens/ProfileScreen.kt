package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.NotificationPreferences
import com.civiceye.app.data.models.User
import com.civiceye.app.ui.components.AppTextField
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.LoadingButton
import com.civiceye.app.ui.components.RoleBadge
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.ProfileUiState
import com.example.BuildConfig

/**
 * Profile screen allowing users to:
 * - View role & email (read-only)
 * - Edit name, mobile, address, and district (PUT /api/users/profile)
 * - Change password (PUT /api/users/change-password)
 * - Logout with a confirmation dialog
 */
@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    onLoadProfile: () -> Unit,
    onFullNameChange: (String) -> Unit,
    onMobileChange: (String) -> Unit,
    onAddressChange: (String) -> Unit,
    onDistrictChange: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onToggleCurrentPasswordVisibility: () -> Unit,
    onToggleNewPasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onChangePassword: () -> Unit,
    onLogoutConfirmed: () -> Unit,
    notificationPrefs: NotificationPreferences = NotificationPreferences(),
    hasNotificationPermission: Boolean = true,
    testNotificationMessage: String? = null,
    onUpdateNotificationPrefs: (NotificationPreferences) -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    unsyncedUploadCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var showLogoutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onLoadProfile()
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = {
                Text(
                    if (unsyncedUploadCount > 0) {
                        "Unsynced uploads pending"
                    } else {
                        "Logout from CivicEye?"
                    },
                )
            },
            text = {
                Text(
                    if (unsyncedUploadCount > 0) {
                        "You have $unsyncedUploadCount unsynced field update(s) or repair photo(s) waiting for internet. " +
                            "Logging out now will clear local cache and you may lose them. Cancel to wait for sync, or logout anyway."
                    } else {
                        "Your saved session token will be cleared from this device. You will need to sign in again."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        onLogoutConfirmed()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_logout_button"),
                ) {
                    Text("Logout")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("profile_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProfileHeaderCard(
                user = uiState.user,
                isLoading = uiState.isLoadingProfile,
            )

            // ---- Edit Profile Details Card ----
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Personal Details",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    if (!uiState.profileError.isNullOrBlank()) {
                        StatusBanner(message = uiState.profileError, type = BannerType.ERROR)
                    }
                    if (!uiState.profileSuccess.isNullOrBlank()) {
                        StatusBanner(message = uiState.profileSuccess, type = BannerType.SUCCESS)
                    }

                    AppTextField(
                        value = uiState.fullName,
                        onValueChange = onFullNameChange,
                        label = "Full Name",
                        leadingIcon = Icons.Rounded.Person,
                        errorMessage = uiState.fullNameError,
                        enabled = !uiState.isSavingProfile,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                        testTag = "profile_name_input",
                    )

                    AppTextField(
                        value = uiState.user?.email.orEmpty(),
                        onValueChange = {},
                        label = "Email (read-only)",
                        leadingIcon = Icons.Rounded.Email,
                        enabled = false,
                        readOnly = true,
                    )

                    AppTextField(
                        value = uiState.mobile,
                        onValueChange = onMobileChange,
                        label = "Phone Number",
                        leadingIcon = Icons.Rounded.Phone,
                        errorMessage = uiState.mobileError,
                        enabled = !uiState.isSavingProfile,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                        testTag = "profile_mobile_input",
                    )

                    AppTextField(
                        value = uiState.address,
                        onValueChange = onAddressChange,
                        label = "Address",
                        placeholder = "House no., street, landmark",
                        leadingIcon = Icons.Rounded.Home,
                        enabled = !uiState.isSavingProfile,
                        singleLine = false,
                        maxLines = 3,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                        testTag = "profile_address_input",
                    )

                    AppTextField(
                        value = uiState.district,
                        onValueChange = onDistrictChange,
                        label = "District",
                        leadingIcon = Icons.Rounded.LocationCity,
                        errorMessage = uiState.districtError,
                        enabled = !uiState.isSavingProfile,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                onSaveProfile()
                            },
                        ),
                        testTag = "profile_district_input",
                    )

                    LoadingButton(
                        text = "Save Changes",
                        loadingText = "Saving...",
                        isLoading = uiState.isSavingProfile,
                        onClick = {
                            focusManager.clearFocus()
                            onSaveProfile()
                        },
                        testTag = "profile_save_button",
                    )
                }
            }

            // ---- Change Password Card ----
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Change Password",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    if (!uiState.passwordError.isNullOrBlank()) {
                        StatusBanner(message = uiState.passwordError, type = BannerType.ERROR)
                    }
                    if (!uiState.passwordSuccess.isNullOrBlank()) {
                        StatusBanner(message = uiState.passwordSuccess, type = BannerType.SUCCESS)
                    }

                    AppTextField(
                        value = uiState.currentPassword,
                        onValueChange = onCurrentPasswordChange,
                        label = "Current Password",
                        leadingIcon = Icons.Rounded.Lock,
                        isPassword = true,
                        passwordVisible = uiState.currentPasswordVisible,
                        onTogglePasswordVisibility = onToggleCurrentPasswordVisibility,
                        errorMessage = uiState.currentPasswordError,
                        enabled = !uiState.isChangingPassword,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                        testTag = "profile_current_password_input",
                    )

                    AppTextField(
                        value = uiState.newPassword,
                        onValueChange = onNewPasswordChange,
                        label = "New Password",
                        placeholder = "Min 8 chars, letter & number",
                        leadingIcon = Icons.Rounded.Lock,
                        isPassword = true,
                        passwordVisible = uiState.newPasswordVisible,
                        onTogglePasswordVisibility = onToggleNewPasswordVisibility,
                        errorMessage = uiState.newPasswordError,
                        enabled = !uiState.isChangingPassword,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                        testTag = "profile_new_password_input",
                    )

                    AppTextField(
                        value = uiState.confirmPassword,
                        onValueChange = onConfirmPasswordChange,
                        label = "Confirm New Password",
                        leadingIcon = Icons.Rounded.Lock,
                        isPassword = true,
                        passwordVisible = uiState.confirmPasswordVisible,
                        onTogglePasswordVisibility = onToggleConfirmPasswordVisibility,
                        errorMessage = uiState.confirmPasswordError,
                        enabled = !uiState.isChangingPassword,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                onChangePassword()
                            },
                        ),
                        testTag = "profile_confirm_password_input",
                    )

                    LoadingButton(
                        text = "Update Password",
                        loadingText = "Updating...",
                        isLoading = uiState.isChangingPassword,
                        onClick = {
                            focusManager.clearFocus()
                            onChangePassword()
                        },
                        testTag = "profile_change_password_button",
                    )
                }
            }

            // ---- Notification Settings Card (Module 8) ----
            NotificationSettingsCard(
                prefs = notificationPrefs,
                hasPermission = hasNotificationPermission,
                testMessage = testNotificationMessage,
                onUpdatePrefs = onUpdateNotificationPrefs,
                onSendTestNotification = onSendTestNotification,
            )

            // ---- Logout Card ----
            OutlinedButton(
                onClick = { showLogoutDialog = true },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("profile_logout_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Logout",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ProfileHeaderCard(
    user: User?,
    isLoading: Boolean,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = CivicTealContainer,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading && user == null) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = CivicTealPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        val initials = user?.fullName
                            ?.trim()
                            ?.split(" ")
                            ?.filter { it.isNotBlank() }
                            ?.take(2)
                            ?.joinToString("") { it.first().uppercase() }
                            .orEmpty()
                        Text(
                            text = initials.ifEmpty { "CE" },
                            style = MaterialTheme.typography.titleLarge,
                            color = CivicTealPrimary,
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = user?.fullName ?: "Loading profile...",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = user?.email.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (user != null) {
                    RoleBadge(role = user.userRole)
                }
            }
        }
    }
}

@Composable
private fun NotificationSettingsCard(
    prefs: NotificationPreferences,
    hasPermission: Boolean,
    testMessage: String?,
    onUpdatePrefs: (NotificationPreferences) -> Unit,
    onSendTestNotification: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification_settings_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = CivicTealPrimary,
                )
                Text(
                    text = "Notification Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (!hasPermission) {
                StatusBanner(
                    message = "Device notifications are turned off. You will still receive alerts inside the Notification Centre.",
                    type = BannerType.INFO,
                )
            }
            if (!testMessage.isNullOrBlank()) {
                StatusBanner(message = testMessage, type = BannerType.SUCCESS)
            }

            PreferenceToggleRow(
                label = "Push Notifications",
                subtitle = "Master switch for all complaint alerts",
                checked = prefs.pushEnabled,
                onCheckedChange = { onUpdatePrefs(prefs.copy(pushEnabled = it)) },
                testTag = "notif_master_toggle",
            )
            HorizontalDivider()
            PreferenceToggleRow(
                label = "Status Updates",
                subtitle = "Review, assignment, and in-progress alerts",
                checked = prefs.statusChangedEnabled,
                enabled = prefs.pushEnabled,
                onCheckedChange = { onUpdatePrefs(prefs.copy(statusChangedEnabled = it)) },
            )
            PreferenceToggleRow(
                label = "Repair Completed",
                subtitle = "High-priority alerts when work is finished",
                checked = prefs.repairCompletedEnabled,
                enabled = prefs.pushEnabled,
                onCheckedChange = { onUpdatePrefs(prefs.copy(repairCompletedEnabled = it)) },
            )
            PreferenceToggleRow(
                label = "Complaint Rejected",
                subtitle = "Alerts with rejection reason",
                checked = prefs.complaintRejectedEnabled,
                enabled = prefs.pushEnabled,
                onCheckedChange = { onUpdatePrefs(prefs.copy(complaintRejectedEnabled = it)) },
            )
            PreferenceToggleRow(
                label = "Reopen Updates",
                subtitle = "Accepted or rejected reopen requests",
                checked = prefs.reopenUpdateEnabled,
                enabled = prefs.pushEnabled,
                onCheckedChange = { onUpdatePrefs(prefs.copy(reopenUpdateEnabled = it)) },
            )
            PreferenceToggleRow(
                label = "Deadline Alerts",
                subtitle = "Upcoming SLA reminders (placeholder)",
                checked = prefs.deadlineAlertEnabled,
                enabled = prefs.pushEnabled,
                onCheckedChange = { onUpdatePrefs(prefs.copy(deadlineAlertEnabled = it)) },
            )

            if (BuildConfig.DEBUG) {
                OutlinedButton(
                    onClick = onSendTestNotification,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("send_test_notification_button"),
                ) {
                    Text("Send test notification (Debug)")
                }
            }
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}
