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
import com.civiceye.app.data.models.DashboardPeriod
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.models.Worker
import com.civiceye.app.data.repository.DashboardComplaintFilters
import com.civiceye.app.data.repository.FakeDashboardRepository
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.DashboardRules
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
 * Unit & Robolectric integration tests for Module 6 (Government Officer Dashboard):
 * - Assignment rules (only from `assigned`, future deadline required, officer cannot close repair)
 * - Default deadline offsets by priority (critical 24h, high 72h, medium 168h)
 * - Overdue calculation (active tasks past deadline only)
 * - Non-blocking workload / unavailability warning rule (>= 5 tasks or unavailable)
 * - Bulk assign limit (1..20)
 * - Reassign requires different worker and reason >= 5 chars
 * - Deadline extension requires reason >= 5 chars
 * - Department visibility & phone redaction, assign/reassign/deadline/bulk mutations,
 *   notifications via Module 8 inbox, Room offline read-only cache, cache clearing on logout,
 *   409 conflict & worker issue simulations.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module6DashboardTests {

    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var trackingRepo: FakeTrackingRepository
    private lateinit var dashboardRepo: FakeDashboardRepository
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
    private val worker1 = User(
        id = "u-worker-1",
        fullName = "Karthik Raja",
        email = "worker@civiceye.in",
        mobile = "9876543212",
        district = "Erode",
        address = "Roads Depot",
        role = UserRole.WORKER.apiValue,
    )
    private val worker3 = User(
        id = "u-worker-3",
        fullName = "Prakash V",
        email = "prakash@civiceye.in",
        mobile = "9876503344",
        district = "Erode",
        address = "Roads Depot",
        role = UserRole.WORKER.apiValue,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CivicEyeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tokenStorage = InMemoryTokenStorage().apply {
            token = "tok-officer-1"
            user = officer
        }
        networkUtils = NetworkUtils(context)
        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        setOnline(true)
        trackingRepo = FakeTrackingRepository(
            notificationDao = db.notificationDao(),
            trackedDao = db.trackedComplaintDao(),
            tokenStorage = tokenStorage,
            prefsStorage = NotificationPreferencesStorage(context),
            notificationHelper = NotificationHelper(context),
            networkUtils = networkUtils,
            moshi = moshi,
        )
        dashboardRepo = FakeDashboardRepository(
            context = context,
            cacheDao = db.dashboardCacheDao(),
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
        val caps = ShadowNetworkCapabilities.newInstance()
        if (online) {
            Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
    }

    // ---- Pure rule tests ----

    @Test
    fun assignmentAllowedOnlyFromAssignedAndFutureDeadlineAndCannotClose() {
        val future = System.currentTimeMillis() + 3_600_000L
        val past = System.currentTimeMillis() - 3_600_000L

        assertTrue(DashboardRules.canAssignFirstWorker(ComplaintStatus.ASSIGNED))
        assertFalse(DashboardRules.canAssignFirstWorker(ComplaintStatus.UNDER_REVIEW))
        assertFalse(DashboardRules.canAssignFirstWorker(ComplaintStatus.WORK_ASSIGNED))
        assertFalse(DashboardRules.canAssignFirstWorker(ComplaintStatus.REPAIRED))
        assertFalse(DashboardRules.canOfficerCloseRepair())

        assertNull(DashboardRules.validateAssign(ComplaintStatus.ASSIGNED, "u-worker-1", future))
        assertNotNull(DashboardRules.validateAssign(ComplaintStatus.UNDER_REVIEW, "u-worker-1", future))
        assertNotNull(DashboardRules.validateAssign(ComplaintStatus.ASSIGNED, "u-worker-1", past))
        assertNotNull(DashboardRules.validateAssign(ComplaintStatus.ASSIGNED, null, future))
    }

    @Test
    fun defaultDeadlineOffsetsMatchPriority() {
        val base = 1_760_000_000_000L
        assertEquals(base + 24L * 3_600_000L, DashboardRules.defaultDeadlineMillis(ManualPriority.CRITICAL, base))
        assertEquals(base + 72L * 3_600_000L, DashboardRules.defaultDeadlineMillis(ManualPriority.HIGH, base))
        assertEquals(base + 168L * 3_600_000L, DashboardRules.defaultDeadlineMillis(ManualPriority.MEDIUM, base))
    }

    @Test
    fun overdueCalculationAppliesOnlyToActiveStatusesPastDeadline() {
        val now = System.currentTimeMillis()
        val pastIso = DashboardRules.formatIso(now - 7_200_000L)
        val futureIso = DashboardRules.formatIso(now + 7_200_000L)

        assertTrue(DashboardRules.isOverdue(pastIso, ComplaintStatus.WORK_ASSIGNED, now))
        assertTrue(DashboardRules.isOverdue(pastIso, ComplaintStatus.IN_PROGRESS, now))
        assertFalse(DashboardRules.isOverdue(futureIso, ComplaintStatus.IN_PROGRESS, now))
        assertFalse(DashboardRules.isOverdue(pastIso, ComplaintStatus.ASSIGNED, now))
        assertFalse(DashboardRules.isOverdue(pastIso, ComplaintStatus.REPAIRED, now))
        assertFalse(DashboardRules.isOverdue(pastIso, ComplaintStatus.CLOSED, now))
        assertFalse(DashboardRules.isOverdue(null, ComplaintStatus.WORK_ASSIGNED, now))
    }

    @Test
    fun workloadWarningFlagsBusyOrUnavailableWorkersOnly() {
        val light = Worker("w1", "A", "9000", "d1", "Roads", true, activeTaskCount = 4, completedCount = 5, overdueCount = 0, avgCompletionHours = 12.0, null, null, null)
        val busy = light.copy(id = "w2", activeTaskCount = 5)
        val offline = light.copy(id = "w3", isAvailable = false, activeTaskCount = 1)

        assertNull(DashboardRules.workloadWarning(light))
        assertNotNull(DashboardRules.workloadWarning(busy))
        assertNotNull(DashboardRules.workloadWarning(offline))
    }

    @Test
    fun bulkAssignLimitAndReassignAndDeadlineValidation() {
        val future = System.currentTimeMillis() + 86_400_000L
        assertNotNull(DashboardRules.validateBulkAssign(emptyList(), "u-worker-1", future))
        assertNull(DashboardRules.validateBulkAssign((1..20).map { "c-$it" }, "u-worker-1", future))
        assertNotNull(DashboardRules.validateBulkAssign((1..21).map { "c-$it" }, "u-worker-1", future))

        assertNotNull(DashboardRules.validateReassign("w1", "w1", "Valid reason"))
        assertNotNull(DashboardRules.validateReassign("w1", "w2", "no"))
        assertNull(DashboardRules.validateReassign("w1", "w2", "Worker on medical leave"))

        val currentDeadline = System.currentTimeMillis() + 48L * 3_600_000L
        val extendedDeadline = currentDeadline + 24L * 3_600_000L
        val shortenedDeadline = currentDeadline - 12L * 3_600_000L
        assertNotNull(DashboardRules.validateDeadlineChange(currentDeadline, extendedDeadline, "ok"))
        assertNull(DashboardRules.validateDeadlineChange(currentDeadline, extendedDeadline, "Waiting for asphalt delivery"))
        assertNull(DashboardRules.validateDeadlineChange(currentDeadline, shortenedDeadline, ""))
    }

    // ---- Repository integration tests ----

    @Test
    fun departmentVisibilityAndCrossDepartmentProtection() = runTest {
        val officerSnap = dashboardRepo.getDashboardSnapshot(DashboardPeriod.DAYS_30)
        assertTrue(officerSnap is ApiResult.Success)
        assertEquals(22, (officerSnap as ApiResult.Success).data.data.summary.total)

        val officerWorkers = dashboardRepo.getWorkers() as ApiResult.Success
        assertEquals(4, officerWorkers.data.data.size)
        assertTrue(officerWorkers.data.data.all { !it.phone.isNullOrBlank() })

        // Officer cannot inspect another department's complaint or worker
        val crossComplaint = dashboardRepo.getComplaintDetail("CE-2026-6023")
        assertTrue(crossComplaint is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (crossComplaint as ApiResult.Error).type)

        val crossWorker = dashboardRepo.getWorkerDetail("u-worker-5")
        assertTrue(crossWorker is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (crossWorker as ApiResult.Error).type)

        // Admin sees all 30 complaints and all 6 workers
        tokenStorage.user = admin
        val adminSnap = dashboardRepo.getDashboardSnapshot(DashboardPeriod.DAYS_30) as ApiResult.Success
        assertEquals(30, adminSnap.data.data.summary.total)
        val adminWorkers = dashboardRepo.getWorkers() as ApiResult.Success
        assertEquals(6, adminWorkers.data.data.size)
    }

    @Test
    fun assignWorkerMovesStatusAndNotifiesWorkerAndCitizen() = runTest {
        val futureIso = DashboardRules.formatIso(DashboardRules.defaultDeadlineMillis(ManualPriority.HIGH))

        // Cannot assign from under_review
        val blocked = dashboardRepo.assignWorker("CE-2026-6020", "u-worker-1", ManualPriority.HIGH, futureIso, "Test")
        assertTrue(blocked is ApiResult.Error)

        // Assign CE-2026-6001 (assigned -> work_assigned)
        val result = dashboardRepo.assignWorker("CE-2026-6001", "u-worker-1", ManualPriority.CRITICAL, futureIso, "Bring cones")
        assertTrue(result is ApiResult.Success)
        val detail = (result as ApiResult.Success).data
        assertEquals(ComplaintStatus.WORK_ASSIGNED, detail.complaint.complaintStatus)
        assertEquals(ManualPriority.CRITICAL, detail.complaint.manualPriority)
        assertEquals("u-worker-1", detail.complaint.workerId)

        // Verify worker got task_assigned
        tokenStorage.user = worker1
        val workerNotifs = (trackingRepo.refreshNotifications(false, 1, 50) as ApiResult.Success).data.data.items
        assertTrue(workerNotifs.any { it.complaintId == "CE-2026-6001" && it.notificationType == NotificationType.TASK_ASSIGNED })

        // Verify citizen got status_changed with "Work assigned to field worker"
        tokenStorage.user = citizen
        val citizenNotifs = (trackingRepo.refreshNotifications(false, 1, 50) as ApiResult.Success).data.data.items
        assertTrue(citizenNotifs.any { it.complaintId == "CE-2026-6001" && it.title == "Work assigned to field worker" })
    }

    @Test
    fun reassignWorkerMovesTaskAndNotifiesBothWorkers() = runTest {
        val detailRes = dashboardRepo.getComplaintDetail("CE-2026-6007") as ApiResult.Success
        val asgId = detailRes.data.data.assignment!!.id

        val res = dashboardRepo.reassignWorker(asgId, "u-worker-3", "Rebalancing urgent workload")
        assertTrue(res is ApiResult.Success)
        assertEquals("u-worker-3", (res as ApiResult.Success).data.complaint.workerId)

        // Old worker no longer has CE-2026-6007
        val oldWorkerDetail = (dashboardRepo.getWorkerDetail("u-worker-1") as ApiResult.Success).data.data
        assertFalse(oldWorkerDetail.currentTasks.any { it.id == "CE-2026-6007" })

        // New worker now has CE-2026-6007
        val newWorkerDetail = (dashboardRepo.getWorkerDetail("u-worker-3") as ApiResult.Success).data.data
        assertTrue(newWorkerDetail.currentTasks.any { it.id == "CE-2026-6007" })

        // Verify both notifications
        tokenStorage.user = worker1
        val oldNotifs = (trackingRepo.refreshNotifications(false, 1, 50) as ApiResult.Success).data.data.items
        assertTrue(oldNotifs.any { it.complaintId == "CE-2026-6007" && it.notificationType == NotificationType.TASK_REASSIGNED })

        tokenStorage.user = worker3
        val newNotifs = (trackingRepo.refreshNotifications(false, 1, 50) as ApiResult.Success).data.data.items
        assertTrue(newNotifs.any { it.complaintId == "CE-2026-6007" && it.notificationType == NotificationType.TASK_ASSIGNED })
    }

    @Test
    fun updateDeadlineEnforcesExtensionReasonAndNotifiesWorker() = runTest {
        val detailRes = dashboardRepo.getComplaintDetail("CE-2026-6010") as ApiResult.Success
        val asg = detailRes.data.data.assignment!!
        val currentMillis = DashboardRules.parseIsoMillis(asg.deadline)!!
        val extendedIso = DashboardRules.formatIso(currentMillis + 48L * 3_600_000L)

        val failShortReason = dashboardRepo.updateDeadline(asg.id, extendedIso, "no")
        assertTrue(failShortReason is ApiResult.Error)
        assertEquals(ApiErrorType.VALIDATION, (failShortReason as ApiResult.Error).type)

        val ok = dashboardRepo.updateDeadline(asg.id, extendedIso, "Heavy rain halted asphalt curing")
        assertTrue(ok is ApiResult.Success)

        tokenStorage.user = worker1
        val workerNotifs = (trackingRepo.refreshNotifications(false, 1, 50) as ApiResult.Success).data.data.items
        assertTrue(workerNotifs.any { it.complaintId == "CE-2026-6010" && it.notificationType == NotificationType.DEADLINE_CHANGED })
    }

    @Test
    fun bulkAssignWorksForMultipleAssignedAndRejectsOverLimit() = runTest {
        val futureIso = DashboardRules.formatIso(DashboardRules.defaultDeadlineMillis(ManualPriority.MEDIUM))

        val tooMany = dashboardRepo.bulkAssign((1..21).map { "c-$it" }, "u-worker-3", ManualPriority.MEDIUM, futureIso, null)
        assertTrue(tooMany is ApiResult.Error)

        val ok = dashboardRepo.bulkAssign(listOf("CE-2026-6002", "CE-2026-6003"), "u-worker-3", ManualPriority.HIGH, futureIso, "Batch patch")
        assertTrue(ok is ApiResult.Success)
        assertEquals(2, (ok as ApiResult.Success).data.assignedCount)

        val waitingAfter = (dashboardRepo.getComplaints(DashboardComplaintFilters(status = "assigned")) as ApiResult.Success).data.data.items
        assertFalse(waitingAfter.any { it.id == "CE-2026-6002" || it.id == "CE-2026-6003" })
    }

    @Test
    fun offlineReadOnlyCacheAndClearOnLogoutAndSimulations() = runTest {
        // Populate cache while online
        assertTrue(dashboardRepo.getDashboardSnapshot(DashboardPeriod.DAYS_30) is ApiResult.Success)
        assertTrue(dashboardRepo.getWorkers() is ApiResult.Success)

        // Switch offline -> reads succeed from cache, writes fail with NETWORK error
        setOnline(false)
        val cachedSnap = dashboardRepo.getDashboardSnapshot(DashboardPeriod.DAYS_30) as ApiResult.Success
        assertTrue(cachedSnap.data.fromCache)
        val cachedWorkers = dashboardRepo.getWorkers() as ApiResult.Success
        assertTrue(cachedWorkers.data.fromCache)
        assertEquals(4, cachedWorkers.data.data.size)

        val futureIso = DashboardRules.formatIso(DashboardRules.defaultDeadlineMillis(ManualPriority.HIGH))
        val offlineAssign = dashboardRepo.assignWorker("CE-2026-6004", "u-worker-1", ManualPriority.HIGH, futureIso, null)
        assertTrue(offlineAssign is ApiResult.Error)
        assertEquals(ApiErrorType.NETWORK, (offlineAssign as ApiResult.Error).type)

        // Logout clears Room tables
        dashboardRepo.clearDashboardCache()
        assertTrue(dashboardRepo.getDashboardSnapshot(DashboardPeriod.DAYS_30) is ApiResult.Error)

        // Back online: test 409 conflict and worker issue alert
        setOnline(true)
        dashboardRepo.simulateConflictOnNextAction("CE-2026-6004")
        val conflict = dashboardRepo.assignWorker("CE-2026-6004", "u-worker-1", ManualPriority.HIGH, futureIso, null)
        assertTrue(conflict is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (conflict as ApiResult.Error).type)

        dashboardRepo.simulateWorkerIssue("CE-2026-6009", "Drain pump hose burst on site")
        val officerNotifs = (trackingRepo.refreshNotifications(false, 1, 50) as ApiResult.Success).data.data.items
        assertTrue(officerNotifs.any { it.complaintId == "CE-2026-6009" && it.notificationType == NotificationType.WORKER_ISSUE })
    }
}
