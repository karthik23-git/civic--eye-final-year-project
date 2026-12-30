package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.User
import com.civiceye.app.data.repository.AuthRepository
import com.civiceye.app.utils.Validators
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val isLoadingProfile: Boolean = false,
    val user: User? = null,
    val fullName: String = "",
    val mobile: String = "",
    val address: String = "",
    val district: String = "",
    val fullNameError: String? = null,
    val mobileError: String? = null,
    val districtError: String? = null,
    val profileError: String? = null,
    val profileSuccess: String? = null,
    val isSavingProfile: Boolean = false,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val currentPasswordVisible: Boolean = false,
    val newPasswordVisible: Boolean = false,
    val confirmPasswordVisible: Boolean = false,
    val currentPasswordError: String? = null,
    val newPasswordError: String? = null,
    val confirmPasswordError: String? = null,
    val passwordError: String? = null,
    val passwordSuccess: String? = null,
    val isChangingPassword: Boolean = false,
)

/**
 * ViewModel for the Profile screen:
 * loads GET /api/users/profile, edits details via PUT /api/users/profile,
 * and updates password via PUT /api/users/change-password.
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    fun loadProfile() {
        viewModelScope.launch {
            val cached = authRepository.getCachedUser()
            if (cached != null) {
                applyUser(cached, isLoading = true)
            } else {
                _uiState.update { it.copy(isLoadingProfile = true) }
            }

            when (val result = authRepository.getProfile()) {
                is ApiResult.Success -> applyUser(result.data, isLoading = false)
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoadingProfile = false, profileError = result.message)
                    }
                }
            }
        }
    }

    private fun applyUser(user: User, isLoading: Boolean) {
        _uiState.update {
            it.copy(
                isLoadingProfile = isLoading,
                user = user,
                fullName = user.fullName,
                mobile = user.mobile,
                address = user.address,
                district = user.district,
                profileError = null,
            )
        }
    }

    fun onFullNameChange(value: String) {
        _uiState.update {
            it.copy(fullName = value, fullNameError = null, profileError = null, profileSuccess = null)
        }
    }

    fun onMobileChange(value: String) {
        val digits = value.filter { it.isDigit() }.take(10)
        _uiState.update {
            it.copy(mobile = digits, mobileError = null, profileError = null, profileSuccess = null)
        }
    }

    fun onAddressChange(value: String) {
        _uiState.update { it.copy(address = value, profileError = null, profileSuccess = null) }
    }

    fun onDistrictChange(value: String) {
        _uiState.update {
            it.copy(district = value, districtError = null, profileError = null, profileSuccess = null)
        }
    }

    fun saveProfile(onSaved: (User) -> Unit) {
        val s = _uiState.value
        val nameErr = Validators.validateFullName(s.fullName)
        val mobileErr = Validators.validateIndianMobile(s.mobile)
        val districtErr = Validators.validateDistrict(s.district)

        if (nameErr != null || mobileErr != null || districtErr != null) {
            _uiState.update {
                it.copy(
                    fullNameError = nameErr,
                    mobileError = mobileErr,
                    districtError = districtErr,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSavingProfile = true, profileError = null, profileSuccess = null)
            }
            when (
                val result = authRepository.updateProfile(
                    fullName = s.fullName,
                    mobile = s.mobile,
                    address = s.address,
                    district = s.district,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            user = result.data,
                            fullName = result.data.fullName,
                            mobile = result.data.mobile,
                            address = result.data.address,
                            district = result.data.district,
                            profileSuccess = "Profile updated successfully.",
                        )
                    }
                    onSaved(result.data)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isSavingProfile = false, profileError = result.message)
                    }
                }
            }
        }
    }

    fun onCurrentPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                currentPassword = value,
                currentPasswordError = null,
                passwordError = null,
                passwordSuccess = null,
            )
        }
    }

    fun onNewPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                newPassword = value,
                newPasswordError = null,
                passwordError = null,
                passwordSuccess = null,
            )
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                confirmPassword = value,
                confirmPasswordError = null,
                passwordError = null,
                passwordSuccess = null,
            )
        }
    }

    fun toggleCurrentPasswordVisibility() {
        _uiState.update { it.copy(currentPasswordVisible = !it.currentPasswordVisible) }
    }

    fun toggleNewPasswordVisibility() {
        _uiState.update { it.copy(newPasswordVisible = !it.newPasswordVisible) }
    }

    fun toggleConfirmPasswordVisibility() {
        _uiState.update { it.copy(confirmPasswordVisible = !it.confirmPasswordVisible) }
    }

    fun changePassword() {
        val s = _uiState.value
        val currentErr = Validators.validateCurrentPassword(s.currentPassword)
        val newErr = Validators.validatePassword(s.newPassword)
        val confirmErr = Validators.validateConfirmPassword(s.newPassword, s.confirmPassword)

        if (currentErr != null || newErr != null || confirmErr != null) {
            _uiState.update {
                it.copy(
                    currentPasswordError = currentErr,
                    newPasswordError = newErr,
                    confirmPasswordError = confirmErr,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isChangingPassword = true, passwordError = null, passwordSuccess = null)
            }
            when (val result = authRepository.changePassword(s.currentPassword, s.newPassword)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isChangingPassword = false,
                            currentPassword = "",
                            newPassword = "",
                            confirmPassword = "",
                            passwordSuccess = result.data,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isChangingPassword = false, passwordError = result.message)
                    }
                }
            }
        }
    }
}
