package com.civiceye.app.data.repository

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.civiceye.app.data.api.VerificationApiService
import com.civiceye.app.data.local.PendingConfirmRepairEntity
import com.civiceye.app.data.local.VerificationCacheDao
import com.civiceye.app.data.local.VerificationDetailCacheEntity
import com.civiceye.app.data.local.VerificationQueueCacheEntity
import com.civiceye.app.data.models.AiVerification
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ChecklistItem
import com.civiceye.app.data.models.CitizenConfirmAnswer
import com.civiceye.app.data.models.CitizenConfirmation
import com.civiceye.app.data.models.CitizenRepairResponse
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.UpdateVerificationConfigRequest
import com.civiceye.app.data.models.VerificationConfig
import com.civiceye.app.data.models.VerificationDashboardStats
import com.civiceye.app.data.models.VerificationDecision
import com.civiceye.app.data.models.VerificationDetailResponse
import com.civiceye.app.data.models.VerificationQueueResponse
import com.civiceye.app.data.models.VerifyRepairRequest
import com.civiceye.app.notifications.ConfirmRepairSyncWorker
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.VerificationRules
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production implementation of [VerificationRepository] backed by FastAPI (`USE_MOCK_API = false`),
 * with Room read-only offline caching for officers and WorkManager queuing for citizen answers.
 */
