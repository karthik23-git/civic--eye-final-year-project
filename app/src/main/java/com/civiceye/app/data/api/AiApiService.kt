package com.civiceye.app.data.api

import com.civiceye.app.data.models.AiHealthResponse
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.PredictionPreview
import okhttp3.MultipartBody
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

/**
 * Retrofit endpoints for Module 3 (AI-Based Image Detection).
 * All routes sit under the `/api/` base URL configured in `app/build.gradle.kts`.
 */
interface AiApiService {

    /** Uploads one compressed image and receives a category preview without creating a complaint. */
    @Multipart
    @POST("ai/predict-preview")
    suspend fun predictPreview(
        @Part image: MultipartBody.Part,
    ): PredictionPreview

    /** Fetches the AI detection result (pending, completed, or failed) for a submitted complaint. */
    @GET("complaints/{id}/ai-result")
    suspend fun getAiResult(
        @Path("id") complaintId: String,
    ): AiResult

    /** Checks whether the FastAPI AI model is loaded or running in demo mode. */
    @GET("ai/health")
    suspend fun getHealth(): AiHealthResponse
}
