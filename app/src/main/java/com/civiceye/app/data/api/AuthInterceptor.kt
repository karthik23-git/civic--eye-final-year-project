package com.civiceye.app.data.api

import com.civiceye.app.data.local.SecureTokenStorage
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OkHttp interceptor that:
 * 1. Attaches "Authorization: Bearer <token>" to protected requests.
 * 2. Detects HTTP 401 responses on protected endpoints, clears the stored token,
 *    and notifies [SessionEventBus] so the app redirects cleanly to Login.
 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenStorage: SecureTokenStorage,
    private val sessionEventBus: SessionEventBus,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val path = originalRequest.url.encodedPath

        // Public endpoints do not need an Authorization header or 401 session-clear trigger.
        val isPublicEndpoint = PUBLIC_PATHS.any { path.endsWith(it) }
        val token = if (isPublicEndpoint) null else tokenStorage.getCachedToken()

        val requestToProceed = if (!token.isNullOrBlank()) {
            originalRequest.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            originalRequest
        }

        val response = chain.proceed(requestToProceed)

        if (!isPublicEndpoint && response.code == 401) {
            runBlocking { tokenStorage.clear() }
            sessionEventBus.notifySessionExpired()
        }

        return response
    }

    private companion object {
        val PUBLIC_PATHS = listOf(
            "/auth/login",
            "/auth/register",
            "/auth/forgot-password",
            "/auth/reset-password",
        )
    }
}
