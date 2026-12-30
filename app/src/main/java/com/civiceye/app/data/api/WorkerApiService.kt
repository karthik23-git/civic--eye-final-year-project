package com.civiceye.app.data.api

import com.civiceye.app.data.models.CompleteRepairRequest
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.RepairReport
import com.civiceye.app.data.models.StartWorkRequest
import com.civiceye.app.data.models.WorkTaskDetail
import com.civiceye.app.data.models.WorkerIssueReport
import com.civiceye.app.data.models.WorkerSummary
import com.civiceye.app.data.models.WorkerTaskListResponse
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit endpoints for Module 7 (Field Worker Management).
 * Base URL already ends with `/api/`.
 * Every endpoint requires a worker JWT; the FastAPI backend also verifies task ownership.
 */
interface WorkerApiService {

    @GET("worker/tasks")
    suspend fun getTasks(
        @Query("status") status: String? = null,
        @Query("sort") sort: String? = null,
        @Query("search") search: String? = null,
        @Query("priority") priority: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 20,
    ): Response<WorkerTaskListResponse>

    @GET("worker/tasks/{id}")
    suspend fun getTaskDetail(
        @Path("id") taskId: String,
    ): Response<WorkTaskDetail>

    @PATCH("worker/tasks/{id}/start")
    suspend fun startWork(
        @Path("id") taskId: String,
        @Body request: StartWorkRequest,
    ): Response<WorkTaskDetail>

    @Multipart
    @POST("worker/tasks/{id}/photos")
    suspend fun uploadRepairPhotos(
        @Path("id") taskId: String,
        @Part("image_type") imageType: RequestBody,
        @Part("latitude") latitude: RequestBody?,
        @Part("longitude") longitude: RequestBody?,
        @Part("captured_at") capturedAt: RequestBody?,
        @Part("is_from_gallery") isFromGallery: RequestBody,
        @Part images: List<MultipartBody.Part>,
    ): Response<List<RepairPhoto>>

    @POST("worker/tasks/{id}/complete")
    suspend fun completeRepair(
        @Path("id") taskId: String,
        @Body request: CompleteRepairRequest,
    ): Response<RepairReport>

    @Multipart
    @POST("worker/tasks/{id}/issue")
    suspend fun reportIssue(
        @Path("id") taskId: String,
        @Part("reason") reason: RequestBody,
        @Part("remarks") remarks: RequestBody,
        @Part photo: MultipartBody.Part?,
    ): Response<WorkerIssueReport>

    @GET("worker/summary")
    suspend fun getSummary(): Response<WorkerSummary>
}
