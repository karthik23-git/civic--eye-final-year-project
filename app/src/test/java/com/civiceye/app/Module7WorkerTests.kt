package com.civiceye.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.local.CivicEyeDatabase
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.RepairImageType
import com.civiceye.app.data.models.SyncState
import com.civiceye.app.data.models.TaskSortOption
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.data.models.WorkerIssueReason
import com.civiceye.app.data.repository.FakeWorkerRepository
import com.civiceye.app.data.repository.SyncAttemptResult
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.WorkerRules
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Unit & Robolectric integration tests for Module 7 (Field Worker Management):
 * - Allowed forward-only status transitions (worker can never set closed)
 * - Complete repair button validation rules
 * - 100 m Haversine site-distance boundary warning
 * - Overdue deadline detection
 * - WorkManager upload queue retry & exponential backoff math
 * - FakeWorkerRepository ownership isolation, offline Room caching, persistent photo
 *   copy, offline sync queue draining, issue reporting, and 409 conflict simulation.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module7WorkerTests {

    private lateinit var context: Context
    private lateinit var db: CivicEyeDatabase
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var networkUtils: NetworkUtils
    private lateinit var moshi: Moshi
    private lateinit var repo: FakeWorkerRepository
    private val tempFiles = mutableListOf<File>()

    private val worker1 = User(
        id = "u-worker-1",
        fullName = "Karthik Raja",
        email = "worker@civiceye.in",
        mobile = "9876543212",
        district = "Erode",
        address = "Depot Yard",
        role = UserRole.WORKER.apiValue,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CivicEyeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tokenStorage = InMemoryTokenStorage().apply {
            token = "tok-worker-1"
            user = worker1
        }
        networkUtils = NetworkUtils(context)
        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        setOnline(true)
        repo = FakeWorkerRepository(
            context = context,
            workTaskDao = db.workTaskDao(),
            repairPhotoDao = db.repairPhotoDao(),
            pendingSyncDao = db.pendingSyncDao(),
            tokenStorage = tokenStorage,
            networkUtils = networkUtils,
            moshi = moshi,
        )
    }

    @After
    fun tearDown() {
        db.close()
        tempFiles.forEach { runCatching { it.delete() } }
        tempFiles.clear()
        val uploadDir = File(context.filesDir, "worker_uploads")
        if (uploadDir.exists()) uploadDir.deleteRecursively()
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

    private fun createDummyPhoto(name: String = "sample.jpg"): File {
        val file = File(context.cacheDir, name)
        file.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3))
        tempFiles.add(file)
        return file
    }

    private fun offsetIso(hours: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, hours) }
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(cal.timeInMillis))
    }

    // ---- Pure Business Rule Unit Tests ----

    @Test
    fun statusTransitions_forwardOnlyAndNeverClosed() {
        // Allowed transitions
        assertTrue(WorkerRules.isAllowedTransition(WorkTaskStatus.WORK_ASSIGNED, WorkTaskStatus.IN_PROGRESS))
        assertTrue(WorkerRules.isAllowedTransition(WorkTaskStatus.IN_PROGRESS, WorkTaskStatus.REPAIRED))
        assertTrue(WorkerRules.isAllowedTransition(WorkTaskStatus.REJECTED_BY_OFFICER, WorkTaskStatus.REPAIRED))

        // Worker can NEVER set closed from any state
        WorkTaskStatus.entries.forEach { status ->
            assertFalse("Worker must never transition $status -> CLOSED", WorkerRules.isAllowedTransition(status, WorkTaskStatus.CLOSED))
        }

        // Cannot skip step or move backward
        assertFalse(WorkerRules.isAllowedTransition(WorkTaskStatus.WORK_ASSIGNED, WorkTaskStatus.REPAIRED))
        assertFalse(WorkerRules.isAllowedTransition(WorkTaskStatus.IN_PROGRESS, WorkTaskStatus.WORK_ASSIGNED))
        assertFalse(WorkerRules.isAllowedTransition(WorkTaskStatus.REPAIRED, WorkTaskStatus.IN_PROGRESS))
        assertFalse(WorkerRules.isAllowedTransition(WorkTaskStatus.CLOSED, WorkTaskStatus.IN_PROGRESS))
        assertFalse(WorkerRules.isAllowedTransition(WorkTaskStatus.REJECTED_BY_OFFICER, WorkTaskStatus.IN_PROGRESS))
    }

    @Test
    fun completeButtonRules_requiresBeforeAfterPhotosDescriptionAndConfirmation() {
        // Valid IN_PROGRESS & REJECTED_BY_OFFICER
        assertTrue(WorkerRules.canSubmitCompletion(WorkTaskStatus.IN_PROGRESS, 1, 1, "Patched pothole with cold mix", true))
        assertTrue(WorkerRules.canSubmitCompletion(WorkTaskStatus.REJECTED_BY_OFFICER, 1, 2, "Re-compacted edges cleanly", true))

        // Missing photos
        assertFalse(WorkerRules.canSubmitCompletion(WorkTaskStatus.IN_PROGRESS, 0, 1, "Patched pothole with cold mix", true))
        assertFalse(WorkerRules.canSubmitCompletion(WorkTaskStatus.IN_PROGRESS, 1, 0, "Patched pothole with cold mix", true))

        // Short / whitespace description
        assertFalse(WorkerRules.canSubmitCompletion(WorkTaskStatus.IN_PROGRESS, 1, 1, "   short  ", true))
        assertNotNull(WorkerRules.validateRepairDescription("too short"))
        assertNull(WorkerRules.validateRepairDescription("Patched and rolled asphalt."))

        // Checkbox unchecked
        assertFalse(WorkerRules.canSubmitCompletion(WorkTaskStatus.IN_PROGRESS, 1, 1, "Patched pothole with cold mix", false))

        // Disallowed statuses
        assertFalse(WorkerRules.canSubmitCompletion(WorkTaskStatus.WORK_ASSIGNED, 1, 1, "Patched pothole with cold mix", true))
        assertFalse(WorkerRules.canSubmitCompletion(WorkTaskStatus.REPAIRED, 1, 1, "Patched pothole with cold mix", true))
        assertFalse(WorkerRules.canSubmitCompletion(WorkTaskStatus.CLOSED, 1, 1, "Patched pothole with cold mix", true))
    }

    @Test
    fun siteDistanceCheck_flagsOnlyStrictlyBeyond100Meters() {
        val siteLat = 11.3422
        val siteLng = 77.7181

        // Same spot -> 0 m, not far
        val same = WorkerRules.checkSiteDistance(siteLat, siteLng, siteLat, siteLng)
        assertEquals(0.0, same.distanceMeters, 0.01)
        assertFalse(same.isFarFromSite)

        // ~90 m north (1 deg lat ~= 111,195 m -> 0.00081 deg ~= 90 m)
        val within100 = WorkerRules.checkSiteDistance(siteLat + 0.00081, siteLng, siteLat, siteLng)
        assertTrue("Expected distance < 100 m but was ${within100.distanceMeters}", within100.distanceMeters <= 100.0)
        assertFalse(within100.isFarFromSite)

        // ~105 m north (0.00095 deg ~= 105.6 m)
        val beyond100 = WorkerRules.checkSiteDistance(siteLat + 0.00095, siteLng, siteLat, siteLng)
        assertTrue("Expected distance > 100 m but was ${beyond100.distanceMeters}", beyond100.distanceMeters > 100.0)
        assertTrue(beyond100.isFarFromSite)
    }

    @Test
    fun overdueLogic_checksActiveStatusAndDeadline() {
        val now = System.currentTimeMillis()
        val past = offsetIso(-4)
        val future = offsetIso(6)

        assertTrue(WorkerRules.isTaskOverdue(past, WorkTaskStatus.WORK_ASSIGNED, now))
        assertTrue(WorkerRules.isTaskOverdue(past, WorkTaskStatus.IN_PROGRESS, now))
        assertTrue(WorkerRules.isTaskOverdue(past, WorkTaskStatus.REJECTED_BY_OFFICER, now))

        assertFalse(WorkerRules.isTaskOverdue(future, WorkTaskStatus.WORK_ASSIGNED, now))
        assertFalse(WorkerRules.isTaskOverdue(past, WorkTaskStatus.REPAIRED, now))
        assertFalse(WorkerRules.isTaskOverdue(past, WorkTaskStatus.CLOSED, now))
        assertFalse(WorkerRules.isTaskOverdue("invalid-date", WorkTaskStatus.WORK_ASSIGNED, now))
        assertFalse(WorkerRules.isTaskOverdue(null, WorkTaskStatus.WORK_ASSIGNED, now))
    }

    @Test
    fun uploadQueueRetryAndExponentialBackoff_behaveCorrectly() {
        // Retry allowed on transient failure below maxAttempts
        assertTrue(WorkerRules.shouldRetryUpload(attemptCount = 0, isPermanentError = false, maxAttempts = 5))
        assertTrue(WorkerRules.shouldRetryUpload(attemptCount = 4, isPermanentError = false, maxAttempts = 5))
        // Stop at maxAttempts
        assertFalse(WorkerRules.shouldRetryUpload(attemptCount = 5, isPermanentError = false, maxAttempts = 5))
        // Permanent error never retries
        assertFalse(WorkerRules.shouldRetryUpload(attemptCount = 0, isPermanentError = true, maxAttempts = 5))

        // Backoff: 15s, 30s, 60s, 120s, ..., capped at 900s (15 min)
        assertEquals(15_000L, WorkerRules.computeBackoffMillis(1))
        assertEquals(30_000L, WorkerRules.computeBackoffMillis(2))
        assertEquals(60_000L, WorkerRules.computeBackoffMillis(3))
        assertEquals(120_000L, WorkerRules.computeBackoffMillis(4))
        assertEquals(900_000L, WorkerRules.computeBackoffMillis(10))
    }

    // ---- FakeWorkerRepository + Room Offline Queue Integration Tests ----

    @Test
    fun seededTasks_ownershipIsolationAndSummaryCounts() = runTest {
        val listRes = repo.getTasks(sort = TaskSortOption.DEADLINE, page = 1, pageSize = 50)
        assertTrue(listRes is ApiResult.Success)
        val items = (listRes as ApiResult.Success).data.data.items
        assertEquals(8, items.size)
        assertTrue(items.none { it.id == "WT-2026-9991" })

        val other = repo.getTaskDetail("WT-2026-9991")
        assertTrue(other is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (other as ApiResult.Error).type)

        val summary = (repo.getSummary() as ApiResult.Success).data.data
        assertEquals(3, summary.newCount)          // 4001, 4002, 4008
        assertEquals(3, summary.inProgressCount)   // 4003, 4004, 4005 (rework)
        assertEquals(1, summary.completedTodayCount) // 4006
        assertEquals(2, summary.overdueCount)      // 4001, 4005
    }

    @Test
    fun startWork_completeRepair_andReportIssueRules() = runTest {
        // Start WT-2026-4001 (work_assigned -> in_progress)
        val started = repo.startWork("WT-2026-4001", "Arrived with patching crew")
        assertTrue(started is ApiResult.Success)
        assertEquals(WorkTaskStatus.IN_PROGRESS, (started as ApiResult.Success).data.task.taskStatus)

        // Cannot complete WT-2026-4003 before adding an after photo
        val missingAfter = repo.completeRepair("WT-2026-4003", "Patched asphalt surface cleanly", "Cold mix", 11.3519, 77.7284, 5.0)
        assertTrue(missingAfter is ApiResult.Error)
        assertEquals(ApiErrorType.VALIDATION, (missingAfter as ApiResult.Error).type)

        // Add after photo -> complete succeeds and moves to REPAIRED (never CLOSED)
        val afterPhoto = repo.addEvidencePhoto(
            taskId = "WT-2026-4003",
            imageType = RepairImageType.AFTER,
            sourceFilePath = createDummyPhoto("after_4003.jpg").absolutePath,
            latitude = 11.3519,
            longitude = 77.7284,
            capturedAt = WorkerRules.nowIsoTimestamp(),
            isFromGallery = false,
        )
        assertTrue(afterPhoto is ApiResult.Success)
        val completed = repo.completeRepair(
            taskId = "WT-2026-4003",
            repairDescription = "Patched asphalt edge and compacted cleanly.",
            materialsUsed = "Cold mix 2 bags",
            completionLatitude = 11.3519,
            completionLongitude = 77.7284,
            distanceFromSiteMeters = 12.0,
        )
        assertTrue(completed is ApiResult.Success)
        val detailAfter = (repo.getTaskDetail("WT-2026-4003") as ApiResult.Success).data.data
        assertEquals(WorkTaskStatus.REPAIRED, detailAfter.task.taskStatus)

        // Report issue keeps task status unchanged
        val statusBeforeIssue = (repo.getTaskDetail("WT-2026-4002") as ApiResult.Success).data.data.task.taskStatus
        val issueRes = repo.reportIssue("WT-2026-4002", WorkerIssueReason.NEEDS_MORE_MATERIALS, "Need 2 LED drivers.", null)
        assertTrue(issueRes is ApiResult.Success)
        val statusAfterIssue = (repo.getTaskDetail("WT-2026-4002") as ApiResult.Success).data.data.task.taskStatus
        assertEquals(statusBeforeIssue, statusAfterIssue)
    }

    @Test
    fun offlineQueue_persistsPhotoEnqueuesActionsAndDrainsOnReconnect() = runTest {
        // Seed Room cache while online first
        repo.getTasks(page = 1, pageSize = 50)
        assertFalse(repo.hasUnsyncedUploads(worker1.id))

        // Go offline -> startWork & addEvidencePhoto queue locally
        setOnline(false)
        val offlineStart = repo.startWork("WT-2026-4002", "Starting offline")
        assertTrue(offlineStart is ApiResult.Success)
        assertEquals(WorkTaskStatus.IN_PROGRESS, (offlineStart as ApiResult.Success).data.task.taskStatus)

        val tempImg = createDummyPhoto("offline_before.jpg")
        val offlinePhoto = repo.addEvidencePhoto(
            taskId = "WT-2026-4002",
            imageType = RepairImageType.BEFORE,
            sourceFilePath = tempImg.absolutePath,
            latitude = 11.3352,
            longitude = 77.7034,
            capturedAt = WorkerRules.nowIsoTimestamp(),
            isFromGallery = false,
        )
        assertTrue(offlinePhoto is ApiResult.Success)
        val savedPhoto = (offlinePhoto as ApiResult.Success).data
        assertEquals(SyncState.PENDING_SYNC, savedPhoto.syncStatus)
        assertTrue("Photo should be copied into persistent filesDir", savedPhoto.localPath!!.contains("worker_uploads"))
        assertTrue(File(savedPhoto.localPath).exists())

        assertTrue(repo.hasUnsyncedUploads(worker1.id))
        assertEquals(2, repo.observePendingSyncCount(worker1.id).first())
        assertTrue("WT-2026-4002" in repo.observePendingTaskIds(worker1.id).first())

        // Reconnect and drain queue through processQueuedAction
        setOnline(true)
        val pending = db.pendingSyncDao().getPendingForWorker(worker1.id)
        assertEquals(2, pending.size)
        pending.forEach { action ->
            val result = repo.processQueuedAction(action)
            assertEquals(SyncAttemptResult.SUCCEEDED, result)
            db.pendingSyncDao().deleteById(action.queueId)
        }
        assertFalse(repo.hasUnsyncedUploads(worker1.id))
        val photoEntity = db.repairPhotoDao().getPhotoById(savedPhoto.id)
        assertEquals(SyncState.SYNCED.apiValue, photoEntity?.syncState)
    }

    @Test
    fun conflictSimulation_andClearWorkerCacheWork() = runTest {
        repo.getTasks(page = 1, pageSize = 50)
        repo.simulateConflictOnNextAction("WT-2026-4001")
        val res = repo.startWork("WT-2026-4001", "Trying to start reassigned task")
        assertTrue(res is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (res as ApiResult.Error).type)

        // Clear worker cache empties all worker Room tables
        repo.clearWorkerCache()
        assertTrue(db.workTaskDao().getTasksForWorker(worker1.id).isEmpty())
        assertTrue(db.pendingSyncDao().getAllPending().isEmpty())
    }
}
