package com.civiceye.app.data.repository

import com.civiceye.app.data.api.AuthApiService
import com.civiceye.app.data.api.SessionEventBus
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorResponse
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AuthResponse
import com.civiceye.app.data.models.ChangePasswordRequest
import com.civiceye.app.data.models.ForgotPasswordRequest
import com.civiceye.app.data.models.LoginRequest
import com.civiceye.app.data.models.RegisterRequest
import com.civiceye.app.data.models.ResetPasswordRequest
import com.civiceye.app.data.models.UpdateProfileRequest
import com.civiceye.app.data.models.User
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.Moshi
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production implementation backed by Retrofit + the FastAPI backend.
 * Maps HTTP codes and network exceptions into friendly UI messages.
 */
@Singleton
class RemoteAuthRepository @Inject constructor(
    private val apiService: AuthApiService,
    private val tokenStorage: SecureTokenStorage,
    private val networkUtils: NetworkUtils,
    private val sessionEventBus: SessionEventBus,
    moshi: Moshi,
) : AuthRepository {

    private val errorAdapter = moshi.adapter(ApiErrorResponse::class.java)

    override suspend fun getSavedToken(): String? = tokenStorage.getToken()

    override suspend fun getCachedUser(): User? = tokenStorage.getUser()

    override suspend fun validateSession(): ApiResult<User> {
        val token = tokenStorage.getToken()
        if (token.isNullOrBlank()) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "No active session.")
        }
        return when (val result = safeApiCall(isProtected = true) { apiService.getCurrentUser() }) {
            is ApiResult.Success -> {
                tokenStorage.saveUser(result.data)
                result
            }
            is ApiResult.Error -> {
                if (result.type == ApiErrorType.UNAUTHORIZED) {
                    tokenStorage.clear()
                }
                result
            }
        }
    }

    override suspend fun registerCitizen(
        fullName: String,
        email: String,
        mobile: String,
        district: String,
        password: String,
    ): ApiResult<AuthResponse> {
        val request = RegisterRequest(
            fullName = fullName.trim(),
            email = email.trim().lowercase(),
            mobile = mobile.trim(),
            district = district.trim(),
            password = password,
        )
        return when (val result = safeApiCall(isProtected = false) { apiService.register(request) }) {
            is ApiResult.Success -> {
                tokenStorage.saveSession(result.data.accessToken, result.data.user)
                result
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun login(identifier: String, password: String): ApiResult<AuthResponse> {
        val request = LoginRequest(
            identifier = identifier.trim(),
            password = password,
        )
        return when (val result = safeApiCall(isProtected = false) { apiService.login(request) }) {
            is ApiResult.Success -> {
                tokenStorage.saveSession(result.data.accessToken, result.data.user)
                result
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun forgotPassword(identifier: String): ApiResult<String> {
        val request = ForgotPasswordRequest(identifier = identifier.trim())
        return when (val result = safeApiCall(isProtected = false) { apiService.forgotPassword(request) }) {
            is ApiResult.Success -> ApiResult.Success(result.data.message)
            is ApiResult.Error -> result
        }
    }

    override suspend fun resetPassword(
        identifier: String,
        resetCode: String,
        newPassword: String,
    ): ApiResult<String> {
        val request = ResetPasswordRequest(
            identifier = identifier.trim(),
            resetCode = resetCode.trim(),
            newPassword = newPassword,
        )
        return when (val result = safeApiCall(isProtected = false) { apiService.resetPassword(request) }) {
            is ApiResult.Success -> ApiResult.Success(result.data.message)
            is ApiResult.Error -> result
        }
    }

    override suspend fun getProfile(): ApiResult<User> {
        return when (val result = safeApiCall(isProtected = true) { apiService.getProfile() }) {
            is ApiResult.Success -> {
                tokenStorage.saveUser(result.data)
                result
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun updateProfile(
        fullName: String,
        mobile: String,
        address: String,
        district: String,
    ): ApiResult<User> {
        val request = UpdateProfileRequest(
            fullName = fullName.trim(),
            mobile = mobile.trim(),
            address = address.trim(),
            district = district.trim(),
        )
        return when (val result = safeApiCall(isProtected = true) { apiService.updateProfile(request) }) {
            is ApiResult.Success -> {
                tokenStorage.saveUser(result.data)
                result
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): ApiResult<String> {
        val request = ChangePasswordRequest(
            currentPassword = currentPassword,
            newPassword = newPassword,
        )
        return when (val result = safeApiCall(isProtected = true) { apiService.changePassword(request) }) {
            is ApiResult.Success -> ApiResult.Success(result.data.message)
            is ApiResult.Error -> result
        }
    }

    override suspend fun logout() {
        tokenStorage.clear()
    }

    override suspend fun simulateExpiredSession() {
        tokenStorage.clear()
        sessionEventBus.notifySessionExpired()
    }

    private suspend fun <T> safeApiCall(
        isProtected: Boolean,
        call: suspend () -> Response<T>,
    ): ApiResult<T> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(
                type = ApiErrorType.NETWORK,
                message = "No internet connection. Please check your network and try again.",
            )
        }
        return try {
            val response = call()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    ApiResult.Success(body)
                } else {
                    ApiResult.Error(ApiErrorType.SERVER, "Server returned an empty response.")
                }
            } else {
                val parsedMessage = parseErrorMessage(response)
                val (type, friendlyMessage) = mapHttpError(
                    code = response.code(),
                    serverMessage = parsedMessage,
                    isProtected = isProtected,
                )
                ApiResult.Error(type, friendlyMessage)
            }
        } catch (_: SocketTimeoutException) {
            ApiResult.Error(
                ApiErrorType.NETWORK,
                "The server took too long to respond. Please try again.",
            )
        } catch (_: IOException) {
            ApiResult.Error(
                ApiErrorType.NETWORK,
                "Could not reach the server. Check your connection and try again.",
            )
        } catch (_: Exception) {
            ApiResult.Error(
                ApiErrorType.UNKNOWN,
                "Something went wrong. Please try again.",
            )
        }
    }

    private fun parseErrorMessage(response: Response<*>): String? {
        return try {
            val raw = response.errorBody()?.string().orEmpty()
            if (raw.isBlank()) return null
            val parsed = errorAdapter.fromJson(raw)
            parsed?.detail ?: parsed?.message
        } catch (_: Exception) {
            null
        }
    }

    private fun mapHttpError(
        code: Int,
        serverMessage: String?,
        isProtected: Boolean,
    ): Pair<ApiErrorType, String> {
        return when (code) {
            401 -> if (isProtected) {
                ApiErrorType.UNAUTHORIZED to "Your session has expired. Please sign in again."
            } else {
                ApiErrorType.UNAUTHORIZED to (serverMessage ?: "Incorrect email/mobile or password.")
            }
            403 -> ApiErrorType.UNAUTHORIZED to (serverMessage ?: "You don't have permission for this action.")
            404 -> ApiErrorType.NOT_FOUND to (serverMessage ?: "Account or resource not found.")
            409 -> ApiErrorType.CONFLICT to (serverMessage ?: "An account with this email or mobile already exists.")
            400, 422 -> ApiErrorType.VALIDATION to (serverMessage ?: "Please check the entered details and try again.")
            in 500..599 -> ApiErrorType.SERVER to "Server error occurred. Please try again shortly."
            else -> ApiErrorType.UNKNOWN to (serverMessage ?: "Unexpected error ($code). Please try again.")
        }
    }
}
