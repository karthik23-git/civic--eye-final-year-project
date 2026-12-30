package com.civiceye.app.data.repository

import com.civiceye.app.data.api.DuplicateApiService
import com.civiceye.app.data.local.DuplicateCacheDao
import com.civiceye.app.data.local.DuplicateDetailCacheEntity
import com.civiceye.app.data.local.DuplicateQueueCacheEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.SupportedComplaintEntity
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.CheckDuplicatesResponse
import com.civiceye.app.data.models.ChooseMainRequest
import com.civiceye.app.data.models.ComplaintDuplicatesResponse
import com.civiceye.app.data.models.DuplicateCandidate
import com.civiceye.app.data.models.DuplicateConfig
import com.civiceye.app.data.models.DuplicateDashboardStats
import com.civiceye.app.data.models.DuplicateGroup
import com.civiceye.app.data.models.DuplicateQueueResponse
import com.civiceye.app.data.models.MapDuplicateGroupInfo
import com.civiceye.app.data.models.RejectDuplicateRequest
import com.civiceye.app.data.models.SupportReport
import com.civiceye.app.data.models.UnlinkComplaintRequest
import com.civiceye.app.data.models.UpdateDuplicateConfigRequest
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.utils.DuplicateRules
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.Moshi
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production implementation of [DuplicateRepository] backed by the FastAPI server
 * (`USE_MOCK_API = false`) with Room read-only offline caching and strict role privacy.
 */
