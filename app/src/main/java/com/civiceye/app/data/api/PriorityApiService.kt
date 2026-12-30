package com.civiceye.app.data.api

import com.civiceye.app.data.models.OverridePriorityRequest
import com.civiceye.app.data.models.PriorityConfig
import com.civiceye.app.data.models.PriorityOverridesResponse
import com.civiceye.app.data.models.PriorityPrediction
import com.civiceye.app.data.models.PriorityQueueResponse
import com.civiceye.app.data.models.PriorityRecommendation
import com.civiceye.app.data.models.UpdatePriorityConfigRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit endpoints for Module 9 (AI Priority Prediction — backend-powered).
 * Base URL already includes `/api/` (configured via `BuildConfig.API_BASE_URL`).
 */
interface PriorityApiService {

    /**
     * Fetches priority prediction for a complaint.
     * Backend strips `factors`, `score`, and `override_info` for citizen callers.
     */
    @GET("complaints/{id}/priority")
    suspend fun getComplaintPriority(
        @Path("id") complaintId: String,
    ): Response<PriorityPrediction>

    @POST("officer/complaints/{id}/priority/confirm")
    suspend fun confirmPriority(
        @Path("id") complaintId: String,
    ): Response<PriorityPrediction>

    @POST("officer/complaints/{id}/priority/override")
    suspend fun overridePriority(
        @Path("id") complaintId: String,
        @Body request: OverridePriorityRequest,
    ): Response<PriorityPrediction>

    @GET("officer/complaints/priority-queue")
    suspend fun getPriorityQueue(
        @Query("level") level: String? = null,
        @Query("category") category: String? = null,
        @Query("area") area: String? = null,
        @Query("status") status: String? = null,
        @Query("needs_officer_confirmation") needsConfirmation: Boolean? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10,
    ): Response<PriorityQueueResponse>

    @GET("officer/priority/recommendations")
    suspend fun getRecommendations(): Response<List<PriorityRecommendation>>

    @GET("admin/priority/config")
    suspend fun getPriorityConfig(): Response<PriorityConfig>

    @PUT("admin/priority/config")
    suspend fun updatePriorityConfig(
        @Body request: UpdatePriorityConfigRequest,
    ): Response<PriorityConfig>

    @GET("admin/priority/overrides")
    suspend fun getOverrides(): Response<PriorityOverridesResponse>
}
