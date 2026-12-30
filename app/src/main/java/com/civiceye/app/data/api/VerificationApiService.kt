package com.civiceye.app.data.api

import com.civiceye.app.data.models.AiVerification
import com.civiceye.app.data.models.CitizenConfirmation
import com.civiceye.app.data.models.CitizenRepairResponse
import com.civiceye.app.data.models.UpdateVerificationConfigRequest
import com.civiceye.app.data.models.VerificationConfig
import com.civiceye.app.data.models.VerificationDecision
import com.civiceye.app.data.models.VerificationDetailResponse
import com.civiceye.app.data.models.VerificationQueueResponse
import com.civiceye.app.data.models.VerifyRepairRequest
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit endpoints for Module 11 (Repair Verification System).
 * Base URL already includes `/api/`.
 */
interface VerificationApiService {

    @GET("officer/verifications")
    suspend fun getVerificationQueue(
        @Query("category") category: String? = null,
        @Query("area") area: String? = null,
        @Query("worker") worker: String? = null,
        @Query("ai_verdict") aiVerdict: String? = null,
        @Query("overdue_only") overdueOnly: Boolean? = null,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("sort") sort: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10,
    ): VerificationQueueResponse

    @GET("officer/verifications/{complaint_id}")
    suspend fun getVerificationDetail(
        @Path("complaint_id") complaintId: String,
    ): VerificationDetailResponse

    @POST("officer/verifications/{complaint_id}/verify")
    suspend fun verifyRepair(
        @Path("complaint_id") complaintId: String,
        @Body request: VerifyRepairRequest,
    ): VerificationDecision

    @Multipart
    @POST("officer/verifications/{complaint_id}/rework")
    suspend fun sendBackForRework(
        @Path("complaint_id") complaintId: String,
        @Part("reason") reason: RequestBody,
        @Part photo: MultipartBody.Part? = null,
    ): VerificationDecision

    @POST("officer/verifications/{complaint_id}/ai-rerun")
    suspend fun rerunAiVerification(
        @Path("complaint_id") complaintId: String,
    ): AiVerification

    @GET("complaints/{id}/repair")
    suspend fun getCitizenRepairView(
        @Path("id") complaintId: String,
    ): CitizenRepairResponse

    @Multipart
    @POST("complaints/{id}/confirm-repair")
    suspend fun confirmRepair(
        @Path("id") complaintId: String,
        @Part("answer") answer: RequestBody,
        @Part("note") note: RequestBody? = null,
        @Part photos: List<MultipartBody.Part> = emptyList(),
    ): CitizenConfirmation

    @GET("admin/verification/config")
    suspend fun getVerificationConfig(): VerificationConfig

    @PUT("admin/verification/config")
    suspend fun updateVerificationConfig(
        @Body request: UpdateVerificationConfigRequest,
    ): VerificationConfig
}
