package com.civiceye.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.local.CivicEyeDatabase
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.CreateReportRequest
import com.civiceye.app.data.models.CreateUserRequest
import com.civiceye.app.data.models.ReportFormat
import com.civiceye.app.data.models.ReportStatus
import com.civiceye.app.data.models.ReportType
import com.civiceye.app.data.models.SystemSettings
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.AdminAnalyticsQuery
import com.civiceye.app.data.repository.FakeAdminRepository
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.AdminRules
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.ReportFileHelper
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
 * Unit & Robolectric integration tests for Module 12 (Admin, Analytics & Reports):
 * - Seeded 25 users, 5 departments (Parks has 0 open complaints), 40 audit log rows, 5 reports
 * - Cannot deactivate self or last remaining active admin
 * - Locked admin permissions (`manage_users`, `edit_system_settings`) always stay ON
 * - Department deactivation blocked when open complaints > 0; allowed when 0
 * - Report request validation (custom period needs both dates, end >= start)
 * - Report polling stops after timeout (5 min / 60 attempts)
 * - Audit log entries appended for create user, status change, password reset (NO password stored),
 *   permission update, report request, and system settings update
 * - Non-admin users blocked from every admin endpoint (UNAUTHORIZED)
 * - Offline read-only Room cache + logout clears cache & downloaded report files
 * - 409 conflict simulation returns ApiErrorType.CONFLICT
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module12AdminTests {

    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var trackingRepo: FakeTrackingRepository
    private lateinit var adminRepo: FakeAdminRepository
    private lateinit var networkUtils: NetworkUtils

    private val adminUser = User(
        id = "u-admin-1",
        fullName = "Meera Iyer",
        email = "admin@civiceye.in",
        mobile = "9876543213",
        district = "Bengaluru",
        address = "Municipal HQ",
        role = UserRole.ADMIN.apiValue,
    )
    private val officerUser = User(
        id = "u-officer-1",
        fullName = "Rohan Kulkarni",
        email = "officer@civiceye.in",
        mobile = "9876500100",
        district = "Bengaluru",
        address = "Zonal Office",
        role = UserRole.OFFICER.apiValue,
    )
    private val citizenUser = User(
        id = "u-citizen-1",
        fullName = "Ananya Sharma",
        email = "citizen@civiceye.in",
        mobile = "9876500300",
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
        runBlocking { tokenStorage.saveSession("tok-admin", adminUser) }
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
        adminRepo = FakeAdminRepository(
            context = context,
            cacheDao = db.adminCacheDao(),
            tokenStorage = tokenStorage,
            trackingRepository = trackingRepo,
            networkUtils = networkUtils,
            moshi = moshi,
        )
    }

    @After
    fun tearDown() {
        ReportFileHelper.clearAllReportFiles(context)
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
    fun seededDatasetCountsMatchSpec() = runTest {
        val usersRes = adminRepo.getUsers(null, null, null, null, page = 1, pageSize = 50)
        assertTrue(usersRes is ApiResult.Success)
        assertEquals(25, (usersRes as ApiResult.Success).data.total)

        val deptsRes = adminRepo.getDepartments()
        assertTrue(deptsRes is ApiResult.Success)
        val depts = (deptsRes as ApiResult.Success).data
        assertEquals(5, depts.size)
        assertTrue(depts.any { it.openComplaintCount == 0 })

        val auditRes = adminRepo.getAuditLog(null, null, null, null, null, page = 1, pageSize = 100)
        assertTrue(auditRes is ApiResult.Success)
        assertEquals(40, (auditRes as ApiResult.Success).data.total)

        val reportsRes = adminRepo.getReports()
        assertTrue(reportsRes is ApiResult.Success)
        assertEquals(5, (reportsRes as ApiResult.Success).data.data.size)
    }

    @Test
    fun cannotDeactivateSelfOrLastActiveAdmin() = runTest {
        // Self deactivation blocked
        val selfRes = adminRepo.updateUserStatus(
            id = adminUser.id,
            isActive = false,
            reason = "Testing self block",
        )
        assertTrue(selfRes is ApiResult.Error)
        assertEquals(ApiErrorType.VALIDATION, (selfRes as ApiResult.Error).type)

        // Deactivate second admin succeeds while 2 admins active
        val otherRes = adminRepo.updateUserStatus(
            id = "u-admin-2",
            isActive = false,
            reason = "Stepping down temporarily",
        )
        assertTrue(otherRes is ApiResult.Success)

        // Pure rule blocks deactivating the last remaining active admin
        val lastAdminTarget = (otherRes as ApiResult.Success).data.copy(id = "u-admin-99", isActive = true)
        val lastErr = AdminRules.validateUserStatusChange(
            currentAdminId = adminUser.id,
            target = lastAdminTarget,
            newActive = false,
            reason = "Trying to disable last admin",
            activeAdminCount = 1,
        )
        assertNotNull(lastErr)
    }

    @Test
    fun lockedAdminPermissionsCannotBeRemoved() = runTest {
        val updated = adminRepo.updateRolePermissions(
            role = UserRole.ADMIN.apiValue,
            permissionKeys = listOf("view_analytics"),
        )
        assertTrue(updated is ApiResult.Success)
        val keys = (updated as ApiResult.Success).data.permissionKeys
        assertTrue("manage_users" in keys)
        assertTrue("edit_system_settings" in keys)
        assertTrue("view_analytics" in keys)
    }

    @Test
    fun departmentDeactivationBlockedWhenOpenComplaintsExist() = runTest {
        // Roads has open complaints -> blocked
        val blocked = adminRepo.updateDepartmentStatus("dept-roads", false)
        assertTrue(blocked is ApiResult.Error)
        assertEquals(ApiErrorType.VALIDATION, (blocked as ApiResult.Error).type)

        // Parks has 0 open complaints -> allowed
        val allowed = adminRepo.updateDepartmentStatus("dept-parks", false)
        assertTrue(allowed is ApiResult.Success)
        assertFalse((allowed as ApiResult.Success).data.isActive)
    }

    @Test
    fun reportRequestCustomDateValidationAndPollingTimeout() {
        assertNull(AdminRules.validateReportRequest(AdminAnalyticsPeriod.DAYS_30, null, null))
        assertNotNull(AdminRules.validateReportRequest(AdminAnalyticsPeriod.CUSTOM, "", "2026-12-01"))
        assertNotNull(AdminRules.validateReportRequest(AdminAnalyticsPeriod.CUSTOM, "2026-12-10", "2026-12-01"))
        assertNull(AdminRules.validateReportRequest(AdminAnalyticsPeriod.CUSTOM, "2026-12-01", "2026-12-10"))

        assertTrue(AdminRules.shouldContinuePolling(elapsedMs = 60_000L, attempts = 12))
        assertFalse(AdminRules.shouldContinuePolling(elapsedMs = AdminRules.REPORT_POLL_MAX_DURATION_MS, attempts = 10))
        assertFalse(AdminRules.shouldContinuePolling(elapsedMs = 10_000L, attempts = AdminRules.REPORT_POLL_MAX_ATTEMPTS))
    }

    @Test
    fun adminMutationsAppendImmutableAuditLogsWithoutStoringPassword() = runTest {
        // Create user
        val created = adminRepo.createUser(
            CreateUserRequest(
                fullName = "New Officer Test",
                email = "newofficer@civiceye.in",
                phone = "9876540001",
                role = UserRole.OFFICER.apiValue,
                departmentId = "dept-roads",
                temporaryPassword = "TempPassword@1",
            ),
        )
        assertTrue(created is ApiResult.Success)
        val newUserId = (created as ApiResult.Success).data.id

        // Status change
        assertTrue(adminRepo.updateUserStatus(newUserId, false, "On extended leave") is ApiResult.Success)

        // Password reset must NOT store the temporary password inside audit logs
        val resetRes = adminRepo.resetUserPassword(newUserId)
        assertTrue(resetRes is ApiResult.Success)
        val issuedPassword = (resetRes as ApiResult.Success).data.temporaryPassword

        // Permission change
        assertTrue(adminRepo.updateRolePermissions(UserRole.OFFICER.apiValue, listOf("view_all_complaints")) is ApiResult.Success)

        // Report request
        assertTrue(
            adminRepo.createReport(
                CreateReportRequest(
                    type = ReportType.MONTHLY_SUMMARY.apiValue,
                    format = ReportFormat.PDF.apiValue,
                    period = AdminAnalyticsPeriod.DAYS_30.apiValue,
                ),
            ) is ApiResult.Success,
        )

        // Settings update
        assertTrue(
            adminRepo.updateSystemSettings(
                SystemSettings(
                    reopenWindowDays = 20,
                    confirmWindowDays = 14,
                    overdueHoursCritical = 24,
                    overdueHoursHigh = 72,
                    overdueHoursMedium = 168,
                    reportExpiryDays = 10,
                ),
            ) is ApiResult.Success,
        )

        val logs = (adminRepo.getAuditLog(null, null, null, null, null, 1, 100) as ApiResult.Success).data.items
        assertEquals(46, logs.size) // 40 seeded + 6 mutations
        val actions = logs.map { it.action }.toSet()
        assertTrue("user_created" in actions)
        assertTrue("user_deactivated" in actions)
        assertTrue("password_reset" in actions)
        assertTrue("permissions_updated" in actions)
        assertTrue("report_requested" in actions)
        assertTrue("system_settings_updated" in actions)
        assertTrue(logs.none { (it.newValue ?: "").contains(issuedPassword) })
    }

    @Test
    fun nonAdminUsersAreBlockedFromAdminEndpoints() = runTest {
        for (user in listOf(officerUser, citizenUser)) {
            tokenStorage.saveSession("tok-non-admin", user)
            val usersErr = adminRepo.getUsers(null, null, null, null, 1, 10)
            val deptsErr = adminRepo.getDepartments()
            val permsErr = adminRepo.getPermissions()
            val auditErr = adminRepo.getAuditLog(null, null, null, null, null, 1, 10)
            val sumErr = adminRepo.getSummary(AdminAnalyticsQuery())
            val settingsErr = adminRepo.getSystemSettings()
            assertEquals(ApiErrorType.UNAUTHORIZED, (usersErr as ApiResult.Error).type)
            assertEquals(ApiErrorType.UNAUTHORIZED, (deptsErr as ApiResult.Error).type)
            assertEquals(ApiErrorType.UNAUTHORIZED, (permsErr as ApiResult.Error).type)
            assertEquals(ApiErrorType.UNAUTHORIZED, (auditErr as ApiResult.Error).type)
            assertEquals(ApiErrorType.UNAUTHORIZED, (sumErr as ApiResult.Error).type)
            assertEquals(ApiErrorType.UNAUTHORIZED, (settingsErr as ApiResult.Error).type)
        }
    }

    @Test
    fun offlineCacheAndLogoutClearCacheAndDownloadedFiles() = runTest {
        val onlineSum = adminRepo.getSummary(AdminAnalyticsQuery())
        assertTrue(onlineSum is ApiResult.Success)
        assertFalse((onlineSum as ApiResult.Success).data.fromCache)
        assertTrue(onlineSum.data.data.demoMode)

        val reports = (adminRepo.getReports() as ApiResult.Success).data.data
        val readyPdf = reports.first { it.reportStatus == ReportStatus.READY && it.reportFormat == ReportFormat.PDF }
        val fileRes = adminRepo.downloadReport(readyPdf)
        assertTrue(fileRes is ApiResult.Success)
        val localFile = (fileRes as ApiResult.Success).data
        assertTrue(localFile.exists() && localFile.length() > 0L)

        // Switch offline -> summary loads read-only from Room cache
        setOnline(false)
        val cachedSum = adminRepo.getSummary(AdminAnalyticsQuery())
        assertTrue(cachedSum is ApiResult.Success)
        assertTrue((cachedSum as ApiResult.Success).data.fromCache)

        // Logout clears Room cache AND downloaded report files
        adminRepo.clearCacheAndDownloadedFiles()
        assertFalse(localFile.exists())
        val afterClear = adminRepo.getSummary(AdminAnalyticsQuery())
        assertTrue(afterClear is ApiResult.Error)
        assertEquals(ApiErrorType.NETWORK, (afterClear as ApiResult.Error).type)
    }

    @Test
    fun conflictSimulationReturnsConflictError() = runTest {
        adminRepo.simulateConflictOnNextAction()
        val res = adminRepo.updateSystemSettings(AdminRules.defaultSettings())
        assertTrue(res is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (res as ApiResult.Error).type)
    }
}
