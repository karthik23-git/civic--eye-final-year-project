package com.civiceye.app.data.repository

import com.civiceye.app.data.api.AiApiService
import com.civiceye.app.data.models.AiHealthResponse
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.ApiErrorResponse
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.PredictionPreview
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production implementation for Module 3 calling the FastAPI backend via Retrofit.
 * Uploads already-compressed JPEG photos (max 1600px, quality ~80, EXIF-rotated by ImageCompressor).
 */
@Singleton
class RemoteAiRepository @Inject constructor(
    private val api: AiApiService,
    private val networkUtils: NetworkUtils,
    moshi: Moshi,
) : AiRepository {

    private val errorAdapter: JsonAdapter<ApiErrorResponse> =
        moshi.adapter(ApiErrorResponse::class.java)

    override suspend fun predictPreview(photo: LocalPhotoItem): ApiResult<PredictionPreview> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "AI preview needs internet")
        }
        val path = photo.filePath
            ?: return ApiResult.Error(ApiErrorType.VALIDATION, "Photo file is unavailable for AI preview.")
        val file = File(path)
        if (!file.exists()) {
            return ApiResult.Error(ApiErrorType.VALIDATION, "Photo file could not be read.")
        }

        return try {
            val part = MultipartBody.Part.createFormData(
                name = "image",
                filename = file.name,
                body = file.asRequestBody(photo.mimeType.toMediaType()),
            )
            ApiResult.Success(api.predictPreview(part))
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "AI preview needs internet")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "AI check unavailable")
        }
    }

    override suspend fun getAiResult(complaintId: String): ApiResult<AiResult> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "AI preview needs internet")
        }
        return try {
            ApiResult.Success(api.getAiResult(complaintId))
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "AI check unavailable")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "AI check unavailable")
        }
    }

    override suspend fun getHealth(): ApiResult<AiHealthResponse> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "No internet connection.")
        }
        return try {
            ApiResult.Success(api.getHealth())
        } catch (e: HttpException) {
            ApiResult.Error(mapHttpErrorType(e.code()), parseErrorMessage(e))
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to reach AI service.")
        }
    }

    private fun mapHttpErrorType(code: Int): ApiErrorType = when (code) {
        401 -> ApiErrorType.UNAUTHORIZED
        404 -> ApiErrorType.NOT_FOUND
        400, 422 -> ApiErrorType.VALIDATION
        in 500..599 -> ApiErrorType.SERVER
        else -> ApiErrorType.UNKNOWN
    }

    private fun parseErrorMessage(e: HttpException): String {
        val raw = try {
            e.response()?.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        val parsed = raw?.let {
            try {
                val body = errorAdapter.fromJson(it)
                body?.detail ?: body?.message
            } catch (_: Exception) {
                null
            }
        }
        return parsed?.takeIf { it.isNotBlank() } ?: "AI check unavailable"
    }
}
