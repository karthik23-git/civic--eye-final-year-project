package com.civiceye.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.local.CivicEyeDatabase
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.RejectionReason
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.FakeOfficerRepository
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.data.repository.OfficerFilterState
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.OfficerRules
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
 * Unit & Robolectric integration tests for Module 5 (Smart Complaint Management):
 * - Allowed Module 5 transitions only (no work_assigned / in_progress / repaired / closed)
 * - Mandatory rejection reason & remarks rules
 * - Default department lookup from category
 * - AI category mismatch & low-confidence manual-review flag logic
 * - Department visibility rules (Officer own dept only, Admin all, Citizen/Worker blocked)
 * - Offline read-only Room cache, notifications, 409 conflict & withdrawn simulations,
 *   and Admin-only category management.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module5OfficerTests {

    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var trackingRepo: FakeTrackingRepository
    private lateinit var officerRepo: FakeOfficerRepository
    private lateinit var networkUtils: NetworkUtils
    private lateinit var moshi: Moshi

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
    private val admin = User(
        id = "u-admin-1",
        fullName = "Meera Iyer",
        email = "admin@civiceye.in",
        mobile = "9876543213",
        district = "Erode",
        address = "Municipal HQ",
        role = UserRole.ADMIN.apiValue,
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
        officerRepo = FakeOfficerRepository(
            context = context,
            officerDao = db.officerComplaintDao(),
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

    private fun signInAs(target: User) {
        tokenStorage.token = "tok-${target.id}"
        tokenStorage.user = target
    }

    // ---- Pure Business Rule Unit Tests ----

    @Test
    fun statusTransitions_module5AllowedOnly() {
        // Allowed to UNDER_REVIEW
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.SUBMITTED, ComplaintStatus.UNDER_REVIEW))
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.AI_DETECTION_COMPLETED, ComplaintStatus.UNDER_REVIEW))
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.REOPENED, ComplaintStatus.UNDER_REVIEW))

        // Allowed to ASSIGNED only from UNDER_REVIEW
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.SUBMITTED, ComplaintStatus.ASSIGNED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.AI_DETECTION_COMPLETED, ComplaintStatus.ASSIGNED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.REJECTED, ComplaintStatus.ASSIGNED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.WITHDRAWN, ComplaintStatus.ASSIGNED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.CLOSED, ComplaintStatus.ASSIGNED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.REPAIRED, ComplaintStatus.ASSIGNED))

        // Allowed to REJECTED from active review states only
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.SUBMITTED, ComplaintStatus.REJECTED))
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.AI_DETECTION_COMPLETED, ComplaintStatus.REJECTED))
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.UNDER_REVIEW, ComplaintStatus.REJECTED))
        assertTrue(OfficerRules.isAllowedTransition(ComplaintStatus.REOPENED, ComplaintStatus.REJECTED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.WITHDRAWN, ComplaintStatus.REJECTED))
        assertFalse(OfficerRules.isAllowedTransition(ComplaintStatus.CLOSED, ComplaintStatus.REJECTED))

        // Module 5 must NEVER allow work_assigned, in_progress, repaired, or closed
        val forbiddenTargets = listOf(
            ComplaintStatus.WORK_ASSIGNED,
            ComplaintStatus.IN_PROGRESS,
            ComplaintStatus.REPAIRED,
            ComplaintStatus.CLOSED,
            ComplaintStatus.WITHDRAWN,
        )
        ComplaintStatus.entries.forEach { from ->
            forbiddenTargets.forEach { to ->
                assertFalse("Module 5 must block $from -> $to", OfficerRules.isAllowedTransition(from, to))
            }
            assertFalse("WITHDRAWN must block all transitions", OfficerRules.isAllowedTransition(ComplaintStatus.WITHDRAWN, from))
        }

        // Reroute allowed only in UNDER_REVIEW or ASSIGNED
        assertTrue(OfficerRules.canReroute(ComplaintStatus.UNDER_REVIEW))
        assertTrue(OfficerRules.canReroute(ComplaintStatus.ASSIGNED))
        assertFalse(OfficerRules.canReroute(ComplaintStatus.SUBMITTED))
        assertFalse(OfficerRules.canReroute(ComplaintStatus.REJECTED))
        assertFalse(OfficerRules.canReroute(ComplaintStatus.WITHDRAWN))
        assertFalse(OfficerRules.canReroute(ComplaintStatus.CLOSED))
    }

    @Test
    fun rejectionValidation_requiresReasonAndRemarksForOther() {
        assertNotNull(OfficerRules.validateRejection(null, "Some remarks"))
        assertNotNull(OfficerRules.validateRejection(RejectionReason.OTHER, ""))
        assertNotNull(OfficerRules.validateRejection(RejectionReason.OTHER, "  no "))
        assertNull(OfficerRules.validateRejection(RejectionReason.OTHER, "Outside municipal limit"))

        // Non-OTHER reasons are valid with empty remarks
        assertNull(OfficerRules.validateRejection(RejectionReason.SPAM_OR_FAKE, ""))
        assertNull(OfficerRules.validateRejection(RejectionReason.UNCLEAR_PHOTO, ""))
    }

    @Test
    fun rerouteValidation_requiresDifferentDepartmentAndReason() {
        assertNotNull(OfficerRules.validateReroute("dept-roads", null, "Belongs to electrical"))
        assertNotNull(OfficerRules.validateReroute("dept-roads", "dept-roads", "Belongs to electrical"))
        assertNotNull(OfficerRules.validateReroute("dept-roads", "dept-elec", "no"))
        assertNull(OfficerRules.validateReroute("dept-roads", "dept-elec", "Streetlight pole issue"))
    }

    @Test
    fun defaultDepartmentFromCategory_andDeleteCategoryRule() {
        val cats = listOf(
            AdminCategory("cat-pothole", "Pothole", "dept-roads", "Roads & Bridges", true, 5),
            AdminCategory("cat-light", "Broken Streetlight", "dept-elec", "Electrical", true, 3),
            AdminCategory("cat-signage", "Damaged Signage", "dept-roads", "Roads & Bridges", true, 0),
        )
        assertEquals("dept-roads", OfficerRules.defaultDepartmentIdForCategory("cat-pothole", cats))
        assertEquals("dept-elec", OfficerRules.defaultDepartmentIdForCategory("cat-light", cats))
        assertNull(OfficerRules.defaultDepartmentIdForCategory("cat-missing", cats))

        assertFalse(OfficerRules.canDeleteCategory(cats[0]))
        assertTrue(OfficerRules.canDeleteCategory(cats[2]))
    }

    @Test
    fun mismatchAndLowConfidenceFlags_workAsExpected() {
        // High confidence match -> no manual review flag
        assertFalse(OfficerRules.isCategoryMismatch("Pothole", "pothole"))
        assertFalse(OfficerRules.needsManualReview("Pothole", "pothole", 0.92f))
        assertFalse(OfficerRules.needsManualReview("Road Damage", "road_damage", 0.65f))

        // Mismatch -> both flags raised
        assertTrue(OfficerRules.isCategoryMismatch("Pothole", "road_damage"))
        assertTrue(OfficerRules.needsManualReview("Pothole", "road_damage", 0.88f))

        // Low confidence -> manual review raised even if labels match
        assertFalse(OfficerRules.isCategoryMismatch("Pothole", "pothole"))
        assertTrue(OfficerRules.needsManualReview("Pothole", "pothole", 0.64f))

        // Unknown / null AI -> not a mismatch, but MUST raise manual review
        assertFalse(OfficerRules.isCategoryMismatch("Pothole", "unknown"))
        assertTrue(OfficerRules.needsManualReview("Pothole", "unknown", 0.40f))
        assertFalse(OfficerRules.isCategoryMismatch("Pothole", null))
        assertTrue(OfficerRules.needsManualReview("Pothole", null, null))
    }

    @Test
    fun canViewComplaint_enforcesDepartmentIsolation() {
        assertTrue(OfficerRules.canViewComplaint(UserRole.OFFICER, "dept-roads", "dept-roads"))
        assertFalse(OfficerRules.canViewComplaint(UserRole.OFFICER, "dept-roads", "dept-elec"))
        assertFalse(OfficerRules.canViewComplaint(UserRole.OFFICER, null, "dept-roads"))

        assertTrue(OfficerRules.canViewComplaint(UserRole.ADMIN, null, "dept-roads"))
        assertTrue(OfficerRules.canViewComplaint(UserRole.ADMIN, null, "dept-elec"))
        assertTrue(OfficerRules.canViewComplaint(UserRole.ADMIN, null, "dept-san"))

        assertFalse(OfficerRules.canViewComplaint(UserRole.CITIZEN, "dept-roads", "dept-roads"))
        assertFalse(OfficerRules.canViewComplaint(UserRole.WORKER, "dept-roads", "dept-roads"))
    }

    // ---- FakeOfficerRepository + Room + Notifications Integration Tests ----

    @Test
    fun departmentVisibility_officerSees10AdminSees15CitizenBlocked() = runTest {
        // Officer u-officer-1 (dept-roads) sees strictly 10 complaints
        signInAs(officer)
        val officerList = (officerRepo.getComplaints(OfficerFilterState(), page = 1, pageSize = 50) as ApiResult.Success).data.data
        assertEquals(10, officerList.total)
        assertTrue(officerList.items.all { it.departmentId == FakeOfficerRepository.DEPT_ROADS })
        assertTrue(officerList.items.none { it.id == "CE-2026-5011" || it.id == "CE-2026-5014" })

        val crossDept = officerRepo.getComplaintDetail("CE-2026-5011")
        assertTrue(crossDept is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (crossDept as ApiResult.Error).type)

        // Admin sees all 15 complaints across all 3 departments
        signInAs(admin)
        val adminList = (officerRepo.getComplaints(OfficerFilterState(), page = 1, pageSize = 50) as ApiResult.Success).data.data
        assertEquals(15, adminList.total)
        assertTrue(officerRepo.getComplaintDetail("CE-2026-5011") is ApiResult.Success)
        assertTrue(officerRepo.getComplaintDetail("CE-2026-5014") is ApiResult.Success)

        // Citizen is blocked
        signInAs(citizen)
        val citizenAttempt = officerRepo.getComplaints(OfficerFilterState(), page = 1, pageSize = 50)
        assertTrue(citizenAttempt is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (citizenAttempt as ApiResult.Error).type)
    }

    @Test
    fun startReview_andApprove_preserveCitizenCategoryAndNotifyCitizen() = runTest {
        signInAs(officer)
        val started = officerRepo.startReview("CE-2026-5001")
        assertTrue(started is ApiResult.Success)
        assertEquals(ComplaintStatus.UNDER_REVIEW, (started as ApiResult.Success).data.complaint.complaintStatus)

        val approved = officerRepo.approveComplaint(
            id = "CE-2026-5001",
            finalCategoryId = "cat-road",
            departmentId = FakeOfficerRepository.DEPT_ROADS,
            remarks = "Confirmed full-lane road damage.",
        )
        assertTrue(approved is ApiResult.Success)
        val detail = (approved as ApiResult.Success).data
        // Citizen's original category MUST never be overwritten
        assertEquals("Pothole", detail.complaint.citizenCategory)
        assertEquals("Road Damage", detail.complaint.finalCategory)
        assertEquals(ComplaintStatus.ASSIGNED, detail.complaint.complaintStatus)
        assertTrue(detail.history.any { it.action == "Started Review" })
        assertTrue(detail.history.any { it.action == "Approved & Routed" })

        // Citizen received status_changed notifications for both transitions
        signInAs(citizen)
        val notifs = (trackingRepo.refreshNotifications(unreadOnly = false, page = 1, pageSize = 50) as ApiResult.Success).data.data.items
        assertTrue(notifs.any { it.complaintId == "CE-2026-5001" && it.type == NotificationType.STATUS_CHANGED.apiValue && it.title == "Under Officer Review" })
        assertTrue(notifs.any { it.complaintId == "CE-2026-5001" && it.type == NotificationType.STATUS_CHANGED.apiValue && it.title.startsWith("Assigned to") })
    }

    @Test
    fun rejectComplaint_enforcesReasonNotifiesCitizenAndBlocksApprove() = runTest {
        signInAs(officer)
        // OTHER with short remarks rejected by validation
        val invalid = officerRepo.rejectComplaint("CE-2026-5002", RejectionReason.OTHER, "no")
        assertTrue(invalid is ApiResult.Error)
        assertEquals(ApiErrorType.VALIDATION, (invalid as ApiResult.Error).type)

        val rejected = officerRepo.rejectComplaint(
            id = "CE-2026-5002",
            reason = RejectionReason.NOT_INFRASTRUCTURE_ISSUE,
            remarks = "Private compound road.",
        )
        assertTrue(rejected is ApiResult.Success)
        val detail = (rejected as ApiResult.Success).data
        assertEquals(ComplaintStatus.REJECTED, detail.complaint.complaintStatus)
        assertTrue(detail.complaint.rejectionReason!!.contains("Private compound road."))

        // Cannot approve a rejected complaint
        val approveAfterReject = officerRepo.approveComplaint("CE-2026-5002", "cat-pothole", FakeOfficerRepository.DEPT_ROADS, null)
        assertTrue(approveAfterReject is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (approveAfterReject as ApiResult.Error).type)

        // Citizen receives COMPLAINT_REJECTED notification with reason
        signInAs(citizen)
        val notifs = (trackingRepo.refreshNotifications(unreadOnly = false, page = 1, pageSize = 50) as ApiResult.Success).data.data.items
        assertTrue(
            notifs.any {
                it.complaintId == "CE-2026-5002" &&
                    it.type == NotificationType.COMPLAINT_REJECTED.apiValue &&
                    it.message.contains("Private compound road.")
            },
        )
    }

    @Test
    fun rerouteComplaint_updatesDepartmentLogsHistoryAndNotifiesOfficer() = runTest {
        signInAs(officer)
        val res = officerRepo.rerouteComplaint(
            id = "CE-2026-5004",
            targetDepartmentId = FakeOfficerRepository.DEPT_SAN,
            reason = "Waterlogging caused by blocked storm-water drain grate.",
        )
        assertTrue(res is ApiResult.Success)
        val detail = (res as ApiResult.Success).data
        assertEquals(FakeOfficerRepository.DEPT_SAN, detail.complaint.departmentId)
        assertTrue(detail.history.any { it.action.startsWith("Rerouted to Sanitation") })

        val notifs = (trackingRepo.refreshNotifications(unreadOnly = false, page = 1, pageSize = 50) as ApiResult.Success).data.data.items
        assertTrue(
            notifs.any {
                it.complaintId == "CE-2026-5004" &&
                    it.type == NotificationType.REROUTED_COMPLAINT.apiValue
            },
        )
    }

    @Test
    fun offlineMode_servesReadOnlyCacheBlocksMutationsAndClearsOnLogout() = runTest {
        signInAs(officer)
        // Populate Room cache while online
        assertTrue(officerRepo.getComplaints(OfficerFilterState(), page = 1, pageSize = 50) is ApiResult.Success)
        assertTrue(officerRepo.getComplaintDetail("CE-2026-5001") is ApiResult.Success)

        // Go offline
        setOnline(false)
        val cachedList = (officerRepo.getComplaints(OfficerFilterState(), page = 1, pageSize = 50) as ApiResult.Success).data
        assertTrue(cachedList.fromCache)
        assertEquals(10, cachedList.data.total)

        val cachedDetail = (officerRepo.getComplaintDetail("CE-2026-5001") as ApiResult.Success).data
        assertTrue(cachedDetail.fromCache)

        // All mutations blocked offline
        assertEquals(ApiErrorType.NETWORK, (officerRepo.startReview("CE-2026-5001") as ApiResult.Error).type)
        assertEquals(ApiErrorType.NETWORK, (officerRepo.approveComplaint("CE-2026-5004", "cat-water", FakeOfficerRepository.DEPT_ROADS, null) as ApiResult.Error).type)
        assertEquals(ApiErrorType.NETWORK, (officerRepo.rejectComplaint("CE-2026-5004", RejectionReason.UNCLEAR_PHOTO, "") as ApiResult.Error).type)
        assertEquals(ApiErrorType.NETWORK, (officerRepo.rerouteComplaint("CE-2026-5004", FakeOfficerRepository.DEPT_SAN, "Drainage issue") as ApiResult.Error).type)

        // Logout clears cached officer tables
        officerRepo.clearOfficerCache()
        assertTrue(db.officerComplaintDao().getForUser(officer.id).isEmpty())
        assertTrue(db.officerComplaintDao().getHistory("CE-2026-5001").isEmpty())
    }

    @Test
    fun conflictAndWithdrawnSimulations_blockReviewActionsSafely() = runTest {
        signInAs(officer)
        officerRepo.simulateConflictOnNextAction("CE-2026-5004")
        val conflict = officerRepo.approveComplaint("CE-2026-5004", "cat-water", FakeOfficerRepository.DEPT_ROADS, null)
        assertTrue(conflict is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (conflict as ApiResult.Error).type)

        officerRepo.simulateWithdrawnByCitizen("CE-2026-5005")
        val detail = (officerRepo.getComplaintDetail("CE-2026-5005") as ApiResult.Success).data.data
        assertEquals(ComplaintStatus.WITHDRAWN, detail.complaint.complaintStatus)

        assertEquals(ApiErrorType.CONFLICT, (officerRepo.approveComplaint("CE-2026-5005", "cat-pothole", FakeOfficerRepository.DEPT_ROADS, null) as ApiResult.Error).type)
        assertEquals(ApiErrorType.CONFLICT, (officerRepo.rejectComplaint("CE-2026-5005", RejectionReason.SPAM_OR_FAKE, "") as ApiResult.Error).type)
        assertEquals(ApiErrorType.CONFLICT, (officerRepo.rerouteComplaint("CE-2026-5005", FakeOfficerRepository.DEPT_ELEC, "Electrical issue") as ApiResult.Error).type)
    }

    @Test
    fun adminCategories_adminOnlyCrudAndDuplicateCheck() = runTest {
        // Officer cannot create or edit categories
        signInAs(officer)
        val officerCreate = officerRepo.createCategory("Broken Footpath", FakeOfficerRepository.DEPT_ROADS, true)
        assertTrue(officerCreate is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (officerCreate as ApiResult.Error).type)

        // Admin can create, duplicate returns CONFLICT, and update works
        signInAs(admin)
        val created = officerRepo.createCategory("Broken Footpath", FakeOfficerRepository.DEPT_ROADS, true)
        assertTrue(created is ApiResult.Success)
        val cat = (created as ApiResult.Success).data
        assertEquals("Broken Footpath", cat.name)
        assertEquals(0, cat.complaintCount)

        val duplicate = officerRepo.createCategory("broken footpath", FakeOfficerRepository.DEPT_ROADS, true)
        assertTrue(duplicate is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (duplicate as ApiResult.Error).type)

        val updated = officerRepo.updateCategory(cat.id, "Damaged Footpath", FakeOfficerRepository.DEPT_SAN, false)
        assertTrue(updated is ApiResult.Success)
        val updatedCat = (updated as ApiResult.Success).data
        assertEquals("Damaged Footpath", updatedCat.name)
        assertEquals(FakeOfficerRepository.DEPT_SAN, updatedCat.departmentId)
        assertFalse(updatedCat.isActive)
    }
}
