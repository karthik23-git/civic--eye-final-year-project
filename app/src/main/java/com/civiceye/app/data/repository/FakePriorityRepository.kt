package com.civiceye.app.data.repository

import com.civiceye.app.data.local.PriorityCacheDao
import com.civiceye.app.data.local.PriorityPredictionEntity
import com.civiceye.app.data.local.PriorityQueueCacheEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.OverrideCountStat
import com.civiceye.app.data.models.PriorityConfig
import com.civiceye.app.data.models.PriorityFactor
import com.civiceye.app.data.models.PriorityFactorKey
import com.civiceye.app.data.models.PriorityHistoryEntry
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityMethod
import com.civiceye.app.data.models.PriorityOverride
import com.civiceye.app.data.models.PriorityOverridesResponse
import com.civiceye.app.data.models.PriorityPrediction
import com.civiceye.app.data.models.PriorityPredictionStatus
import com.civiceye.app.data.models.PriorityQueueItem
import com.civiceye.app.data.models.PriorityQueueResponse
import com.civiceye.app.data.models.PriorityRecommendation
import com.civiceye.app.data.models.PrioritySuggestedChange
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.PriorityRules
import com.squareup.moshi.Moshi
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mock repository for Module 9 (`USE_MOCK_API = true`).
 *
 * Seeds **20 complaints** spanning all 4 levels (`low`, `medium`, `high`, `critical`),
 * using every one of the 8 factor keys (`weather_risk` as nullable placeholder on select records),
 * **3 historical overrides**, **1 pending prediction** (`CE-2026-6006`, completes on 3rd fetch),
 * and **1 failed prediction** (`CE-2026-6021`, letting officers set priority manually).
 *
 * Every prediction is explicitly marked `demo_mode = true` and `method = "rules"` so mock
 * output is never presented as a trained ML model.
 *
 * TODO(Module 10 - Duplicate Detection): Call recalculation when a duplicate complaint is linked.
 * TODO(Module 3 - AI Detection): Call recalculation when an AI image result finishes updating.
 */