@Singleton
class RemoteDuplicateRepository @Inject constructor(
    private val api: DuplicateApiService,
    private val cacheDao: DuplicateCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : DuplicateRepository {

    private val queueAdapter = moshi.adapter(DuplicateQueueResponse::class.java)
    private val detailAdapter = moshi.adapter(ComplaintDuplicatesResponse::class.java)
    private val textType = "text/plain".toMediaType()
    private val imageType = "image/jpeg".toMediaType()

    override suspend fun checkDuplicates(
        categoryId: String,
        latitude: Double,
        longitude: Double,
        imageFile: File?,
    ): ApiResult<CheckDuplicatesResponse> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Duplicate check needs internet")
        }
        return try {
            val part = imageFile?.takeIf { it.exists() }?.let {
                MultipartBody.Part.createFormData("image", it.name, it.asRequestBody(imageType))
            }
            val result = withTimeoutOrNull(DuplicateRules.CHECK_DUPLICATES_TIMEOUT_MS) {
                api.checkDuplicates(
                    categoryId = categoryId.toRequestBody(textType),
                    latitude = latitude.toString().toRequestBody(textType),
                    longitude = longitude.toString().toRequestBody(textType),
                    image = part,
                )
            }
            if (result == null) {
                ApiResult.Error(ApiErrorType.NETWORK, "Duplicate check timed out — you can still submit.")
            } else {
                ApiResult.Success(result.copy(matches = result.matches.take(3)))
            }
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not check duplicates.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Duplicate check unavailable — you can still submit.")
        }
    }

    override suspend fun addSupport(
        mainId: String,
        note: String?,
        latitude: Double,
        longitude: Double,
        photos: List<File>,
    ): ApiResult<SupportReport> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to add support.")
        }
        return try {
            val parts = photos.take(DuplicateRules.MAX_SUPPORT_PHOTOS).filter { it.exists() }.mapIndexed { i, f ->
                MultipartBody.Part.createFormData("photos", f.name.ifBlank { "support_$i.jpg" }, f.asRequestBody(imageType))
            }
            val report = api.addSupport(
                mainId = mainId,
                note = note?.trim()?.takeIf { it.isNotBlank() }?.toRequestBody(textType),
                latitude = latitude.toString().toRequestBody(textType),
                longitude = longitude.toString().toRequestBody(textType),
                photos = parts,
            )
            tokenStorage.getUser()?.id?.let { uid ->
                cacheDao.upsertSupported(
                    SupportedComplaintEntity(
                        compositeKey = "$uid|$mainId",
                        citizenId = uid,
                        mainComplaintId = mainId,
                        createdAt = report.createdAt,
                    ),
                )
            }
            ApiResult.Success(report)
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not add your support.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error adding support.")
        }
    }

    override suspend fun getSupportedComplaintIds(): Set<String> {
        val uid = tokenStorage.getUser()?.id ?: return emptySet()
        return cacheDao.getSupportedIds(uid).toSet()
    }

    override suspend fun getComplaintDuplicates(
        complaintId: String,
    ): ApiResult<DuplicateFetchResult<ComplaintDuplicatesResponse>> {
        val user = tokenStorage.getUser()
        val isStaff = user?.userRole == UserRole.OFFICER || user?.userRole == UserRole.ADMIN
        val roleKey = if (isStaff) "staff" else "citizen"
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getDetail(complaintId, roleKey)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached duplicate details.")
            val parsed = runCatching { detailAdapter.fromJson(cached.payloadJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached duplicate details.")
            return ApiResult.Success(
                DuplicateFetchResult(
                    data = if (isStaff) parsed else DuplicateRules.toCitizenView(parsed),
                    fromCache = true,
                    offlineMessage = "Offline mode — showing cached duplicate details (read-only).",
                ),
            )
        }
        return try {
            val raw = api.getComplaintDuplicates(complaintId)
            val safe = if (isStaff) raw else DuplicateRules.toCitizenView(raw)
            cacheDao.upsertDetail(
                DuplicateDetailCacheEntity(
                    complaintId = complaintId,
                    payloadJson = detailAdapter.toJson(safe),
                    viewerRole = roleKey,
                ),
            )
            ApiResult.Success(DuplicateFetchResult(data = safe))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load duplicate details.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading duplicate details.")
        }
    }

    override suspend fun getOfficerDuplicates(
        filters: DuplicateQueueFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<DuplicateFetchResult<DuplicateQueueResponse>> {
        val key = "${filters.toCacheKey()}|p$page"
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getQueue(key)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached duplicate queue.")
            val parsed = runCatching { queueAdapter.fromJson(cached.payloadJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached duplicate queue.")
            return ApiResult.Success(
                DuplicateFetchResult(
                    data = parsed,
                    fromCache = true,
                    offlineMessage = "Offline mode — showing cached queue. Needs internet to confirm or reject.",
                ),
            )
        }
        return try {
            val res = api.getOfficerDuplicates(
                confidenceLevel = filters.confidenceLevel,
                category = filters.category,
                area = filters.area,
                status = filters.status,
                page = page,
                pageSize = pageSize,
            )
            cacheDao.upsertQueue(DuplicateQueueCacheEntity(filterKey = key, payloadJson = queueAdapter.toJson(res)))
            ApiResult.Success(DuplicateFetchResult(data = res))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load duplicate review queue.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading duplicate review queue.")
        }
    }

    override suspend fun getCandidateById(candidateId: String): ApiResult<DuplicateFetchResult<DuplicateCandidate>> {
        val q = getOfficerDuplicates(DuplicateQueueFilters(status = null), page = 1, pageSize = 100)
        return when (q) {
            is ApiResult.Success -> {
                val found = q.data.data.items.firstOrNull { it.id == candidateId }
                    ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Duplicate suggestion not found.")
                ApiResult.Success(DuplicateFetchResult(found, q.data.fromCache, q.data.offlineMessage))
            }
            is ApiResult.Error -> q
        }
    }

    override suspend fun confirmDuplicate(candidateId: String): ApiResult<DuplicateGroup> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to confirm link.")
        return try {
            ApiResult.Success(api.confirmDuplicate(candidateId))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not confirm duplicate link.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to confirm link.")
        }
    }

    override suspend fun rejectDuplicate(candidateId: String, reason: String?): ApiResult<DuplicateCandidate> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to reject suggestion.")
        return try {
            ApiResult.Success(api.rejectDuplicate(candidateId, RejectDuplicateRequest(reason)))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not reject duplicate suggestion.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to reject suggestion.")
        }
    }

    override suspend fun unlinkComplaint(complaintId: String, reason: String): ApiResult<DuplicateGroup> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to unlink report.")
        DuplicateRules.validateUnlinkReason(reason)?.let { return ApiResult.Error(ApiErrorType.VALIDATION, it) }
        return try {
            ApiResult.Success(api.unlinkComplaint(complaintId, UnlinkComplaintRequest(reason.trim())))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not unlink complaint.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to unlink report.")
        }
    }

    override suspend fun chooseMainComplaint(
        candidateId: String,
        newMainComplaintId: String,
        reason: String?,
    ): ApiResult<DuplicateGroup> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to choose main complaint.")
        return try {
            ApiResult.Success(api.chooseMainComplaint(candidateId, ChooseMainRequest(newMainComplaintId, reason)))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not update main complaint.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to update main complaint.")
        }
    }

    override suspend fun getDuplicateGroup(mainId: String): ApiResult<DuplicateFetchResult<DuplicateGroup>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to load duplicate group.")
        }
        return try {
            ApiResult.Success(DuplicateFetchResult(data = api.getDuplicateGroup(mainId)))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load duplicate group.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading duplicate group.")
        }
    }

    override suspend fun getDashboardStats(): DuplicateDashboardStats {
        val res = getOfficerDuplicates(DuplicateQueueFilters(status = "suggested"), page = 1, pageSize = 1)
        val pending = (res as? ApiResult.Success)?.data?.data
        return DuplicateDashboardStats(
            duplicatesToReview = pending?.total ?: 0,
            totalLinkedReports = pending?.totalLinkedReports ?: 0,
            actionNeededCount = pending?.actionNeededCount ?: 0,
        )
    }

    override suspend fun getMapGroupInfo(complaintId: String): MapDuplicateGroupInfo? = null

    override suspend fun getAllMapGroups(): Map<String, MapDuplicateGroupInfo> = emptyMap()

    override suspend fun getDuplicateConfig(): ApiResult<DuplicateConfig> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return try {
            ApiResult.Success(api.getDuplicateConfig())
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load duplicate settings.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading duplicate settings.")
        }
    }

    override suspend fun updateDuplicateConfig(config: DuplicateConfig): ApiResult<DuplicateConfig> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        DuplicateRules.validateConfig(config)?.let { return ApiResult.Error(ApiErrorType.VALIDATION, it) }
        return try {
            val saved = api.updateDuplicateConfig(
                UpdateDuplicateConfigRequest(
                    radiusM = config.radiusM,
                    timeWindowDays = config.timeWindowDays,
                    thresholds = config.thresholds,
                    imageWeightPercent = config.imageWeightPercent,
                ),
            )
            ApiResult.Success(saved)
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not save duplicate settings.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error saving duplicate settings.")
        }
    }

    override suspend fun clearCache() {
        cacheDao.clearQueues()
        cacheDao.clearDetails()
        cacheDao.clearSupported()
    }

    private fun mapHttpError(code: Int, fallback: String): ApiResult.Error = when (code) {
        401, 403 -> ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Access denied or session expired.")
        404 -> ApiResult.Error(ApiErrorType.NOT_FOUND, "Duplicate record not found.")
        409 -> ApiResult.Error(ApiErrorType.CONFLICT, "Another officer already updated this duplicate suggestion. Refreshing latest state.")
        else -> ApiResult.Error(ApiErrorType.UNKNOWN, "$fallback (HTTP $code)")
    }
}
