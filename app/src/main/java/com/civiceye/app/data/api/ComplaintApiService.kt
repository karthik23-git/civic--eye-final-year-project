package com.civiceye.app.data.api

import com.civiceye.app.data.models.Category
import com.civiceye.app.data.models.Complaint
import com.civiceye.app.data.models.ComplaintListResponse
import com.civiceye.app.data.models.UpdateComplaintRequest
import com.civiceye.app.data.models.WithdrawComplaintRequest
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract for Module 2 citizen complaint endpoints (prefix `/api`).
 * Base URL comes from `BuildConfig.API_BASE_URL` and `AuthInterceptor` injects the Bearer token.
 */
interface ComplaintApiService {

    @GET("categories")
    suspend fun getCategories(): Response<List<Category>>

    @Multipart
    @POST("complaints")
    suspend fun submitComplaint(
        @Part("category_id") categoryId: RequestBody,
        @Part("description") description: RequestBody,
        @Part("latitude") latitude: RequestBody,
        @Part("longitude") longitude: RequestBody,
        @Part("address") address: RequestBody,
        @Part("area") area: RequestBody,
        @Part("district") district: RequestBody,
        @Part images: List<MultipartBody.Part>,
    ): Response<Complaint>

    @GET("complaints/my")
    suspend fun getMyComplaints(
        @Query("status") status: String? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10,
    ): Response<ComplaintListResponse>

    @GET("complaints/{id}")
    suspend fun getComplaintById(@Path("id") id: String): Response<Complaint>

    @PUT("complaints/{id}")
    suspend fun updateComplaint(
        @Path("id") id: String,
        @Body request: UpdateComplaintRequest,
    ): Response<Complaint>

    @PATCH("complaints/{id}/withdraw")
    suspend fun withdrawComplaint(
        @Path("id") id: String,
        @Body request: WithdrawComplaintRequest,
    ): Response<Complaint>
}
