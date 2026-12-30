package com.civiceye.app.data.api

import com.civiceye.app.data.models.AuthResponse
import com.civiceye.app.data.models.ChangePasswordRequest
import com.civiceye.app.data.models.ForgotPasswordRequest
import com.civiceye.app.data.models.LoginRequest
import com.civiceye.app.data.models.MessageResponse
import com.civiceye.app.data.models.RegisterRequest
import com.civiceye.app.data.models.ResetPasswordRequest
import com.civiceye.app.data.models.UpdateProfileRequest
import com.civiceye.app.data.models.User
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

/**
 * Retrofit contract matching the FastAPI backend endpoints under the `/api` prefix.
 * Base URL is configured via `BuildConfig.API_BASE_URL` (e.g. `http://10.0.2.2:8000/api/`).
 */
interface AuthApiService {

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @GET("auth/me")
    suspend fun getCurrentUser(): Response<User>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<MessageResponse>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<MessageResponse>

    @GET("users/profile")
    suspend fun getProfile(): Response<User>

    @PUT("users/profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): Response<User>

    @PUT("users/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<MessageResponse>
}
