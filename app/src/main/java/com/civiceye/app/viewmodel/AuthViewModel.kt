package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.api.SessionEventBus
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.User
import com.civiceye.app.data.repository.AuthRepository
import com.civiceye.app.data.repository.TrackingRepository
import com.civiceye.app.utils.Validators
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Navigation events emitted by [AuthViewModel] so screens stay stateless and predictable. */
sealed class AuthNavEvent {
    data object ToWelcome : AuthNavEvent()
    data class ToRoleHome(val user: User) : AuthNavEvent()
    data class ToResetPassword(val identifier: String, val message: String) : AuthNavEvent()
    data class ToLogin(val bannerMessage: String? = null) : AuthNavEvent()
}

data class LoginUiState(
    val identifier: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val identifierError: String? = null,
    val passwordError: String? = null,
    val generalError: String? = null,
    val infoMessage: String? = null,
    val isLoading: Boolean = false,
)

data class RegisterUiState(
    val fullName: String = "",
    val email: String = "",
    val mobile: String = "",
    val district: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val passwordVisible: Boolean = false,
    val confirmPasswordVisible: Boolean = false,
    val fullNameError: String? = null,
    val emailError: String? = null,
    val mobileError: String? = null,
    val districtError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val generalError: String? = null,
    val isLoading: Boolean = false,
)

data class ForgotPasswordUiState(
    val identifier: String = "",
    val identifierError: String? = null,
    val generalError: String? = null,
    val isLoading: Boolean = false,
)

data class ResetPasswordUiState(
    val identifier: String = "",
    val resetCode: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val newPasswordVisible: Boolean = false,
    val confirmPasswordVisible: Boolean = false,
    val resetCodeError: String? = null,
    val newPasswordError: String? = null,
    val confirmPasswordError: String? = null,
    val generalError: String? = null,
    val infoMessage: String? = null,
    val isLoading: Boolean = false,
)

data class SessionUiState(
    val isCheckingSession: Boolean = true,
    val currentUser: User? = null,
)

/**
 * Shared ViewModel managing session state, Splash check, Login, citizen Register,
 * Forgot/Reset Password, Logout, and HTTP 401 session expiration events.
 */
