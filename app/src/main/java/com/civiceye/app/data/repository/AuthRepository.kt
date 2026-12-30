package com.civiceye.app.data.repository

import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AuthResponse
import com.civiceye.app.data.models.User

/**
 * Abstraction over authentication and profile operations.
 * Hilt provides either [FakeAuthRepository] (when `USE_MOCK_API == true`)
 * or [RemoteAuthRepository] (when `USE_MOCK_API == false`).
 */
interface AuthRepository {
    suspend fun getSavedToken(): String?
    suspend fun getCachedUser(): User?
    suspend fun validateSession(): ApiResult<User>
    suspend fun registerCitizen(
        fullName: String,
        email: String,
        mobile: String,
        district: String,
        password: String,
    ): ApiResult<AuthResponse>
    suspend fun login(identifier: String, password: String): ApiResult<AuthResponse>
    suspend fun forgotPassword(identifier: String): ApiResult<String>
    suspend fun resetPassword(
        identifier: String,
        resetCode: String,
        newPassword: String,
    ): ApiResult<String>
    suspend fun getProfile(): ApiResult<User>
    suspend fun updateProfile(
        fullName: String,
        mobile: String,
        address: String,
        district: String,
    ): ApiResult<User>
    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): ApiResult<String>
    suspend fun logout()
    /** Only used in mock mode to verify the 401 session-expired redirect flow. */
    suspend fun simulateExpiredSession()
}