@Singleton
class FakePriorityRepository @Inject constructor(
    private val cacheDao: PriorityCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val trackingRepository: TrackingRepository,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : PriorityRepository {

    private val predictionAdapter = moshi.adapter(PriorityPrediction::class.java)
    private val queueAdapter = moshi.adapter(PriorityQueueResponse::class.java)

    private data class SeedMeta(
        val id: String,
        val category: String,
        val area: String,
        val deptId: String,
        val deptName: String,
        val status: ComplaintStatus,
        val ageLabel: String,
        val score: Int,
        val topReason: String,
        val factors: List<PriorityFactor>,
        val isPending: Boolean = false,
        val isFailed: Boolean = false,
        val isConfirmed: Boolean = false,
        val initialOverride: PriorityOverride? = null,
    )

    private val predictions = mutableMapOf<String, PriorityPrediction>()
    private val queueMeta = mutableMapOf<String, PriorityQueueItem>()
    private val history = mutableMapOf<String, MutableList<PriorityHistoryEntry>>()
    private val overrides = mutableListOf<PriorityOverride>()
    private val pendingPollCounts = mutableMapOf<String, Int>()
    private val conflictIds = mutableSetOf<String>()
    private var config: PriorityConfig = PriorityRules.defaultConfig()
    private var seeded = false

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    private fun factor(
        key: PriorityFactorKey,
        valueText: String,
        points: Int,
        maxPoints: Int,
    ) = PriorityFactor(
        key = key.apiValue,
        label = key.displayLabel,
        valueText = valueText,
        points = points,
        maxPoints = maxPoints,
    )

    private fun ensureSeeded() {
        if (seeded) return
        seeded = true
        val ts = nowIso()

        val seeds = listOf(
            // ---- Critical (80..100) — ALWAYS needs_officer_confirmation = true ----
            SeedMeta(
                id = "CE-2026-6007", category = "Pothole", area = "Erode Bus Stand",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.WORK_ASSIGNED,
                ageLabel = "30h ago", score = 91,
                topReason = "Large pothole on busy bus stand exit, 6 reports",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Large deep pothole (> 30 cm)", 19, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Arterial bus route", 19, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "6 reports nearby", 14, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "High commuter footfall", 14, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Two-wheeler skid hazard", 9, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Main bus stand entrance", 9, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 30 hours", 3, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Light rain expected (placeholder)", 4, 5),
                ),
                initialOverride = PriorityOverride(
                    complaintId = "CE-2026-6007",
                    oldLevel = PriorityLevel.HIGH.apiValue,
                    newLevel = PriorityLevel.CRITICAL.apiValue,
                    reason = "Field check showed sharp concrete edge causing repeated evening skids.",
                    changedByName = "Rohan Kulkarni",
                    changedByRole = "officer",
                    createdAt = ts,
                ),
            ),
            SeedMeta(
                id = "CE-2026-6008", category = "Road Damage", area = "Perundurai Road",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.IN_PROGRESS,
                ageLabel = "40h ago", score = 88,
                topReason = "Exposed rebar near hospital gate on main road",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Structural curb collapse", 18, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Major hospital corridor", 19, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "4 reports nearby", 12, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Ambulance & heavy traffic", 14, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Exposed steel rebar", 10, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Adjacent to hospital gate", 10, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 40 hours", 3, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Not available (placeholder)", 2, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6024", category = "Broken Streetlight", area = "Mettur Road",
                deptId = DEPT_ELEC, deptName = "Electrical & Streetlights", status = ComplaintStatus.IN_PROGRESS,
                ageLabel = "20h ago", score = 84,
                topReason = "Exposed live wiring on dark junction pole",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Damaged junction box", 17, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Main junction road", 16, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "3 reports nearby", 11, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Evening pedestrian crossing", 13, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Live electrical exposure", 10, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Signal crossing", 9, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 20 hours", 3, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Rain increases shock risk (placeholder)", 5, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6001", category = "Pothole", area = "Erode Bus Stand",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.ASSIGNED,
                ageLabel = "3h ago", score = 82,
                topReason = "Deep crater on bus bay exit lane, 5 reports",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Deep pothole (~25 cm)", 17, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Arterial bus route", 18, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "5 reports nearby", 13, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "High daily commuters", 13, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Sudden braking / skid risk", 8, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Transit hub entrance", 9, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 3 hours", 1, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Dry conditions (placeholder)", 3, 5),
                ),
            ),

            // ---- High (55..79) ----
            SeedMeta(
                id = "CE-2026-6009", category = "Waterlogging", area = "Mettur Road",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.IN_PROGRESS,
                ageLabel = "24h ago", score = 74,
                topReason = "Flooded culvert blocking two bus lanes",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Standing water > 15 cm", 15, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Main arterial road", 17, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "3 reports nearby", 10, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Bus & school traffic", 12, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Hidden pothole under water", 7, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Near bus stop", 7, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 24 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Showers likely (placeholder)", 4, 5),
                ),
                isConfirmed = true,
            ),
            SeedMeta(
                id = "CE-2026-5001", category = "Pothole", area = "Erode Bus Stand",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.AI_DETECTION_COMPLETED,
                ageLabel = "6h ago", score = 71,
                topReason = "Confirmed pothole near transit crossing",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Wide surface pothole", 14, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Main city road", 16, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "3 reports nearby", 10, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Dense commuter zone", 12, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Vehicle tyre damage risk", 7, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Near pedestrian crossing", 8, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 6 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Not available (placeholder)", 2, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6002", category = "Road Damage", area = "Perundurai Road",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.ASSIGNED,
                ageLabel = "5h ago", score = 68,
                topReason = "Cracked asphalt stretch outside hospital gate",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Severe surface cracking", 14, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Hospital access road", 16, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "2 reports nearby", 8, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Regular ambulance lane", 11, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Uneven braking surface", 7, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Hospital zone", 9, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 5 hours", 1, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Dry (placeholder)", 2, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6028", category = "Drainage Blockage", area = "Surampatti",
                deptId = DEPT_SAN, deptName = "Sanitation & Drainage", status = ComplaintStatus.WORK_ASSIGNED,
                ageLabel = "18h ago", score = 66,
                topReason = "Blocked silt trap spilling wastewater onto lane",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Overflowing storm drain", 15, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Collector road", 12, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "2 reports nearby", 8, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "School pedestrians", 11, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Sanitation & slip risk", 8, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Near primary school", 8, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 18 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Light drizzle (placeholder)", 2, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-5002", category = "Road Damage", area = "Perundurai Road",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.UNDER_REVIEW,
                ageLabel = "9h ago", score = 63,
                topReason = "Broken asphalt patch with AI category mismatch",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Moderate depth cracks", 12, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Main road", 16, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "2 reports nearby", 7, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Medium-high traffic", 11, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Loose gravel debris", 6, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Commercial bus bay", 7, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 9 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Clear (placeholder)", 2, 5),
                ),
                initialOverride = PriorityOverride(
                    complaintId = "CE-2026-5002",
                    oldLevel = PriorityLevel.HIGH.apiValue,
                    newLevel = PriorityLevel.MEDIUM.apiValue,
                    reason = "AI misread debris as deep pothole; manageable single-lane repair.",
                    changedByName = "Rohan Kulkarni",
                    changedByRole = "officer",
                    createdAt = ts,
                ),
            ),
            SeedMeta(
                id = "CE-2026-6010", category = "Pothole", area = "Thindal",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.WORK_ASSIGNED,
                ageLabel = "12h ago", score = 59,
                topReason = "Wide crater before college turn",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Medium-large pothole", 13, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Collector road", 13, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "2 reports nearby", 6, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "College bus route", 10, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Turn-lane swerve risk", 6, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Near college entrance", 7, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 12 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Dry (placeholder)", 2, 5),
                ),
                initialOverride = PriorityOverride(
                    complaintId = "CE-2026-6010",
                    oldLevel = PriorityLevel.MEDIUM.apiValue,
                    newLevel = PriorityLevel.HIGH.apiValue,
                    reason = "College morning rush causes heavy two-wheeler congestion at this bend.",
                    changedByName = "Meera Iyer",
                    changedByRole = "admin",
                    createdAt = ts,
                ),
            ),
            SeedMeta(
                id = "CE-2026-6003", category = "Waterlogging", area = "Veerappanchatram Main Junction",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.ASSIGNED,
                ageLabel = "8h ago", score = 57,
                topReason = "Stagnant rainwater pooling across junction lanes",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Shallow standing water", 11, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Busy junction", 15, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "1 report nearby", 5, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Steady daily traffic", 10, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Slippery surface", 6, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Public market junction", 6, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 8 hours", 1, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Rain possible (placeholder)", 3, 5),
                ),
            ),

            // ---- Medium (30..54) ----
            SeedMeta(
                id = "CE-2026-6004", category = "Pothole", area = "Mettur Road",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.ASSIGNED,
                ageLabel = "10h ago", score = 49,
                topReason = "Minor potholes near traffic signal",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Shallow surface holes", 10, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Secondary road", 11, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "1 report nearby", 5, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Moderate traffic", 8, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Low-speed bump hazard", 5, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Standard crossing", 6, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 10 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Clear (placeholder)", 2, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6011", category = "Road Damage", area = "Sampath Nagar",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.IN_PROGRESS,
                ageLabel = "18h ago", score = 44,
                topReason = "Edge erosion along residential avenue",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Shoulder wear", 9, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Residential street", 8, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "1 report", 4, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Local residents", 7, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Minor edge drop", 5, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Residential area", 6, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 18 hours", 3, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Clear (placeholder)", 2, 5),
                ),
                isConfirmed = true,
            ),
            SeedMeta(
                id = "CE-2026-6023", category = "Broken Streetlight", area = "Perundurai Road",
                deptId = DEPT_ELEC, deptName = "Electrical & Streetlights", status = ComplaintStatus.ASSIGNED,
                ageLabel = "6h ago", score = 42,
                topReason = "Two LED poles dimmed along side stretch",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Partial lighting outage", 8, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Collector road", 10, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "No duplicates", 3, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Evening walkers", 7, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Reduced visibility", 6, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Adjacent street", 5, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 6 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Not available (placeholder)", 1, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6027", category = "Garbage", area = "Erode Bus Stand",
                deptId = DEPT_SAN, deptName = "Sanitation & Drainage", status = ComplaintStatus.ASSIGNED,
                ageLabel = "4h ago", score = 39,
                topReason = "Overflowing waste bin beside platform 4",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Full roadside bin", 8, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Transit walkway", 8, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "1 report", 4, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Commuters waiting", 8, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Hygiene nuisance", 4, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Public bus stand", 5, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 4 hours", 1, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Clear (placeholder)", 1, 5),
                ),
            ),

            // ---- Low (0..29) ----
            SeedMeta(
                id = "CE-2026-6005", category = "Road Damage", area = "Surampatti",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.ASSIGNED,
                ageLabel = "14h ago", score = 26,
                topReason = "Cosmetic crack along low-traffic footpath curb",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Minor surface chip", 5, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Side lane", 4, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "Single report", 2, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Few passersby", 4, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Low safety risk", 3, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Residential lane", 4, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 14 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Dry (placeholder)", 2, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6012", category = "Pothole", area = "Karungalpalayam",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.WORK_ASSIGNED,
                ageLabel = "16h ago", score = 22,
                topReason = "Peeling patch on low-speed residential lane",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Thin topcoat peeling", 4, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Residential dead-end", 3, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "Single report", 2, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Very low volume", 4, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Minimal hazard", 2, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Residential cul-de-sac", 3, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 16 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Clear (placeholder)", 2, 5),
                ),
            ),
            SeedMeta(
                id = "CE-2026-6029", category = "Garbage", area = "Veerappanchatram Main Junction",
                deptId = DEPT_SAN, deptName = "Sanitation & Drainage", status = ComplaintStatus.IN_PROGRESS,
                ageLabel = "14h ago", score = 19,
                topReason = "Minor dry-waste litter beside corner wall",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Small litter pile", 4, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Side walkway", 3, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "Single report", 2, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Light footfall", 4, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Low risk", 2, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Corner wall", 2, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 14 hours", 1, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Dry (placeholder)", 1, 5),
                ),
            ),

            // ---- Pending prediction (polls pending x2, then completes on 3rd!) ----
            SeedMeta(
                id = "CE-2026-6006", category = "Pothole", area = "Sathy Road",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.ASSIGNED,
                ageLabel = "19h ago", score = 62,
                topReason = "Sunken patch around manhole cover on Sathy Road",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Depressed ring around manhole", 13, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Collector road", 14, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "2 reports nearby", 8, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Two-wheeler route", 10, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Wheel trap risk", 7, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Near junction", 6, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Open for 19 hours", 2, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Not available (placeholder)", 2, 5),
                ),
                isPending = true,
            ),

            // ---- Failed prediction fallback (officer must set priority manually) ----
            SeedMeta(
                id = "CE-2026-6021", category = "Road Damage", area = "Thindal",
                deptId = DEPT_ROADS, deptName = "Roads & Bridges", status = ComplaintStatus.SUBMITTED,
                ageLabel = "1h ago", score = 0,
                topReason = "Prediction unavailable — set manually",
                factors = emptyList(),
                isFailed = true,
            ),
        )

        // Also seed aliases for citizen Module 2/8 demo IDs so Citizen Detail & Track always show a final label!
        seeds.forEach { s ->
            val level = PriorityRules.levelForScore(s.score, config.thresholds)
            val status = when {
                s.isPending -> PriorityPredictionStatus.PENDING
                s.isFailed -> PriorityPredictionStatus.FAILED
                else -> PriorityPredictionStatus.COMPLETED
            }
            val needsConfirm = s.initialOverride == null &&
                !s.isConfirmed &&
                !s.isFailed &&
                (PriorityRules.requiresOfficerConfirmation(level) || s.status == ComplaintStatus.AI_DETECTION_COMPLETED)

            val pred = PriorityPrediction(
                complaintId = s.id,
                level = level.apiValue,
                score = s.score,
                method = PriorityMethod.RULES.apiValue,
                modelVersion = "civic-priority-rules-v0.1",
                factors = s.factors,
                needsOfficerConfirmation = needsConfirm,
                demoMode = true,
                createdAt = ts,
                status = status.apiValue,
                isConfirmed = s.isConfirmed,
                confirmedByName = if (s.isConfirmed) "Rohan Kulkarni" else null,
                overrideInfo = s.initialOverride,
                topReason = s.topReason,
            )
            predictions[s.id] = pred
            queueMeta[s.id] = PriorityQueueItem(
                complaintId = s.id,
                complaintCode = s.id,
                level = pred.effectiveLevel.apiValue,
                score = s.score,
                topReason = s.topReason,
                category = s.category,
                area = s.area,
                departmentId = s.deptId,
                departmentName = s.deptName,
                status = s.status.apiValue,
                ageLabel = s.ageLabel,
                needsOfficerConfirmation = needsConfirm,
                isConfirmed = s.isConfirmed,
                demoMode = true,
                method = PriorityMethod.RULES.apiValue,
                createdAt = ts,
                overrideInfo = s.initialOverride,
                predictionStatus = status.apiValue,
            )
            history[s.id] = mutableListOf(
                PriorityHistoryEntry(
                    id = "ph-${s.id}-1",
                    complaintId = s.id,
                    action = if (s.isFailed) "Priority failed" else "Priority calculated",
                    note = if (s.isFailed) "Backend prediction unavailable." else "Demo rules-based score ${s.score}/100 (${level.label}).",
                    changedBy = "System (Rules-based)",
                    createdAt = ts,
                ),
            )
            s.initialOverride?.let { ov ->
                overrides.add(ov)
                history[s.id]?.add(
                    PriorityHistoryEntry(
                        id = "ph-${s.id}-2",
                        complaintId = s.id,
                        action = "Priority overridden",
                        note = "${ov.oldPriorityLevel.label} → ${ov.newPriorityLevel.label}: ${ov.reason}",
                        changedBy = "${ov.changedByName} (${ov.changedByRole})",
                        createdAt = ov.createdAt,
                    ),
                )
            }
        }

        // Citizen demo complaints (Module 2 & 8 IDs mapped so citizens see final label only)
        val citizenLevels = mapOf(
            "CE-2026-1046" to (PriorityLevel.HIGH to 72),
            "CE-2026-1045" to (PriorityLevel.MEDIUM to 48),
            "CE-2026-1044" to (PriorityLevel.HIGH to 64),
            "CE-2026-1043" to (PriorityLevel.MEDIUM to 40),
            "CE-2026-1042" to (PriorityLevel.LOW to 24),
            "CE-2026-1041" to (PriorityLevel.LOW to 20),
            "CE-2026-3001" to (PriorityLevel.MEDIUM to 46),
            "CE-2026-3003" to (PriorityLevel.HIGH to 67),
            "CE-2026-3006" to (PriorityLevel.CRITICAL to 85),
            "CE-2026-3007" to (PriorityLevel.HIGH to 60),
            "CE-2026-3009" to (PriorityLevel.HIGH to 70),
            "CE-2026-3010" to (PriorityLevel.LOW to 18),
        )
        citizenLevels.forEach { (id, pair) ->
            if (!predictions.containsKey(id)) {
                predictions[id] = PriorityPrediction(
                    complaintId = id,
                    level = pair.first.apiValue,
                    score = pair.second,
                    method = PriorityMethod.RULES.apiValue,
                    modelVersion = "civic-priority-rules-v0.1",
                    factors = listOf(
                        factor(PriorityFactorKey.SEVERITY, "Reported issue extent", (pair.second * 0.25).toInt(), 20),
                        factor(PriorityFactorKey.ROAD_IMPORTANCE, "Public road segment", (pair.second * 0.25).toInt(), 20),
                    ),
                    needsOfficerConfirmation = PriorityRules.requiresOfficerConfirmation(pair.first),
                    demoMode = true,
                    createdAt = ts,
                    status = PriorityPredictionStatus.COMPLETED.apiValue,
                    topReason = "Calculated from severity and road type",
                )
            }
        }
    }

    private fun deptForOfficer(userId: String): String = when (userId) {
        "u-officer-2" -> DEPT_ELEC
        "u-officer-3" -> DEPT_SAN
        else -> DEPT_ROADS
    }

    override suspend fun getComplaintPriority(complaintId: String): ApiResult<PriorityFetchResult<PriorityPrediction>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
        val viewerId = user?.id ?: "anon"
        val role = user?.userRole ?: UserRole.CITIZEN
        val cacheKey = "${viewerId}_$complaintId"

        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getPrediction(cacheKey)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached priority for $complaintId.")
            val decoded = runCatching { predictionAdapter.fromJson(cached.predictionJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached priority.")
            val safe = if (role == UserRole.CITIZEN || role == UserRole.WORKER) PriorityRules.toCitizenView(decoded) else decoded
            return ApiResult.Success(
                PriorityFetchResult(
                    data = safe,
                    fromCache = true,
                    offlineMessage = "Offline — showing cached priority (read-only). Needs internet to confirm or override.",
                ),
            )
        }

        delay(220L)
        var pred = predictions[complaintId]
        if (pred == null) {
            // Default rules-based demo prediction for any newly created complaint
            val ts = nowIso()
            pred = PriorityPrediction(
                complaintId = complaintId,
                level = PriorityLevel.MEDIUM.apiValue,
                score = 45,
                method = PriorityMethod.RULES.apiValue,
                modelVersion = "civic-priority-rules-v0.1",
                factors = listOf(
                    factor(PriorityFactorKey.SEVERITY, "Reported issue", 10, 20),
                    factor(PriorityFactorKey.ROAD_IMPORTANCE, "Local public road", 10, 20),
                    factor(PriorityFactorKey.REPEATED_COMPLAINTS, "1 report", 5, 15),
                    factor(PriorityFactorKey.PEOPLE_AFFECTED, "Neighborhood commuters", 8, 15),
                    factor(PriorityFactorKey.HAZARD_TYPE, "Standard civic issue", 5, 10),
                    factor(PriorityFactorKey.LOCATION_SENSITIVITY, "Public street", 4, 10),
                    factor(PriorityFactorKey.AGE_OF_COMPLAINT, "Newly submitted", 1, 5),
                    factor(PriorityFactorKey.WEATHER_RISK, "Not available (placeholder)", 2, 5),
                ),
                needsOfficerConfirmation = false,
                demoMode = true,
                createdAt = ts,
                status = PriorityPredictionStatus.COMPLETED.apiValue,
                topReason = "Standard civic issue awaiting field review",
            )
            predictions[complaintId] = pred
        }

        // Pending demo complaint finishes after 2 polls
        if (pred.predictionStatus == PriorityPredictionStatus.PENDING) {
            val polls = (pendingPollCounts[complaintId] ?: 0) + 1
            pendingPollCounts[complaintId] = polls
            if (polls >= 3) {
                pred = pred.copy(status = PriorityPredictionStatus.COMPLETED.apiValue)
                predictions[complaintId] = pred
                queueMeta[complaintId]?.let {
                    queueMeta[complaintId] = it.copy(predictionStatus = PriorityPredictionStatus.COMPLETED.apiValue)
                }
            }
        }

        val resultForRole = if (role == UserRole.CITIZEN || role == UserRole.WORKER) {
            PriorityRules.toCitizenView(pred)
        } else {
            pred
        }

        cacheDao.upsertPrediction(
            PriorityPredictionEntity(
                cacheKey = cacheKey,
                viewerUserId = viewerId,
                complaintId = complaintId,
                predictionJson = predictionAdapter.toJson(resultForRole),
            ),
        )
        return ApiResult.Success(PriorityFetchResult(resultForRole))
    }

    override suspend fun getPriorityHistory(complaintId: String): List<PriorityHistoryEntry> {
        ensureSeeded()
        return history[complaintId].orEmpty().sortedByDescending { it.createdAt }
    }

    override suspend fun confirmPriority(complaintId: String): ApiResult<PriorityPrediction> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to confirm priority.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers or admins can confirm priority.")
        }
        if (conflictIds.remove(complaintId)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Another officer updated this priority first. Refreshing latest data.")
        }
        delay(260L)
        val current = predictions[complaintId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Priority prediction not found.")
        val updated = current.copy(
            isConfirmed = true,
            needsOfficerConfirmation = false,
            confirmedByName = user.fullName,
            suggestedChange = null,
        )
        predictions[complaintId] = updated
        queueMeta[complaintId]?.let {
            queueMeta[complaintId] = it.copy(
                isConfirmed = true,
                needsOfficerConfirmation = false,
            )
        }
        addHistory(
            complaintId,
            "Priority confirmed",
            "Confirmed ${updated.effectiveLevel.label} (${updated.score}/100).",
            "${user.fullName} (${user.role})",
        )
        return ApiResult.Success(updated)
    }

    override suspend fun overridePriority(
        complaintId: String,
        newLevel: PriorityLevel,
        reason: String,
    ): ApiResult<PriorityPrediction> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to override priority.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers or admins can override priority.")
        }
        val validationError = PriorityRules.validateOverride(reason)
        if (validationError != null) {
            return ApiResult.Error(ApiErrorType.VALIDATION, validationError)
        }
        if (conflictIds.remove(complaintId)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Another officer changed this priority first. Refreshing latest data.")
        }
        delay(300L)
        val current = predictions[complaintId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Priority prediction not found.")
        val oldLevel = current.effectiveLevel
        val ts = nowIso()
        val ov = PriorityOverride(
            complaintId = complaintId,
            oldLevel = oldLevel.apiValue,
            newLevel = newLevel.apiValue,
            reason = reason.trim(),
            changedByName = user.fullName,
            changedByRole = user.role,
            createdAt = ts,
        )
        overrides.add(0, ov)
        val updated = current.copy(
            level = newLevel.apiValue,
            status = PriorityPredictionStatus.COMPLETED.apiValue,
            isConfirmed = true,
            needsOfficerConfirmation = false,
            overrideInfo = ov,
            suggestedChange = null,
        )
        predictions[complaintId] = updated
        queueMeta[complaintId]?.let {
            queueMeta[complaintId] = it.copy(
                level = newLevel.apiValue,
                isConfirmed = true,
                needsOfficerConfirmation = false,
                overrideInfo = ov,
                predictionStatus = PriorityPredictionStatus.COMPLETED.apiValue,
            )
        }
        addHistory(
            complaintId,
            "Priority overridden",
            "${oldLevel.label} → ${newLevel.label}: ${reason.trim()}",
            "${user.fullName} (${user.role})",
        )

        // Notify officer if raised to critical!
        if (oldLevel != PriorityLevel.CRITICAL && newLevel == PriorityLevel.CRITICAL) {
            sendOfficerAlert(
                complaintId = complaintId,
                type = NotificationType.PRIORITY_RAISED,
                title = "Priority Raised to Critical",
                message = "$complaintId was raised from ${oldLevel.label} to Critical by ${user.fullName}.",
            )
        }
        return ApiResult.Success(updated)
    }

    override suspend fun getPriorityQueue(
        filters: PriorityQueueFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<PriorityFetchResult<PriorityQueueResponse>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Officer or Admin access required.")
        }

        val cacheKey = "${user.id}_${filters.toCacheKey()}_p$page"
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getQueue(cacheKey)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached priority queue available.")
            val decoded = runCatching { queueAdapter.fromJson(cached.responseJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached priority queue.")
            return ApiResult.Success(
                PriorityFetchResult(
                    data = decoded,
                    fromCache = true,
                    offlineMessage = "Offline — showing cached priority queue (read-only). Needs internet to confirm or override.",
                ),
            )
        }

        delay(260L)
        val officerDept = if (user.userRole == UserRole.OFFICER) deptForOfficer(user.id) else null
        val filtered = queueMeta.values
            .filter { officerDept == null || it.departmentId == officerDept }
            .filter { filters.level.isNullOrBlank() || it.level.equals(filters.level, ignoreCase = true) }
            .filter { filters.category.isNullOrBlank() || it.category.equals(filters.category, ignoreCase = true) }
            .filter { filters.area.isNullOrBlank() || it.area.contains(filters.area, ignoreCase = true) }
            .filter { filters.status.isNullOrBlank() || it.status.equals(filters.status, ignoreCase = true) }
            .filter { !filters.needsConfirmationOnly || it.needsOfficerConfirmation }
            .sortedByDescending { it.score }

        val start = (page - 1).coerceAtLeast(0) * pageSize
        val pageItems = if (start < filtered.size) {
            filtered.subList(start, (start + pageSize).coerceAtMost(filtered.size))
        } else {
            emptyList()
        }
        val response = PriorityQueueResponse(
            items = pageItems,
            page = page,
            pageSize = pageSize,
            total = filtered.size,
            hasMore = start + pageSize < filtered.size,
        )
        cacheDao.upsertQueue(
            PriorityQueueCacheEntity(
                cacheKey = cacheKey,
                viewerUserId = user.id,
                responseJson = queueAdapter.toJson(response),
            ),
        )
        return ApiResult.Success(PriorityFetchResult(response))
    }

    override suspend fun getRecommendations(): ApiResult<PriorityFetchResult<List<PriorityRecommendation>>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Officer or Admin access required.")
        }
        val offline = !networkUtils.isConnected()
        if (!offline) delay(180L)
        val officerDept = if (user.userRole == UserRole.OFFICER) deptForOfficer(user.id) else null
        val top = queueMeta.values
            .filter { officerDept == null || it.departmentId == officerDept }
            .filter { it.predStatus == PriorityPredictionStatus.COMPLETED }
            .filter { it.complaintStatus != ComplaintStatus.CLOSED && it.complaintStatus != ComplaintStatus.REJECTED }
            .sortedByDescending { it.score }
            .take(10)
            .map {
                PriorityRecommendation(
                    complaintId = it.complaintId,
                    complaintCode = it.complaintCode,
                    level = it.level,
                    score = it.score,
                    shortReason = it.topReason,
                    category = it.category,
                    area = it.area,
                    status = it.status,
                    needsOfficerConfirmation = it.needsOfficerConfirmation,
                )
            }
        return ApiResult.Success(
            PriorityFetchResult(
                data = top,
                fromCache = offline,
                offlineMessage = if (offline) "Offline — showing cached recommendations." else null,
            ),
        )
    }

    override suspend fun getCriticalComplaintCount(): Int {
        ensureSeeded()
        val user = tokenStorage.getUser() ?: return 0
        val officerDept = if (user.userRole == UserRole.OFFICER) deptForOfficer(user.id) else null
        return queueMeta.values.count {
            (officerDept == null || it.departmentId == officerDept) &&
                it.priorityLevel == PriorityLevel.CRITICAL &&
                it.complaintStatus != ComplaintStatus.CLOSED &&
                it.complaintStatus != ComplaintStatus.REJECTED
        }
    }

    override suspend fun getPriorityConfig(): ApiResult<PriorityConfig> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Admin access required for priority settings.")
        }
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to load priority settings.")
        }
        delay(180L)
        return ApiResult.Success(config)
    }

    override suspend fun updatePriorityConfig(config: PriorityConfig): ApiResult<PriorityConfig> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Admin access required to update priority settings.")
        }
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to save priority settings.")
        }
        val err = PriorityRules.validateConfig(config)
        if (err != null) {
            return ApiResult.Error(ApiErrorType.VALIDATION, err)
        }
        delay(240L)
        val updated = config.copy(
            updatedAt = nowIso(),
            updatedByName = user.fullName,
        )
        this.config = updated
        // Recompute non-overridden levels with the new thresholds
        predictions.forEach { (id, pred) ->
            if (pred.overrideInfo == null && pred.predictionStatus == PriorityPredictionStatus.COMPLETED) {
                val newLevel = PriorityRules.levelForScore(pred.score, updated.thresholds)
                predictions[id] = pred.copy(
                    level = newLevel.apiValue,
                    needsOfficerConfirmation = PriorityRules.requiresOfficerConfirmation(newLevel) && !pred.isConfirmed,
                )
                queueMeta[id]?.let {
                    queueMeta[id] = it.copy(
                        level = newLevel.apiValue,
                        needsOfficerConfirmation = PriorityRules.requiresOfficerConfirmation(newLevel) && !pred.isConfirmed,
                    )
                }
            }
        }
        return ApiResult.Success(updated)
    }

    override suspend fun getOverrides(): ApiResult<PriorityOverridesResponse> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Admin access required to view overrides.")
        }
        delay(180L)
        val byOfficer = overrides
            .groupBy { it.changedByName }
            .map { (name, list) -> OverrideCountStat(name, list.size) }
            .sortedByDescending { it.count }
        val byReason = overrides
            .groupBy { it.reason }
            .map { (r, list) -> OverrideCountStat(r, list.size) }
            .sortedByDescending { it.count }
        return ApiResult.Success(PriorityOverridesResponse(overrides.toList(), byOfficer, byReason))
    }

    override suspend fun clearCache() {
        cacheDao.clearPredictions()
        cacheDao.clearQueues()
    }

    override suspend fun simulateConflictOnNextAction(complaintId: String) {
        conflictIds.add(complaintId)
    }

    override suspend fun simulateFailedPrediction(complaintId: String) {
        ensureSeeded()
        val current = predictions[complaintId] ?: return
        val failed = current.copy(status = PriorityPredictionStatus.FAILED.apiValue)
        predictions[complaintId] = failed
        queueMeta[complaintId]?.let {
            queueMeta[complaintId] = it.copy(predictionStatus = PriorityPredictionStatus.FAILED.apiValue)
        }
    }

    /**
     * Simulates recalculation when new evidence arrives (duplicate report, nearby report,
     * or updated AI image result). If an officer already overrode this complaint's priority,
     * it ONLY suggests the change rather than overwriting their decision.
     */
    override suspend fun simulateNewSignalRecalculation(
        complaintId: String,
        reason: String,
    ): ApiResult<PriorityPrediction>? {
        ensureSeeded()
        val current = predictions[complaintId] ?: return null
        val bumpedScore = (current.score + 18).coerceAtMost(96)
        val newLevel = PriorityRules.levelForScore(bumpedScore, config.thresholds)
        val ts = nowIso()

        return if (current.overrideInfo != null) {
            // Respect officer's override — suggest only!
            val suggested = current.copy(
                suggestedChange = PrioritySuggestedChange(
                    suggestedLevel = newLevel.apiValue,
                    suggestedScore = bumpedScore,
                    reason = reason,
                    createdAt = ts,
                ),
            )
            predictions[complaintId] = suggested
            addHistory(
                complaintId,
                "Priority update suggested",
                "Officer override kept. New signal suggests ${newLevel.label} ($bumpedScore/100): $reason",
                "System (Rules-based)",
            )
            ApiResult.Success(suggested)
        } else {
            val oldLevel = current.priorityLevel
            val updated = current.copy(
                score = bumpedScore,
                level = newLevel.apiValue,
                status = PriorityPredictionStatus.COMPLETED.apiValue,
                needsOfficerConfirmation = PriorityRules.requiresOfficerConfirmation(newLevel) || current.needsOfficerConfirmation,
                topReason = reason,
                createdAt = ts,
            )
            predictions[complaintId] = updated
            queueMeta[complaintId]?.let {
                queueMeta[complaintId] = it.copy(
                    score = bumpedScore,
                    level = newLevel.apiValue,
                    topReason = reason,
                    needsOfficerConfirmation = updated.needsOfficerConfirmation,
                    predictionStatus = PriorityPredictionStatus.COMPLETED.apiValue,
                )
            }
            addHistory(
                complaintId,
                "Priority updated",
                "${oldLevel.label} → ${newLevel.label} ($bumpedScore/100): $reason",
                "System (Rules-based)",
            )
            if (oldLevel != PriorityLevel.CRITICAL && newLevel == PriorityLevel.CRITICAL) {
                sendOfficerAlert(
                    complaintId = complaintId,
                    type = NotificationType.PRIORITY_RAISED,
                    title = "Priority Raised to Critical",
                    message = "$complaintId rose to Critical ($bumpedScore/100): $reason",
                )
            }
            ApiResult.Success(updated)
        }
    }

    private fun addHistory(complaintId: String, action: String, note: String, changedBy: String) {
        val list = history.getOrPut(complaintId) { mutableListOf() }
        list.add(
            PriorityHistoryEntry(
                id = "ph-${UUID.randomUUID().toString().take(8)}",
                complaintId = complaintId,
                action = action,
                note = note,
                changedBy = changedBy,
                createdAt = nowIso(),
            ),
        )
    }

    private suspend fun sendOfficerAlert(
        complaintId: String,
        type: NotificationType,
        title: String,
        message: String,
    ) {
        val notif = AppNotification(
            id = "np-${UUID.randomUUID().toString().take(8)}",
            userId = "u-officer-1",
            complaintId = complaintId,
            complaintCode = complaintId,
            type = type.apiValue,
            title = title,
            message = message,
            isRead = false,
            createdAt = nowIso(),
        )
        if (trackingRepository is FakeTrackingRepository) {
            trackingRepository.enqueueServerNotification(notif)
        } else {
            trackingRepository.saveIncomingNotification(notif)
        }
    }

    companion object {
        const val DEPT_ROADS = "dept-roads"
        const val DEPT_ELEC = "dept-elec"
        const val DEPT_SAN = "dept-san"
    }
}
