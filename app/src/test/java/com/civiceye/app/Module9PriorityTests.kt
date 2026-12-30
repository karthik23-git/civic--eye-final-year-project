package com.civiceye.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.local.CivicEyeDatabase
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.PriorityFactorWeight
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityMethod
import com.civiceye.app.data.models.PriorityPredictionStatus
import com.civiceye.app.data.models.PriorityThresholds
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.FakePriorityRepository
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.data.repository.PriorityQueueFilters
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.PriorityRules
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * Unit & Robolectric integration tests for Module 9 (AI Priority Prediction):
 * - Score threshold mapping (low/medium/high/critical boundaries)
 * - Override reason validation (>= 10 characters)
 * - Critical complaints ALWAYS require human officer confirmation
 * - Factor weights must total 100 and thresholds must stay strictly ordered
 * - Default editable deadline offsets by level (24h, 3d, 7d, 14d)
 * - Citizen view strips factors, score, method, modelVersion, overrideInfo, and suggestedChange
 * - FakePriorityRepository: 20 seeded complaints, 3 overrides, pending polling,
 *   confirm/override audit history, recalculation on overridden complaints only suggests change,
 *   PRIORITY_RAISED alert when non-overridden jumps to critical, 409 conflict,
 *   offline Room read-only cache, cache clearing on logout, and admin-only config protection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module9PriorityTests {

    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var trackingRepo: FakeTrackingRepository
    private lateinit var priorityRepo: FakePriorityRepository
    private lateinit var networkUtils: NetworkUtils
    private lateinit var moshi: Moshi

    private val officer = User(
        id = "u-officer-1",
        fullName = "Rohan Kulkarni",
        email = "officer@civiceye.in",
        mobile = "9876543211",
        district = "Erode",
        address = "Zonal Office",
        role = UserRole.OFFICER.apiValue,
    )
    private val admin = User(
        id = "u-admin-1",
        fullName = "Meera Iyer",
        email = "admin@civiceye.in",
        mobile = "9876543213",
        district = "Erode",
        address = "Municipal HQ",
        role = UserRole.ADMIN.apiValue,
    )
    private val citizen = User(
        id = "u-citizen-1",
        fullName = "Ananya Sharma",
        email = "citizen@civiceye.in",
        mobile = "9876543210",
        district = "Erode",
        address = "Erode",
        role = UserRole.CITIZEN.apiValue,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CivicEyeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tokenStorage = InMemoryTokenStorage()
        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        networkUtils = NetworkUtils(context)
        setOnline(true)

        val prefsStorage = NotificationPreferencesStorage(context)
        val helper = NotificationHelper(context)
        trackingRepo = FakeTrackingRepository(
            notificationDao = db.notificationDao(),
            trackedDao = db.trackedComplaintDao(),
            tokenStorage = tokenStorage,
            prefsStorage = prefsStorage,
            notificationHelper = helper,
            networkUtils = networkUtils,
            moshi = moshi,
        )
        priorityRepo = FakePriorityRepository(
            cacheDao = db.priorityCacheDao(),
            tokenStorage = tokenStorage,
            trackingRepository = trackingRepo,
            networkUtils = networkUtils,
            moshi = moshi,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun setOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val caps = if (online) {
            ShadowNetworkCapabilities.newInstance().apply {
                Shadows.shadowOf(this).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                Shadows.shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                Shadows.shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        } else {
            null
        }
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Test
    fun levelThresholdsFromScoreBoundaries() {
        val t = PriorityThresholds(mediumMin = 30, highMin = 55, criticalMin = 80)
        assertEquals(PriorityLevel.LOW, PriorityRules.levelForScore(0, t))
        assertEquals(PriorityLevel.LOW, PriorityRules.levelForScore(29, t))
        assertEquals(PriorityLevel.MEDIUM, PriorityRules.levelForScore(30, t))
        assertEquals(PriorityLevel.MEDIUM, PriorityRules.levelForScore(54, t))
        assertEquals(PriorityLevel.HIGH, PriorityRules.levelForScore(55, t))
        assertEquals(PriorityLevel.HIGH, PriorityRules.levelForScore(79, t))
        assertEquals(PriorityLevel.CRITICAL, PriorityRules.levelForScore(80, t))
        assertEquals(PriorityLevel.CRITICAL, PriorityRules.levelForScore(100, t))
    }

    @Test
    fun overrideReasonRequiresMinimumTenCharacters() {
        assertNotNull(PriorityRules.validateOverride(""))
        assertNotNull(PriorityRules.validateOverride("Too short"))
        assertNotNull(PriorityRules.validateOverride("   9 chars "))
        assertNull(PriorityRules.validateOverride("Site check verified deeper crater."))
    }

    @Test
    fun criticalAlwaysRequiresOfficerConfirmation() {
        assertTrue(PriorityRules.requiresOfficerConfirmation(PriorityLevel.CRITICAL))
        assertFalse(PriorityRules.requiresOfficerConfirmation(PriorityLevel.HIGH))
        assertFalse(PriorityRules.requiresOfficerConfirmation(PriorityLevel.MEDIUM))
        assertFalse(PriorityRules.requiresOfficerConfirmation(PriorityLevel.LOW))
    }

    @Test
    fun weightsMustTotal100AndThresholdsOrdered() {
        val defaultCfg = PriorityRules.defaultConfig()
        assertEquals(100, defaultCfg.factors.sumOf { it.maxPoints })
        assertNull(PriorityRules.validateConfig(defaultCfg))

        val badSum = defaultCfg.factors.toMutableList().apply {
            this[0] = this[0].copy(maxPoints = 10)
        }
        assertNotNull(PriorityRules.validateWeights(badSum))

        val negative = defaultCfg.factors.toMutableList().apply {
            this[0] = this[0].copy(maxPoints = -5)
            this[1] = this[1].copy(maxPoints = 45)
        }
        assertNotNull(PriorityRules.validateWeights(negative))

        assertNotNull(PriorityRules.validateThresholds(PriorityThresholds(mediumMin = 0, highMin = 55, criticalMin = 80)))
        assertNotNull(PriorityRules.validateThresholds(PriorityThresholds(mediumMin = 60, highMin = 55, criticalMin = 80)))
        assertNotNull(PriorityRules.validateThresholds(PriorityThresholds(mediumMin = 30, highMin = 85, criticalMin = 80)))
        assertNotNull(PriorityRules.validateThresholds(PriorityThresholds(mediumMin = 30, highMin = 55, criticalMin = 105)))
    }

    @Test
    fun defaultDeadlineByLevelMatchesSpecification() {
        val now = 1_700_000_000_000L
        val hour = 3_600_000L
        assertEquals(now + 24 * hour, PriorityRules.defaultDeadlineMillis(PriorityLevel.CRITICAL, now))
        assertEquals(now + 72 * hour, PriorityRules.defaultDeadlineMillis(PriorityLevel.HIGH, now))
        assertEquals(now + 168 * hour, PriorityRules.defaultDeadlineMillis(PriorityLevel.MEDIUM, now))
        assertEquals(now + 336 * hour, PriorityRules.defaultDeadlineMillis(PriorityLevel.LOW, now))
    }

    @Test
    fun citizenViewHidesFactorsScoreMethodAndOverrides() = runTest {
        tokenStorage.saveSession("tok-citizen", citizen)
        val res = priorityRepo.getComplaintPriority("CE-2026-6007")
        assertTrue(res is ApiResult.Success)
        val p = (res as ApiResult.Success).data.data
        assertEquals(PriorityLevel.CRITICAL, p.effectiveLevel)
        assertEquals("Critical priority", PriorityRules.citizenLabel(p.effectiveLevel))
        assertEquals(0, p.score)
        assertTrue(p.factors.isEmpty())
        assertEquals("", p.method)
        assertEquals("", p.modelVersion)
        assertNull(p.overrideInfo)
        assertNull(p.suggestedChange)
        assertFalse(p.needsOfficerConfirmation)
    }

    @Test
    fun seededQueueHas20Complaints3OverridesDemoModeAndRulesLabel() = runTest {
        tokenStorage.saveSession("tok-admin", admin)
        val q = priorityRepo.getPriorityQueue(PriorityQueueFilters(), page = 1, pageSize = 50)
        assertTrue(q is ApiResult.Success)
        val data = (q as ApiResult.Success).data.data
        assertEquals(20, data.total)
        assertTrue(data.items.all { it.demoMode })
        assertTrue(data.items.all { it.priorityMethod == PriorityMethod.RULES })
        // Sorted by score descending
        val scores = data.items.map { it.score }
        assertEquals(scores.sortedDescending(), scores)

        val ov = priorityRepo.getOverrides()
        assertTrue(ov is ApiResult.Success)
        assertEquals(3, (ov as ApiResult.Success).data.items.size)
    }

    @Test
    fun pendingPredictionCompletesOnThirdFetch() = runTest {
        tokenStorage.saveSession("tok-officer", officer)
        val r1 = (priorityRepo.getComplaintPriority("CE-2026-6006") as ApiResult.Success).data.data
        val r2 = (priorityRepo.getComplaintPriority("CE-2026-6006") as ApiResult.Success).data.data
        val r3 = (priorityRepo.getComplaintPriority("CE-2026-6006") as ApiResult.Success).data.data
        assertEquals(PriorityPredictionStatus.PENDING, r1.predictionStatus)
        assertEquals(PriorityPredictionStatus.PENDING, r2.predictionStatus)
        assertEquals(PriorityPredictionStatus.COMPLETED, r3.predictionStatus)
        assertTrue(r3.factors.isNotEmpty())
    }

    @Test
    fun overrideAddsHistoryAndPreventsOverwriteOnRecalculation() = runTest {
        tokenStorage.saveSession("tok-officer", officer)
        val shortErr = priorityRepo.overridePriority("CE-2026-6002", PriorityLevel.CRITICAL, "short")
        assertTrue(shortErr is ApiResult.Error)

        val ok = priorityRepo.overridePriority(
            "CE-2026-6002",
            PriorityLevel.MEDIUM,
            "Site visit showed issue is on side curb, low traffic impact.",
        )
        assertTrue(ok is ApiResult.Success)
        val afterOv = (ok as ApiResult.Success).data
        assertEquals(PriorityLevel.MEDIUM, afterOv.effectiveLevel)
        assertNotNull(afterOv.overrideInfo)

        val recalc = priorityRepo.simulateNewSignalRecalculation("CE-2026-6002", "Two new reports received.")
        assertTrue(recalc is ApiResult.Success)
        val afterRecalc = (recalc as ApiResult.Success).data
        // Existing override is preserved; only a suggested change is added.
        assertEquals(PriorityLevel.MEDIUM, afterRecalc.effectiveLevel)
        assertNotNull(afterRecalc.suggestedChange)
        val hist = priorityRepo.getPriorityHistory("CE-2026-6002")
        assertTrue(hist.any { it.action.contains("Overridden", ignoreCase = true) })
        assertTrue(hist.any { it.action.contains("Priority update suggested", ignoreCase = true) })
    }

    @Test
    fun recalculationJumpingToCriticalSendsPriorityRaisedNotification() = runTest {
        tokenStorage.saveSession("tok-officer", officer)
        // CE-2026-6002 starts high (non-overridden) and jumps to critical on recalculation
        val recalc = priorityRepo.simulateNewSignalRecalculation("CE-2026-6002", "Heavy bus traffic signal.")
        assertTrue(recalc is ApiResult.Success)
        val alerts = trackingRepo.refreshNotifications(false, 1, 50)
        assertTrue(alerts is ApiResult.Success)
        assertTrue(
            (alerts as ApiResult.Success).data.data.items.any {
                it.complaintId == "CE-2026-6002" && it.notificationType == NotificationType.PRIORITY_RAISED
            },
        )
    }

    @Test
    fun conflictReturns409AndOfflineUsesRoomCacheThenClearsOnLogout() = runTest {
        tokenStorage.saveSession("tok-officer", officer)
        val first = priorityRepo.getComplaintPriority("CE-2026-6001")
        assertTrue(first is ApiResult.Success)
        assertFalse((first as ApiResult.Success).data.fromCache)

        priorityRepo.simulateConflictOnNextAction("CE-2026-6001")
        val conflict = priorityRepo.confirmPriority("CE-2026-6001")
        assertTrue(conflict is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (conflict as ApiResult.Error).type)

        // Go offline -> serves cached read-only prediction
        setOnline(false)
        val cached = priorityRepo.getComplaintPriority("CE-2026-6001")
        assertTrue(cached is ApiResult.Success)
        assertTrue((cached as ApiResult.Success).data.fromCache)
        assertNotNull(cached.data.offlineMessage)

        // Actions blocked offline
        val offlineConfirm = priorityRepo.confirmPriority("CE-2026-6001")
        assertTrue(offlineConfirm is ApiResult.Error)

        // Logout clears cache
        priorityRepo.clearCache()
        val afterLogout = priorityRepo.getComplaintPriority("CE-2026-6001")
        assertTrue(afterLogout is ApiResult.Error)
    }

    @Test
    fun adminConfigIsRoleRestrictedAndValidatesWeights() = runTest {
        tokenStorage.saveSession("tok-officer", officer)
        val denied = priorityRepo.updatePriorityConfig(PriorityRules.defaultConfig())
        assertTrue(denied is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (denied as ApiResult.Error).type)

        tokenStorage.saveSession("tok-admin", admin)
        val badConfig = PriorityRules.defaultConfig().copy(
            factors = PriorityRules.defaultConfig().factors.mapIndexed { idx, f ->
                if (idx == 0) PriorityFactorWeight(f.key, f.label, f.description, 10, f.isPlaceholder) else f
            },
        )
        assertTrue(priorityRepo.updatePriorityConfig(badConfig) is ApiResult.Error)

        val valid = PriorityRules.defaultConfig().copy(
            thresholds = PriorityThresholds(mediumMin = 35, highMin = 60, criticalMin = 85),
        )
        val saved = priorityRepo.updatePriorityConfig(valid)
        assertTrue(saved is ApiResult.Success)
        assertEquals(85, (saved as ApiResult.Success).data.thresholds.criticalMin)
    }
}