@Singleton
class RemoteVerificationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: VerificationApiService,
    private val cacheDao: VerificationCacheDao,
    private val trackingRepository: TrackingRepository,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : VerificationRepository {

    private val queueAdapter = moshi.adapter(VerificationQueueResponse::class.java)
    private val detailAdapter = moshi.adapter(VerificationDetailResponse::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java),
    )
    private val textType = "text/plain".toMediaType()
    private val imageType = "image/jpeg".toMediaType()

    override suspend fun getVerificationQueue(
        filters: VerificationQueueFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<VerificationFetchResult<VerificationQueueResponse>> {
        val key = "${filters.toCacheKey()}|p$page"
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getQueue(key)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached verification queue.")
            val parsed = runCatching { queueAdapter.fromJson(cached.payloadJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached verification queue.")
            return ApiResult.Success(
                VerificationFetchResult(
                    data = parsed,
                    fromCache = true,
                    offlineMessage = "Offline mode — showing cached queue. Verify, Rework, and AI re-run need internet.",
                ),
            )
        }
        return try {
            val res = api.getVerificationQueue(
                category = filters.category,
                area = filters.area,
                worker = filters.worker,
                aiVerdict = filters.aiVerdict,
                overdueOnly = if (filters.overdueOnly) true else null,
                dateFrom = filters.dateFrom,
                dateTo = filters.dateTo,
                sort = filters.sort,
                page = page,
                pageSize = pageSize,
            )
            cacheDao.upsertQueue(VerificationQueueCacheEntity(key, queueAdapter.toJson(res)))
            ApiResult.Success(VerificationFetchResult(data = res))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load verification queue.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading verification queue.")
        }
    }

    override suspend fun getVerificationDetail(
        complaintId: String,
    ): ApiResult<VerificationFetchResult<VerificationDetailResponse>> {
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getDetail(complaintId)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached verification details.")
            val parsed = runCatching { detailAdapter.fromJson(cached.payloadJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached verification details.")
            return ApiResult.Success(
                VerificationFetchResult(
                    data = parsed,
                    fromCache = true,
                    offlineMessage = "Offline mode — read-only preview. Actions need internet.",
                ),
            )
        }
        return try {
            val res = api.getVerificationDetail(complaintId)
            cacheDao.upsertDetail(VerificationDetailCacheEntity(complaintId, detailAdapter.toJson(res)))
            ApiResult.Success(VerificationFetchResult(data = res))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load verification details.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading verification details.")
        }
    }

    override suspend fun verifyRepair(
        complaintId: String,
        checklist: List<ChecklistItem>,
        remarks: String?,
        markSiteInspection: Boolean,
        officerCheckedPhotos: Boolean,
    ): ApiResult<VerificationDecision> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to verify and close.")
        }
        return try {
            ApiResult.Success(
                api.verifyRepair(
                    complaintId,
                    VerifyRepairRequest(
                        checklist = checklist,
                        remarks = remarks?.trim()?.takeIf { it.isNotBlank() },
                        markSiteInspection = markSiteInspection,
                        officerCheckedPhotos = officerCheckedPhotos,
                    ),
                ),
            )
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not verify repair.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to verify and close.")
        }
    }

    override suspend fun sendBackForRework(
        complaintId: String,
        reason: String,
        photoFile: File?,
    ): ApiResult<VerificationDecision> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to send work back for rework.")
        }
        VerificationRules.validateReworkReason(reason)?.let {
            return ApiResult.Error(ApiErrorType.VALIDATION, it)
        }
        return try {
            val part = photoFile?.takeIf { it.exists() }?.let {
                MultipartBody.Part.createFormData("photo", it.name, it.asRequestBody(imageType))
            }
            ApiResult.Success(api.sendBackForRework(complaintId, reason.trim().toRequestBody(textType), part))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not send task back for rework.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to send work back for rework.")
        }
    }

    override suspend fun rerunAiVerification(complaintId: String): ApiResult<AiVerification> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to re-run AI check.")
        }
        return try {
            ApiResult.Success(api.rerunAiVerification(complaintId))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not re-run AI comparison.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to re-run AI check.")
        }
    }

    override suspend fun getCitizenRepairView(
        complaintId: String,
    ): ApiResult<VerificationFetchResult<CitizenRepairResponse>> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to load repair photos.")
        }
        return try {
            ApiResult.Success(VerificationFetchResult(data = api.getCitizenRepairView(complaintId)))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load repair summary.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading repair summary.")
        }
    }

    override suspend fun submitCitizenConfirmation(
        complaintId: String,
        answer: CitizenConfirmAnswer,
        note: String?,
        photos: List<File>,
    ): ApiResult<CitizenConfirmation> {
        if (answer == CitizenConfirmAnswer.NOT_FIXED) {
            VerificationRules.validateDisputeNote(note.orEmpty())?.let {
                return ApiResult.Error(ApiErrorType.VALIDATION, it)
            }
        }
        val safePhotos = photos.take(VerificationRules.MAX_CONFIRM_PHOTOS).filter { it.exists() }
        if (!networkUtils.isConnected()) {
            // Queue offline via Room + WorkManager and show "Pending sync" tag.
            cacheDao.upsertPendingConfirmation(
                PendingConfirmRepairEntity(
                    complaintId = complaintId,
                    answer = answer.apiValue,
                    note = note?.trim(),
                    photoPathsJson = stringListAdapter.toJson(safePhotos.map { it.absolutePath }),
                ),
            )
            enqueueSyncWork()
            return ApiResult.Success(
                CitizenConfirmation(
                    complaintId = complaintId,
                    answer = answer.apiValue,
                    note = note?.trim(),
                    photoUrls = safePhotos.map { it.absolutePath },
                    pendingSync = true,
                ),
            )
        }
        return try {
            val parts = safePhotos.mapIndexed { i, f ->
                MultipartBody.Part.createFormData("photos", f.name.ifBlank { "confirm_$i.jpg" }, f.asRequestBody(imageType))
            }
            val saved = api.confirmRepair(
                complaintId = complaintId,
                answer = answer.apiValue.toRequestBody(textType),
                note = note?.trim()?.takeIf { it.isNotBlank() }?.toRequestBody(textType),
                photos = parts,
            )
            if (answer == CitizenConfirmAnswer.NOT_FIXED) {
                runCatching {
                    trackingRepository.submitReopenRequest(
                        complaintId = complaintId,
                        reason = note.orEmpty().trim(),
                        photos = safePhotos.mapIndexed { i, f ->
                            LocalPhotoItem(id = "dispute-$i", uriString = f.toURI().toString(), filePath = f.absolutePath)
                        },
                    )
                }
            }
            ApiResult.Success(saved)
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not submit your confirmation.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error submitting confirmation.")
        }
    }

    override suspend fun flushPendingConfirmations(): Int {
        if (!networkUtils.isConnected()) return 0
        val pending = cacheDao.getPendingConfirmations()
        var synced = 0
        pending.forEach { entity ->
            val paths = runCatching { stringListAdapter.fromJson(entity.photoPathsJson).orEmpty() }.getOrDefault(emptyList())
            val files = paths.map { File(it) }.filter { it.exists() }
            val res = submitCitizenConfirmation(
                complaintId = entity.complaintId,
                answer = CitizenConfirmAnswer.fromApiValue(entity.answer),
                note = entity.note,
                photos = files,
            )
            if (res is ApiResult.Success && !res.data.pendingSync) {
                cacheDao.deletePendingConfirmation(entity.complaintId)
                synced++
            }
        }
        return synced
    }

    override suspend fun getDashboardStats(): VerificationDashboardStats {
        val res = getVerificationQueue(VerificationQueueFilters(), page = 1, pageSize = 1)
        val q = (res as? ApiResult.Success)?.data?.data
        return VerificationDashboardStats(
            waitingForVerification = q?.waitingCount ?: 0,
            reopenedAfterClose = q?.reopenedAfterCloseCount ?: 0,
            avgVerifyHours = q?.avgVerifyHours ?: 0.0,
        )
    }

    override suspend fun getWorkerOutcomeMap(): Map<String, String> = emptyMap()

    override suspend fun getVerificationConfig(): ApiResult<VerificationConfig> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return try {
            ApiResult.Success(api.getVerificationConfig())
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load verification settings.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading verification settings.")
        }
    }

    override suspend fun updateVerificationConfig(config: VerificationConfig): ApiResult<VerificationConfig> {
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        VerificationRules.validateConfig(config)?.let { return ApiResult.Error(ApiErrorType.VALIDATION, it) }
        return try {
            ApiResult.Success(
                api.updateVerificationConfig(
                    UpdateVerificationConfigRequest(
                        locationRadiusM = config.locationRadiusM,
                        confirmWindowDays = config.confirmWindowDays,
                        minAiConfidence = config.minAiConfidence,
                    ),
                ),
            )
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not save verification settings.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error saving verification settings.")
        }
    }

    override suspend fun clearCache() {
        cacheDao.clearQueues()
        cacheDao.clearDetails()
        cacheDao.clearPendingConfirmations()
    }

    private fun enqueueSyncWork() {
        val req = OneTimeWorkRequestBuilder<ConfirmRepairSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                ConfirmRepairSyncWorker.WORK_NAME,
                ExistingWorkPolicy.KEEP,
                req,
            )
        }
    }

    private fun mapHttpError(code: Int, fallback: String): ApiResult.Error = when (code) {
        401, 403 -> ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Access denied or session expired.")
        404 -> ApiResult.Error(ApiErrorType.NOT_FOUND, "Verification record not found.")
        409 -> ApiResult.Error(ApiErrorType.CONFLICT, "Another officer already made a decision on this complaint. Refreshing latest state.")
        else -> ApiResult.Error(ApiErrorType.UNKNOWN, "$fallback (HTTP $code)")
    }
}
