package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.civiceye.app.ui.components.AppTextField
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.LoadingButton
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.viewmodel.ResetPasswordUiState

/**
 * Reset Password screen: enter the 6-digit reset code and choose a new password.
 */
@Composable
fun ResetPasswordScreen(
    uiState: ResetPasswordUiState,
    onResetCodeChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onToggleNewPasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("reset_password_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(title = "Reset Password", onBackClick = onBackClick)
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
            ) {
                Text(
                    text = "Set a new password",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (uiState.identifier.isNotBlank()) {
                        "Enter the 6-digit code sent to ${uiState.identifier}."
                    } else {
                        "Enter your 6-digit reset code and create a new password."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(18.dp))

                if (!uiState.infoMessage.isNullOrBlank()) {
                    StatusBanner(message = uiState.infoMessage, type = BannerType.INFO)
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if (!uiState.generalError.isNullOrBlank()) {
                    StatusBanner(message = uiState.generalError, type = BannerType.ERROR)
                    Spacer(modifier = Modifier.height(14.dp))
                }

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
                        AppTextField(
                            value = uiState.resetCode,
                            onValueChange = onResetCodeChange,
                            label = "6-Digit Reset Code",
                            placeholder = "123456",
                            leadingIcon = Icons.Rounded.Pin,
                            errorMessage = uiState.resetCodeError,
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            testTag = "reset_code_input",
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
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            testTag = "reset_new_password_input",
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
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    onSubmit()
                                },
                            ),
                            testTag = "reset_confirm_password_input",
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        LoadingButton(
                            text = "Update Password",
                            loadingText = "Updating...",
                            isLoading = uiState.isLoading,
                            onClick = {
                                focusManager.clearFocus()
                                onSubmit()
                            },
                            testTag = "reset_submit_button",
                        )
                    }
                }
            }
        }
    }
}
