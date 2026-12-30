package com.civiceye.app.data.repository

import com.civiceye.app.data.local.PendingConfirmRepairEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.VerificationCacheDao
import com.civiceye.app.data.local.VerificationDetailCacheEntity
import com.civiceye.app.data.local.VerificationQueueCacheEntity
import com.civiceye.app.data.models.AiDetection
import com.civiceye.app.data.models.AiVerdict
import com.civiceye.app.data.models.AiVerification
import com.civiceye.app.data.models.AiVerificationStatus
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.BoundingBox
import com.civiceye.app.data.models.ChecklistItem
import com.civiceye.app.data.models.CitizenConfirmAnswer
import com.civiceye.app.data.models.CitizenConfirmation
import com.civiceye.app.data.models.CitizenRepairResponse
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.RepairEvidence
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.models.VerificationConfig
import com.civiceye.app.data.models.VerificationDashboardStats
import com.civiceye.app.data.models.VerificationDecision
import com.civiceye.app.data.models.VerificationDecisionType
import com.civiceye.app.data.models.VerificationDetailResponse
import com.civiceye.app.data.models.VerificationQualityFlag
import com.civiceye.app.data.models.VerificationQueueItem
import com.civiceye.app.data.models.VerificationQueueResponse
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.VerificationRules
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory mock implementation of [VerificationRepository] used when `USE_MOCK_API = true`.
 *
 * Seeded data:
 * - 12 complaints waiting for verification (`repaired`), covering clear repair, problem still
 *   visible, inconclusive, blurry, too dark, different scene, GPS far, missing GPS, pending AI
 *   (completes on 3rd fetch), failed AI, citizen dispute/reopen, and overdue waiting (>24h).
 * - 2 reworked tasks (`in_progress` with rework history).
 * - 3 citizen-confirmed closed complaints.
 * - 1 citizen dispute (`not_fixed`).
 *
 * All mock AI verdicts carry `demoMode = true` and `modelVersion = "rules-mock-v1"`.
 * AI verdicts NEVER change complaint status.
 */
