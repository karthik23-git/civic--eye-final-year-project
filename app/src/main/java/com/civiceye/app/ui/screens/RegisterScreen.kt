package com.civiceye.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.civiceye.app.ui.components.AppTextField
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.LoadingButton
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.viewmodel.RegisterUiState

/**
 * Citizen-only registration screen.
 * Notice there is NO role selector — officers and workers are created only by the admin.
 */
@Composable
fun RegisterScreen(
    uiState: RegisterUiState,
    onFullNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onMobileChange: (String) -> Unit,
    onDistrictChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onSubmitRegister: () -> Unit,
    onLoginClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("register_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(title = "Citizen Registration", onBackClick = onBackClick)
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
            ) {
                Text(
                    text = "Create your account",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Registration is for citizens only. Officer and worker accounts are created by an admin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(18.dp))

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
                            value = uiState.fullName,
                            onValueChange = onFullNameChange,
                            label = "Full Name",
                            placeholder = "e.g. Ananya Sharma",
                            leadingIcon = Icons.Rounded.Person,
                            errorMessage = uiState.fullNameError,
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            testTag = "register_name_input",
                        )

                        AppTextField(
                            value = uiState.email,
                            onValueChange = onEmailChange,
                            label = "Email Address",
                            placeholder = "name@example.com",
                            leadingIcon = Icons.Rounded.Email,
                            errorMessage = uiState.emailError,
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            testTag = "register_email_input",
                        )

                        AppTextField(
                            value = uiState.mobile,
                            onValueChange = onMobileChange,
                            label = "Mobile Number (10 digits)",
                            placeholder = "9876543210",
                            leadingIcon = Icons.Rounded.Phone,
                            errorMessage = uiState.mobileError,
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            testTag = "register_mobile_input",
                        )

                        AppTextField(
                            value = uiState.district,
                            onValueChange = onDistrictChange,
                            label = "District",
                            placeholder = "e.g. Bengaluru Urban",
                            leadingIcon = Icons.Rounded.LocationCity,
                            errorMessage = uiState.districtError,
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            testTag = "register_district_input",
                        )

                        AppTextField(
                            value = uiState.password,
                            onValueChange = onPasswordChange,
                            label = "Password",
                            placeholder = "Min 8 chars, letter & number",
                            leadingIcon = Icons.Rounded.Lock,
                            isPassword = true,
                            passwordVisible = uiState.passwordVisible,
                            onTogglePasswordVisibility = onTogglePasswordVisibility,
                            errorMessage = uiState.passwordError,
                            enabled = !uiState.isLoading,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            testTag = "register_password_input",
                        )

                        AppTextField(
                            value = uiState.confirmPassword,
                            onValueChange = onConfirmPasswordChange,
                            label = "Confirm Password",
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
                                    onSubmitRegister()
                                },
                            ),
                            testTag = "register_confirm_password_input",
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        LoadingButton(
                            text = "Create Citizen Account",
                            loadingText = "Creating account...",
                            isLoading = uiState.isLoading,
                            onClick = {
                                focusManager.clearFocus()
                                onSubmitRegister()
                            },
                            testTag = "register_submit_button",
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Already have an account?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = onLoginClick,
                        enabled = !uiState.isLoading,
                    ) {
                        Text(
                            text = "Login",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