@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val trackingRepository: TrackingRepository,
    private val sessionEventBus: SessionEventBus,
) : ViewModel() {

    private val _sessionState = MutableStateFlow(SessionUiState())
    val sessionState: StateFlow<SessionUiState> = _sessionState.asStateFlow()

    private val _loginState = MutableStateFlow(LoginUiState())
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val _registerState = MutableStateFlow(RegisterUiState())
    val registerState: StateFlow<RegisterUiState> = _registerState.asStateFlow()

    private val _forgotState = MutableStateFlow(ForgotPasswordUiState())
    val forgotState: StateFlow<ForgotPasswordUiState> = _forgotState.asStateFlow()

    private val _resetState = MutableStateFlow(ResetPasswordUiState())
    val resetState: StateFlow<ResetPasswordUiState> = _resetState.asStateFlow()

    private val _navEvents = MutableSharedFlow<AuthNavEvent>(extraBufferCapacity = 1)
    val navEvents: SharedFlow<AuthNavEvent> = _navEvents.asSharedFlow()

    init {
        observeSessionExpiry()
        checkExistingSession()
    }

    private fun observeSessionExpiry() {
        viewModelScope.launch {
            sessionEventBus.sessionExpired.collect { message ->
                trackingRepository.clearSessionDataAndUnregisterDevice()
                _sessionState.value = SessionUiState(isCheckingSession = false, currentUser = null)
                _loginState.update {
                    it.copy(
                        password = "",
                        generalError = message,
                        infoMessage = null,
                        isLoading = false,
                    )
                }
                _navEvents.emit(AuthNavEvent.ToLogin(bannerMessage = message))
            }
        }
    }

    /** Called on Splash launch: verifies saved encrypted token before routing. */
    fun checkExistingSession() {
        viewModelScope.launch {
            _sessionState.update { it.copy(isCheckingSession = true) }
            when (val result = authRepository.validateSession()) {
                is ApiResult.Success -> {
                    _sessionState.value = SessionUiState(
                        isCheckingSession = false,
                        currentUser = result.data,
                    )
                    trackingRepository.registerDeviceToken()
                    trackingRepository.refreshNotifications()
                    _navEvents.emit(AuthNavEvent.ToRoleHome(result.data))
                }
                is ApiResult.Error -> {
                    _sessionState.value = SessionUiState(
                        isCheckingSession = false,
                        currentUser = null,
                    )
                    _navEvents.emit(AuthNavEvent.ToWelcome)
                }
            }
        }
    }

    /** Keeps session user in sync after profile edits. */
    fun onUserUpdated(updatedUser: User) {
        _sessionState.update { it.copy(currentUser = updatedUser) }
    }

    // ---- Login actions ----

    fun onLoginIdentifierChange(value: String) {
        _loginState.update {
            it.copy(identifier = value, identifierError = null, generalError = null, infoMessage = null)
        }
    }

    fun onLoginPasswordChange(value: String) {
        _loginState.update {
            it.copy(password = value, passwordError = null, generalError = null, infoMessage = null)
        }
    }

    fun toggleLoginPasswordVisibility() {
        _loginState.update { it.copy(passwordVisible = !it.passwordVisible) }
    }

    fun fillDemoCredentials(identifier: String, password: String) {
        _loginState.update {
            it.copy(
                identifier = identifier,
                password = password,
                identifierError = null,
                passwordError = null,
                generalError = null,
                infoMessage = null,
            )
        }
    }

    fun submitLogin() {
        val current = _loginState.value
        val identifierErr = Validators.validateIdentifier(current.identifier)
        val passwordErr = if (current.password.isEmpty()) "Password is required." else null

        if (identifierErr != null || passwordErr != null) {
            _loginState.update {
                it.copy(identifierError = identifierErr, passwordError = passwordErr)
            }
            return
        }

        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, generalError = null, infoMessage = null) }
            when (val result = authRepository.login(current.identifier, current.password)) {
                is ApiResult.Success -> {
                    _sessionState.value = SessionUiState(
                        isCheckingSession = false,
                        currentUser = result.data.user,
                    )
                    trackingRepository.registerDeviceToken()
                    trackingRepository.refreshNotifications()
                    _loginState.value = LoginUiState()
                    _navEvents.emit(AuthNavEvent.ToRoleHome(result.data.user))
                }
                is ApiResult.Error -> {
                    _loginState.update {
                        it.copy(isLoading = false, generalError = result.message)
                    }
                }
            }
        }
    }

    // ---- Register actions (citizen only) ----

    fun onRegisterFullNameChange(value: String) {
        _registerState.update { it.copy(fullName = value, fullNameError = null, generalError = null) }
    }

    fun onRegisterEmailChange(value: String) {
        _registerState.update { it.copy(email = value, emailError = null, generalError = null) }
    }

    fun onRegisterMobileChange(value: String) {
        val filtered = value.filter { it.isDigit() }.take(10)
        _registerState.update { it.copy(mobile = filtered, mobileError = null, generalError = null) }
    }

    fun onRegisterDistrictChange(value: String) {
        _registerState.update { it.copy(district = value, districtError = null, generalError = null) }
    }

    fun onRegisterPasswordChange(value: String) {
        _registerState.update { it.copy(password = value, passwordError = null, generalError = null) }
    }

    fun onRegisterConfirmPasswordChange(value: String) {
        _registerState.update {
            it.copy(confirmPassword = value, confirmPasswordError = null, generalError = null)
        }
    }

    fun toggleRegisterPasswordVisibility() {
        _registerState.update { it.copy(passwordVisible = !it.passwordVisible) }
    }

    fun toggleRegisterConfirmPasswordVisibility() {
        _registerState.update { it.copy(confirmPasswordVisible = !it.confirmPasswordVisible) }
    }

    fun submitRegister() {
        val s = _registerState.value
        val fullNameErr = Validators.validateFullName(s.fullName)
        val emailErr = Validators.validateEmail(s.email)
        val mobileErr = Validators.validateIndianMobile(s.mobile)
        val districtErr = Validators.validateDistrict(s.district)
        val passwordErr = Validators.validatePassword(s.password)
        val confirmErr = Validators.validateConfirmPassword(s.password, s.confirmPassword)

        val hasErrors = listOf(
            fullNameErr, emailErr, mobileErr, districtErr, passwordErr, confirmErr,
        ).any { it != null }

        if (hasErrors) {
            _registerState.update {
                it.copy(
                    fullNameError = fullNameErr,
                    emailError = emailErr,
                    mobileError = mobileErr,
                    districtError = districtErr,
                    passwordError = passwordErr,
                    confirmPasswordError = confirmErr,
                )
            }
            return
        }

        viewModelScope.launch {
            _registerState.update { it.copy(isLoading = true, generalError = null) }
            when (
                val result = authRepository.registerCitizen(
                    fullName = s.fullName,
                    email = s.email,
                    mobile = s.mobile,
                    district = s.district,
                    password = s.password,
                )
            ) {
                is ApiResult.Success -> {
                    _sessionState.value = SessionUiState(
                        isCheckingSession = false,
                        currentUser = result.data.user,
                    )
                    trackingRepository.registerDeviceToken()
                    _registerState.value = RegisterUiState()
                    _navEvents.emit(AuthNavEvent.ToRoleHome(result.data.user))
                }
                is ApiResult.Error -> {
                    _registerState.update {
                        it.copy(isLoading = false, generalError = result.message)
                    }
                }
            }
        }
    }

    // ---- Forgot password actions ----

    fun onForgotIdentifierChange(value: String) {
        _forgotState.update { it.copy(identifier = value, identifierError = null, generalError = null) }
    }

    fun submitForgotPassword() {
        val identifier = _forgotState.value.identifier
        val err = Validators.validateIdentifier(identifier)
        if (err != null) {
            _forgotState.update { it.copy(identifierError = err) }
            return
        }

        viewModelScope.launch {
            _forgotState.update { it.copy(isLoading = true, generalError = null) }
            when (val result = authRepository.forgotPassword(identifier)) {
                is ApiResult.Success -> {
                    _forgotState.update { it.copy(isLoading = false) }
                    _resetState.value = ResetPasswordUiState(
                        identifier = identifier.trim(),
                        infoMessage = result.data,
                    )
                    _navEvents.emit(AuthNavEvent.ToResetPassword(identifier.trim(), result.data))
                }
                is ApiResult.Error -> {
                    _forgotState.update { it.copy(isLoading = false, generalError = result.message) }
                }
            }
        }
    }

    // ---- Reset password actions ----

    fun prepareResetScreen(identifier: String) {
        if (_resetState.value.identifier.isBlank() && identifier.isNotBlank()) {
            _resetState.update { it.copy(identifier = identifier) }
        }
    }

    fun onResetCodeChange(value: String) {
        val digits = value.filter { it.isDigit() }.take(6)
        _resetState.update { it.copy(resetCode = digits, resetCodeError = null, generalError = null) }
    }

    fun onResetNewPasswordChange(value: String) {
        _resetState.update { it.copy(newPassword = value, newPasswordError = null, generalError = null) }
    }

    fun onResetConfirmPasswordChange(value: String) {
        _resetState.update {
            it.copy(confirmPassword = value, confirmPasswordError = null, generalError = null)
        }
    }

    fun toggleResetNewPasswordVisibility() {
        _resetState.update { it.copy(newPasswordVisible = !it.newPasswordVisible) }
    }

    fun toggleResetConfirmPasswordVisibility() {
        _resetState.update { it.copy(confirmPasswordVisible = !it.confirmPasswordVisible) }
    }

    fun submitResetPassword() {
        val s = _resetState.value
        val codeErr = Validators.validateResetCode(s.resetCode)
        val newPassErr = Validators.validatePassword(s.newPassword)
        val confirmErr = Validators.validateConfirmPassword(s.newPassword, s.confirmPassword)

        if (codeErr != null || newPassErr != null || confirmErr != null) {
            _resetState.update {
                it.copy(
                    resetCodeError = codeErr,
                    newPasswordError = newPassErr,
                    confirmPasswordError = confirmErr,
                )
            }
            return
        }

        viewModelScope.launch {
            _resetState.update { it.copy(isLoading = true, generalError = null) }
            when (val result = authRepository.resetPassword(s.identifier, s.resetCode, s.newPassword)) {
                is ApiResult.Success -> {
                    _resetState.value = ResetPasswordUiState()
                    _loginState.update {
                        it.copy(
                            identifier = s.identifier,
                            password = "",
                            generalError = null,
                            infoMessage = result.data,
                        )
                    }
                    _navEvents.emit(AuthNavEvent.ToLogin(bannerMessage = result.data))
                }
                is ApiResult.Error -> {
                    _resetState.update { it.copy(isLoading = false, generalError = result.message) }
                }
            }
        }
    }

    // ---- Session actions ----

    fun logout() {
        viewModelScope.launch {
            trackingRepository.clearSessionDataAndUnregisterDevice()
            authRepository.logout()
            _sessionState.value = SessionUiState(isCheckingSession = false, currentUser = null)
            _loginState.value = LoginUiState(infoMessage = "You have been signed out.")
            _navEvents.emit(AuthNavEvent.ToWelcome)
        }
    }

    fun simulateExpiredSession() {
        viewModelScope.launch {
            authRepository.simulateExpiredSession()
        }
    }
}
