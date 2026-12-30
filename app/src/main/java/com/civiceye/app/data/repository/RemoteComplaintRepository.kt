package com.civiceye.app.data.repository

import com.civiceye.app.data.api.ComplaintApiService
import com.civiceye.app.data.models.ApiErrorResponse
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.Category
import com.civiceye.app.data.models.Complaint
import com.civiceye.app.data.models.ComplaintListResponse
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.UpdateComplaintRequest
import com.civiceye.app.data.models.WithdrawComplaintRequest
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production Retrofit repository for citizen complaints (FastAPI /api endpoints).
 */
@Singleton
class RemoteComplaintRepository @Inject constructor(
    private val apiService: ComplaintApiService,
    private val networkUtils: NetworkUtils,
    moshi: Moshi,
) : ComplaintRepository {

    private val errorAdapter: JsonAdapter<ApiErrorResponse> =
        moshi.adapter(ApiErrorResponse::class.java)
    private val textPlain = "text/plain".toMediaType()

    override suspend fun getCategories(): ApiResult<List<Category>> =
        safeApiCall { apiService.getCategories() }

    override suspend fun submitComplaint(
        categoryId: String,
        description: String,
        latitude: Double,
        longitude: Double,
        address: String,
        area: String,
        district: String,
        photos: List<LocalPhotoItem>,
    ): ApiResult<Complaint> {
        val imageParts = photos.mapNotNull { photo ->
            val path = photo.filePath ?: return@mapNotNull null
            val file = File(path)
            if (!file.exists()) return@mapNotNull null
            val mediaType = photo.mimeType.toMediaType()
            MultipartBody.Part.createFormData(
                name = "images",
                filename = file.name,
                body = file.asRequestBody(mediaType),
            )
        }
        if (imageParts.isEmpty()) {
            return ApiResult.Error(
                ApiErrorType.VALIDATION,
                "Please attach at least one valid photo before submitting.",
            )
        }

        return safeApiCall {
            apiService.submitComplaint(
                categoryId = categoryId.toRequestBody(textPlain),
                description = description.trim().toRequestBody(textPlain),
                latitude = latitude.toString().toRequestBody(textPlain),
                longitude = longitude.toString().toRequestBody(textPlain),
                address = address.trim().toRequestBody(textPlain),
                area = area.trim().toRequestBody(textPlain),
                district = district.trim().toRequestBody(textPlain),
                images = imageParts,
            )
        }
    }

    override suspend fun getMyComplaints(
        status: String?,
        search: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<ComplaintListResponse> = safeApiCall {
        apiService.getMyComplaints(
            status = status?.takeIf { it.isNotBlank() },
            search = search?.trim()?.takeIf { it.isNotBlank() },
            page = page,
            pageSize = pageSize,
        )
    }

    override suspend fun getComplaintById(id: String): ApiResult<Complaint> =
        safeApiCall { apiService.getComplaintById(id) }

    override suspend fun updateComplaint(
        id: String,
        categoryId: String,
        description: String,
        latitude: Double,
        longitude: Double,
        address: String,
        area: String,
        district: String,
    ): ApiResult<Complaint> = safeApiCall {
        apiService.updateComplaint(
            id = id,
            request = UpdateComplaintRequest(
                categoryId = categoryId,
                description = description.trim(),
                latitude = latitude,
                longitude = longitude,
                address = address.trim(),
                area = area.trim(),
                district = district.trim(),
            ),
        )
    }

    override suspend fun withdrawComplaint(
        id: String,
        reason: String,
    ): ApiResult<Complaint> = safeApiCall {
        apiService.withdrawComplaint(
            id = id,
            request = WithdrawComplaintRequest(reason = reason.trim()),
        )
    }

    private suspend fun <T> safeApiCall(call: suspend () -> Response<T>): ApiResult<T> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(
                ApiErrorType.NETWORK,
                "No internet connection. Your form data is saved — please retry once online.",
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
                val message = parseError(response)
                val (type, friendly) = when (response.code()) {
                    401 -> ApiErrorType.UNAUTHORIZED to "Your session has expired. Please sign in again."
                    403 -> ApiErrorType.UNAUTHORIZED to (message ?: "You do not have permission to access this complaint.")
                    404 -> ApiErrorType.NOT_FOUND to (message ?: "Complaint not found.")
                    409 -> ApiErrorType.CONFLICT to (message ?: "This complaint can no longer be modified.")
                    400, 422 -> ApiErrorType.VALIDATION to (message ?: "Please check the complaint details and try again.")
                    in 500..599 -> ApiErrorType.SERVER to "Server error. Please try again in a moment."
                    else -> ApiErrorType.UNKNOWN to (message ?: "Unexpected error (${response.code()}).")
                }
                ApiResult.Error(type, friendly)
            }
        } catch (_: SocketTimeoutException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Request timed out. Your form data is kept — please retry.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to reach the server. Check your internet and try again.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "Something went wrong. Please try again.")
        }
    }

    private fun parseError(response: Response<*>): String? {
        return try {
            val raw = response.errorBody()?.string().orEmpty()
            if (raw.isBlank()) return null
            val parsed = errorAdapter.fromJson(raw)
            parsed?.detail ?: parsed?.message
        } catch (_: Exception) {
            null
        }
    }
}
