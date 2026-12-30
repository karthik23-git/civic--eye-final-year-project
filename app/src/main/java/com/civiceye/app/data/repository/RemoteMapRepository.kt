package com.civiceye.app.data.repository

import com.civiceye.app.data.api.MapApiService
import com.civiceye.app.data.models.ApiErrorResponse
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AreaStat
import com.civiceye.app.data.models.Hotspot
import com.civiceye.app.data.models.MapBounds
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapComplaintListResponse
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production Retrofit repository for Module 4 map monitoring endpoints.
 */
@Singleton
class RemoteMapRepository @Inject constructor(
    private val apiService: MapApiService,
    private val networkUtils: NetworkUtils,
    moshi: Moshi,
) : MapRepository {

    private val errorAdapter: JsonAdapter<ApiErrorResponse> =
        moshi.adapter(ApiErrorResponse::class.java)

    override suspend fun getMapComplaints(
        filters: MapFilterState,
        bounds: MapBounds?,
        limit: Int,
    ): ApiResult<MapComplaintListResponse> = safeApiCall {
        apiService.getMapComplaints(
            categoryId = filters.categoryId,
            status = filters.status,
            area = filters.area,
            dateFrom = filters.dateFrom,
            dateTo = filters.dateTo,
            minLat = bounds?.minLat,
            maxLat = bounds?.maxLat,
            minLng = bounds?.minLng,
            maxLng = bounds?.maxLng,
            limit = limit,
        )
    }

    override suspend fun getNearbyComplaints(
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
    ): ApiResult<List<MapComplaint>> = safeApiCall {
        apiService.getNearbyComplaints(latitude, longitude, radiusMeters)
    }

    override suspend fun getAreas(): ApiResult<List<AreaStat>> =
        safeApiCall { apiService.getAreas() }

    override suspend fun getHotspots(minCount: Int): ApiResult<List<Hotspot>> =
        safeApiCall { apiService.getHotspots(minCount) }

    private suspend fun <T> safeApiCall(call: suspend () -> Response<T>): ApiResult<T> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(
                ApiErrorType.NETWORK,
                "No internet connection. Showing last loaded markers.",
            )
        }
        return try {
            val response = call()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    ApiResult.Success(body)
                } else {
                    ApiResult.Error(ApiErrorType.SERVER, "Empty response from map service.")
                }
            } else {
                val serverMsg = parseError(response)
                val (type, msg) = when (response.code()) {
                    401 -> ApiErrorType.UNAUTHORIZED to "Your session has expired. Please sign in again."
                    403 -> ApiErrorType.UNAUTHORIZED to (serverMsg ?: "You do not have access to this map view.")
                    in 500..599 -> ApiErrorType.SERVER to "Server error loading map data. Please retry."
                    else -> ApiErrorType.UNKNOWN to (serverMsg ?: "Could not load map data (${response.code()}).")
                }
                ApiResult.Error(type, msg)
            }
        } catch (_: SocketTimeoutException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Map request timed out. Showing last loaded markers.")
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorType.NETWORK, "Unable to reach the server. Showing last loaded markers.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "Unexpected error loading map data.")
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
