package com.civiceye.app

import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.local.CivicEyeDatabase
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.AiDetectionCategory
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.FakeAiRepository
import com.civiceye.app.data.repository.FakeComplaintRepository
import com.civiceye.app.data.repository.FakeMapRepository
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.viewmodel.ComplaintDetailViewModel
import com.civiceye.app.viewmodel.NotificationsViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
 * Integration tests for Module 8 (Complaint Tracking, Room Cache, Offline Privacy,
 * Notification Centre, Multi-Account Isolation, Reopen Flow, Debug Simulator, and
 * ViewModel fixes).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module8TrackingIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var prefsStorage: NotificationPreferencesStorage
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var networkUtils: NetworkUtils
    private lateinit var moshi: Moshi
    private lateinit var trackingRepo: FakeTrackingRepository

    private val citizen = User(
        id = "u-citizen-1",
        fullName = "Ananya Sharma",
        email = "citizen@civiceye.in",
        mobile = "9876543210",
        district = "Erode",
        address = "Erode",
        role = UserRole.CITIZEN.apiValue,
    )
    private val officer = User(
        id = "u-officer-1",
        fullName = "Rohan Kulkarni",
        email = "officer@civiceye.in",
        mobile = "9876543211",
        district = "Erode",
        address = "Zonal Office",
        role = UserRole.OFFICER.apiValue,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModelStore = ViewModelStore()
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CivicEyeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tokenStorage = InMemoryTokenStorage().apply {
            token = "tok-citizen"
            user = citizen
        }
        prefsStorage = NotificationPreferencesStorage(context)
        notificationHelper = NotificationHelper(context)
        networkUtils = NetworkUtils(context)
        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        setOnline(true)

        trackingRepo = FakeTrackingRepository(
            notificationDao = db.notificationDao(),
            trackedDao = db.trackedComplaintDao(),
            tokenStorage = tokenStorage,
            prefsStorage = prefsStorage,
            notificationHelper = notificationHelper,
            networkUtils = networkUtils,
            moshi = moshi,
        )
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        testDispatcher.scheduler.advanceUntilIdle()
        db.close()
        Dispatchers.resetMain()
    }

    private fun <T : ViewModel> registerVm(vm: T): T {
        viewModelStore.put("test-${vm::class.java.simpleName}", vm)
        return vm
    }

    private fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(15)
        }
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue("Timed out waiting for async ViewModel/Room state", predicate())
    }

    private fun setOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val activeNetwork = cm.activeNetwork
        if (activeNetwork != null) {
            if (online) {
                val caps = ShadowNetworkCapabilities.newInstance()
                Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                shadowCm.setNetworkCapabilities(activeNetwork, caps)
            } else {
                shadowCm.setNetworkCapabilities(activeNetwork, ShadowNetworkCapabilities.newInstance())
            }
        }
    }

    @Test
    fun trackComplaint_all8StagesAndExtrasAndModule2MirrorsResolve() = runTest {
        val expectedStages = listOf(
            "CE-2026-3001" to ComplaintStatus.SUBMITTED,
            "CE-2026-3002" to ComplaintStatus.AI_DETECTION_COMPLETED,
            "CE-2026-3003" to ComplaintStatus.UNDER_REVIEW,
            "CE-2026-3004" to ComplaintStatus.ASSIGNED,
            "CE-2026-3005" to ComplaintStatus.WORK_ASSIGNED,
            "CE-2026-3006" to ComplaintStatus.IN_PROGRESS,
            "CE-2026-3007" to ComplaintStatus.REPAIRED,
            "CE-2026-3008" to ComplaintStatus.CLOSED,
            "CE-2026-3009" to ComplaintStatus.REOPENED,
            "CE-2026-3010" to ComplaintStatus.REJECTED,
            "CE-2026-3011" to ComplaintStatus.CLOSED,
            "CE-2026-1041" to ComplaintStatus.WITHDRAWN,
            "CE-2026-1046" to ComplaintStatus.SUBMITTED,
        )
        expectedStages.forEach { (code, expected) ->
            val res = trackingRepo.trackComplaint(code)
            assertTrue("Expected tracking success for $code", res is ApiResult.Success)
            val data = (res as ApiResult.Success).data.data
            assertEquals(expected, data.complaintStatus)
        }

        // Public complaint owned by someone else hides ownership.
        val pub = (trackingRepo.trackComplaint("CE-2026-2001") as ApiResult.Success).data.data
        assertFalse(pub.isOwner)
    }

    @Test
    fun notifications_crudDeduplicationAndMultiAccountIsolation() = runTest {
        val citizenList = (trackingRepo.refreshNotifications() as ApiResult.Success).data.data
        assertEquals(10, citizenList.total)
        assertEquals(4, citizenList.unreadCount)

        // Mark one read
        trackingRepo.markAsRead("n-1")
        assertEquals(3, (trackingRepo.getUnreadCount() as ApiResult.Success).data)

        // Duplicate incoming notification is ignored
        trackingRepo.saveIncomingNotification(
            AppNotification("n-1", citizen.id, "CE-2026-3007", "CE-2026-3007", "repair_completed", "Repair Completed", "msg", false, "2026-12-23 10:00"),
        )
        assertEquals(10, db.notificationDao().getForUser(citizen.id).size)

        // Mark all read & delete
        trackingRepo.markAllAsRead()
        assertEquals(0, (trackingRepo.getUnreadCount() as ApiResult.Success).data)
        trackingRepo.deleteNotification("n-1")
        assertEquals(9, db.notificationDao().getForUser(citizen.id).size)

        // Switch account -> officer sees strictly own 2 notifications
        tokenStorage.saveSession("tok-officer", officer)
        val officerList = (trackingRepo.refreshNotifications() as ApiResult.Success).data.data
        assertEquals(2, officerList.total)
        assertEquals(2, officerList.unreadCount)
        assertTrue(officerList.items.all { it.userId == officer.id })

        // Logout cleanup clears Room & FCM token
        trackingRepo.registerDeviceToken("fcm-test-token")
        trackingRepo.clearSessionDataAndUnregisterDevice()
        assertTrue(db.notificationDao().getForUser(officer.id).isEmpty())
        assertTrue(db.notificationDao().getForUser(citizen.id).isEmpty())
        assertNull(prefsStorage.getFcmToken())
    }

    @Test
    fun offlineFallback_servesRoomCacheAndMasksOwnerOnDifferentViewer() = runTest {
        // Cache CE-2026-3007 online as citizen (isOwner = true)
        val online = (trackingRepo.trackComplaint("CE-2026-3007") as ApiResult.Success).data
        assertFalse(online.fromCache)
        assertTrue(online.data.isOwner)

        // Go offline as same citizen -> served from cache with isOwner = true
        setOnline(false)
        val offlineSame = (trackingRepo.trackComplaint("CE-2026-3007") as ApiResult.Success).data
        assertTrue(offlineSame.fromCache)
        assertTrue(offlineSame.data.isOwner)
        assertNotNull(offlineSame.offlineMessage)

        // Go offline as officer (without cache clear) -> isOwner MUST be masked to false
        tokenStorage.saveSession("tok-officer", officer)
        val offlineOther = (trackingRepo.trackComplaint("CE-2026-3007") as ApiResult.Success).data
        assertTrue(offlineOther.fromCache)
        assertFalse("Must mask isOwner when cached by a different viewer", offlineOther.data.isOwner)

        // Uncached code offline -> NETWORK error
        val missing = trackingRepo.trackComplaint("CE-2026-3001")
        assertTrue(missing is ApiResult.Error)
        assertEquals(ApiErrorType.NETWORK, (missing as ApiResult.Error).type)
    }

    @Test
    fun reopenFlow_allowsEligibleBlocksPendingAndExpired() = runTest {
        // CE-2026-3007 (repaired 2 days ago) -> eligible
        val ok = trackingRepo.submitReopenRequest("CE-2026-3007", "Pothole reopened after heavy rain.", emptyList())
        assertTrue(ok is ApiResult.Success)

        // Second reopen on same complaint -> blocked (pending already exists)
        val dup = trackingRepo.submitReopenRequest("CE-2026-3007", "Another reopen attempt here.", emptyList())
        assertTrue(dup is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (dup as ApiResult.Error).type)

        // CE-2026-3008 has a seeded pending reopen request -> blocked
        val seededPending = trackingRepo.submitReopenRequest("CE-2026-3008", "Still seeing garbage pile.", emptyList())
        assertTrue(seededPending is ApiResult.Error)

        // CE-2026-3011 repaired 22 days ago -> blocked (> 15 day window)
        val expired = trackingRepo.submitReopenRequest("CE-2026-3011", "Too late to reopen this one.", emptyList())
        assertTrue(expired is ApiResult.Error)
    }

    @Test
    fun simulateStatusChange_advancesStageAndCreatesNotification() = runTest {
        val beforeUnread = (trackingRepo.refreshNotifications() as ApiResult.Success).data.data.unreadCount
        val sim = trackingRepo.simulateStatusChange("CE-2026-3001")
        assertTrue(sim is ApiResult.Success)
        val updated = (sim as ApiResult.Success).data
        assertEquals(ComplaintStatus.AI_DETECTION_COMPLETED, updated.complaintStatus)

        val afterList = trackingRepo.observeNotifications(citizen.id).first()
        assertTrue(afterList.any { it.complaintCode == "CE-2026-3001" && !it.isRead })
        val afterUnread = (trackingRepo.getUnreadCount() as ApiResult.Success).data
        assertEquals(beforeUnread + 1, afterUnread)
    }

    @Test
    fun notificationsViewModel_setUnreadOnly_filtersLocallyWithoutLosingAllItems() = runTest(testDispatcher) {
        val vm = registerVm(NotificationsViewModel(trackingRepo, tokenStorage))
        vm.bindToCurrentUser()
        awaitCondition { vm.uiState.value.items.size == 10 && !vm.uiState.value.isLoading }

        assertEquals(10, vm.uiState.value.items.size)
        assertEquals(4, vm.uiState.value.unreadCount)

        vm.setUnreadOnly(true)
        assertTrue(vm.uiState.value.unreadOnly)
        assertEquals(4, vm.uiState.value.items.size)
        assertTrue(vm.uiState.value.items.all { !it.isRead })

        vm.setUnreadOnly(false)
        assertFalse(vm.uiState.value.unreadOnly)
        assertEquals(10, vm.uiState.value.items.size)
    }

    @Test
    fun complaintDetailViewModel_clearsStaleStateAndPreservesPhotosOnSimulate() = runTest(testDispatcher) {
        val complaintRepo = FakeComplaintRepository(context, tokenStorage)
        val mapRepo = FakeMapRepository(context, tokenStorage)
        val aiRepo = FakeAiRepository(networkUtils)
        val vm = registerVm(ComplaintDetailViewModel(complaintRepo, mapRepo, trackingRepo, aiRepo))

        // Load CE-2026-1046 (has real photo, description, coordinates, and completed AI pothole result)
        vm.loadComplaint("CE-2026-1046")
        awaitCondition {
            vm.uiState.value.complaint?.id == "CE-2026-1046" &&
                !vm.uiState.value.isLoading &&
                vm.uiState.value.aiResult?.complaintId == "CE-2026-1046"
        }
        assertEquals(AiDetectionCategory.POTHOLE, vm.uiState.value.aiResult?.detectionCategory)
        assertTrue(vm.uiState.value.aiResult?.demoMode == true)
        val original = vm.uiState.value.complaint!!
        assertEquals("CE-2026-1046", original.id)
        assertTrue(original.images.isNotEmpty())
        val originalDesc = original.description
        val originalLat = original.location.latitude

        // Debug simulate advances status while keeping real photo, description, and coordinates!
        vm.simulateNextStatus("CE-2026-1046")
        awaitCondition {
            vm.uiState.value.complaint?.complaintStatus == ComplaintStatus.AI_DETECTION_COMPLETED
        }
        val simulated = vm.uiState.value.complaint!!
        assertEquals(ComplaintStatus.AI_DETECTION_COMPLETED, simulated.complaintStatus)
        assertEquals(original.images, simulated.images)
        assertEquals(originalDesc, simulated.description)
        assertEquals(originalLat, simulated.location.latitude, 0.0001)

        // Silent refresh must NOT revert simulated status back to SUBMITTED
        vm.loadComplaint("CE-2026-1046", silentRefresh = true)
        awaitCondition { !vm.uiState.value.isRefreshing }
        assertEquals(ComplaintStatus.AI_DETECTION_COMPLETED, vm.uiState.value.complaint!!.complaintStatus)

        // Switching to another complaint ID clears stale fields and loads new complaint + AI result
        vm.loadComplaint("CE-2026-1045")
        awaitCondition {
            vm.uiState.value.complaint?.id == "CE-2026-1045" &&
                !vm.uiState.value.isLoading &&
                vm.uiState.value.aiResult?.complaintId == "CE-2026-1045"
        }
        assertEquals("CE-2026-1045", vm.uiState.value.complaint!!.id)
        assertEquals(ComplaintStatus.IN_PROGRESS, vm.uiState.value.complaint!!.complaintStatus)
        assertEquals(AiDetectionCategory.ROAD_DAMAGE, vm.uiState.value.aiResult?.detectionCategory)
    }

    @Test
    fun notificationHelper_createChannels_registersPrivateChannels() {
        notificationHelper.createChannels()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val updates = manager.getNotificationChannel(NotificationHelper.CHANNEL_COMPLAINT_UPDATES)
        val repair = manager.getNotificationChannel(NotificationHelper.CHANNEL_REPAIR_COMPLETED)
        assertNotNull(updates)
        assertNotNull(repair)
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, updates.lockscreenVisibility)
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, repair.lockscreenVisibility)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, repair.importance)
    }
}
