package com.civiceye.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.local.CivicEyeDatabase
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.data.models.AiVerdict
import com.civiceye.app.data.models.AiVerification
import com.civiceye.app.data.models.AiVerificationStatus
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.CitizenConfirmAnswer
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.RepairEvidence
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.models.VerificationConfig
import com.civiceye.app.data.models.VerificationQualityFlag
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.data.repository.FakeVerificationRepository
import com.civiceye.app.data.repository.VerificationQueueFilters
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.VerificationRules
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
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
 * Unit & Robolectric integration tests for Module 11 (Repair Verification System):
 * - Close requires before + after photos & worker completion report
 * - Rework requires mandatory reason >= 10 characters
 * - AI verdict NEVER changes complaint status (even `appears_resolved`)
 * - Poor quality flags (blurry, too_dark, different_scene, no_gps) downgrade verdict to Inconclusive
 * - Manual override warning required when AI flags `problem_still_visible` or `gps_far`
 * - Confirmation window remaining days calculation
 * - Citizen `not_fixed` dispute creates a Module 8 reopen request & notifies officer
 * - Citizen repair view hides AI verdict/factors and worker PII
 * - FakeVerificationRepository seeds 12 waiting, 2 reworked, 3 confirmed, 1 dispute, all `demo_mode = true`
 * - Offline read-only cache for officer queue/detail + offline citizen queue ("Pending sync") + logout clear
 * - 409 conflict simulation handling
 * - Admin-only config validation (radius 20..300m, window 1..60d, confidence 0.3..0.9)
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module11VerificationTests {

    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var trackingRepo: FakeTrackingRepository
    private lateinit var verifRepo: FakeVerificationRepository
    private lateinit var networkUtils: NetworkUtils

    private val officer = User(
        id = "officer-1",
        fullName = "Officer Priya",
        email = "officer@civiceye.in",
        mobile = "9876543211",
        district = "Bengaluru",
        address = "Zonal Office",
        role = UserRole.OFFICER.apiValue,
    )
    private val admin = User(
        id = "admin-1",
        fullName = "Admin Meera",
        email = "admin@civiceye.in",
        mobile = "9876543212",
        district = "Bengaluru",
        address = "HQ",
        role = UserRole.ADMIN.apiValue,
    )
    private val citizen = User(
        id = "citizen-1",
        fullName = "Citizen Arjun",
        email = "citizen@civiceye.in",
        mobile = "9876543210",
        district = "Bengaluru",
        address = "Indiranagar",
        role = UserRole.CITIZEN.apiValue,
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CivicEyeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tokenStorage = InMemoryTokenStorage()
        runBlocking { tokenStorage.saveSession("tok-officer", officer) }
        networkUtils = NetworkUtils(context)
        setOnline(true)
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        trackingRepo = FakeTrackingRepository(
            notificationDao = db.notificationDao(),
            trackedDao = db.trackedComplaintDao(),
            tokenStorage = tokenStorage,
            prefsStorage = NotificationPreferencesStorage(context),
            notificationHelper = NotificationHelper(context),
            networkUtils = networkUtils,
            moshi = moshi,
        )
        verifRepo = FakeVerificationRepository(
            cacheDao = db.verificationCacheDao(),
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
        val nc = ShadowNetworkCapabilities.newInstance()
        if (online) {
            Shadows.shadowOf(nc).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            Shadows.shadowOf(nc).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowCm.setNetworkCapabilities(cm.activeNetwork, nc)
    }

    @Test
    fun verifyEvidence_requiresBeforeAfterPhotosAndReport() {
        val noBefore = RepairEvidence("t1", "c1", afterPhotos = listOf("a"), repairDescription = "Fixed")
        val noAfter = RepairEvidence("t1", "c1", beforePhotos = listOf("b"), repairDescription = "Fixed")
        val noReport = RepairEvidence("t1", "c1", beforePhotos = listOf("b"), afterPhotos = listOf("a"), repairDescription = "  ")
        val valid = RepairEvidence("t1", "c1", beforePhotos = listOf("b"), afterPhotos = listOf("a"), repairDescription = "Patched")

        assertNotNull(VerificationRules.validateVerifyEvidence(noBefore))
        assertNotNull(VerificationRules.validateVerifyEvidence(noAfter))
        assertNotNull(VerificationRules.validateVerifyEvidence(noReport))
        assertNull(VerificationRules.validateVerifyEvidence(valid))
    }

    @Test
    fun reworkReason_requiresAtLeastTenCharacters() {
        assertNotNull(VerificationRules.validateReworkReason("Too short"))
        assertNull(VerificationRules.validateReworkReason("Still open pothole at edge"))
    }

    @Test
    fun effectiveVerdict_downgradesPoorQualityAndLowConfidenceToInconclusive() {
        val blurry = AiVerification(
            complaintId = "c1",
            verdict = AiVerdict.APPEARS_RESOLVED.apiValue,
            confidence = 0.88,
            qualityFlags = listOf(VerificationQualityFlag.BLURRY.apiValue),
        )
        val lowConf = AiVerification(
            complaintId = "c2",
            verdict = AiVerdict.APPEARS_RESOLVED.apiValue,
            confidence = 0.40,
        )
        assertEquals(AiVerdict.INCONCLUSIVE, VerificationRules.effectiveVerdict(blurry))
        assertEquals(AiVerdict.INCONCLUSIVE, VerificationRules.effectiveVerdict(lowConf, minConfidence = 0.55))
        assertFalse(VerificationRules.formatConfidenceLabel(1.0).contains("100%"))
    }

    @Test
    fun manualOverrideWarning_triggersForProblemVisibleOrFarGps() {
        val okEvidence = RepairEvidence("t1", "c1", beforePhotos = listOf("b"), afterPhotos = listOf("a"), repairDescription = "ok", distanceFromSiteM = 20.0)
        val farEvidence = okEvidence.copy(distanceFromSiteM = 240.0)
        val visibleAi = AiVerification(complaintId = "c1", verdict = AiVerdict.PROBLEM_STILL_VISIBLE.apiValue, confidence = 0.8)
        val okAi = AiVerification(complaintId = "c1", verdict = AiVerdict.APPEARS_RESOLVED.apiValue, confidence = 0.8)

        assertTrue(VerificationRules.requiresManualOverrideWarning(visibleAi, okEvidence))
        assertTrue(VerificationRules.requiresManualOverrideWarning(okAi, farEvidence, radiusM = 100))
        assertFalse(VerificationRules.requiresManualOverrideWarning(okAi, okEvidence, radiusM = 100))
    }

    @Test
    fun confirmationWindow_remainingDaysLogic() {
        val now = 1_700_000_000_000L
        assertEquals(15, VerificationRules.remainingConfirmDays(now, now, windowDays = 15))
        assertEquals(10, VerificationRules.remainingConfirmDays(now - 5L * 86_400_000L, now, windowDays = 15))
        assertEquals(0, VerificationRules.remainingConfirmDays(now - 20L * 86_400_000L, now, windowDays = 15))
    }

    @Test
    fun seededQueue_hasTwelveWaitingItemsAllDemoMode() = runTest {
        val res = verifRepo.getVerificationQueue(VerificationQueueFilters(), page = 1, pageSize = 20)
        assertTrue(res is ApiResult.Success)
        val q = (res as ApiResult.Success).data.data
        assertEquals(12, q.total)
        assertEquals(1, q.reopenedAfterCloseCount)
        assertTrue(q.items.all { it.demoMode })
    }

    @Test
    fun aiRerun_neverChangesComplaintStatus() = runTest {
        val before = (verifRepo.getVerificationDetail("c-ver-101") as ApiResult.Success).data.data
        assertEquals(ComplaintStatus.REPAIRED, before.complaintStatus)

        val rerun = verifRepo.rerunAiVerification("c-ver-101")
        assertTrue(rerun is ApiResult.Success)

        val after = (verifRepo.getVerificationDetail("c-ver-101") as ApiResult.Success).data.data
        assertEquals(ComplaintStatus.REPAIRED, after.complaintStatus)
        assertTrue(after.aiVerification.demoMode)
    }

    @Test
    fun pendingAi_completesOnThirdFetch() = runTest {
        val first = (verifRepo.getVerificationDetail("c-ver-109") as ApiResult.Success).data.data
        assertEquals(AiVerificationStatus.PENDING, first.aiVerification.jobStatus)
        val second = (verifRepo.getVerificationDetail("c-ver-109") as ApiResult.Success).data.data
        assertEquals(AiVerificationStatus.PENDING, second.aiVerification.jobStatus)
        val third = (verifRepo.getVerificationDetail("c-ver-109") as ApiResult.Success).data.data
        assertEquals(AiVerificationStatus.COMPLETED, third.aiVerification.jobStatus)
    }

    @Test
    fun verifyRepair_requiresManualCheckWhenAiFlagsProblemVisible() = runTest {
        val blocked = verifRepo.verifyRepair(
            complaintId = "c-ver-102",
            checklist = VerificationRules.defaultChecklist(),
            officerCheckedPhotos = false,
        )
        assertTrue(blocked is ApiResult.Error)
        assertEquals(ApiErrorType.VALIDATION, (blocked as ApiResult.Error).type)

        val allowed = verifRepo.verifyRepair(
            complaintId = "c-ver-102",
            checklist = VerificationRules.defaultChecklist().map { it.copy(checked = true) },
            officerCheckedPhotos = true,
        )
        assertTrue(allowed is ApiResult.Success)
        val detail = (verifRepo.getVerificationDetail("c-ver-102") as ApiResult.Success).data.data
        assertEquals(ComplaintStatus.CLOSED, detail.complaintStatus)
    }

    @Test
    fun sendBackForRework_setsInProgressAndRecordsHistory() = runTest {
        val res = verifRepo.sendBackForRework("c-ver-103", "Garbage bags still left beside the wall.")
        assertTrue(res is ApiResult.Success)
        val detail = (verifRepo.getVerificationDetail("c-ver-103") as ApiResult.Success).data.data
        assertEquals(ComplaintStatus.IN_PROGRESS, detail.complaintStatus)
        assertEquals(1, detail.history.size)
        val outcomes = verifRepo.getWorkerOutcomeMap()
        assertEquals("Rework", outcomes["CE-2026-8103"])
    }

    @Test
    fun citizenDispute_createsReopenRequestAndHidesAiAndWorkerPii() = runTest {
        // Verify and close first so citizen can respond
        verifRepo.verifyRepair("c-ver-101", VerificationRules.defaultChecklist(), officerCheckedPhotos = true)

        tokenStorage.saveSession("tok-citizen", citizen)
        val repairView = (verifRepo.getCitizenRepairView("c-ver-101") as ApiResult.Success).data.data
        assertTrue(repairView.canConfirm)
        assertEquals(15, repairView.remainingDays)
        // CitizenRepairResponse type structurally omits workerName, workerPhone, aiVerdict, and factors.

        val invalidDispute = verifRepo.submitCitizenConfirmation("c-ver-101", CitizenConfirmAnswer.NOT_FIXED, note = "No")
        assertTrue(invalidDispute is ApiResult.Error)

        val dispute = verifRepo.submitCitizenConfirmation(
            complaintId = "c-ver-101",
            answer = CitizenConfirmAnswer.NOT_FIXED,
            note = "The pothole sank again right after morning rain.",
        )
        assertTrue(dispute is ApiResult.Success)

        val reopens = trackingRepo.getReopenRequests("CE-2026-8101")
        assertTrue(reopens is ApiResult.Success)
        assertEquals(1, (reopens as ApiResult.Success).data.size)

        tokenStorage.saveSession("tok-officer", officer)
        val notif = trackingRepo.refreshNotifications()
        assertTrue(notif is ApiResult.Success)
        val officerAlerts = (notif as ApiResult.Success).data.data.items
        assertTrue(officerAlerts.any { it.notificationType == NotificationType.REPAIR_DISPUTED })
    }

    @Test
    fun offlineCacheAndCitizenPendingSyncQueue_workAndClearOnLogout() = runTest {
        // Populate Room queue cache while online
        assertTrue(verifRepo.getVerificationQueue() is ApiResult.Success)

        // Go offline -> officer gets read-only cached queue
        setOnline(false)
        val cached = verifRepo.getVerificationQueue()
        assertTrue(cached is ApiResult.Success)
        assertTrue((cached as ApiResult.Success).data.fromCache)

        // Citizen submits confirmation offline -> queued with pendingSync = true
        tokenStorage.saveSession("tok-citizen", citizen)
        val queued = verifRepo.submitCitizenConfirmation("c-ver-301", CitizenConfirmAnswer.CONFIRMED, "Looks great")
        assertTrue(queued is ApiResult.Success)
        assertTrue((queued as ApiResult.Success).data.pendingSync)

        // Logout clears Room cache + pending queue
        verifRepo.clearCache()
        assertNull(db.verificationCacheDao().getQueue("||||false|||waiting_desc|p1"))
        assertTrue(db.verificationCacheDao().getPendingConfirmations().isEmpty())
    }

    @Test
    fun conflictSimulation_returnsConflictError() = runTest {
        verifRepo.simulateConflictOnNextAction("c-ver-101")
        val res = verifRepo.verifyRepair("c-ver-101", VerificationRules.defaultChecklist())
        assertTrue(res is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (res as ApiResult.Error).type)
    }

    @Test
    fun adminConfig_enforcesRoleAndBounds() = runTest {
        // Officer blocked
        val denied = verifRepo.getVerificationConfig()
        assertTrue(denied is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (denied as ApiResult.Error).type)

        // Admin allowed
        tokenStorage.saveSession("tok-admin", admin)
        val badRadius = verifRepo.updateVerificationConfig(VerificationConfig(locationRadiusM = 10))
        assertTrue(badRadius is ApiResult.Error)
        val badWindow = verifRepo.updateVerificationConfig(VerificationConfig(confirmWindowDays = 90))
        assertTrue(badWindow is ApiResult.Error)
        val badConf = verifRepo.updateVerificationConfig(VerificationConfig(minAiConfidence = 0.95))
        assertTrue(badConf is ApiResult.Error)

        val valid = verifRepo.updateVerificationConfig(
            VerificationConfig(locationRadiusM = 150, confirmWindowDays = 20, minAiConfidence = 0.65),
        )
        assertTrue(valid is ApiResult.Success)
        assertEquals(150, (valid as ApiResult.Success).data.locationRadiusM)
    }
}
