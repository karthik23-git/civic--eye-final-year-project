package com.civiceye.app.data.api

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight app-wide event bus for notifying the UI when a protected API call
 * returns HTTP 401 (Unauthorized / expired session), so the user is routed to Login.
 */
@Singleton
class SessionEventBus @Inject constructor() {
    private val _sessionExpired = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val sessionExpired: SharedFlow<String> = _sessionExpired.asSharedFlow()

    fun notifySessionExpired(message: String = "Your session has expired. Please sign in again.") {
        _sessionExpired.tryEmit(message)
    }
}
