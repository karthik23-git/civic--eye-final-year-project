package com.civiceye.app.data.repository

import com.civiceye.app.data.local.DuplicateCacheDao
import com.civiceye.app.data.local.DuplicateDetailCacheEntity
import com.civiceye.app.data.local.DuplicateQueueCacheEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.SupportedComplaintEntity
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.CheckDuplicatesResponse
import com.civiceye.app.data.models.ComplaintDuplicatesResponse
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.DuplicateCandidate
import com.civiceye.app.data.models.DuplicateCandidateStatus
import com.civiceye.app.data.models.DuplicateComplaintSnapshot
import com.civiceye.app.data.models.DuplicateConfig
import com.civiceye.app.data.models.DuplicateConfidenceLevel
import com.civiceye.app.data.models.DuplicateDashboardStats
import com.civiceye.app.data.models.DuplicateGroup
import com.civiceye.app.data.models.DuplicateMethod
import com.civiceye.app.data.models.DuplicateQueueResponse
import com.civiceye.app.data.models.LinkHistoryAction
import com.civiceye.app.data.models.LinkHistoryItem
import com.civiceye.app.data.models.MapDuplicateGroupInfo
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.PublicDuplicateMatch
import com.civiceye.app.data.models.SupportReport
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.utils.DuplicateRules
import com.civiceye.app.utils.GeoUtils
import com.civiceye.app.utils.NetworkUtils
import com.squareup.moshi.Moshi
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Realistic mock implementation of Module 10 (Duplicate Complaint Detection)
 * used when `BuildConfig.USE_MOCK_API == true`.
 *
 * Seeds **15 complaints** forming **4 groups** (including a flattened transitive chain
 * `CE-2026-6025 -> CE-2026-6020 -> CE-2026-6001` and an "Action needed" withdrawn main group),
 * **6 suggested candidates** (low/medium/high), **1 action-needed pending item**, and
 * **3 rejected suggestions**, all marked `demo_mode = true`.
 */