@Singleton
class FakeVerificationRepository @Inject constructor(
    private val cacheDao: VerificationCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val trackingRepository: TrackingRepository,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : VerificationRepository {

    private data class SeedRecord(
        val complaintId: String,
        val complaintCode: String,
        val category: String,
        val area: String,
        val department: String,
        val workerId: String,
        val workerName: String,
        val workerReworkCount: Int,
        var status: ComplaintStatus,
        val waitingHours: Int,
        val workCompletedAt: String,
        var verifiedAtMillis: Long?,
        val evidence: RepairEvidence,
        var ai: AiVerification,
        val history: MutableList<VerificationDecision>,
        var citizenConfirmation: CitizenConfirmation?,
        var siteInspectionMarked: Boolean = false,
        var reopenedByCitizen: Boolean = false,
        var pendingFetchCount: Int = 0,
    )

    private val lock = Any()
    private val records = LinkedHashMap<String, SeedRecord>()
    private val conflictArmedIds = mutableSetOf<String>()
    private var config = VerificationConfig(
        locationRadiusM = 100,
        confirmWindowDays = 15,
        minAiConfidence = 0.55,
        verifiedCount = 3,
        reworkCount = 2,
        aiAgreedCount = 4,
        aiDecisionsTotal = 5,
        updatedByName = "System Default",
        updatedAt = isoHoursAgo(48),
    )

    private val queueAdapter = moshi.adapter(VerificationQueueResponse::class.java)
    private val detailAdapter = moshi.adapter(VerificationDetailResponse::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java),
    )

    init {
        seedRecords()
    }

    override suspend fun getVerificationQueue(
        filters: VerificationQueueFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<VerificationFetchResult<VerificationQueueResponse>> {
        val key = "${filters.toCacheKey()}|p$page"
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getQueue(key)
                ?: return ApiResult.Error(
                    ApiErrorType.NETWORK,
                    "Offline — no cached verification queue available.",
                )
            val parsed = runCatching { queueAdapter.fromJson(cached.payloadJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Could not read cached verification queue.")
            return ApiResult.Success(
                VerificationFetchResult(
                    data = parsed,
                    fromCache = true,
                    offlineMessage = "Offline mode — showing cached queue. Actions require internet.",
                ),
            )
        }

        val response = synchronized(lock) {
            val currentConfig = config
            val allWaiting = records.values.filter {
                it.status == ComplaintStatus.REPAIRED || it.reopenedByCitizen
            }
            val filtered = allWaiting.filter { rec ->
                val catOk = filters.category.isNullOrBlank() ||
                    rec.category.equals(filters.category, ignoreCase = true)
                val areaOk = filters.area.isNullOrBlank() ||
                    rec.area.contains(filters.area, ignoreCase = true)
                val workerOk = filters.worker.isNullOrBlank() ||
                    rec.workerName.contains(filters.worker, ignoreCase = true)
                val effVerdict = VerificationRules.effectiveVerdict(rec.ai, currentConfig.minAiConfidence)
                val verdictOk = filters.aiVerdict.isNullOrBlank() ||
                    effVerdict.apiValue.equals(filters.aiVerdict, ignoreCase = true)
                val overdueOk = !filters.overdueOnly || rec.waitingHours >= VerificationRules.OVERDUE_VERIFY_HOURS
                catOk && areaOk && workerOk && verdictOk && overdueOk
            }

            val sorted = when (filters.sort) {
                "waiting_asc" -> filtered.sortedBy { it.waitingHours }
                "ai_flagged" -> filtered.sortedBy {
                    when {
                        it.reopenedByCitizen -> 0
                        it.ai.aiVerdict == AiVerdict.PROBLEM_STILL_VISIBLE -> 1
                        it.ai.qualityFlags.isNotEmpty() -> 2
                        it.ai.jobStatus != AiVerificationStatus.COMPLETED -> 3
                        else -> 4
                    }
                }
                else -> filtered.sortedByDescending { it.waitingHours }
            }

            val safePage = page.coerceAtLeast(1)
            val safeSize = pageSize.coerceAtLeast(1)
            val fromIndex = ((safePage - 1) * safeSize).coerceAtMost(sorted.size)
            val toIndex = (fromIndex + safeSize).coerceAtMost(sorted.size)
            val slice = sorted.subList(fromIndex, toIndex).map { it.toQueueItem(currentConfig.minAiConfidence) }

            val reopenedCount = records.values.count { it.reopenedByCitizen }
            val avgHours = records.values
                .filter { it.status == ComplaintStatus.CLOSED || it.status == ComplaintStatus.REPAIRED }
                .map { it.waitingHours.toDouble() }
                .average()
                .takeIf { !it.isNaN() } ?: 0.0

            VerificationQueueResponse(
                items = slice,
                page = safePage,
                pageSize = safeSize,
                total = sorted.size,
                hasMore = toIndex < sorted.size,
                waitingCount = allWaiting.size,
                reopenedAfterCloseCount = reopenedCount,
                avgVerifyHours = avgHours,
            )
        }

        cacheDao.upsertQueue(VerificationQueueCacheEntity(key, queueAdapter.toJson(response)))
        return ApiResult.Success(VerificationFetchResult(data = response))
    }

    override suspend fun getVerificationDetail(
        complaintId: String,
    ): ApiResult<VerificationFetchResult<VerificationDetailResponse>> {
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getDetail(complaintId)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached verification detail.")
            val parsed = runCatching { detailAdapter.fromJson(cached.payloadJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Could not read cached verification detail.")
            return ApiResult.Success(
                VerificationFetchResult(
                    data = parsed,
                    fromCache = true,
                    offlineMessage = "Offline mode — read-only preview. Actions need internet.",
                ),
            )
        }

        val detail = synchronized(lock) {
            val rec = records[complaintId] ?: return@synchronized null
            // Simulate async backend comparison finishing on 3rd fetch for pending AI record.
            if (rec.ai.jobStatus == AiVerificationStatus.PENDING) {
                rec.pendingFetchCount += 1
                if (rec.pendingFetchCount >= 3) {
                    rec.ai = rec.ai.copy(
                        verdict = AiVerdict.APPEARS_RESOLVED.apiValue,
                        confidence = 0.78,
                        sameLocationScore = 0.86,
                        status = AiVerificationStatus.COMPLETED.apiValue,
                        demoMode = true,
                        createdAt = Instant.now().toString(),
                    )
                }
            }
            rec.toDetailResponse()
        } ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Verification record not found.")

        cacheDao.upsertDetail(VerificationDetailCacheEntity(complaintId, detailAdapter.toJson(detail)))
        return ApiResult.Success(VerificationFetchResult(data = detail))
    }

    override suspend fun verifyRepair(
        complaintId: String,
        checklist: List<ChecklistItem>,
        remarks: String?,
        markSiteInspection: Boolean,
        officerCheckedPhotos: Boolean,
    ): ApiResult<VerificationDecision> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Internet connection required to verify and close.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in first.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers or admins can verify repairs.")
        }

        var workerNotify: AppNotification? = null
        var citizenNotify: AppNotification? = null

        val result = synchronized(lock) {
            if (conflictArmedIds.remove(complaintId)) {
                return@synchronized ApiResult.Error(
                    ApiErrorType.CONFLICT,
                    "Another officer already made a decision on this complaint. Refreshing latest state.",
                )
            }
            val rec = records[complaintId]
                ?: return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
            if (rec.status != ComplaintStatus.REPAIRED && !rec.reopenedByCitizen) {
                return@synchronized ApiResult.Error(
                    ApiErrorType.CONFLICT,
                    "This complaint is no longer waiting for verification.",
                )
            }
            VerificationRules.validateVerifyEvidence(rec.evidence)?.let { msg ->
                return@synchronized ApiResult.Error(ApiErrorType.VALIDATION, msg)
            }
            if (VerificationRules.requiresManualOverrideWarning(rec.ai, rec.evidence, config.locationRadiusM) &&
                !officerCheckedPhotos
            ) {
                return@synchronized ApiResult.Error(
                    ApiErrorType.VALIDATION,
                    "Please confirm that you checked the photos yourself before closing.",
                )
            }

            val effVerdict = VerificationRules.effectiveVerdict(rec.ai, config.minAiConfidence)
            val decision = VerificationDecision(
                id = "dec-${UUID.randomUUID().toString().take(8)}",
                complaintId = rec.complaintId,
                decision = VerificationDecisionType.VERIFIED.apiValue,
                reason = remarks?.trim()?.takeIf { it.isNotBlank() },
                checklist = checklist,
                decidedByName = user.fullName,
                decidedByRole = user.userRole.displayName,
                aiVerdictAtDecision = effVerdict.apiValue,
                siteInspectionMarked = markSiteInspection,
                createdAt = Instant.now().toString(),
            )
            rec.history.add(0, decision)
            rec.status = ComplaintStatus.CLOSED
            rec.reopenedByCitizen = false
            rec.siteInspectionMarked = markSiteInspection
            rec.verifiedAtMillis = System.currentTimeMillis()
            config = config.copy(
                verifiedCount = config.verifiedCount + 1,
                aiDecisionsTotal = config.aiDecisionsTotal + 1,
                aiAgreedCount = config.aiAgreedCount + if (effVerdict == AiVerdict.APPEARS_RESOLVED) 1 else 0,
            )

            workerNotify = AppNotification(
                id = "notif-${UUID.randomUUID().toString().take(8)}",
                userId = rec.workerId,
                complaintId = rec.complaintId,
                complaintCode = rec.complaintCode,
                type = NotificationType.TASK_VERIFIED.apiValue,
                title = "Repair verified: ${rec.complaintCode}",
                message = "Officer verified and closed your repair work.",
                isRead = false,
                createdAt = Instant.now().toString(),
            )
            citizenNotify = AppNotification(
                id = "notif-${UUID.randomUUID().toString().take(8)}",
                userId = "citizen-1",
                complaintId = rec.complaintId,
                complaintCode = rec.complaintCode,
                type = NotificationType.REPAIR_CONFIRM_REQUEST.apiValue,
                title = "Is ${rec.complaintCode} fixed?",
                message = "Please review the repair photos and confirm within ${config.confirmWindowDays} days.",
                isRead = false,
                createdAt = Instant.now().toString(),
            )
            ApiResult.Success(decision)
        }

        if (result is ApiResult.Success) {
            workerNotify?.let { emitNotification(it) }
            citizenNotify?.let { emitNotification(it) }
        }
        return result
    }

    override suspend fun sendBackForRework(
        complaintId: String,
        reason: String,
        photoFile: File?,
    ): ApiResult<VerificationDecision> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Internet connection required to send back for rework.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in first.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers or admins can request rework.")
        }
        VerificationRules.validateReworkReason(reason)?.let {
            return ApiResult.Error(ApiErrorType.VALIDATION, it)
        }

        var workerNotify: AppNotification? = null
        val result = synchronized(lock) {
            if (conflictArmedIds.remove(complaintId)) {
                return@synchronized ApiResult.Error(
                    ApiErrorType.CONFLICT,
                    "Another officer already made a decision on this complaint. Refreshing latest state.",
                )
            }
            val rec = records[complaintId]
                ?: return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
            if (rec.status != ComplaintStatus.REPAIRED && !rec.reopenedByCitizen) {
                return@synchronized ApiResult.Error(
                    ApiErrorType.CONFLICT,
                    "This complaint is no longer waiting for verification.",
                )
            }

            val effVerdict = VerificationRules.effectiveVerdict(rec.ai, config.minAiConfidence)
            val decision = VerificationDecision(
                id = "dec-${UUID.randomUUID().toString().take(8)}",
                complaintId = rec.complaintId,
                decision = VerificationDecisionType.REWORK_NEEDED.apiValue,
                reason = reason.trim(),
                decidedByName = user.fullName,
                decidedByRole = user.userRole.displayName,
                aiVerdictAtDecision = effVerdict.apiValue,
                reworkPhotoUrl = photoFile?.takeIf { it.exists() }?.absolutePath,
                createdAt = Instant.now().toString(),
            )
            rec.history.add(0, decision)
            rec.status = ComplaintStatus.IN_PROGRESS
            rec.reopenedByCitizen = false
            config = config.copy(
                reworkCount = config.reworkCount + 1,
                aiDecisionsTotal = config.aiDecisionsTotal + 1,
                aiAgreedCount = config.aiAgreedCount + if (effVerdict == AiVerdict.PROBLEM_STILL_VISIBLE) 1 else 0,
            )

            workerNotify = AppNotification(
                id = "notif-${UUID.randomUUID().toString().take(8)}",
                userId = rec.workerId,
                complaintId = rec.complaintId,
                complaintCode = rec.complaintCode,
                type = NotificationType.REWORK_NEEDED.apiValue,
                title = "Rework needed: ${rec.complaintCode}",
                message = reason.trim(),
                isRead = false,
                createdAt = Instant.now().toString(),
            )
            ApiResult.Success(decision)
        }

        if (result is ApiResult.Success) {
            workerNotify?.let { emitNotification(it) }
        }
        return result
    }

    override suspend fun rerunAiVerification(complaintId: String): ApiResult<AiVerification> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Internet connection required to re-run AI check.")
        }
        // Short simulated FastAPI inference delay.
        delay(250)
        return synchronized(lock) {
            val rec = records[complaintId]
                ?: return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
            // Safety rule: AI re-run NEVER modifies rec.status.
            val next = if (rec.ai.jobStatus != AiVerificationStatus.COMPLETED) {
                rec.ai.copy(
                    verdict = AiVerdict.APPEARS_RESOLVED.apiValue,
                    confidence = 0.76,
                    sameLocationScore = 0.85,
                    qualityFlags = emptyList(),
                    status = AiVerificationStatus.COMPLETED.apiValue,
                    demoMode = true,
                    modelVersion = "rules-mock-v1",
                    createdAt = Instant.now().toString(),
                )
            } else {
                rec.ai.copy(
                    confidence = (rec.ai.confidence + 0.02).coerceAtMost(0.94),
                    demoMode = true,
                    createdAt = Instant.now().toString(),
                )
            }
            rec.ai = next
            ApiResult.Success(next)
        }
    }

    override suspend fun getCitizenRepairView(
        complaintId: String,
    ): ApiResult<VerificationFetchResult<CitizenRepairResponse>> {
        val pending = cacheDao.getPendingConfirmations().firstOrNull { it.complaintId == complaintId }
        val response = synchronized(lock) {
            val rec = records[complaintId] ?: return@synchronized null
            val verifiedMillis = rec.verifiedAtMillis
            val remainingDays = if (verifiedMillis != null) {
                VerificationRules.remainingConfirmDays(
                    verifiedAtMillis = verifiedMillis,
                    windowDays = config.confirmWindowDays,
                )
            } else {
                0
            }
            val pendingConf = pending?.let {
                val paths = runCatching { stringListAdapter.fromJson(it.photoPathsJson).orEmpty() }
                    .getOrDefault(emptyList())
                CitizenConfirmation(
                    complaintId = it.complaintId,
                    answer = it.answer,
                    note = it.note,
                    photoUrls = paths,
                    createdAt = Instant.ofEpochMilli(it.createdAtMillis).toString(),
                    pendingSync = true,
                )
            }
            // Privacy guarantee: NO worker personal details, NO AI verdict/factors.
            CitizenRepairResponse(
                complaintId = rec.complaintId,
                complaintCode = rec.complaintCode,
                status = rec.status.apiValue,
                beforePhotos = rec.evidence.beforePhotos,
                afterPhotos = rec.evidence.afterPhotos,
                workCompletedAt = rec.evidence.workCompletedAt,
                verifiedAt = verifiedMillis?.let { Instant.ofEpochMilli(it).toString() },
                confirmWindowDays = config.confirmWindowDays,
                remainingDays = remainingDays,
                canConfirm = rec.status == ComplaintStatus.CLOSED && remainingDays > 0 && pendingConf == null &&
                    rec.citizenConfirmation == null,
                confirmation = pendingConf ?: rec.citizenConfirmation,
            )
        } ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Repair record not found.")

        return ApiResult.Success(VerificationFetchResult(data = response))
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
        val safePhotos = photos.take(VerificationRules.MAX_CONFIRM_PHOTOS)
        if (!networkUtils.isConnected()) {
            cacheDao.upsertPendingConfirmation(
                PendingConfirmRepairEntity(
                    complaintId = complaintId,
                    answer = answer.apiValue,
                    note = note?.trim(),
                    photoPathsJson = stringListAdapter.toJson(safePhotos.map { it.absolutePath }),
                ),
            )
            return ApiResult.Success(
                CitizenConfirmation(
                    complaintId = complaintId,
                    answer = answer.apiValue,
                    note = note?.trim(),
                    photoUrls = safePhotos.map { it.absolutePath },
                    createdAt = Instant.now().toString(),
                    pendingSync = true,
                ),
            )
        }

        var officerNotify: AppNotification? = null
        var reopenMeta: Triple<String, String, String>? = null
        val saved = synchronized(lock) {
            val rec = records[complaintId]
                ?: return@synchronized null
            val conf = CitizenConfirmation(
                complaintId = rec.complaintId,
                answer = answer.apiValue,
                note = note?.trim()?.takeIf { it.isNotBlank() },
                photoUrls = safePhotos.map { it.absolutePath },
                createdAt = Instant.now().toString(),
                pendingSync = false,
            )
            rec.citizenConfirmation = conf
            if (answer == CitizenConfirmAnswer.NOT_FIXED) {
                rec.status = ComplaintStatus.REOPENED
                rec.reopenedByCitizen = true
                reopenMeta = Triple(rec.complaintCode, rec.category, rec.area)
                officerNotify = AppNotification(
                    id = "notif-${UUID.randomUUID().toString().take(8)}",
                    userId = "officer-1",
                    complaintId = rec.complaintId,
                    complaintCode = rec.complaintCode,
                    type = NotificationType.REPAIR_DISPUTED.apiValue,
                    title = "Repair disputed: ${rec.complaintCode}",
                    message = note?.trim().orEmpty(),
                    isRead = false,
                    createdAt = Instant.now().toString(),
                )
            }
            conf
        } ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Repair record not found.")

        // Create a matching Module 8 reopen request when citizen disputes the repair.
        if (answer == CitizenConfirmAnswer.NOT_FIXED) {
            val meta = reopenMeta
            if (meta != null && trackingRepository is FakeTrackingRepository) {
                trackingRepository.ensureTrackedClosedForReopen(
                    complaintCode = meta.first,
                    category = meta.second,
                    area = meta.third,
                    completedAtIso = Instant.now().toString(),
                )
            }
            trackingRepository.submitReopenRequest(
                complaintId = meta?.first ?: complaintId,
                reason = note.orEmpty().trim(),
                photos = safePhotos.mapIndexed { idx, file ->
                    LocalPhotoItem(
                        id = "dispute-$idx",
                        uriString = file.toURI().toString(),
                        filePath = file.absolutePath,
                    )
                },
            )
            officerNotify?.let { emitNotification(it) }
        }
        return ApiResult.Success(saved)
    }

    override suspend fun flushPendingConfirmations(): Int {
        if (!networkUtils.isConnected()) return 0
        val pending = cacheDao.getPendingConfirmations()
        var synced = 0
        pending.forEach { entity ->
            val paths = runCatching { stringListAdapter.fromJson(entity.photoPathsJson).orEmpty() }
                .getOrDefault(emptyList())
            val files = paths.map { File(it) }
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

    override suspend fun getDashboardStats(): VerificationDashboardStats = synchronized(lock) {
        val waiting = records.values.count { it.status == ComplaintStatus.REPAIRED || it.reopenedByCitizen }
        val reopened = records.values.count { it.reopenedByCitizen }
        val avgHours = records.values
            .filter { it.status == ComplaintStatus.REPAIRED || it.status == ComplaintStatus.CLOSED }
            .map { it.waitingHours.toDouble() }
            .average()
            .takeIf { !it.isNaN() } ?: 0.0
        VerificationDashboardStats(
            waitingForVerification = waiting,
            reopenedAfterClose = reopened,
            avgVerifyHours = avgHours,
        )
    }

    override suspend fun getWorkerOutcomeMap(): Map<String, String> = synchronized(lock) {
        val outcomes = mutableMapOf<String, String>()
        records.values.forEach { rec ->
            val latest = rec.history.firstOrNull() ?: return@forEach
            outcomes[rec.complaintCode] = when (latest.decisionType) {
                VerificationDecisionType.VERIFIED -> "Verified"
                VerificationDecisionType.REWORK_NEEDED -> "Rework"
            }
        }
        outcomes
    }

    override suspend fun getVerificationConfig(): ApiResult<VerificationConfig> {
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in first.")
        if (user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only admins can view or change verification settings.")
        }
        return ApiResult.Success(synchronized(lock) { config })
    }

    override suspend fun updateVerificationConfig(config: VerificationConfig): ApiResult<VerificationConfig> {
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in first.")
        if (user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only admins can update verification settings.")
        }
        VerificationRules.validateConfig(config)?.let {
            return ApiResult.Error(ApiErrorType.VALIDATION, it)
        }
        val updated = synchronized(lock) {
            this.config = this.config.copy(
                locationRadiusM = config.locationRadiusM,
                confirmWindowDays = config.confirmWindowDays,
                minAiConfidence = config.minAiConfidence,
                updatedByName = user.fullName,
                updatedAt = Instant.now().toString(),
            )
            this.config
        }
        return ApiResult.Success(updated)
    }

    override suspend fun clearCache() {
        cacheDao.clearQueues()
        cacheDao.clearDetails()
        cacheDao.clearPendingConfirmations()
    }

    override suspend fun simulateConflictOnNextAction(complaintId: String) {
        synchronized(lock) {
            conflictArmedIds.add(complaintId)
        }
    }

    private suspend fun emitNotification(notification: AppNotification) {
        if (trackingRepository is FakeTrackingRepository) {
            trackingRepository.enqueueServerNotification(notification)
        } else {
            trackingRepository.saveIncomingNotification(notification)
        }
    }

    private fun SeedRecord.toQueueItem(minConfidence: Double): VerificationQueueItem {
        val effVerdict = VerificationRules.effectiveVerdict(ai, minConfidence)
        return VerificationQueueItem(
            complaintId = complaintId,
            complaintCode = complaintCode,
            category = category,
            area = area,
            department = department,
            workerName = workerName,
            status = status.apiValue,
            workCompletedAt = workCompletedAt,
            waitingHours = waitingHours,
            aiVerdict = effVerdict.apiValue,
            aiStatus = ai.status,
            qualityFlags = ai.qualityFlags,
            demoMode = ai.demoMode,
            isOverdue = waitingHours >= VerificationRules.OVERDUE_VERIFY_HOURS,
            reopenedByCitizen = reopenedByCitizen,
        )
    }

    private fun SeedRecord.toDetailResponse(): VerificationDetailResponse = VerificationDetailResponse(
        complaintId = complaintId,
        complaintCode = complaintCode,
        category = category,
        area = area,
        department = department,
        workerName = workerName,
        workerReworkCount = workerReworkCount,
        status = status.apiValue,
        evidence = evidence,
        aiVerification = ai,
        history = history.toList(),
        citizenConfirmation = citizenConfirmation,
        siteInspectionMarked = siteInspectionMarked,
    )

    private fun seedRecords() {
        // --- 12 complaints waiting for verification (`repaired`) ---
        addWaiting(
            id = "c-ver-101", code = "CE-2026-8101", category = "Pothole", area = "Indiranagar",
            dept = "Roads & Potholes", worker = "Ramesh Kumar", reworkCount = 0, waitingHours = 6,
            distanceM = 18.0, lat = 12.9784, lon = 77.6408,
            verdict = AiVerdict.APPEARS_RESOLVED, confidence = 0.88, sameLoc = 0.91, flags = emptyList(),
            desc = "Deep pothole filled with hot-mix bitumen and compacted flush with road surface.",
        )
        addWaiting(
            id = "c-ver-102", code = "CE-2026-8102", category = "Road Damage", area = "Koramangala",
            dept = "Roads & Potholes", worker = "Suresh Nair", reworkCount = 1, waitingHours = 14,
            distanceM = 34.0, lat = 12.9352, lon = 77.6245,
            verdict = AiVerdict.PROBLEM_STILL_VISIBLE, confidence = 0.79, sameLoc = 0.86, flags = emptyList(),
            desc = "Patched central cracked strip along 100ft road junction.",
            residual = listOf(
                AiDetection(
                    label = "road_damage",
                    confidence = 0.79f,
                    boundingBox = BoundingBox(x = 0.24f, y = 0.42f, width = 0.46f, height = 0.28f),
                ),
            ),
            annotatedAfter = "mock://annotated/c-ver-102-after",
        )
        addWaiting(
            id = "c-ver-103", code = "CE-2026-8103", category = "Garbage", area = "Jayanagar",
            dept = "Solid Waste", worker = "Anil Verma", reworkCount = 0, waitingHours = 9,
            distanceM = 28.0, lat = 12.9250, lon = 77.5938,
            verdict = AiVerdict.INCONCLUSIVE, confidence = 0.44, sameLoc = 0.62, flags = emptyList(),
            desc = "Cleared open dump beside corner transformer and disinfected kerb.",
        )
        addWaiting(
            id = "c-ver-104", code = "CE-2026-8104", category = "Drainage Blockage", area = "Whitefield",
            dept = "Stormwater Drains", worker = "Vikram Das", reworkCount = 0, waitingHours = 11,
            distanceM = 22.0, lat = 12.9698, lon = 77.7499,
            verdict = AiVerdict.APPEARS_RESOLVED, confidence = 0.71, sameLoc = 0.77,
            flags = listOf(VerificationQualityFlag.BLURRY),
            desc = "Removed silt and plastic debris from stormwater grate.",
        )
        addWaiting(
            id = "c-ver-105", code = "CE-2026-8105", category = "Broken Streetlight", area = "HSR Layout",
            dept = "Electrical", worker = "Mahesh Gowda", reworkCount = 0, waitingHours = 16,
            distanceM = 14.0, lat = 12.9121, lon = 77.6446,
            verdict = AiVerdict.INCONCLUSIVE, confidence = 0.58, sameLoc = 0.68,
            flags = listOf(VerificationQualityFlag.TOO_DARK),
            desc = "Replaced LED fixture and driver fuse on pole #42.",
        )
        addWaiting(
            id = "c-ver-106", code = "CE-2026-8106", category = "Waterlogging", area = "BTM Layout",
            dept = "Stormwater Drains", worker = "Ravi Shankar", reworkCount = 1, waitingHours = 18,
            distanceM = 40.0, lat = 12.9166, lon = 77.6101,
            verdict = AiVerdict.INCONCLUSIVE, confidence = 0.63, sameLoc = 0.24,
            flags = listOf(VerificationQualityFlag.DIFFERENT_SCENE),
            desc = "Pumped out stagnant water and unclogged side outflow.",
        )
        addWaiting(
            id = "c-ver-107", code = "CE-2026-8107", category = "Pothole", area = "Malleshwaram",
            dept = "Roads & Potholes", worker = "Karthik Rao", reworkCount = 0, waitingHours = 12,
            distanceM = 240.0, lat = 13.0031, lon = 77.5643, completionLatOffset = 0.0019,
            verdict = AiVerdict.APPEARS_RESOLVED, confidence = 0.81, sameLoc = 0.83,
            flags = listOf(VerificationQualityFlag.GPS_FAR),
            desc = "Filled pothole patch near 8th cross signal and rolled cold mix.",
        )
        addWaiting(
            id = "c-ver-108", code = "CE-2026-8108", category = "Garbage", area = "Rajajinagar",
            dept = "Solid Waste", worker = "Deepak Joshi", reworkCount = 0, waitingHours = 15,
            distanceM = null, lat = 12.9982, lon = 77.5530, includeCompletionGps = false,
            verdict = AiVerdict.APPEARS_RESOLVED, confidence = 0.77, sameLoc = 0.79,
            flags = listOf(VerificationQualityFlag.NO_GPS),
            desc = "Removed piled construction waste and swept sidewalk clear.",
        )
        addWaiting(
            id = "c-ver-109", code = "CE-2026-8109", category = "Road Damage", area = "Yelahanka",
            dept = "Roads & Potholes", worker = "Nagaraj K", reworkCount = 0, waitingHours = 4,
            distanceM = 12.0, lat = 13.1007, lon = 77.5963,
            verdict = AiVerdict.INCONCLUSIVE, confidence = 0.0, sameLoc = 0.0, flags = emptyList(),
            aiStatus = AiVerificationStatus.PENDING,
            desc = "Levelled sunken manhole collar and reinforced surrounding asphalt.",
        )
        addWaiting(
            id = "c-ver-110", code = "CE-2026-8110", category = "Broken Streetlight", area = "Hebbal",
            dept = "Electrical", worker = "Praveen M", reworkCount = 0, waitingHours = 7,
            distanceM = 20.0, lat = 13.0358, lon = 77.5970,
            verdict = AiVerdict.INCONCLUSIVE, confidence = 0.0, sameLoc = 0.0, flags = emptyList(),
            aiStatus = AiVerificationStatus.FAILED,
            desc = "Replaced damaged underground cable joint and tested dusk sensor.",
        )
        // Reopened / disputed by citizen (also counts as the 1 seeded dispute)
        addWaiting(
            id = "c-ver-111", code = "CE-2026-8111", category = "Pothole", area = "Indiranagar",
            dept = "Roads & Potholes", worker = "Ramesh Kumar", reworkCount = 1, waitingHours = 22,
            distanceM = 19.0, lat = 12.9719, lon = 77.6412,
            verdict = AiVerdict.PROBLEM_STILL_VISIBLE, confidence = 0.74, sameLoc = 0.88, flags = emptyList(),
            desc = "Initial patch washed away during rain; pending officer re-check.",
            overrideStatus = ComplaintStatus.REOPENED,
            reopenedByCitizen = true,
            priorHistory = mutableListOf(
                VerificationDecision(
                    id = "dec-prior-111",
                    complaintId = "c-ver-111",
                    decision = VerificationDecisionType.VERIFIED.apiValue,
                    reason = "Looks packed from initial dry-day photo.",
                    decidedByName = "Officer Priya",
                    decidedByRole = "Officer",
                    aiVerdictAtDecision = AiVerdict.APPEARS_RESOLVED.apiValue,
                    createdAt = isoHoursAgo(96),
                ),
            ),
            citizenConf = CitizenConfirmation(
                complaintId = "c-ver-111",
                answer = CitizenConfirmAnswer.NOT_FIXED.apiValue,
                note = "The patch sank after one night of rain and the pothole reopened wide.",
                photoUrls = listOf("mock://dispute/c-ver-111-1"),
                createdAt = isoHoursAgo(22),
            ),
        )
        addWaiting(
            id = "c-ver-112", code = "CE-2026-8112", category = "Drainage Blockage", area = "Banashankari",
            dept = "Stormwater Drains", worker = "Santosh B", reworkCount = 0, waitingHours = 36,
            distanceM = 31.0, lat = 12.9255, lon = 77.5468,
            verdict = AiVerdict.INCONCLUSIVE, confidence = 0.61, sameLoc = 0.59,
            flags = listOf(VerificationQualityFlag.WRONG_ANGLE),
            desc = "Jet-washed blocked drain culvert near bus stop.",
        )

        // --- 2 reworked tasks (`in_progress`) ---
        addReworked("c-ver-201", "CE-2026-8201", "Pothole", "Koramangala", "Ramesh Kumar", "Edges left unsealed; apply bitumen sealant around perimeter.")
        addReworked("c-ver-202", "CE-2026-8202", "Garbage", "Jayanagar", "Anil Verma", "Overflowing plastic bags remain behind the concrete bin.")

        // --- 3 citizen-confirmed closed complaints ---
        addConfirmedClosed("c-ver-301", "CE-2026-8301", "Broken Streetlight", "HSR Layout", "Mahesh Gowda", daysAgo = 2)
        addConfirmedClosed("c-ver-302", "CE-2026-8302", "Waterlogging", "Whitefield", "Vikram Das", daysAgo = 4)
        addConfirmedClosed("c-ver-303", "CE-2026-8303", "Road Damage", "Malleshwaram", "Karthik Rao", daysAgo = 6)
    }

    private fun addWaiting(
        id: String,
        code: String,
        category: String,
        area: String,
        dept: String,
        worker: String,
        reworkCount: Int,
        waitingHours: Int,
        distanceM: Double?,
        lat: Double,
        lon: Double,
        completionLatOffset: Double = 0.0001,
        includeCompletionGps: Boolean = true,
        verdict: AiVerdict,
        confidence: Double,
        sameLoc: Double,
        flags: List<VerificationQualityFlag>,
        aiStatus: AiVerificationStatus = AiVerificationStatus.COMPLETED,
        desc: String,
        residual: List<AiDetection> = emptyList(),
        annotatedAfter: String? = null,
        overrideStatus: ComplaintStatus = ComplaintStatus.REPAIRED,
        reopenedByCitizen: Boolean = false,
        priorHistory: MutableList<VerificationDecision> = mutableListOf(),
        citizenConf: CitizenConfirmation? = null,
    ) {
        val completedIso = isoHoursAgo(waitingHours)
        val evidence = RepairEvidence(
            taskId = "task-$id",
            complaintId = id,
            problemPhotos = listOf("mock://problem/$id-1", "mock://problem/$id-2"),
            beforePhotos = listOf("mock://before/$id"),
            afterPhotos = listOf("mock://after/$id"),
            annotatedProblemUrl = "mock://annotated/$id-problem",
            completionLatitude = if (includeCompletionGps) lat + completionLatOffset else null,
            completionLongitude = if (includeCompletionGps) lon else null,
            complaintLatitude = lat,
            complaintLongitude = lon,
            distanceFromSiteM = distanceM,
            photoTakenAt = listOf(isoHoursAgo(waitingHours + 2), completedIso),
            repairDescription = desc,
            materialsUsed = "Standard municipal kit",
            workStartedAt = isoHoursAgo(waitingHours + 3),
            workCompletedAt = completedIso,
        )
        val ai = AiVerification(
            complaintId = id,
            afterImageId = "img-after-$id",
            verdict = verdict.apiValue,
            confidence = confidence,
            sameLocationScore = sameLoc,
            qualityFlags = flags.map { it.apiValue },
            residualDetections = residual,
            annotatedAfterUrl = annotatedAfter,
            modelVersion = "rules-mock-v1",
            demoMode = true,
            status = aiStatus.apiValue,
            createdAt = completedIso,
        )
        records[id] = SeedRecord(
            complaintId = id,
            complaintCode = code,
            category = category,
            area = area,
            department = dept,
            workerId = "worker-1",
            workerName = worker,
            workerReworkCount = reworkCount,
            status = overrideStatus,
            waitingHours = waitingHours,
            workCompletedAt = completedIso,
            verifiedAtMillis = if (overrideStatus == ComplaintStatus.REOPENED) {
                System.currentTimeMillis() - 4L * 86_400_000L
            } else {
                null
            },
            evidence = evidence,
            ai = ai,
            history = priorHistory,
            citizenConfirmation = citizenConf,
            reopenedByCitizen = reopenedByCitizen,
        )
    }

    private fun addReworked(
        id: String,
        code: String,
        category: String,
        area: String,
        worker: String,
        reason: String,
    ) {
        val ts = isoHoursAgo(30)
        records[id] = SeedRecord(
            complaintId = id,
            complaintCode = code,
            category = category,
            area = area,
            department = "Roads & Potholes",
            workerId = "worker-1",
            workerName = worker,
            workerReworkCount = 1,
            status = ComplaintStatus.IN_PROGRESS,
            waitingHours = 30,
            workCompletedAt = ts,
            verifiedAtMillis = null,
            evidence = RepairEvidence(
                taskId = "task-$id",
                complaintId = id,
                problemPhotos = listOf("mock://problem/$id"),
                beforePhotos = listOf("mock://before/$id"),
                afterPhotos = listOf("mock://after/$id"),
                complaintLatitude = 12.93,
                complaintLongitude = 77.62,
                distanceFromSiteM = 20.0,
                repairDescription = "Initial repair submitted.",
                workCompletedAt = ts,
            ),
            ai = AiVerification(
                complaintId = id,
                verdict = AiVerdict.PROBLEM_STILL_VISIBLE.apiValue,
                confidence = 0.72,
                sameLocationScore = 0.84,
                demoMode = true,
                createdAt = ts,
            ),
            history = mutableListOf(
                VerificationDecision(
                    id = "dec-rw-$id",
                    complaintId = id,
                    decision = VerificationDecisionType.REWORK_NEEDED.apiValue,
                    reason = reason,
                    decidedByName = "Officer Priya",
                    decidedByRole = "Officer",
                    aiVerdictAtDecision = AiVerdict.PROBLEM_STILL_VISIBLE.apiValue,
                    createdAt = isoHoursAgo(26),
                ),
            ),
            citizenConfirmation = null,
        )
    }

    private fun addConfirmedClosed(
        id: String,
        code: String,
        category: String,
        area: String,
        worker: String,
        daysAgo: Int,
    ) {
        val verifiedMillis = System.currentTimeMillis() - daysAgo * 86_400_000L
        val verifiedIso = Instant.ofEpochMilli(verifiedMillis).toString()
        val completedIso = Instant.ofEpochMilli(verifiedMillis - 8L * 3_600_000L).toString()
        records[id] = SeedRecord(
            complaintId = id,
            complaintCode = code,
            category = category,
            area = area,
            department = "Municipal Works",
            workerId = "worker-1",
            workerName = worker,
            workerReworkCount = 0,
            status = ComplaintStatus.CLOSED,
            waitingHours = 8,
            workCompletedAt = completedIso,
            verifiedAtMillis = verifiedMillis,
            evidence = RepairEvidence(
                taskId = "task-$id",
                complaintId = id,
                problemPhotos = listOf("mock://problem/$id"),
                beforePhotos = listOf("mock://before/$id"),
                afterPhotos = listOf("mock://after/$id"),
                complaintLatitude = 12.95,
                complaintLongitude = 77.61,
                distanceFromSiteM = 15.0,
                repairDescription = "Completed and inspected on site.",
                workCompletedAt = completedIso,
            ),
            ai = AiVerification(
                complaintId = id,
                verdict = AiVerdict.APPEARS_RESOLVED.apiValue,
                confidence = 0.86,
                sameLocationScore = 0.90,
                demoMode = true,
                createdAt = completedIso,
            ),
            history = mutableListOf(
                VerificationDecision(
                    id = "dec-ok-$id",
                    complaintId = id,
                    decision = VerificationDecisionType.VERIFIED.apiValue,
                    reason = "Verified clean and safe.",
                    checklist = VerificationRules.defaultChecklist().map { it.copy(checked = true) },
                    decidedByName = "Officer Priya",
                    decidedByRole = "Officer",
                    aiVerdictAtDecision = AiVerdict.APPEARS_RESOLVED.apiValue,
                    createdAt = verifiedIso,
                ),
            ),
            citizenConfirmation = CitizenConfirmation(
                complaintId = id,
                answer = CitizenConfirmAnswer.CONFIRMED.apiValue,
                note = "Looks properly fixed, thank you!",
                createdAt = Instant.ofEpochMilli(verifiedMillis + 3_600_000L).toString(),
            ),
        )
    }

    private fun isoHoursAgo(hours: Int): String =
        Instant.now().minus(hours.toLong(), ChronoUnit.HOURS).toString()
}
