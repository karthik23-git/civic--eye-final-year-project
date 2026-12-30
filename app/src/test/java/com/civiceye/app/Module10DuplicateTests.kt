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
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.DuplicateCandidateStatus
import com.civiceye.app.data.models.DuplicateConfidenceLevel
import com.civiceye.app.data.models.DuplicateThresholds
import com.civiceye.app.data.models.LinkHistoryAction
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.DuplicateQueueFilters
import com.civiceye.app.data.repository.FakeDuplicateRepository
import com.civiceye.app.data.repository.FakePriorityRepository
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.DuplicateRules
import com.civiceye.app.utils.NetworkUtils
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
 * Unit & Robolectric integration tests for Module 10 (Duplicate Complaint Detection):
 * - Candidate eligibility rules (radius, time window, related categories, closed/rejected main excluded)
 * - Confidence labels never claim certainty (no "100%")
 * - Transitive chain flattening (A -> B -> C resolves to root C) with cycle protection
 * - Unlink requires mandatory reason >= 5 characters
 * - One support per citizen per complaint (returns CONFLICT on duplicate attempt)
 * - Citizen view hides officer candidates, group members, and link history
 * - FakeDuplicateRepository: 4 groups, 6 suggested + 1 action-needed, 3 rejected, demo_mode = true
 * - Confirm / Reject / Choose Main / Unlink + immutable link history + notifications
 * - 409 conflict simulation handling
 * - Room offline read-only cache & cache clearing on logout
 * - Admin-only duplicate config validation (radius, time window, thresholds, image weight 0..60%)
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module10DuplicateTests {

    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var trackingRepo: FakeTrackingRepository
    private lateinit var priorityRepo: FakePriorityRepository
    private lateinit var dupRepo: FakeDuplicateRepository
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
        dupRepo = FakeDuplicateRepository(
            cacheDao = db.duplicateCacheDao(),
            tokenStorage = tokenStorage,
            trackingRepository = trackingRepo,
            priorityRepository = priorityRepo,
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
        val caps = ShadowNetworkCapabilities.newInstance()
        val shadowCaps = Shadows.shadowOf(caps)
        if (online) {
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Test
    fun candidateRules_enforceRadiusTimeWindowCategoryAndOpenMain() {
        val cfg = DuplicateRules.defaultConfig()
        assertTrue(
            DuplicateRules.isEligibleCandidate(25.0, 48.0, "Pothole", "Road Damage", ComplaintStatus.UNDER_REVIEW, cfg),
        )
        // Too far
        assertFalse(
            DuplicateRules.isEligibleCandidate(80.0, 48.0, "Pothole", "Pothole", ComplaintStatus.SUBMITTED, cfg),
        )
        // Outside 30-day window
        assertFalse(
            DuplicateRules.isEligibleCandidate(20.0, 31 * 24.0, "Pothole", "Pothole", ComplaintStatus.SUBMITTED, cfg),
        )
        // Unrelated categories
        assertFalse(
            DuplicateRules.isEligibleCandidate(15.0, 12.0, "Garbage", "Broken Streetlight", ComplaintStatus.SUBMITTED, cfg),
        )
        // Closed main complaint must NOT absorb new report as duplicate
        assertFalse(
            DuplicateRules.isEligibleCandidate(10.0, 12.0, "Pothole", "Pothole", ComplaintStatus.CLOSED, cfg),
        )
        assertFalse(
            DuplicateRules.isEligibleCandidate(10.0, 12.0, "Pothole", "Pothole", ComplaintStatus.REJECTED, cfg),
        )
    }

    @Test
    fun confidenceLevelLabels_neverClaimCertainty() {
        assertEquals("Possible duplicate", DuplicateRules.confidenceLabel(DuplicateConfidenceLevel.LOW))
        assertEquals("Likely duplicate", DuplicateRules.confidenceLabel(DuplicateConfidenceLevel.MEDIUM))
        assertEquals("Very likely duplicate", DuplicateRules.confidenceLabel(DuplicateConfidenceLevel.HIGH))
        DuplicateConfidenceLevel.entries.forEach { level ->
            assertFalse(level.label.contains("100"))
            assertFalse(level.label.contains("certain", ignoreCase = true))
        }
        assertEquals(DuplicateConfidenceLevel.LOW, DuplicateRules.confidenceForScore(40))
        assertEquals(DuplicateConfidenceLevel.MEDIUM, DuplicateRules.confidenceForScore(55))
        assertEquals(DuplicateConfidenceLevel.HIGH, DuplicateRules.confidenceForScore(80))
    }

    @Test
    fun chainGrouping_flattensTransitiveLinksAndHandlesCycles() {
        val chain = mapOf("A" to "B", "B" to "C")
        assertEquals("C", DuplicateRules.resolveRootMain("A", chain))
        assertEquals("C", DuplicateRules.resolveRootMain("B", chain))
        assertEquals("C", DuplicateRules.resolveRootMain("C", chain))

        val grouped = DuplicateRules.buildFlatGroups(listOf("A", "B", "C", "D"), chain)
        assertEquals(setOf("A", "B", "C"), grouped["C"]?.toSet())
        assertEquals(listOf("D"), grouped["D"])

        // Cycle safety: must terminate cleanly without infinite loop
        val cycle = mapOf("X" to "Y", "Y" to "X")
        val resolved = DuplicateRules.resolveRootMain("X", cycle)
        assertTrue(resolved == "X" || resolved == "Y")
    }

    @Test
    fun unlinkReasonValidation_requiresMinimumFiveChars() {
        assertNotNull(DuplicateRules.validateUnlinkReason(""))
        assertNotNull(DuplicateRules.validateUnlinkReason("  ok  "))
        assertNull(DuplicateRules.validateUnlinkReason("Separate drain location"))
    }

    @Test
    fun seededMockData_hasExpectedGroupsCandidatesRejectedAndDemoMode() = runTest {
        tokenStorage.saveSession("tok-officer", officer)

        // All suggested + action-needed items
        val suggested = dupRepo.getOfficerDuplicates(DuplicateQueueFilters(status = "suggested"), 1, 20)
        assertTrue(suggested is ApiResult.Success)
        val sData = (suggested as ApiResult.Success).data.data
        assertEquals(7, sData.items.size) // 6 suggested + 1 action_needed
        assertTrue(sData.items.all { it.demoMode })
        assertTrue(sData.items.any { it.actionNeeded && it.candidateStatus == DuplicateCandidateStatus.AUTO_LINKED_PENDING })
        assertEquals(1, sData.actionNeededCount)

        // 3 rejected suggestions
        val rejected = dupRepo.getOfficerDuplicates(DuplicateQueueFilters(status = "rejected"), 1, 20)
        assertEquals(3, (rejected as ApiResult.Success).data.data.items.size)

        // Transitive chain CE-2026-6025 -> CE-2026-6020 -> CE-2026-6001 is flattened into one group
        val groupRes = dupRepo.getDuplicateGroup("CE-2026-6025")
        assertTrue(groupRes is ApiResult.Success)
        val grp = (groupRes as ApiResult.Success).data.data
        assertEquals("CE-2026-6001", grp.mainComplaintId)
        assertTrue(grp.memberComplaintIds.containsAll(listOf("CE-2026-6001", "CE-2026-6020", "CE-2026-6025")))

        // 4 seeded map groups
        val mapGroups = dupRepo.getAllMapGroups()
        val distinctMains = mapGroups.values.map { it.mainComplaintId }.toSet()
        assertEquals(4, distinctMains.size)
        assertEquals(12, mapGroups["CE-2026-6007"]?.affectedCount)
    }

    @Test
    fun citizenView_hidesOfficerCandidatesAndOtherCitizensDetails() = runTest {
        tokenStorage.saveSession("tok-citizen", citizen)
        val res = dupRepo.getComplaintDuplicates("CE-2026-6012")
        assertTrue(res is ApiResult.Success)
        val data = (res as ApiResult.Success).data.data
        assertTrue(data.isLinkedToMain)
        assertEquals("CE-2026-6007", data.mainComplaintId)
        assertEquals(12, data.affectedCount)
        assertTrue(data.candidates.isEmpty())
        assertNull(data.group)
        assertTrue(data.linkHistory.isEmpty())

        // Pre-submit check returns at most 3 public matches with demo_mode = true
        val check = dupRepo.checkDuplicates("Pothole", 11.3410, 77.7172)
        assertTrue(check is ApiResult.Success)
        val cData = (check as ApiResult.Success).data
        assertTrue(cData.demoMode)
        assertTrue(cData.matches.size in 1..3)
    }

    @Test
    fun oneSupportPerCitizen_enforcedAndMilestoneAlertEmitted() = runTest {
        tokenStorage.saveSession("tok-citizen", citizen)
        val first = dupRepo.addSupport("CE-2026-6005", "Same blocked drain", 11.3265, 77.6778)
        assertTrue(first is ApiResult.Success)

        // Second support by same citizen must return CONFLICT
        val second = dupRepo.addSupport("CE-2026-6005", "Again", 11.3265, 77.6778)
        assertTrue(second is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (second as ApiResult.Error).type)

        // Supported ID persisted for "Supported" tag
        assertTrue("CE-2026-6005" in dupRepo.getSupportedComplaintIds())

        // Officer should receive a 5-affected milestone alert on CE-2026-6005
        tokenStorage.saveSession("tok-officer", officer)
        val notifs = trackingRepo.refreshNotifications(false, 1, 50)
        val items = (notifs as ApiResult.Success).data.data.items
        assertTrue(items.any { it.notificationType == NotificationType.SUPPORTERS_MILESTONE && it.complaintId == "CE-2026-6005" })
    }

    @Test
    fun officerConfirmRejectChooseMainAndUnlink_updateHistoryAndNotifyCitizen() = runTest {
        tokenStorage.saveSession("tok-officer", officer)

        // Confirm cand-2
        val confirmRes = dupRepo.confirmDuplicate("cand-2")
        assertTrue(confirmRes is ApiResult.Success)
        val confirmedGroup = (confirmRes as ApiResult.Success).data
        assertTrue(confirmedGroup.memberComplaintIds.contains("CE-2026-6032"))
        assertTrue(confirmedGroup.linkHistory.any { it.actionType == LinkHistoryAction.LINKED })

        // Citizen receives REPORT_LINKED alert
        tokenStorage.saveSession("tok-citizen", citizen)
        val cNotifs = (trackingRepo.refreshNotifications(false, 1, 50) as ApiResult.Success).data.data.items
        assertTrue(cNotifs.any { it.notificationType == NotificationType.REPORT_LINKED && it.complaintId == "CE-2026-6032" })

        // Switch back to officer: unlink with short reason fails validation
        tokenStorage.saveSession("tok-officer", officer)
        val badUnlink = dupRepo.unlinkComplaint("CE-2026-6032", "no")
        assertTrue(badUnlink is ApiResult.Error)
        assertEquals(ApiErrorType.VALIDATION, (badUnlink as ApiResult.Error).type)

        val goodUnlink = dupRepo.unlinkComplaint("CE-2026-6032", "Different pole across the street")
        assertTrue(goodUnlink is ApiResult.Success)

        // Reject cand-4
        val rejRes = dupRepo.rejectDuplicate("cand-4", "Separate road section")
        assertTrue(rejRes is ApiResult.Success)
        assertEquals(DuplicateCandidateStatus.REJECTED, (rejRes as ApiResult.Success).data.candidateStatus)

        // Choose new main on Action Needed group (cand-action-1)
        val chooseRes = dupRepo.chooseMainComplaint("cand-action-1", "CE-2026-6021")
        assertTrue(chooseRes is ApiResult.Success)
        val fixedGroup = (chooseRes as ApiResult.Success).data
        assertEquals("CE-2026-6021", fixedGroup.mainComplaintId)
        assertFalse(fixedGroup.needsNewMain)
    }

    @Test
    fun conflictSimulation_returnsConflictError() = runTest {
        tokenStorage.saveSession("tok-officer", officer)
        dupRepo.simulateConflictOnNextAction("cand-3")
        val res = dupRepo.confirmDuplicate("cand-3")
        assertTrue(res is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (res as ApiResult.Error).type)
    }

    @Test
    fun offlineMode_returnsCachedReadOnlyQueueAndLogoutClearsCache() = runTest {
        tokenStorage.saveSession("tok-officer", officer)
        // Warm cache while online
        val online = dupRepo.getOfficerDuplicates(DuplicateQueueFilters(status = "suggested"), 1, 10)
        assertTrue(online is ApiResult.Success)
        assertFalse((online as ApiResult.Success).data.fromCache)

        // Go offline -> cached read-only returned, writes blocked
        setOnline(false)
        val offline = dupRepo.getOfficerDuplicates(DuplicateQueueFilters(status = "suggested"), 1, 10)
        assertTrue(offline is ApiResult.Success)
        assertTrue((offline as ApiResult.Success).data.fromCache)
        assertNotNull((offline as ApiResult.Success).data.offlineMessage)

        val blockedConfirm = dupRepo.confirmDuplicate("cand-1")
        assertTrue(blockedConfirm is ApiResult.Error)
        assertEquals(ApiErrorType.NETWORK, (blockedConfirm as ApiResult.Error).type)

        // Logout clears cache -> offline read now fails cleanly
        dupRepo.clearCache()
        val afterClear = dupRepo.getOfficerDuplicates(DuplicateQueueFilters(status = "suggested"), 1, 10)
        assertTrue(afterClear is ApiResult.Error)
    }

    @Test
    fun adminConfig_validatesRangesAndRestrictsNonAdmins() = runTest {
        // Officer denied
        tokenStorage.saveSession("tok-officer", officer)
        val denied = dupRepo.getDuplicateConfig()
        assertTrue(denied is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (denied as ApiResult.Error).type)

        // Admin allowed + validation enforced
        tokenStorage.saveSession("tok-admin", admin)
        val loaded = (dupRepo.getDuplicateConfig() as ApiResult.Success).data
        assertEquals(50, loaded.radiusM)
        assertEquals(30, loaded.timeWindowDays)

        assertNotNull(DuplicateRules.validateConfig(loaded.copy(radiusM = 5)))
        assertNotNull(DuplicateRules.validateConfig(loaded.copy(radiusM = 250)))
        assertNotNull(DuplicateRules.validateConfig(loaded.copy(timeWindowDays = 0)))
        assertNotNull(DuplicateRules.validateConfig(loaded.copy(timeWindowDays = 120)))
        assertNotNull(DuplicateRules.validateConfig(loaded.copy(imageWeightPercent = 75)))
        assertNotNull(DuplicateRules.validateConfig(loaded.copy(thresholds = DuplicateThresholds(80, 70))))

        val updated = dupRepo.updateDuplicateConfig(loaded.copy(radiusM = 75, imageWeightPercent = 40))
        assertTrue(updated is ApiResult.Success)
        assertEquals(75, (updated as ApiResult.Success).data.radiusM)
        assertEquals(40, (updated as ApiResult.Success).data.imageWeightPercent)
    }
}
