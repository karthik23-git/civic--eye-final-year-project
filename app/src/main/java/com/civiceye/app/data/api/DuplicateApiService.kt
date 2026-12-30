package com.civiceye.app.data.api

import com.civiceye.app.data.models.CheckDuplicatesResponse
import com.civiceye.app.data.models.ChooseMainRequest
import com.civiceye.app.data.models.ComplaintDuplicatesResponse
import com.civiceye.app.data.models.DuplicateCandidate
import com.civiceye.app.data.models.DuplicateConfig
import com.civiceye.app.data.models.DuplicateGroup
import com.civiceye.app.data.models.DuplicateQueueResponse
import com.civiceye.app.data.models.RejectDuplicateRequest
import com.civiceye.app.data.models.SupportReport
import com.civiceye.app.data.models.UnlinkComplaintRequest
import com.civiceye.app.data.models.UpdateDuplicateConfigRequest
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
 * Retrofit contract for Module 10 (Duplicate Complaint Detection, prefix `/api`).
 * Duplicate detection runs on the FastAPI backend — never on the phone.
 */
interface DuplicateApiService {

    @Multipart
    @POST("api/complaints/check-duplicates")
    suspend fun checkDuplicates(
        @Part("category_id") categoryId: RequestBody,
        @Part("latitude") latitude: RequestBody,
        @Part("longitude") longitude: RequestBody,
        @Part image: MultipartBody.Part? = null,
    ): CheckDuplicatesResponse

    @Multipart
    @POST("api/complaints/{main_id}/support")
    suspend fun addSupport(
        @Path("main_id") mainId: String,
        @Part("note") note: RequestBody?,
        @Part("latitude") latitude: RequestBody,
        @Part("longitude") longitude: RequestBody,
        @Part photos: List<MultipartBody.Part> = emptyList(),
    ): SupportReport

    @GET("api/complaints/{id}/duplicates")
    suspend fun getComplaintDuplicates(
        @Path("id") complaintId: String,
    ): ComplaintDuplicatesResponse

    @GET("api/officer/duplicates")
    suspend fun getOfficerDuplicates(
        @Query("confidence_level") confidenceLevel: String? = null,
        @Query("category") category: String? = null,
        @Query("area") area: String? = null,
        @Query("status") status: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10,
    ): DuplicateQueueResponse

    @POST("api/officer/duplicates/{candidate_id}/confirm")
    suspend fun confirmDuplicate(
        @Path("candidate_id") candidateId: String,
    ): DuplicateGroup

    @POST("api/officer/duplicates/{candidate_id}/reject")
    suspend fun rejectDuplicate(
        @Path("candidate_id") candidateId: String,
        @Body body: RejectDuplicateRequest = RejectDuplicateRequest(),
    ): DuplicateCandidate

    @POST("api/officer/complaints/{id}/unlink")
    suspend fun unlinkComplaint(
        @Path("id") complaintId: String,
        @Body body: UnlinkComplaintRequest,
    ): DuplicateGroup

    @POST("api/officer/duplicates/{candidate_id}/choose-main")
    suspend fun chooseMainComplaint(
        @Path("candidate_id") candidateId: String,
        @Body body: ChooseMainRequest,
    ): DuplicateGroup

    @GET("api/officer/duplicate-groups/{main_id}")
    suspend fun getDuplicateGroup(
        @Path("main_id") mainId: String,
    ): DuplicateGroup

    @GET("api/admin/duplicates/config")
    suspend fun getDuplicateConfig(): DuplicateConfig

    @PUT("api/admin/duplicates/config")
    suspend fun updateDuplicateConfig(
        @Body body: UpdateDuplicateConfigRequest,
    ): DuplicateConfig
}