@Singleton
class FakeDuplicateRepository @Inject constructor(
    private val cacheDao: DuplicateCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val trackingRepository: TrackingRepository,
    private val priorityRepository: PriorityRepository,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : DuplicateRepository {

    private val queueAdapter = moshi.adapter(DuplicateQueueResponse::class.java)
    private val detailAdapter = moshi.adapter(ComplaintDuplicatesResponse::class.java)

    private val lock = Any()
    private var seeded = false
    private var historySeq = 100
    private var notifSeq = 500
    private var conflictTargetId: String? = null

    private val complaints = linkedMapOf<String, DuplicateComplaintSnapshot>()
    // childId -> parentId (flattened on read via DuplicateRules.resolveRootMain)
    private val parentLinks = linkedMapOf<String, String>()
    private val candidates = linkedMapOf<String, DuplicateCandidate>()
    private val supportReports = mutableMapOf<String, MutableList<SupportReport>>()
    private val linkHistory = mutableMapOf<String, MutableList<LinkHistoryItem>>()
    private val groupCreatedAt = mutableMapOf<String, String>()

    private var config: DuplicateConfig = DuplicateRules.defaultConfig().copy(
        confirmedCount = 5,
        rejectedCount = 3,
        updatedByName = "Admin (Seeded)",
        updatedAt = isoDaysAgo(5),
    )

    private fun ensureSeeded() {
        synchronized(lock) {
            if (seeded) return
            seeded = true

            // ---- 15 seeded complaints across Erode (NO citizen PII) ----
            // Group 1: Pothole cluster at Erode Bus Stand (12 citizens affected: 1 main + 2 linked + 9 supporters)
            putComplaint(
                id = "CE-2026-6007",
                category = "Pothole",
                aiCategory = "pothole",
                status = ComplaintStatus.UNDER_REVIEW,
                description = "Deep pothole near Erode Bus Stand exit causing vehicles to swerve sharply.",
                area = "Erode Bus Stand",
                lat = 11.3410,
                lng = 77.7172,
                daysAgo = 3,
                supporters = 10,
            )
            putComplaint(
                id = "CE-2026-6012",
                category = "Pothole",
                aiCategory = "pothole",
                status = ComplaintStatus.UNDER_REVIEW,
                description = "Large road crater right beside bus bay 3 gate.",
                area = "Erode Bus Stand",
                lat = 11.34115,
                lng = 77.71732,
                daysAgo = 2,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6015",
                category = "Road Damage",
                aiCategory = "pothole",
                status = ComplaintStatus.SUBMITTED,
                description = "Broken asphalt patch at bus stand main exit lane.",
                area = "Erode Bus Stand",
                lat = 11.34108,
                lng = 77.71708,
                daysAgo = 1,
                supporters = 1,
            )

            // Group 2: Transitive chain CE-2026-6025 -> CE-2026-6020 -> CE-2026-6001 (flattened automatically)
            putComplaint(
                id = "CE-2026-6001",
                category = "Road Damage",
                aiCategory = "road_damage",
                status = ComplaintStatus.ASSIGNED,
                description = "Cracked road edge near Perundurai Road signal junction.",
                area = "Perundurai Road",
                lat = 11.3358,
                lng = 77.7026,
                daysAgo = 8,
                supporters = 2,
            )
            putComplaint(
                id = "CE-2026-6020",
                category = "Road Damage",
                aiCategory = "road_damage",
                status = ComplaintStatus.UNDER_REVIEW,
                description = "Road surface peeling near Perundurai Road bus stop.",
                area = "Perundurai Road",
                lat = 11.33592,
                lng = 77.70272,
                daysAgo = 6,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6025",
                category = "Pothole",
                aiCategory = "pothole",
                status = ComplaintStatus.SUBMITTED,
                description = "Wide pothole formed along the damaged Perundurai Road signal edge.",
                area = "Perundurai Road",
                lat = 11.33601,
                lng = 77.70279,
                daysAgo = 4,
                supporters = 1,
            )

            // Group 3: "Action needed" — main complaint was withdrawn, linked reports need a new main
            putComplaint(
                id = "CE-2026-6009",
                category = "Garbage",
                aiCategory = "garbage",
                status = ComplaintStatus.WITHDRAWN,
                description = "Overflowing waste pile behind Mettur Road vegetable stalls.",
                area = "Mettur Road",
                lat = 11.3472,
                lng = 77.7219,
                daysAgo = 10,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6021",
                category = "Garbage",
                aiCategory = "garbage",
                status = ComplaintStatus.UNDER_REVIEW,
                description = "Garbage heap uncollected behind Mettur Road market lane.",
                area = "Mettur Road",
                lat = 11.34730,
                lng = 77.72195,
                daysAgo = 9,
                supporters = 2,
            )
            putComplaint(
                id = "CE-2026-6022",
                category = "Garbage",
                aiCategory = "garbage",
                status = ComplaintStatus.SUBMITTED,
                description = "Foul smell from uncollected market waste near stall 12.",
                area = "Mettur Road",
                lat = 11.34712,
                lng = 77.72206,
                daysAgo = 7,
                supporters = 1,
            )

            // Group 4: Drainage blockage at Thindal (1 main + 1 linked + 3 supporters)
            putComplaint(
                id = "CE-2026-6005",
                category = "Drainage Blockage",
                aiCategory = "drainage_blockage",
                status = ComplaintStatus.WORK_ASSIGNED,
                description = "Blocked storm drain overflowing onto Thindal main service lane.",
                area = "Thindal",
                lat = 11.3265,
                lng = 77.6778,
                daysAgo = 5,
                supporters = 3,
            )
            putComplaint(
                id = "CE-2026-6019",
                category = "Waterlogging",
                aiCategory = "waterlogging",
                status = ComplaintStatus.UNDER_REVIEW,
                description = "Stagnant water across Thindal service road after drain overflow.",
                area = "Thindal",
                lat = 11.32662,
                lng = 77.67791,
                daysAgo = 4,
                supporters = 1,
            )

            // Standalone complaints used for suggested & rejected duplicate pairs
            putComplaint(
                id = "CE-2026-6030",
                category = "Pothole",
                aiCategory = "pothole",
                status = ComplaintStatus.SUBMITTED,
                description = "Deep pothole near bus stand north exit causing scooter skids.",
                area = "Erode Bus Stand",
                lat = 11.34112,
                lng = 77.71725,
                daysAgo = 0,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6031",
                category = "Broken Streetlight",
                aiCategory = "broken_streetlight",
                status = ComplaintStatus.UNDER_REVIEW,
                description = "Two streetlights completely dark along Surampatti four-road.",
                area = "Surampatti",
                lat = 11.3228,
                lng = 77.7235,
                daysAgo = 6,
                supporters = 4,
            )
            putComplaint(
                id = "CE-2026-6032",
                category = "Broken Streetlight",
                aiCategory = "broken_streetlight",
                status = ComplaintStatus.SUBMITTED,
                description = "Streetlight pole flickering and off at Surampatti junction.",
                area = "Surampatti",
                lat = 11.32295,
                lng = 77.72365,
                daysAgo = 2,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6033",
                category = "Waterlogging",
                aiCategory = "waterlogging",
                status = ComplaintStatus.SUBMITTED,
                description = "Rainwater standing near Sathy Road underpass sidewalk.",
                area = "Sathy Road",
                lat = 11.3515,
                lng = 77.7145,
                daysAgo = 5,
                supporters = 2,
            )
            putComplaint(
                id = "CE-2026-6034",
                category = "Drainage Blockage",
                aiCategory = "drainage_blockage",
                status = ComplaintStatus.SUBMITTED,
                description = "Drain cover clogged with plastic near Sathy Road corner.",
                area = "Sathy Road",
                lat = 11.35178,
                lng = 77.71472,
                daysAgo = 1,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6035",
                category = "Road Damage",
                aiCategory = "road_damage",
                status = ComplaintStatus.UNDER_REVIEW,
                description = "Broken shoulder slab at Sampath Nagar park entrance.",
                area = "Sampath Nagar",
                lat = 11.3312,
                lng = 77.7074,
                daysAgo = 7,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6036",
                category = "Pothole",
                aiCategory = "pothole",
                status = ComplaintStatus.SUBMITTED,
                description = "Small pothole forming outside Sampath Nagar park gate.",
                area = "Sampath Nagar",
                lat = 11.33152,
                lng = 77.70761,
                daysAgo = 1,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6037",
                category = "Garbage",
                aiCategory = "garbage",
                status = ComplaintStatus.SUBMITTED,
                description = "Overflowing dustbin beside Karungalpalayam clinic.",
                area = "Karungalpalayam",
                lat = 11.3542,
                lng = 77.7341,
                daysAgo = 4,
                supporters = 1,
            )
            putComplaint(
                id = "CE-2026-6038",
                category = "Garbage",
                aiCategory = "garbage",
                status = ComplaintStatus.SUBMITTED,
                description = "Unattended plastic waste near Karungalpalayam bus bay.",
                area = "Karungalpalayam",
                lat = 11.35455,
                lng = 77.73432,
                daysAgo = 1,
                supporters = 1,
            )

            // ---- Confirmed links (4 groups, including chain CE-2026-6025 -> CE-2026-6020 -> CE-2026-6001) ----
            parentLinks["CE-2026-6012"] = "CE-2026-6007"
            parentLinks["CE-2026-6015"] = "CE-2026-6007"
            parentLinks["CE-2026-6020"] = "CE-2026-6001"
            parentLinks["CE-2026-6025"] = "CE-2026-6020" // transitive chain!
            parentLinks["CE-2026-6021"] = "CE-2026-6009" // withdrawn main -> Action needed
            parentLinks["CE-2026-6022"] = "CE-2026-6009"
            parentLinks["CE-2026-6019"] = "CE-2026-6005"

            groupCreatedAt["CE-2026-6007"] = isoDaysAgo(2)
            groupCreatedAt["CE-2026-6001"] = isoDaysAgo(6)
            groupCreatedAt["CE-2026-6009"] = isoDaysAgo(9)
            groupCreatedAt["CE-2026-6005"] = isoDaysAgo(4)

            // Seed realistic support reports for Group 1 (makes 1 + 2 linked + 9 = 12 affected)
            val seededSupports = (1..9).map { i ->
                SupportReport(
                    id = "sup-seed-$i",
                    mainComplaintId = "CE-2026-6007",
                    citizenId = "u-other-citizen-$i",
                    note = if (i % 2 == 0) "Saw the same pothole during morning commute." else null,
                    latitude = 11.3410 + (i * 0.00002),
                    longitude = 77.7172 + (i * 0.00001),
                    createdAt = isoDaysAgo(2, hoursAgo = i * 3),
                )
            }
            supportReports["CE-2026-6007"] = seededSupports.toMutableList()
            supportReports["CE-2026-6001"] = mutableListOf(
                SupportReport(
                    id = "sup-seed-20",
                    mainComplaintId = "CE-2026-6001",
                    citizenId = "u-other-citizen-20",
                    note = "Cracked edge is getting wider.",
                    latitude = 11.33585,
                    longitude = 77.70265,
                    createdAt = isoDaysAgo(5),
                ),
            )
            supportReports["CE-2026-6005"] = mutableListOf(
                SupportReport("sup-seed-30", "CE-2026-6005", "u-other-citizen-30", "Water entering shop front.", emptyList(), 11.32655, 77.67782, isoDaysAgo(3)),
                SupportReport("sup-seed-31", "CE-2026-6005", "u-other-citizen-31", null, emptyList(), 11.32658, 77.67785, isoDaysAgo(2)),
            )

            // Seed link history
            addHistory("CE-2026-6007", LinkHistoryAction.LINKED, "Inspector Karthik", "Officer", "Same pothole beside Erode Bus Stand exit lane.", isoDaysAgo(2))
            addHistory("CE-2026-6007", LinkHistoryAction.LINKED, "Inspector Karthik", "Officer", "Confirmed matching bay 3 crater photo.", isoDaysAgo(1))
            addHistory("CE-2026-6007", LinkHistoryAction.SUPPORT_ADDED, "Citizen", "Citizen", "8 neighbours added support for this pothole.", isoDaysAgo(1, 2))
            addHistory("CE-2026-6001", LinkHistoryAction.LINKED, "Inspector Meera", "Officer", "Flattened chain CE-2026-6025 -> CE-2026-6020 -> CE-2026-6001.", isoDaysAgo(4))
            addHistory("CE-2026-6009", LinkHistoryAction.LINKED, "Inspector Karthik", "Officer", "Same overflowing garbage behind Mettur Road stalls.", isoDaysAgo(8))
            addHistory("CE-2026-6005", LinkHistoryAction.LINKED, "Inspector Meera", "Officer", "Drain blockage and standing water share root cause.", isoDaysAgo(3))

            // ---- 6 Suggested Candidates (2 high, 2 medium, 2 low) ----
            addCandidate(
                id = "cand-1",
                complaintId = "CE-2026-6030",
                matchedId = "CE-2026-6007",
                sameCategory = true,
                imageSimilarity = 0.86,
                score = 91,
                method = DuplicateMethod.GPS_PLUS_IMAGE,
                status = DuplicateCandidateStatus.SUGGESTED,
                daysAgo = 0,
            )
            addCandidate(
                id = "cand-2",
                complaintId = "CE-2026-6032",
                matchedId = "CE-2026-6031",
                sameCategory = true,
                imageSimilarity = 0.74,
                score = 84,
                method = DuplicateMethod.GPS_PLUS_IMAGE,
                status = DuplicateCandidateStatus.SUGGESTED,
                daysAgo = 2,
            )
            addCandidate(
                id = "cand-3",
                complaintId = "CE-2026-6034",
                matchedId = "CE-2026-6033",
                sameCategory = false,
                imageSimilarity = 0.58,
                score = 71,
                method = DuplicateMethod.GPS_PLUS_IMAGE,
                status = DuplicateCandidateStatus.SUGGESTED,
                daysAgo = 1,
            )
            addCandidate(
                id = "cand-4",
                complaintId = "CE-2026-6036",
                matchedId = "CE-2026-6035",
                sameCategory = false,
                imageSimilarity = null,
                score = 62,
                method = DuplicateMethod.GPS_RULES,
                status = DuplicateCandidateStatus.SUGGESTED,
                daysAgo = 1,
            )
            addCandidate(
                id = "cand-5",
                complaintId = "CE-2026-6038",
                matchedId = "CE-2026-6037",
                sameCategory = true,
                imageSimilarity = null,
                score = 48,
                method = DuplicateMethod.GPS_RULES,
                status = DuplicateCandidateStatus.SUGGESTED,
                daysAgo = 1,
            )
            addCandidate(
                id = "cand-6",
                complaintId = "CE-2026-6036",
                matchedId = "CE-2026-6001",
                sameCategory = true,
                imageSimilarity = null,
                score = 39,
                method = DuplicateMethod.GPS_RULES,
                status = DuplicateCandidateStatus.SUGGESTED,
                daysAgo = 1,
            )

            // Action-needed item for Group 3 (withdrawn main complaint)
            addCandidate(
                id = "cand-action-1",
                complaintId = "CE-2026-6021",
                matchedId = "CE-2026-6022",
                sameCategory = true,
                imageSimilarity = 0.78,
                score = 86,
                method = DuplicateMethod.GPS_PLUS_IMAGE,
                status = DuplicateCandidateStatus.AUTO_LINKED_PENDING,
                daysAgo = 1,
                actionNeeded = true,
                actionNeededReason = "Original main complaint CE-2026-6009 was withdrawn. Choose a new main complaint.",
            )

            // ---- 3 Rejected Suggestions ----
            addCandidate(
                id = "cand-rej-1",
                complaintId = "CE-2026-6037",
                matchedId = "CE-2026-6009",
                sameCategory = true,
                imageSimilarity = 0.21,
                score = 34,
                method = DuplicateMethod.GPS_PLUS_IMAGE,
                status = DuplicateCandidateStatus.REJECTED,
                daysAgo = 3,
            )
            addCandidate(
                id = "cand-rej-2",
                complaintId = "CE-2026-6034",
                matchedId = "CE-2026-6005",
                sameCategory = true,
                imageSimilarity = null,
                score = 31,
                method = DuplicateMethod.GPS_RULES,
                status = DuplicateCandidateStatus.REJECTED,
                daysAgo = 2,
            )
            addCandidate(
                id = "cand-rej-3",
                complaintId = "CE-2026-6032",
                matchedId = "CE-2026-6007",
                sameCategory = false,
                imageSimilarity = null,
                score = 22,
                method = DuplicateMethod.GPS_RULES,
                status = DuplicateCandidateStatus.REJECTED,
                daysAgo = 4,
            )
        }
    }

    private fun putComplaint(
        id: String,
        category: String,
        aiCategory: String?,
        status: ComplaintStatus,
        description: String,
        area: String,
        lat: Double,
        lng: Double,
        daysAgo: Int,
        supporters: Int,
    ) {
        complaints[id] = DuplicateComplaintSnapshot(
            id = id,
            complaintCode = id,
            category = category,
            aiCategory = aiCategory,
            status = status.apiValue,
            description = description,
            area = area,
            latitude = lat,
            longitude = lng,
            photoUrl = null,
            createdAt = isoDaysAgo(daysAgo),
            supporterCount = supporters,
        )
    }

    private fun addCandidate(
        id: String,
        complaintId: String,
        matchedId: String,
        sameCategory: Boolean,
        imageSimilarity: Double?,
        score: Int,
        method: DuplicateMethod,
        status: DuplicateCandidateStatus,
        daysAgo: Int,
        actionNeeded: Boolean = false,
        actionNeededReason: String? = null,
    ) {
        val a = complaints[complaintId]
        val b = complaints[matchedId]
        val dist = if (a != null && b != null) {
            GeoUtils.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude).roundToInt().toDouble()
        } else {
            24.0
        }
        val gapHours = (daysAgo + 1) * 18.0
        val conf = DuplicateRules.confidenceForScore(score, config.thresholds)
        candidates[id] = DuplicateCandidate(
            id = id,
            complaintId = complaintId,
            matchedComplaintId = matchedId,
            distanceM = dist,
            sameCategory = sameCategory,
            timeGapHours = gapHours,
            imageSimilarity = imageSimilarity,
            score = score,
            confidenceLevel = conf.apiValue,
            method = method.apiValue,
            demoMode = true,
            status = status.apiValue,
            createdAt = isoDaysAgo(daysAgo),
            complaintSummary = a,
            matchedSummary = b,
            actionNeeded = actionNeeded,
            actionNeededReason = actionNeededReason,
        )
    }

    private fun addHistory(
        complaintId: String,
        action: LinkHistoryAction,
        byName: String,
        byRole: String,
        reason: String,
        createdAt: String = isoNow(),
    ) {
        val list = linkHistory.getOrPut(complaintId) { mutableListOf() }
        list.add(
            0,
            LinkHistoryItem(
                id = "lh-${++historySeq}",
                complaintId = complaintId,
                action = action.apiValue,
                byName = byName,
                byRole = byRole,
                reason = reason,
                createdAt = createdAt,
            ),
        )
    }

    override suspend fun checkDuplicates(
        categoryId: String,
        latitude: Double,
        longitude: Double,
        imageFile: File?,
    ): ApiResult<CheckDuplicatesResponse> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Duplicate check needs internet")
        }
        delay(350)

        val currentConfig = synchronized(lock) { config }
        val matches = synchronized(lock) {
            complaints.values
                .filter { snap ->
                    val rootId = DuplicateRules.resolveRootMain(snap.id, parentLinks)
                    rootId == snap.id &&
                        snap.complaintStatus != ComplaintStatus.WITHDRAWN &&
                        DuplicateRules.isEligibleCandidate(
                            distanceM = GeoUtils.distanceMeters(latitude, longitude, snap.latitude, snap.longitude),
                            timeGapHours = 24.0,
                            categoryA = categoryId,
                            categoryB = snap.category,
                            mainStatus = snap.complaintStatus,
                            config = currentConfig,
                        )
                }
                .map { snap ->
                    val dist = GeoUtils.distanceMeters(latitude, longitude, snap.latitude, snap.longitude)
                    val score = computeMockScore(dist, categoryId, snap.category, imageFile != null, currentConfig)
                    val conf = DuplicateRules.confidenceForScore(score, currentConfig.thresholds)
                    val method = if (imageFile != null) DuplicateMethod.GPS_PLUS_IMAGE else DuplicateMethod.GPS_RULES
                    val group = buildGroupLocked(snap.id)
                    PublicDuplicateMatch(
                        id = snap.id,
                        complaintCode = snap.complaintCode,
                        category = snap.category,
                        status = snap.status,
                        distanceM = dist.roundToInt().toDouble(),
                        area = snap.area,
                        thumbnail = snap.photoUrl,
                        createdAt = snap.createdAt,
                        supporterCount = group?.affectedCount ?: snap.supporterCount,
                        confidenceLevel = conf.apiValue,
                        method = method.apiValue,
                        demoMode = true,
                    )
                }
                .sortedBy { it.distanceM }
                .take(3)
        }
        val method = if (imageFile != null) DuplicateMethod.GPS_PLUS_IMAGE.apiValue else DuplicateMethod.GPS_RULES.apiValue
        return ApiResult.Success(CheckDuplicatesResponse(matches = matches, demoMode = true, method = method))
    }

    private fun computeMockScore(
        distM: Double,
        catA: String,
        catB: String,
        hasImage: Boolean,
        cfg: DuplicateConfig,
    ): Int {
        val distFactor = (1.0 - (distM / cfg.radiusM.coerceAtLeast(1)).coerceIn(0.0, 1.0)) * 60.0
        val catFactor = if (catA.equals(catB, ignoreCase = true)) 25.0 else 15.0
        val imgFactor = if (hasImage) cfg.imageWeightPercent * 0.25 else 0.0
        return (distFactor + catFactor + imgFactor).roundToInt().coerceIn(25, 96)
    }

    override suspend fun addSupport(
        mainId: String,
        note: String?,
        latitude: Double,
        longitude: Double,
        photos: List<File>,
    ): ApiResult<SupportReport> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to add support.")
        }
        delay(250)

        val user = tokenStorage.getUser()
        val citizenId = user?.id ?: "u-citizen-1"
        val userName = user?.fullName ?: "Citizen"

        var crossedMilestone: Int? = null
        var targetRootId = mainId
        val report = synchronized(lock) {
            targetRootId = DuplicateRules.resolveRootMain(mainId, parentLinks)
            val main = complaints[targetRootId]
                ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
            if (main.complaintStatus == ComplaintStatus.CLOSED || main.complaintStatus == ComplaintStatus.REJECTED) {
                return ApiResult.Error(
                    ApiErrorType.CONFLICT,
                    "This complaint is already ${main.complaintStatus.label.lowercase()}. Please file a new report or reopen it.",
                )
            }
            val list = supportReports.getOrPut(targetRootId) { mutableListOf() }
            if (DuplicateRules.hasCitizenAlreadySupported(citizenId, list.map { it.citizenId })) {
                return ApiResult.Error(
                    ApiErrorType.CONFLICT,
                    "You have already supported ${main.complaintCode}.",
                )
            }
            val oldAffected = computeAffectedCountLocked(targetRootId)
            val created = SupportReport(
                id = "sup-${++historySeq}",
                mainComplaintId = targetRootId,
                citizenId = citizenId,
                note = note?.trim()?.takeIf { it.isNotBlank() },
                photoUrls = photos.take(DuplicateRules.MAX_SUPPORT_PHOTOS).map { it.absolutePath },
                latitude = latitude,
                longitude = longitude,
                createdAt = isoNow(),
            )
            list.add(0, created)
            complaints[targetRootId] = main.copy(supporterCount = main.supporterCount + 1)
            addHistory(
                complaintId = targetRootId,
                action = LinkHistoryAction.SUPPORT_ADDED,
                byName = userName,
                byRole = "Citizen",
                reason = note?.trim()?.takeIf { it.isNotBlank() } ?: "Citizen confirmed this is the same issue.",
            )
            val newAffected = computeAffectedCountLocked(targetRootId)
            crossedMilestone = DuplicateRules.crossedSupporterMilestone(oldAffected, newAffected)
            created
        }

        cacheDao.upsertSupported(
            SupportedComplaintEntity(
                compositeKey = "$citizenId|$targetRootId",
                citizenId = citizenId,
                mainComplaintId = targetRootId,
                createdAt = report.createdAt,
            ),
        )

        // Feed Module 9 priority recalculation signal (safe best-effort).
        runCatching {
            priorityRepository.simulateNewSignalRecalculation(
                targetRootId,
                "Citizen added support ('same issue' report).",
            )
        }

        crossedMilestone?.let { milestone ->
            emitNotification(
                userId = "u-officer-1",
                complaintId = targetRootId,
                complaintCode = targetRootId,
                type = NotificationType.SUPPORTERS_MILESTONE,
                title = "$milestone citizens affected by $targetRootId",
                message = "Citizen support reached the $milestone-affected milestone. Review priority if needed.",
            )
        }

        return ApiResult.Success(report)
    }

    override suspend fun getSupportedComplaintIds(): Set<String> {
        val uid = tokenStorage.getUser()?.id ?: "u-citizen-1"
        val cached = cacheDao.getSupportedIds(uid).toSet()
        val mem = synchronized(lock) {
            supportReports.entries
                .filter { (_, list) -> list.any { it.citizenId == uid } }
                .map { it.key }
                .toSet()
        }
        return cached + mem
    }

    override suspend fun getComplaintDuplicates(
        complaintId: String,
    ): ApiResult<DuplicateFetchResult<ComplaintDuplicatesResponse>> {
        ensureSeeded()
        val role = tokenStorage.getUser()?.userRole ?: UserRole.CITIZEN
        val isStaff = role == UserRole.OFFICER || role == UserRole.ADMIN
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
                    offlineMessage = "Offline mode — showing cached duplicate info (read-only).",
                ),
            )
        }

        delay(180)
        val raw = synchronized(lock) {
            val mainId = DuplicateRules.resolveRootMain(complaintId, parentLinks)
            val main = complaints[mainId]
            val group = buildGroupLocked(mainId)
            val relatedCandidates = if (isStaff) {
                candidates.values
                    .filter { it.complaintId == complaintId || it.matchedComplaintId == complaintId || it.complaintId == mainId || it.matchedComplaintId == mainId }
                    .sortedByDescending { it.score }
            } else {
                emptyList()
            }
            ComplaintDuplicatesResponse(
                complaintId = complaintId,
                mainComplaintId = mainId,
                isLinkedToMain = mainId != complaintId,
                supporterCount = group?.let { it.affectedCount } ?: (main?.supporterCount ?: 1),
                affectedCount = group?.affectedCount ?: (main?.supporterCount ?: 1),
                mainStatus = main?.status,
                candidates = relatedCandidates,
                group = if (isStaff) group else null,
                linkHistory = if (isStaff) (linkHistory[mainId].orEmpty() + if (complaintId != mainId) linkHistory[complaintId].orEmpty() else emptyList()).distinctBy { it.id } else emptyList(),
                demoMode = true,
            )
        }

        val safe = if (isStaff) raw else DuplicateRules.toCitizenView(raw)
        cacheDao.upsertDetail(
            DuplicateDetailCacheEntity(
                complaintId = complaintId,
                payloadJson = detailAdapter.toJson(safe),
                viewerRole = roleKey,
            ),
        )
        return ApiResult.Success(DuplicateFetchResult(data = safe))
    }

    override suspend fun getOfficerDuplicates(
        filters: DuplicateQueueFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<DuplicateFetchResult<DuplicateQueueResponse>> {
        ensureSeeded()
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

        delay(220)
        val res = synchronized(lock) {
            val refreshed = candidates.values.map { enrichCandidateLocked(it) }
            val filtered = refreshed.filter { c ->
                val matchesConf = filters.confidenceLevel.isNullOrBlank() ||
                    c.confidenceLevel.equals(filters.confidenceLevel, ignoreCase = true)
                val matchesCat = filters.category.isNullOrBlank() ||
                    (c.complaintSummary?.category?.equals(filters.category, ignoreCase = true) == true) ||
                    (c.matchedSummary?.category?.equals(filters.category, ignoreCase = true) == true)
                val matchesArea = filters.area.isNullOrBlank() ||
                    (c.complaintSummary?.area?.equals(filters.area, ignoreCase = true) == true) ||
                    (c.matchedSummary?.area?.equals(filters.area, ignoreCase = true) == true)
                val matchesStatus = when {
                    filters.status.isNullOrBlank() -> true
                    filters.status.equals("suggested", ignoreCase = true) ->
                        c.candidateStatus == DuplicateCandidateStatus.SUGGESTED || c.candidateStatus == DuplicateCandidateStatus.AUTO_LINKED_PENDING
                    else -> c.status.equals(filters.status, ignoreCase = true)
                }
                matchesConf && matchesCat && matchesArea && matchesStatus
            }.sortedWith(compareByDescending<DuplicateCandidate> { it.actionNeeded }.thenByDescending { it.score })

            val safePage = page.coerceAtLeast(1)
            val from = ((safePage - 1) * pageSize).coerceAtMost(filtered.size)
            val to = (from + pageSize).coerceAtMost(filtered.size)
            val actionNeededCount = candidates.values.count { it.actionNeeded && it.candidateStatus == DuplicateCandidateStatus.AUTO_LINKED_PENDING }
            val totalLinked = parentLinks.size

            DuplicateQueueResponse(
                items = filtered.subList(from, to),
                page = safePage,
                pageSize = pageSize,
                total = filtered.size,
                hasMore = to < filtered.size,
                actionNeededCount = actionNeededCount,
                totalLinkedReports = totalLinked,
            )
        }

        cacheDao.upsertQueue(DuplicateQueueCacheEntity(filterKey = key, payloadJson = queueAdapter.toJson(res)))
        return ApiResult.Success(DuplicateFetchResult(data = res))
    }

    override suspend fun getCandidateById(candidateId: String): ApiResult<DuplicateFetchResult<DuplicateCandidate>> {
        ensureSeeded()
        val found = synchronized(lock) { candidates[candidateId]?.let { enrichCandidateLocked(it) } }
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Duplicate suggestion not found.")
        return ApiResult.Success(
            DuplicateFetchResult(
                data = found,
                fromCache = !networkUtils.isConnected(),
                offlineMessage = if (!networkUtils.isConnected()) "Offline mode — read-only preview." else null,
            ),
        )
    }

    override suspend fun confirmDuplicate(candidateId: String): ApiResult<DuplicateGroup> {
        ensureSeeded()
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to confirm link.")
        val role = tokenStorage.getUser()?.userRole ?: UserRole.CITIZEN
        if (role != UserRole.OFFICER && role != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers can confirm duplicate links.")
        }
        delay(240)
        if (consumeConflict(candidateId)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Another officer already updated this duplicate suggestion. Refreshing latest state.")
        }

        val actor = tokenStorage.getUser()?.fullName ?: "Officer"
        var rootMainId = ""
        var linkedId = ""
        val group = synchronized(lock) {
            val cand = candidates[candidateId]
                ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Duplicate suggestion not found.")
            if (cand.candidateStatus == DuplicateCandidateStatus.CONFIRMED) {
                return ApiResult.Error(ApiErrorType.CONFLICT, "This suggestion was already confirmed.")
            }
            val mainRoot = DuplicateRules.resolveRootMain(cand.matchedComplaintId, parentLinks)
            val mainSnap = complaints[mainRoot]
            if (mainSnap != null && (mainSnap.complaintStatus == ComplaintStatus.CLOSED || mainSnap.complaintStatus == ComplaintStatus.REJECTED)) {
                return ApiResult.Error(ApiErrorType.CONFLICT, "Cannot link to a ${mainSnap.complaintStatus.label.lowercase()} complaint.")
            }
            linkedId = cand.complaintId
            rootMainId = mainRoot
            if (linkedId != rootMainId) {
                parentLinks[linkedId] = rootMainId
                // Flatten any reports that were previously pointing to linkedId.
                parentLinks.keys.toList().forEach { id ->
                    if (parentLinks[id] == linkedId && id != rootMainId) {
                        parentLinks[id] = rootMainId
                    }
                }
            }
            groupCreatedAt.putIfAbsent(rootMainId, isoNow())
            candidates[candidateId] = cand.copy(
                status = DuplicateCandidateStatus.CONFIRMED.apiValue,
                actionNeeded = false,
                actionNeededReason = null,
            )
            config = config.copy(confirmedCount = config.confirmedCount + 1)
            addHistory(
                complaintId = rootMainId,
                action = LinkHistoryAction.LINKED,
                byName = actor,
                byRole = role.displayName,
                reason = "Confirmed $linkedId as duplicate of $rootMainId (score ${cand.score}/100, ${cand.confidence.label}).",
            )
            buildGroupLocked(rootMainId)
        } ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Could not build duplicate group.")

        // Notify citizen and nudge Module 9 priority recalculation.
        emitNotification(
            userId = "u-citizen-1",
            complaintId = linkedId,
            complaintCode = linkedId,
            type = NotificationType.REPORT_LINKED,
            title = "Your report was linked to $rootMainId",
            message = "Your complaint $linkedId is tracked together with main complaint $rootMainId.",
        )
        runCatching {
            priorityRepository.simulateNewSignalRecalculation(rootMainId, "Duplicate report $linkedId confirmed and linked.")
        }
        return ApiResult.Success(group)
    }

    override suspend fun rejectDuplicate(candidateId: String, reason: String?): ApiResult<DuplicateCandidate> {
        ensureSeeded()
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to reject suggestion.")
        val role = tokenStorage.getUser()?.userRole ?: UserRole.CITIZEN
        if (role != UserRole.OFFICER && role != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers can reject duplicate suggestions.")
        }
        delay(200)
        if (consumeConflict(candidateId)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Another officer already updated this duplicate suggestion. Refreshing latest state.")
        }

        val actor = tokenStorage.getUser()?.fullName ?: "Officer"
        val updated = synchronized(lock) {
            val cand = candidates[candidateId]
                ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Duplicate suggestion not found.")
            val next = cand.copy(
                status = DuplicateCandidateStatus.REJECTED.apiValue,
                actionNeeded = false,
                actionNeededReason = null,
            )
            candidates[candidateId] = next
            config = config.copy(rejectedCount = config.rejectedCount + 1)
            addHistory(
                complaintId = cand.matchedComplaintId,
                action = LinkHistoryAction.REJECTED_SUGGESTION,
                byName = actor,
                byRole = role.displayName,
                reason = reason?.trim()?.takeIf { it.isNotBlank() } ?: "Marked as separate issue.",
            )
            enrichCandidateLocked(next)
        }
        return ApiResult.Success(updated)
    }

    override suspend fun unlinkComplaint(complaintId: String, reason: String): ApiResult<DuplicateGroup> {
        ensureSeeded()
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to unlink report.")
        val role = tokenStorage.getUser()?.userRole ?: UserRole.CITIZEN
        if (role != UserRole.OFFICER && role != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers can unlink complaints.")
        }
        DuplicateRules.validateUnlinkReason(reason)?.let { return ApiResult.Error(ApiErrorType.VALIDATION, it) }
        delay(220)
        if (consumeConflict(complaintId)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Another officer already updated this group. Refreshing latest state.")
        }

        val actor = tokenStorage.getUser()?.fullName ?: "Officer"
        val group = synchronized(lock) {
            val oldRoot = DuplicateRules.resolveRootMain(complaintId, parentLinks)
            if (oldRoot == complaintId) {
                return ApiResult.Error(ApiErrorType.VALIDATION, "Select a linked report (not the main complaint) to unlink.")
            }
            // Reparent any direct children of complaintId directly to oldRoot so flattening stays valid.
            parentLinks.keys.toList().forEach { child ->
                if (parentLinks[child] == complaintId) {
                    parentLinks[child] = oldRoot
                }
            }
            parentLinks.remove(complaintId)
            addHistory(
                complaintId = oldRoot,
                action = LinkHistoryAction.UNLINKED,
                byName = actor,
                byRole = role.displayName,
                reason = "Unlinked $complaintId: ${reason.trim()}",
            )
            addHistory(
                complaintId = complaintId,
                action = LinkHistoryAction.UNLINKED,
                byName = actor,
                byRole = role.displayName,
                reason = "Separated from $oldRoot: ${reason.trim()}",
            )
            buildGroupLocked(oldRoot)
        } ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Duplicate group not found.")

        return ApiResult.Success(group)
    }

    override suspend fun chooseMainComplaint(
        candidateId: String,
        newMainComplaintId: String,
        reason: String?,
    ): ApiResult<DuplicateGroup> {
        ensureSeeded()
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to update main complaint.")
        val role = tokenStorage.getUser()?.userRole ?: UserRole.CITIZEN
        if (role != UserRole.OFFICER && role != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers can choose the main complaint.")
        }
        delay(220)

        val actor = tokenStorage.getUser()?.fullName ?: "Officer"
        val group = synchronized(lock) {
            val newMain = complaints[newMainComplaintId]
                ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Selected main complaint not found.")
            if (newMain.complaintStatus == ComplaintStatus.CLOSED || newMain.complaintStatus == ComplaintStatus.REJECTED) {
                return ApiResult.Error(ApiErrorType.CONFLICT, "Cannot pick a ${newMain.complaintStatus.label.lowercase()} complaint as main.")
            }
            val cand = candidates[candidateId]
            val groupAnchor = cand?.complaintId ?: newMainComplaintId
            val oldRoot = DuplicateRules.resolveRootMain(groupAnchor, parentLinks)

            val allMembers = (complaints.keys.filter { DuplicateRules.resolveRootMain(it, parentLinks) == oldRoot } +
                listOfNotNull(cand?.complaintId, cand?.matchedComplaintId, newMainComplaintId)).toSet()

            // Reparent all other members directly under the chosen main complaint (flat, no chains).
            parentLinks.remove(newMainComplaintId)
            allMembers.filter { it != newMainComplaintId }.forEach { memberId ->
                parentLinks[memberId] = newMainComplaintId
            }
            groupCreatedAt[newMainComplaintId] = groupCreatedAt[oldRoot] ?: isoNow()

            if (cand != null) {
                candidates[candidateId] = cand.copy(
                    status = DuplicateCandidateStatus.CONFIRMED.apiValue,
                    actionNeeded = false,
                    actionNeededReason = null,
                )
            }
            addHistory(
                complaintId = newMainComplaintId,
                action = LinkHistoryAction.LINKED,
                byName = actor,
                byRole = role.displayName,
                reason = reason?.trim()?.takeIf { it.isNotBlank() }
                    ?: "Selected $newMainComplaintId as the new main complaint for this group.",
            )
            buildGroupLocked(newMainComplaintId)
        } ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Could not update duplicate group.")

        return ApiResult.Success(group)
    }

    override suspend fun getDuplicateGroup(mainId: String): ApiResult<DuplicateFetchResult<DuplicateGroup>> {
        ensureSeeded()
        val group = synchronized(lock) { buildGroupLocked(DuplicateRules.resolveRootMain(mainId, parentLinks)) }
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Duplicate group not found.")
        return ApiResult.Success(
            DuplicateFetchResult(
                data = group,
                fromCache = !networkUtils.isConnected(),
                offlineMessage = if (!networkUtils.isConnected()) "Offline mode — showing cached group info." else null,
            ),
        )
    }

    override suspend fun getDashboardStats(): DuplicateDashboardStats {
        ensureSeeded()
        return synchronized(lock) {
            DuplicateDashboardStats(
                duplicatesToReview = candidates.values.count {
                    it.candidateStatus == DuplicateCandidateStatus.SUGGESTED ||
                        it.candidateStatus == DuplicateCandidateStatus.AUTO_LINKED_PENDING
                },
                totalLinkedReports = parentLinks.size,
                actionNeededCount = candidates.values.count {
                    it.actionNeeded && it.candidateStatus == DuplicateCandidateStatus.AUTO_LINKED_PENDING
                },
            )
        }
    }

    override suspend fun getMapGroupInfo(complaintId: String): MapDuplicateGroupInfo? {
        ensureSeeded()
        return synchronized(lock) {
            val root = DuplicateRules.resolveRootMain(complaintId, parentLinks)
            val members = complaints.keys.filter { DuplicateRules.resolveRootMain(it, parentLinks) == root }
            if (members.size <= 1) null else MapDuplicateGroupInfo(
                mainComplaintId = root,
                affectedCount = computeAffectedCountLocked(root),
                memberIds = members,
            )
        }
    }

    override suspend fun getAllMapGroups(): Map<String, MapDuplicateGroupInfo> {
        ensureSeeded()
        return synchronized(lock) {
            val grouped = DuplicateRules.buildFlatGroups(complaints.keys, parentLinks)
            val out = mutableMapOf<String, MapDuplicateGroupInfo>()
            grouped.forEach { (root, members) ->
                if (members.size > 1) {
                    val info = MapDuplicateGroupInfo(root, computeAffectedCountLocked(root), members)
                    members.forEach { out[it] = info }
                }
            }
            out
        }
    }

    override suspend fun getDuplicateConfig(): ApiResult<DuplicateConfig> {
        ensureSeeded()
        val role = tokenStorage.getUser()?.userRole ?: UserRole.CITIZEN
        if (role != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Admin access is required for duplicate detection settings.")
        }
        return ApiResult.Success(synchronized(lock) { config })
    }

    override suspend fun updateDuplicateConfig(config: DuplicateConfig): ApiResult<DuplicateConfig> {
        ensureSeeded()
        val role = tokenStorage.getUser()?.userRole ?: UserRole.CITIZEN
        if (role != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only administrators can change duplicate settings.")
        }
        DuplicateRules.validateConfig(config)?.let { return ApiResult.Error(ApiErrorType.VALIDATION, it) }
        delay(200)
        val actorName = tokenStorage.getUser()?.fullName ?: "Admin"
        val saved = synchronized(lock) {
            this.config = this.config.copy(
                radiusM = config.radiusM,
                timeWindowDays = config.timeWindowDays,
                thresholds = config.thresholds,
                imageWeightPercent = config.imageWeightPercent,
                updatedByName = actorName,
                updatedAt = isoNow(),
            )
            this.config
        }
        return ApiResult.Success(saved)
    }

    override suspend fun clearCache() {
        conflictTargetId = null
        cacheDao.clearQueues()
        cacheDao.clearDetails()
        cacheDao.clearSupported()
    }

    override suspend fun simulateConflictOnNextAction(targetId: String) {
        conflictTargetId = targetId
    }

    private fun consumeConflict(targetId: String): Boolean {
        return if (conflictTargetId == targetId) {
            conflictTargetId = null
            true
        } else {
            false
        }
    }

    private fun enrichCandidateLocked(c: DuplicateCandidate): DuplicateCandidate = c.copy(
        complaintSummary = complaints[c.complaintId] ?: c.complaintSummary,
        matchedSummary = complaints[c.matchedComplaintId] ?: c.matchedSummary,
    )

    private fun computeAffectedCountLocked(rootId: String): Int {
        val linkedCount = complaints.keys.count { it != rootId && DuplicateRules.resolveRootMain(it, parentLinks) == rootId }
        val supportCount = supportReports[rootId]?.size ?: 0
        // Keep seeded Group 1 readable as "12 citizens affected" (1 main + 2 linked + 8 supports + 1 extra)
        val base = 1 + linkedCount + supportCount
        val mainSup = complaints[rootId]?.supporterCount ?: 1
        return maxOf(base, linkedCount + mainSup)
    }

    private fun buildGroupLocked(rootId: String): DuplicateGroup? {
        val main = complaints[rootId] ?: return null
        val memberIds = complaints.keys.filter { DuplicateRules.resolveRootMain(it, parentLinks) == rootId }
        val linkedCount = (memberIds.size - 1).coerceAtLeast(0)
        val needsNewMain = main.complaintStatus == ComplaintStatus.WITHDRAWN || main.complaintStatus == ComplaintStatus.REJECTED
        return DuplicateGroup(
            mainComplaintId = rootId,
            linkedCount = linkedCount,
            affectedCount = computeAffectedCountLocked(rootId),
            memberComplaintIds = memberIds,
            createdAt = groupCreatedAt[rootId] ?: main.createdAt,
            mainStatus = main.status,
            needsNewMain = needsNewMain && linkedCount > 0,
            needsNewMainReason = if (needsNewMain && linkedCount > 0) {
                "Original main complaint ${main.complaintCode} was ${main.complaintStatus.label.lowercase()}. Choose a new main complaint."
            } else {
                null
            },
            members = memberIds.mapNotNull { complaints[it] },
            supportReports = supportReports[rootId].orEmpty().toList(),
            linkHistory = linkHistory[rootId].orEmpty().toList(),
        )
    }

    private suspend fun emitNotification(
        userId: String,
        complaintId: String,
        complaintCode: String,
        type: NotificationType,
        title: String,
        message: String,
    ) {
        val notif = AppNotification(
            id = "dup-notif-${++notifSeq}",
            userId = userId,
            complaintId = complaintId,
            complaintCode = complaintCode,
            type = type.apiValue,
            title = title,
            message = message,
            isRead = false,
            createdAt = isoNow(),
        )
        if (trackingRepository is FakeTrackingRepository) {
            trackingRepository.enqueueServerNotification(notif)
        } else {
            trackingRepository.saveIncomingNotification(notif)
        }
    }

    private fun isoNow(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date())

    private fun isoDaysAgo(days: Int, hoursAgo: Int = 0): String {
        val millis = System.currentTimeMillis() - (days * 24L + hoursAgo) * 3_600_000L
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(millis))
    }
}
