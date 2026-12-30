package com.civiceye.app.data.models

/** Categories of errors so the UI can react specifically (for example, redirecting on 401). */
enum class ApiErrorType {
    NETWORK,
    UNAUTHORIZED,
    CONFLICT,
    VALIDATION,
    NOT_FOUND,
    SERVER,
    UNKNOWN,
}

/**
 * Simple result wrapper returned by repositories to ViewModels.
 * Keeps Retrofit/HTTP exceptions inside the data layer.
 */
sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val type: ApiErrorType,
        val message: String,
    ) : ApiResult<Nothing>()
}
