package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Supported user roles in Civic Eye.
 * Self-registration always assigns [CITIZEN]. Officers and workers are created by an admin.
 */
enum class UserRole(val apiValue: String, val displayName: String) {
    CITIZEN("citizen", "Citizen"),
    OFFICER("officer", "Officer"),
    WORKER("worker", "Worker"),
    ADMIN("admin", "Admin");

    companion object {
        fun fromApiValue(value: String?): UserRole {
            return entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) }
                ?: CITIZEN
        }
    }
}

/**
 * Basic profile details returned by the backend and cached securely for the active session.
 * Never includes a password field.
 */
@JsonClass(generateAdapter = true)
data class User(
    val id: String,
    @Json(name = "full_name") val fullName: String,
    val email: String,
    val mobile: String,
    val district: String,
    val address: String = "",
    val role: String,
) {
    val userRole: UserRole
        get() = UserRole.fromApiValue(role)
}

/**
 * Payload sent to POST /api/auth/register.
 * Notice there is NO role field — the backend always creates citizen accounts here.
 */
@JsonClass(generateAdapter = true)
data class RegisterRequest(
    @Json(name = "full_name") val fullName: String,
    val email: String,
    val mobile: String,
    val district: String,
    val password: String,
)

/** Payload sent to POST /api/auth/login. [identifier] accepts email or 10-digit mobile. */
@JsonClass(generateAdapter = true)
data class LoginRequest(
    val identifier: String,
    val password: String,
)

/** Response from POST /api/auth/login and POST /api/auth/register (if auto-login is enabled). */
@JsonClass(generateAdapter = true)
data class AuthResponse(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "token_type") val tokenType: String = "bearer",
    val user: User,
)

/** Payload sent to POST /api/auth/forgot-password. */
@JsonClass(generateAdapter = true)
data class ForgotPasswordRequest(
    val identifier: String,
)

/** Payload sent to POST /api/auth/reset-password. */
@JsonClass(generateAdapter = true)
data class ResetPasswordRequest(
    val identifier: String,
    @Json(name = "reset_code") val resetCode: String,
    @Json(name = "new_password") val newPassword: String,
)

/** Payload sent to PUT /api/users/profile. Role and email cannot be changed here. */
@JsonClass(generateAdapter = true)
data class UpdateProfileRequest(
    @Json(name = "full_name") val fullName: String,
    val mobile: String,
    val address: String,
    val district: String,
)

/** Payload sent to PUT /api/users/change-password. */
@JsonClass(generateAdapter = true)
data class ChangePasswordRequest(
    @Json(name = "current_password") val currentPassword: String,
    @Json(name = "new_password") val newPassword: String,
)

/** Generic message response returned by password reset / update endpoints. */
@JsonClass(generateAdapter = true)
data class MessageResponse(
    val message: String,
)

/** FastAPI standard error envelope ({"detail": "..."}). */
@JsonClass(generateAdapter = true)
data class ApiErrorResponse(
    val detail: String? = null,
    val message: String? = null,
)
