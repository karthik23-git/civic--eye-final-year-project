package com.civiceye.app.data.repository

import android.content.Context
import android.net.Uri
import com.civiceye.app.data.local.PendingSyncActionEntity
import com.civiceye.app.data.local.PendingSyncDao
import com.civiceye.app.data.local.RepairPhotoDao
import com.civiceye.app.data.local.RepairPhotoEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.WorkTaskDao
import com.civiceye.app.data.local.WorkTaskEntity
import com.civiceye.app.data.local.WorkerSyncActionType
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.RepairImageType
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.RepairReport
import com.civiceye.app.data.models.SyncState
import com.civiceye.app.data.models.TaskPriority
import com.civiceye.app.data.models.TaskSortOption
import com.civiceye.app.data.models.WorkTask
import com.civiceye.app.data.models.WorkTaskDetail
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.data.models.WorkUpdate
import com.civiceye.app.data.models.WorkerIssueReason
import com.civiceye.app.data.models.WorkerIssueReport
import com.civiceye.app.data.models.WorkerSummary
import com.civiceye.app.data.models.WorkerTaskListResponse
import com.civiceye.app.notifications.WorkerSyncWorker
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.WorkerRules
import com.example.R
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Serializable payloads stored in `pending_sync_actions.payloadJson`. */
@JsonClass(generateAdapter = true)
data class QueuedStartPayload(val remarks: String? = null)

@JsonClass(generateAdapter = true)
data class QueuedPhotoPayload(
    val photoId: String,
    val imageType: String,
    val localPath: String,
    val latitude: Double?,
    val longitude: Double?,
    val capturedAt: String,
    val isFromGallery: Boolean,
)

@JsonClass(generateAdapter = true)
data class QueuedCompletePayload(
    val repairDescription: String,
    val materialsUsed: String?,
    val completionLatitude: Double?,
    val completionLongitude: Double?,
    val distanceFromSiteMeters: Double?,
)

@JsonClass(generateAdapter = true)
data class QueuedIssuePayload(
    val reason: String,
    val remarks: String,
    val photoPath: String?,
)

/**
 * Shared mappers converting between Room entities and Module 7 domain models.
 * Reused by both [FakeWorkerRepository] and [RemoteWorkerRepository].
 */
internal object WorkerEntityMappers {
    fun WorkTask.toEntity(
        moshi: Moshi,
        updates: List<WorkUpdate> = emptyList(),
        report: RepairReport? = null,
    ): WorkTaskEntity {
        val photosAdapter: JsonAdapter<List<String>> =
            moshi.adapter(Types.newParameterizedType(List::class.java, String::class.java))
        val updatesAdapter: JsonAdapter<List<WorkUpdate>> =
            moshi.adapter(Types.newParameterizedType(List::class.java, WorkUpdate::class.java))
        val reportAdapter: JsonAdapter<RepairReport> = moshi.adapter(RepairReport::class.java)
        return WorkTaskEntity(
            id = id,
            complaintId = complaintId,
            complaintCode = complaintCode,
            category = category,
            title = title,
            description = description,
            priority = priority,
            status = status,
            deadline = deadline,
            area = area,
            address = address,
            latitude = latitude,
            longitude = longitude,
            assignedBy = assignedBy,
            assignedAt = assignedAt,
            problemPhotosJson = photosAdapter.toJson(problemPhotos),
            reworkReason = reworkReason,
            assignedWorkerId = assignedWorkerId,
            updatesJson = updatesAdapter.toJson(updates),
            reportJson = report?.let { reportAdapter.toJson(it) },
        )
    }

    fun WorkTaskEntity.toDetail(moshi: Moshi, photos: List<RepairPhoto>): WorkTaskDetail {
        val photosAdapter: JsonAdapter<List<String>> =
            moshi.adapter(Types.newParameterizedType(List::class.java, String::class.java))
        val updatesAdapter: JsonAdapter<List<WorkUpdate>> =
            moshi.adapter(Types.newParameterizedType(List::class.java, WorkUpdate::class.java))
        val reportAdapter: JsonAdapter<RepairReport> = moshi.adapter(RepairReport::class.java)

        val problemUrls = runCatching { photosAdapter.fromJson(problemPhotosJson) }.getOrNull().orEmpty()
        val updates = runCatching { updatesAdapter.fromJson(updatesJson) }.getOrNull().orEmpty()
        val report = reportJson?.let { runCatching { reportAdapter.fromJson(it) }.getOrNull() }

        val task = WorkTask(
            id = id,
            complaintId = complaintId,
            complaintCode = complaintCode,
            category = category,
            title = title,
            description = description,
            priority = priority,
            status = status,
            deadline = deadline,
            area = area,
            address = address,
            latitude = latitude,
            longitude = longitude,
            assignedBy = assignedBy,
            assignedAt = assignedAt,
            problemPhotos = problemUrls,
            reworkReason = reworkReason,
            assignedWorkerId = assignedWorkerId,
        )
        return WorkTaskDetail(
            task = task,
            updates = updates,
            beforePhotos = photos.filter { it.repairImageType == RepairImageType.BEFORE },
            afterPhotos = photos.filter { it.repairImageType == RepairImageType.AFTER },
            report = report,
        )
    }

    fun RepairPhoto.toEntity(workerId: String): RepairPhotoEntity = RepairPhotoEntity(
        id = id,
        taskId = taskId,
        workerId = workerId,
        imageType = imageType,
        url = url,
        localPath = localPath,
        capturedAt = capturedAt,
        latitude = latitude,
        longitude = longitude,
        isFromGallery = isFromGallery,
        syncState = syncState,
    )

    fun RepairPhotoEntity.toModel(): RepairPhoto = RepairPhoto(
        id = id,
        taskId = taskId,
        imageType = imageType,
        url = url,
        localPath = localPath,
        capturedAt = capturedAt,
        latitude = latitude,
        longitude = longitude,
        isFromGallery = isFromGallery,
        syncState = syncState,
    )

    /** Copies compressed photos from temporary cache into persistent app-private filesDir so queued uploads survive restarts. */
    fun copyToPersistentStorage(context: Context, sourcePath: String, photoId: String): String {
        val dir = File(context.filesDir, "worker_uploads").apply { mkdirs() }
        val source = File(sourcePath)
        if (!source.exists()) return sourcePath
        val target = File(dir, "evidence_$photoId.jpg")
        if (source.absolutePath != target.absolutePath) {
            source.copyTo(target, overwrite = true)
        }
        return target.absolutePath
    }
}

/**
 * Mock repository for Module 7 (`USE_MOCK_API = true`).
 *
 * Seeds **8 tasks around Erode, Tamil Nadu** assigned to demo worker `u-worker-1`
 * (covering every status, priority, overdue deadline, and a "Rework needed" task),
 * plus 1 isolated task assigned to `u-worker-2` to prove strict worker ownership.
 *
 * Integrates directly with Room + WorkManager so offline caching, pending sync badges,
 * and logout warnings behave identically to the real FastAPI backend.
 */
@Singleton
class FakeWorkerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workTaskDao: WorkTaskDao,
    private val repairPhotoDao: RepairPhotoDao,
    private val pendingSyncDao: PendingSyncDao,
    private val tokenStorage: SecureTokenStorage,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : WorkerRepository {

    private val tasks = mutableMapOf<String, WorkTask>()
    private val updatesMap = mutableMapOf<String, MutableList<WorkUpdate>>()
    private val photosMap = mutableMapOf<String, MutableList<RepairPhoto>>()
    private val reportsMap = mutableMapOf<String, RepairReport>()
    private val issueReports = mutableListOf<WorkerIssueReport>()
    private val conflictTasks = mutableSetOf<String>()
    private var seeded = false

    private fun resUri(resId: Int): String =
        Uri.parse("android.resource://${context.packageName}/$resId").toString()

    private suspend fun currentWorkerId(): String = tokenStorage.getUser()?.id ?: "u-worker-1"

    private fun ensureSeeded() {
        if (seeded) return
        seeded = true

        val potholeUrl = resUri(R.drawable.img_pothole_sample_1798029488781)
        val garbageUrl = resUri(R.drawable.img_garbage_sample_1798029489252)
        val streetlightUrl = resUri(R.drawable.img_streetlight_sample_1798029489083)

        val seededTasks = listOf(
            // 1. New (Overdue, High Priority) - Erode Bus Stand
            WorkTask(
                id = "WT-2026-4001",
                complaintId = "CE-2026-2002",
                complaintCode = "CE-2026-2002",
                category = "Pothole",
                title = "Deep pothole near Bus Stand main exit",
                description = "Large crater across the bus bay exit causing sharp braking during peak hours. Needs cold-mix asphalt patching and edge compaction.",
                priority = TaskPriority.HIGH.apiValue,
                status = WorkTaskStatus.WORK_ASSIGNED.apiValue,
                deadline = isoOffsetHours(-5), // Overdue
                area = "Erode Bus Stand",
                address = "14 Brough Road, Near Erode Central Bus Stand, Erode 638001",
                latitude = 11.3422,
                longitude = 77.7181,
                assignedBy = "Rohan Kulkarni (Roads Officer)",
                assignedAt = isoOffsetHours(-26),
                problemPhotos = listOf(potholeUrl),
                assignedWorkerId = "u-worker-1",
            ),
            // 2. New (Due today, Medium Priority) - Perundurai Road
            WorkTask(
                id = "WT-2026-4002",
                complaintId = "CE-2026-2012",
                complaintCode = "CE-2026-2012",
                category = "Broken Streetlight",
                title = "Two LED street lamps out near GH junction",
                description = "Consecutive lamp poles are dark after sunset. Inspect MCB box, replace faulty LED driver, and test timer switch.",
                priority = TaskPriority.MEDIUM.apiValue,
                status = WorkTaskStatus.WORK_ASSIGNED.apiValue,
                deadline = isoOffsetHours(4), // Today
                area = "Perundurai Road",
                address = "88 Perundurai Road, Opposite Government Hospital, Erode 638011",
                latitude = 11.3352,
                longitude = 77.7034,
                assignedBy = "Rohan Kulkarni (Electrical Officer)",
                assignedAt = isoOffsetHours(-10),
                problemPhotos = listOf(streetlightUrl),
                assignedWorkerId = "u-worker-1",
            ),
            // 3. In Progress (Due today, High Priority) - Mettur Road (pre-seeded 1 before photo)
            WorkTask(
                id = "WT-2026-4003",
                complaintId = "CE-2026-2021",
                complaintCode = "CE-2026-2021",
                category = "Road Damage",
                title = "Cracked asphalt strip beside Mettur Road signal",
                description = "Surface edge broke away after utility trench work. Level base gravel and relay bituminous top coat.",
                priority = TaskPriority.HIGH.apiValue,
                status = WorkTaskStatus.IN_PROGRESS.apiValue,
                deadline = isoOffsetHours(3),
                area = "Mettur Road",
                address = "212 Mettur Road, Near EVN Signal, Erode 638009",
                latitude = 11.3519,
                longitude = 77.7284,
                assignedBy = "Rohan Kulkarni (Roads Officer)",
                assignedAt = isoOffsetHours(-18),
                problemPhotos = listOf(potholeUrl),
                assignedWorkerId = "u-worker-1",
            ),
            // 4. In Progress (Due tomorrow, Low Priority) - Surampatti
            WorkTask(
                id = "WT-2026-4004",
                complaintId = "CE-2026-2005",
                complaintCode = "CE-2026-2005",
                category = "Drainage Blockage",
                title = "Blocked storm drain grate at Surampatti Four Roads",
                description = "Plastic waste and silt blocking water outflow near the corner shop. Clear chamber and flush culvert line.",
                priority = TaskPriority.LOW.apiValue,
                status = WorkTaskStatus.IN_PROGRESS.apiValue,
                deadline = isoOffsetHours(20),
                area = "Surampatti",
                address = "Surampatti Four Roads Junction, Erode 638009",
                latitude = 11.3396,
                longitude = 77.7224,
                assignedBy = "Rohan Kulkarni (Sanitation Officer)",
                assignedAt = isoOffsetHours(-30),
                problemPhotos = listOf(garbageUrl),
                assignedWorkerId = "u-worker-1",
            ),
            // 5. Rework Needed (Overdue, High Priority) - Thindal (officer rejected placeholder from Module 11)
            WorkTask(
                id = "WT-2026-4005",
                complaintId = "CE-2026-2031",
                complaintCode = "CE-2026-2031",
                category = "Pothole",
                title = "Re-compact settled pothole patch at Thindal",
                description = "Temporary patch settled under bus traffic leaving a 4 cm depression. Re-fill, roll firmly, and upload a fresh wide-angle after photo.",
                priority = TaskPriority.HIGH.apiValue,
                status = WorkTaskStatus.REJECTED_BY_OFFICER.apiValue,
                deadline = isoOffsetHours(-3), // Overdue
                area = "Thindal",
                address = "Thindal Velalar College Main Road, Erode 638012",
                latitude = 11.3185,
                longitude = 77.6745,
                assignedBy = "Rohan Kulkarni (Roads Officer)",
                assignedAt = isoOffsetHours(-48),
                problemPhotos = listOf(potholeUrl),
                reworkReason = "After photo was too blurry and the patch edge is still uneven. Please re-compact the edges and upload a clear daytime photo.",
                assignedWorkerId = "u-worker-1",
            ),
            // 6. Repaired / Waiting for verification (Completed today, Medium Priority) - Sathy Road
            WorkTask(
                id = "WT-2026-4006",
                complaintId = "CE-2026-2016",
                complaintCode = "CE-2026-2016",
                category = "Garbage",
                title = "Clear roadside garbage heap near Sathy Road market",
                description = "Cleared dumped municipal waste and sprinkled bleaching powder along the walkway.",
                priority = TaskPriority.MEDIUM.apiValue,
                status = WorkTaskStatus.REPAIRED.apiValue,
                deadline = isoOffsetHours(2),
                area = "Sathy Road",
                address = "Sathy Road Vegetable Market Entrance, Erode 638003",
                latitude = 11.3484,
                longitude = 77.7102,
                assignedBy = "Rohan Kulkarni (Sanitation Officer)",
                assignedAt = isoOffsetHours(-22),
                problemPhotos = listOf(garbageUrl),
                assignedWorkerId = "u-worker-1",
            ),
            // 7. Closed (Read-only history) - Sampath Nagar
            WorkTask(
                id = "WT-2026-4007",
                complaintId = "CE-2026-2035",
                complaintCode = "CE-2026-2035",
                category = "Waterlogging",
                title = "Clear stagnant rainwater channel in Sampath Nagar",
                description = "Desilted roadside channel and opened catch-pit outlet to drain standing water.",
                priority = TaskPriority.MEDIUM.apiValue,
                status = WorkTaskStatus.CLOSED.apiValue,
                deadline = isoOffsetHours(-30),
                area = "Sampath Nagar",
                address = "5th Cross, Sampath Nagar, Erode 638011",
                latitude = 11.3372,
                longitude = 77.7310,
                assignedBy = "Rohan Kulkarni (Roads Officer)",
                assignedAt = isoOffsetHours(-56),
                problemPhotos = listOf(potholeUrl),
                assignedWorkerId = "u-worker-1",
            ),
            // 8. New (Due in 2 days, Low Priority) - Karungalpalayam
            WorkTask(
                id = "WT-2026-4008",
                complaintId = "CE-2026-2026",
                complaintCode = "CE-2026-2026",
                category = "Waterlogging",
                title = "Check slow-draining gutter near Karungalpalayam arch",
                description = "Water collects near the bus stop curb after light rain. Clear inlet grille and verify slope.",
                priority = TaskPriority.LOW.apiValue,
                status = WorkTaskStatus.WORK_ASSIGNED.apiValue,
                deadline = isoOffsetHours(44),
                area = "Karungalpalayam",
                address = "Cauvery Road, Karungalpalayam Arch, Erode 638003",
                latitude = 11.3562,
                longitude = 77.7391,
                assignedBy = "Rohan Kulkarni (Roads Officer)",
                assignedAt = isoOffsetHours(-6),
                problemPhotos = listOf(potholeUrl),
                assignedWorkerId = "u-worker-1",
            ),
            // Isolated task assigned to a DIFFERENT worker (must NEVER appear for u-worker-1)
            WorkTask(
                id = "WT-2026-9991",
                complaintId = "CE-2026-9991",
                complaintCode = "CE-2026-9991",
                category = "Pothole",
                title = "Private worker task (isolation check)",
                description = "Assigned to another worker to verify strict ownership filtering.",
                priority = TaskPriority.HIGH.apiValue,
                status = WorkTaskStatus.WORK_ASSIGNED.apiValue,
                deadline = isoOffsetHours(5),
                area = "Veerappanchatram",
                address = "Veerappanchatram Main Road, Erode",
                latitude = 11.3602,
                longitude = 77.7075,
                assignedBy = "Rohan Kulkarni",
                assignedAt = isoOffsetHours(-4),
                problemPhotos = listOf(potholeUrl),
                assignedWorkerId = "u-worker-2",
            ),
        )

        seededTasks.forEach { task ->
            tasks[task.id] = task
            updatesMap[task.id] = mutableListOf(
                WorkUpdate(
                    id = "upd-${task.id}-1",
                    taskId = task.id,
                    status = WorkTaskStatus.WORK_ASSIGNED.apiValue,
                    remarks = "Assigned by ${task.assignedBy}",
                    createdAt = task.assignedAt,
                ),
            )
            photosMap[task.id] = mutableListOf()
        }

        // Seed updates & photos for active / reworked / completed tasks
        updatesMap["WT-2026-4003"]?.add(
            WorkUpdate("upd-4003-2", "WT-2026-4003", WorkTaskStatus.IN_PROGRESS.apiValue, "Barricaded lane and began cutting loose edge.", isoOffsetHours(-4)),
        )
        photosMap["WT-2026-4003"]?.add(
            RepairPhoto(
                id = "rp-4003-b1",
                taskId = "WT-2026-4003",
                imageType = RepairImageType.BEFORE.apiValue,
                url = potholeUrl,
                capturedAt = isoOffsetHours(-4),
                latitude = 11.3519,
                longitude = 77.7284,
                isFromGallery = false,
                syncState = SyncState.SYNCED.apiValue,
            ),
        )

        updatesMap["WT-2026-4005"]?.addAll(
            listOf(
                WorkUpdate("upd-4005-2", "WT-2026-4005", WorkTaskStatus.IN_PROGRESS.apiValue, "Started patching road dip.", isoOffsetHours(-26)),
                WorkUpdate("upd-4005-3", "WT-2026-4005", WorkTaskStatus.REPAIRED.apiValue, "Completed patch and uploaded photos.", isoOffsetHours(-19)),
                WorkUpdate("upd-4005-4", "WT-2026-4005", WorkTaskStatus.REJECTED_BY_OFFICER.apiValue, "Rework requested: edge uneven and photo blurry.", isoOffsetHours(-9)),
            ),
        )
        photosMap["WT-2026-4005"]?.addAll(
            listOf(
                RepairPhoto("rp-4005-b1", "WT-2026-4005", RepairImageType.BEFORE.apiValue, potholeUrl, null, isoOffsetHours(-26), 11.3185, 77.6745, false, SyncState.SYNCED.apiValue),
                RepairPhoto("rp-4005-a1", "WT-2026-4005", RepairImageType.AFTER.apiValue, potholeUrl, null, isoOffsetHours(-19), 11.3186, 77.6746, false, SyncState.SYNCED.apiValue),
            ),
        )

        // Completed today (repaired, awaiting verification)
        val completedTodayTime = isoOffsetHours(-2)
        updatesMap["WT-2026-4006"]?.addAll(
            listOf(
                WorkUpdate("upd-4006-2", "WT-2026-4006", WorkTaskStatus.IN_PROGRESS.apiValue, "Tipper truck arrived on site.", isoOffsetHours(-5)),
                WorkUpdate("upd-4006-3", "WT-2026-4006", WorkTaskStatus.REPAIRED.apiValue, "Waste cleared and disinfected.", completedTodayTime),
            ),
        )
        val p4006Before = RepairPhoto("rp-4006-b1", "WT-2026-4006", RepairImageType.BEFORE.apiValue, garbageUrl, null, isoOffsetHours(-5), 11.3484, 77.7102, false, SyncState.SYNCED.apiValue)
        val p4006After = RepairPhoto("rp-4006-a1", "WT-2026-4006", RepairImageType.AFTER.apiValue, streetlightUrl, null, completedTodayTime, 11.3485, 77.7103, false, SyncState.SYNCED.apiValue)
        photosMap["WT-2026-4006"]?.addAll(listOf(p4006Before, p4006After))
        reportsMap["WT-2026-4006"] = RepairReport(
            taskId = "WT-2026-4006",
            repairDescription = "Removed 1.5 tonnes of dumped market waste and applied lime powder along the pavement.",
            materialsUsed = "Bleaching powder 5 kg, tipper vehicle",
            workStartedAt = isoOffsetHours(-5),
            workCompletedAt = completedTodayTime,
            beforePhotos = listOf(p4006Before),
            afterPhotos = listOf(p4006After),
            completionLatitude = 11.3485,
            completionLongitude = 77.7103,
            distanceFromSiteMeters = 16.0,
        )

        // Closed history task
        val closedTime = isoOffsetHours(-26)
        updatesMap["WT-2026-4007"]?.addAll(
            listOf(
                WorkUpdate("upd-4007-2", "WT-2026-4007", WorkTaskStatus.IN_PROGRESS.apiValue, "Desilting started.", isoOffsetHours(-32)),
                WorkUpdate("upd-4007-3", "WT-2026-4007", WorkTaskStatus.REPAIRED.apiValue, "Channel cleared and verified flowing.", isoOffsetHours(-28)),
                WorkUpdate("upd-4007-4", "WT-2026-4007", WorkTaskStatus.CLOSED.apiValue, "Verified & closed by Rohan Kulkarni.", closedTime),
            ),
        )
        val p4007Before = RepairPhoto("rp-4007-b1", "WT-2026-4007", RepairImageType.BEFORE.apiValue, potholeUrl, null, isoOffsetHours(-32), 11.3372, 77.7310, false, SyncState.SYNCED.apiValue)
        val p4007After = RepairPhoto("rp-4007-a1", "WT-2026-4007", RepairImageType.AFTER.apiValue, streetlightUrl, null, isoOffsetHours(-28), 11.3372, 77.7311, false, SyncState.SYNCED.apiValue)
        photosMap["WT-2026-4007"]?.addAll(listOf(p4007Before, p4007After))
        reportsMap["WT-2026-4007"] = RepairReport(
            taskId = "WT-2026-4007",
            repairDescription = "Desilted the 20m drain channel and replaced the cracked slab grate.",
            materialsUsed = "Precast slab grate x1, cement 1 bag",
            workStartedAt = isoOffsetHours(-32),
            workCompletedAt = isoOffsetHours(-28),
            beforePhotos = listOf(p4007Before),
            afterPhotos = listOf(p4007After),
            completionLatitude = 11.3372,
            completionLongitude = 77.7311,
            distanceFromSiteMeters = 11.0,
        )
    }

    override fun observePendingSyncCount(workerId: String): Flow<Int> =
        pendingSyncDao.observePendingCount(workerId)

    override fun observePendingTaskIds(workerId: String): Flow<Set<String>> =
        pendingSyncDao.observePendingForWorker(workerId).map { list -> list.map { it.taskId }.toSet() }

    override fun observePhotosForTask(taskId: String): Flow<List<RepairPhoto>> =
        repairPhotoDao.observePhotosForTask(taskId).map { list ->
            list.map { with(WorkerEntityMappers) { it.toModel() } }
        }

    override suspend fun getSummary(): ApiResult<TaskFetchResult<WorkerSummary>> {
        ensureSeeded()
        val workerId = currentWorkerId()
        if (!networkUtils.isConnected()) {
            val cached = workTaskDao.getTasksForWorker(workerId).map {
                with(WorkerEntityMappers) { it.toDetail(moshi, emptyList()).task }
            }
            return ApiResult.Success(
                TaskFetchResult(
                    data = computeSummary(cached),
                    fromCache = true,
                    offlineMessage = "Offline — showing cached summary.",
                ),
            )
        }
        delay(220L)
        val own = tasks.values.filter { it.assignedWorkerId == workerId }
        return ApiResult.Success(TaskFetchResult(computeSummary(own)))
    }

    override suspend fun getTasks(
        statusFilter: String?,
        sort: TaskSortOption,
        search: String?,
        priorityFilter: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<TaskFetchResult<WorkerTaskListResponse>> {
        ensureSeeded()
        val workerId = currentWorkerId()

        if (!networkUtils.isConnected()) {
            val cached = workTaskDao.getTasksForWorker(workerId).map {
                with(WorkerEntityMappers) { it.toDetail(moshi, emptyList()).task }
            }
            val filtered = applyFiltersAndSort(cached, statusFilter, sort, search, priorityFilter)
            return ApiResult.Success(
                TaskFetchResult(
                    data = WorkerTaskListResponse(items = filtered, page = 1, pageSize = filtered.size, total = filtered.size, hasMore = false),
                    fromCache = true,
                    offlineMessage = "You are offline. Showing saved tasks.",
                ),
            )
        }

        delay(320L)
        val own = tasks.values.filter { it.assignedWorkerId == workerId }
        // Persist into Room for offline field access.
        with(WorkerEntityMappers) {
            workTaskDao.upsertAll(
                own.map { task ->
                    task.toEntity(
                        moshi = moshi,
                        updates = updatesMap[task.id].orEmpty(),
                        report = reportsMap[task.id],
                    )
                },
            )
            // Keep any local pending photos untouched while caching synced server photos.
            own.forEach { task ->
                val existingLocal = repairPhotoDao.getPhotosForTask(task.id).associateBy { it.id }
                val toUpsert = photosMap[task.id].orEmpty()
                    .filter { existingLocal[it.id]?.syncState != SyncState.PENDING_SYNC.apiValue }
                    .map { it.toEntity(workerId) }
                if (toUpsert.isNotEmpty()) repairPhotoDao.upsertAll(toUpsert)
            }
        }

        val filtered = applyFiltersAndSort(own, statusFilter, sort, search, priorityFilter)
        val startIdx = ((page - 1).coerceAtLeast(0)) * pageSize
        val pageItems = if (startIdx < filtered.size) {
            filtered.subList(startIdx, (startIdx + pageSize).coerceAtMost(filtered.size))
        } else {
            emptyList()
        }
        return ApiResult.Success(
            TaskFetchResult(
                data = WorkerTaskListResponse(
                    items = pageItems,
                    page = page,
                    pageSize = pageSize,
                    total = filtered.size,
                    hasMore = startIdx + pageSize < filtered.size,
                ),
            ),
        )
    }

    override suspend fun getTaskDetail(taskId: String): ApiResult<TaskFetchResult<WorkTaskDetail>> {
        ensureSeeded()
        val workerId = currentWorkerId()
        if (!networkUtils.isConnected()) {
            val cachedEntity = workTaskDao.getTaskById(taskId, workerId)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline and this task is not cached yet.")
            val cachedPhotos = repairPhotoDao.getPhotosForTask(taskId).map {
                with(WorkerEntityMappers) { it.toModel() }
            }
            val detail = with(WorkerEntityMappers) { cachedEntity.toDetail(moshi, cachedPhotos) }
            return ApiResult.Success(
                TaskFetchResult(
                    data = detail,
                    fromCache = true,
                    offlineMessage = "Offline — viewing cached task details.",
                ),
            )
        }

        delay(240L)
        val task = tasks[taskId]
            ?: return ApiResult.Error(ApiErrorType.UNKNOWN, "Task $taskId was not found.")
        if (task.assignedWorkerId != workerId) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This task is not assigned to your account.")
        }

        // Merge server photos with any locally queued offline photos so UI always reflects pending work.
        val localPhotos = repairPhotoDao.getPhotosForTask(taskId)
        val mergedPhotos = mergePhotos(workerId, taskId, photosMap[taskId].orEmpty(), localPhotos)
        val detail = WorkTaskDetail(
            task = task,
            updates = updatesMap[taskId].orEmpty().toList(),
            beforePhotos = mergedPhotos.filter { it.repairImageType == RepairImageType.BEFORE },
            afterPhotos = mergedPhotos.filter { it.repairImageType == RepairImageType.AFTER },
            report = reportsMap[taskId],
        )
        with(WorkerEntityMappers) {
            workTaskDao.upsert(task.toEntity(moshi, detail.updates, detail.report))
        }
        return ApiResult.Success(TaskFetchResult(detail))
    }

    override suspend fun startWork(taskId: String, remarks: String?): ApiResult<WorkTaskDetail> {
        ensureSeeded()
        val workerId = currentWorkerId()
        val task = tasks[taskId]
            ?: workTaskDao.getTaskById(taskId, workerId)?.let {
                with(WorkerEntityMappers) { it.toDetail(moshi, emptyList()).task }
            }
            ?: return ApiResult.Error(ApiErrorType.UNKNOWN, "Task not found.")

        if (task.assignedWorkerId != workerId) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "You can only update your own tasks.")
        }
        if (conflictTasks.remove(taskId)) {
            return ApiResult.Error(
                ApiErrorType.CONFLICT,
                "This task was updated or reassigned by the officer. Refreshing latest details.",
            )
        }
        if (!WorkerRules.isAllowedTransition(task.taskStatus, WorkTaskStatus.IN_PROGRESS)) {
            return ApiResult.Error(
                ApiErrorType.CONFLICT,
                "Cannot start work from status '${task.taskStatus.label}'.",
            )
        }

        // Update Room optimistically so offline field workers immediately see progress.
        val updatedTask = task.copy(status = WorkTaskStatus.IN_PROGRESS.apiValue)
        val newUpdate = WorkUpdate(
            id = "upd-${UUID.randomUUID().toString().take(8)}",
            taskId = taskId,
            status = WorkTaskStatus.IN_PROGRESS.apiValue,
            remarks = remarks?.trim()?.takeIf { it.isNotBlank() } ?: "Work started on site.",
            createdAt = WorkerRules.nowIsoTimestamp(),
        )
        val nextUpdates = (updatesMap[taskId].orEmpty() + newUpdate)

        if (!networkUtils.isConnected()) {
            with(WorkerEntityMappers) {
                workTaskDao.upsert(updatedTask.toEntity(moshi, nextUpdates, reportsMap[taskId]))
            }
            val payload = moshi.adapter(QueuedStartPayload::class.java)
                .toJson(QueuedStartPayload(remarks?.trim()))
            pendingSyncDao.enqueue(
                PendingSyncActionEntity(
                    taskId = taskId,
                    workerId = workerId,
                    actionType = WorkerSyncActionType.START_WORK,
                    payloadJson = payload,
                ),
            )
            triggerQueueSync()
            val photos = repairPhotoDao.getPhotosForTask(taskId).map {
                with(WorkerEntityMappers) { it.toModel() }
            }
            return ApiResult.Success(
                WorkTaskDetail(
                    task = updatedTask,
                    updates = nextUpdates,
                    beforePhotos = photos.filter { it.repairImageType == RepairImageType.BEFORE },
                    afterPhotos = photos.filter { it.repairImageType == RepairImageType.AFTER },
                    report = reportsMap[taskId],
                ),
            )
        }

        delay(450L)
        tasks[taskId] = updatedTask
        updatesMap[taskId] = nextUpdates.toMutableList()
        with(WorkerEntityMappers) {
            workTaskDao.upsert(updatedTask.toEntity(moshi, nextUpdates, reportsMap[taskId]))
        }
        val photos = photosMap[taskId].orEmpty()
        return ApiResult.Success(
            WorkTaskDetail(
                task = updatedTask,
                updates = nextUpdates,
                beforePhotos = photos.filter { it.repairImageType == RepairImageType.BEFORE },
                afterPhotos = photos.filter { it.repairImageType == RepairImageType.AFTER },
                report = reportsMap[taskId],
            ),
        )
    }

    override suspend fun addEvidencePhoto(
        taskId: String,
        imageType: RepairImageType,
        sourceFilePath: String,
        latitude: Double?,
        longitude: Double?,
        capturedAt: String,
        isFromGallery: Boolean,
    ): ApiResult<RepairPhoto> = withContext(Dispatchers.IO) {
        ensureSeeded()
        val workerId = currentWorkerId()
        val photoId = "rp-${UUID.randomUUID().toString().take(8)}"
        // Always copy into persistent filesDir so queued photos survive app kill & phone reboot.
        val persistentPath = WorkerEntityMappers.copyToPersistentStorage(context, sourceFilePath, photoId)
        val localUri = Uri.fromFile(File(persistentPath)).toString()

        val pendingPhoto = RepairPhoto(
            id = photoId,
            taskId = taskId,
            imageType = imageType.apiValue,
            url = localUri,
            localPath = persistentPath,
            capturedAt = capturedAt,
            latitude = latitude,
            longitude = longitude,
            isFromGallery = isFromGallery,
            syncState = if (networkUtils.isConnected()) SyncState.UPLOADING.apiValue else SyncState.PENDING_SYNC.apiValue,
        )
        with(WorkerEntityMappers) {
            repairPhotoDao.upsert(pendingPhoto.toEntity(workerId))
        }

        if (!networkUtils.isConnected()) {
            val payload = moshi.adapter(QueuedPhotoPayload::class.java).toJson(
                QueuedPhotoPayload(
                    photoId = photoId,
                    imageType = imageType.apiValue,
                    localPath = persistentPath,
                    latitude = latitude,
                    longitude = longitude,
                    capturedAt = capturedAt,
                    isFromGallery = isFromGallery,
                ),
            )
            pendingSyncDao.enqueue(
                PendingSyncActionEntity(
                    taskId = taskId,
                    workerId = workerId,
                    actionType = WorkerSyncActionType.UPLOAD_PHOTO,
                    payloadJson = payload,
                ),
            )
            triggerQueueSync()
            return@withContext ApiResult.Success(pendingPhoto.copy(syncState = SyncState.PENDING_SYNC.apiValue))
        }

        delay(550L)
        val synced = pendingPhoto.copy(syncState = SyncState.SYNCED.apiValue)
        photosMap.getOrPut(taskId) { mutableListOf() }.add(synced)
        repairPhotoDao.markPhotoSynced(photoId, SyncState.SYNCED.apiValue, synced.url)
        ApiResult.Success(synced)
    }

    override suspend fun removeEvidencePhoto(taskId: String, photoId: String): ApiResult<Unit> {
        ensureSeeded()
        photosMap[taskId]?.removeAll { it.id == photoId }
        repairPhotoDao.deleteById(photoId)
        pendingSyncDao.deletePhotoAction(taskId, photoId)
        return ApiResult.Success(Unit)
    }

    override suspend fun completeRepair(
        taskId: String,
        repairDescription: String,
        materialsUsed: String?,
        completionLatitude: Double?,
        completionLongitude: Double?,
        distanceFromSiteMeters: Double?,
    ): ApiResult<RepairReport> {
        ensureSeeded()
        val workerId = currentWorkerId()
        val task = tasks[taskId]
            ?: return ApiResult.Error(ApiErrorType.UNKNOWN, "Task not found.")
        if (task.assignedWorkerId != workerId) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "You can only complete your own tasks.")
        }
        if (conflictTasks.remove(taskId)) {
            return ApiResult.Error(
                ApiErrorType.CONFLICT,
                "This task was changed or reassigned by the officer. Latest data will reload.",
            )
        }

        val localEntities = repairPhotoDao.getPhotosForTask(taskId)
        val serverPhotos = photosMap[taskId].orEmpty()
        val serverIds = serverPhotos.map { it.id }.toSet()
        val localModels = localEntities.map { with(WorkerEntityMappers) { it.toModel() } }
        val localById = localModels.associateBy { it.id }
        val currentPhotos = serverPhotos.map { localById[it.id] ?: it } +
            localModels.filter { it.id !in serverIds }
        val before = currentPhotos.filter { it.repairImageType == RepairImageType.BEFORE }
        val after = currentPhotos.filter { it.repairImageType == RepairImageType.AFTER }

        if (!WorkerRules.canSubmitCompletion(task.taskStatus, before.size, after.size, repairDescription, confirmed = true)) {
            return ApiResult.Error(
                ApiErrorType.VALIDATION,
                "Add at least 1 before photo, 1 after photo, and a repair description of at least 10 characters.",
            )
        }

        val startedAt = updatesMap[taskId]?.firstOrNull {
            it.status == WorkTaskStatus.IN_PROGRESS.apiValue
        }?.createdAt
        val completedAt = WorkerRules.nowIsoTimestamp()
        val report = RepairReport(
            taskId = taskId,
            repairDescription = repairDescription.trim(),
            materialsUsed = materialsUsed?.trim()?.takeIf { it.isNotBlank() },
            workStartedAt = startedAt,
            workCompletedAt = completedAt,
            beforePhotos = before,
            afterPhotos = after,
            completionLatitude = completionLatitude,
            completionLongitude = completionLongitude,
            distanceFromSiteMeters = distanceFromSiteMeters,
        )
        val updatedTask = task.copy(
            status = WorkTaskStatus.REPAIRED.apiValue,
            reworkReason = null,
        )
        val updateEntry = WorkUpdate(
            id = "upd-${UUID.randomUUID().toString().take(8)}",
            taskId = taskId,
            status = WorkTaskStatus.REPAIRED.apiValue,
            remarks = "Repair submitted for officer verification.",
            createdAt = completedAt,
        )
        val nextUpdates = updatesMap[taskId].orEmpty() + updateEntry

        if (!networkUtils.isConnected()) {
            with(WorkerEntityMappers) {
                workTaskDao.upsert(updatedTask.toEntity(moshi, nextUpdates, report))
            }
            val payload = moshi.adapter(QueuedCompletePayload::class.java).toJson(
                QueuedCompletePayload(
                    repairDescription = repairDescription.trim(),
                    materialsUsed = materialsUsed?.trim()?.takeIf { it.isNotBlank() },
                    completionLatitude = completionLatitude,
                    completionLongitude = completionLongitude,
                    distanceFromSiteMeters = distanceFromSiteMeters,
                ),
            )
            pendingSyncDao.enqueue(
                PendingSyncActionEntity(
                    taskId = taskId,
                    workerId = workerId,
                    actionType = WorkerSyncActionType.COMPLETE_REPAIR,
                    payloadJson = payload,
                ),
            )
            triggerQueueSync()
            return ApiResult.Success(report)
        }

        delay(550L)
        tasks[taskId] = updatedTask
        updatesMap[taskId] = nextUpdates.toMutableList()
        reportsMap[taskId] = report
        with(WorkerEntityMappers) {
            workTaskDao.upsert(updatedTask.toEntity(moshi, nextUpdates, report))
        }
        return ApiResult.Success(report)
    }

    override suspend fun reportIssue(
        taskId: String,
        reason: WorkerIssueReason,
        remarks: String,
        photoFilePath: String?,
    ): ApiResult<WorkerIssueReport> {
        ensureSeeded()
        val workerId = currentWorkerId()
        val persistentPath = photoFilePath?.let {
            WorkerEntityMappers.copyToPersistentStorage(context, it, "issue_${UUID.randomUUID().toString().take(6)}")
        }
        val issue = WorkerIssueReport(
            id = "iss-${UUID.randomUUID().toString().take(8)}",
            taskId = taskId,
            reason = reason.label,
            remarks = remarks.trim(),
            photoUrl = persistentPath?.let { Uri.fromFile(File(it)).toString() },
            createdAt = WorkerRules.nowIsoTimestamp(),
        )

        if (!networkUtils.isConnected()) {
            val payload = moshi.adapter(QueuedIssuePayload::class.java).toJson(
                QueuedIssuePayload(reason.apiValue, remarks.trim(), persistentPath),
            )
            pendingSyncDao.enqueue(
                PendingSyncActionEntity(
                    taskId = taskId,
                    workerId = workerId,
                    actionType = WorkerSyncActionType.REPORT_ISSUE,
                    payloadJson = payload,
                ),
            )
            triggerQueueSync()
            return ApiResult.Success(issue)
        }

        delay(400L)
        // Important rule: reporting an issue does NOT change task status.
        issueReports.add(issue)
        updatesMap.getOrPut(taskId) { mutableListOf() }.add(
            WorkUpdate(
                id = "upd-${UUID.randomUUID().toString().take(8)}",
                taskId = taskId,
                status = tasks[taskId]?.status ?: WorkTaskStatus.IN_PROGRESS.apiValue,
                remarks = "Issue reported: ${reason.label} — ${remarks.trim()}",
                createdAt = issue.createdAt,
            ),
        )
        return ApiResult.Success(issue)
    }

    override suspend fun processQueuedAction(action: PendingSyncActionEntity): SyncAttemptResult {
        ensureSeeded()
        if (!networkUtils.isConnected()) return SyncAttemptResult.RETRY_LATER

        return when (action.actionType) {
            WorkerSyncActionType.START_WORK -> {
                val p = runCatching {
                    moshi.adapter(QueuedStartPayload::class.java).fromJson(action.payloadJson)
                }.getOrNull() ?: return SyncAttemptResult.PERMANENT_FAILURE
                val task = tasks[action.taskId] ?: return SyncAttemptResult.PERMANENT_FAILURE
                if (WorkerRules.isAllowedTransition(task.taskStatus, WorkTaskStatus.IN_PROGRESS)) {
                    tasks[action.taskId] = task.copy(status = WorkTaskStatus.IN_PROGRESS.apiValue)
                    updatesMap.getOrPut(action.taskId) { mutableListOf() }.add(
                        WorkUpdate(
                            id = "upd-sync-${action.queueId}",
                            taskId = action.taskId,
                            status = WorkTaskStatus.IN_PROGRESS.apiValue,
                            remarks = p.remarks ?: "Work started (synced from offline queue).",
                            createdAt = WorkerRules.nowIsoTimestamp(),
                        ),
                    )
                }
                SyncAttemptResult.SUCCEEDED
            }
            WorkerSyncActionType.UPLOAD_PHOTO -> {
                val p = runCatching {
                    moshi.adapter(QueuedPhotoPayload::class.java).fromJson(action.payloadJson)
                }.getOrNull() ?: return SyncAttemptResult.PERMANENT_FAILURE
                val uriStr = Uri.fromFile(File(p.localPath)).toString()
                val synced = RepairPhoto(
                    id = p.photoId,
                    taskId = action.taskId,
                    imageType = p.imageType,
                    url = uriStr,
                    localPath = p.localPath,
                    capturedAt = p.capturedAt,
                    latitude = p.latitude,
                    longitude = p.longitude,
                    isFromGallery = p.isFromGallery,
                    syncState = SyncState.SYNCED.apiValue,
                )
                photosMap.getOrPut(action.taskId) { mutableListOf() }.removeAll { it.id == p.photoId }
                photosMap.getOrPut(action.taskId) { mutableListOf() }.add(synced)
                repairPhotoDao.markPhotoSynced(p.photoId, SyncState.SYNCED.apiValue, uriStr)
                SyncAttemptResult.SUCCEEDED
            }
            WorkerSyncActionType.COMPLETE_REPAIR -> {
                val p = runCatching {
                    moshi.adapter(QueuedCompletePayload::class.java).fromJson(action.payloadJson)
                }.getOrNull() ?: return SyncAttemptResult.PERMANENT_FAILURE
                val task = tasks[action.taskId] ?: return SyncAttemptResult.PERMANENT_FAILURE
                if (!WorkerRules.isAllowedTransition(task.taskStatus, WorkTaskStatus.REPAIRED)) {
                    return SyncAttemptResult.PERMANENT_FAILURE
                }
                val photos = repairPhotoDao.getPhotosForTask(action.taskId).map {
                    with(WorkerEntityMappers) { it.toModel() }
                }
                val report = RepairReport(
                    taskId = action.taskId,
                    repairDescription = p.repairDescription,
                    materialsUsed = p.materialsUsed,
                    workCompletedAt = WorkerRules.nowIsoTimestamp(),
                    beforePhotos = photos.filter { it.repairImageType == RepairImageType.BEFORE },
                    afterPhotos = photos.filter { it.repairImageType == RepairImageType.AFTER },
                    completionLatitude = p.completionLatitude,
                    completionLongitude = p.completionLongitude,
                    distanceFromSiteMeters = p.distanceFromSiteMeters,
                )
                tasks[action.taskId] = task.copy(status = WorkTaskStatus.REPAIRED.apiValue, reworkReason = null)
                reportsMap[action.taskId] = report
                SyncAttemptResult.SUCCEEDED
            }
            WorkerSyncActionType.REPORT_ISSUE -> {
                val p = runCatching {
                    moshi.adapter(QueuedIssuePayload::class.java).fromJson(action.payloadJson)
                }.getOrNull() ?: return SyncAttemptResult.PERMANENT_FAILURE
                issueReports.add(
                    WorkerIssueReport(
                        id = "iss-sync-${action.queueId}",
                        taskId = action.taskId,
                        reason = p.reason,
                        remarks = p.remarks,
                        photoUrl = p.photoPath?.let { Uri.fromFile(File(it)).toString() },
                        createdAt = WorkerRules.nowIsoTimestamp(),
                    ),
                )
                SyncAttemptResult.SUCCEEDED
            }
            else -> SyncAttemptResult.PERMANENT_FAILURE
        }
    }

    override fun triggerQueueSync() {
        WorkerSyncWorker.enqueueSync(context)
    }

    override suspend fun hasUnsyncedUploads(workerId: String): Boolean =
        pendingSyncDao.countPendingForWorker(workerId) > 0

    override suspend fun clearWorkerCache() {
        workTaskDao.clearAll()
        repairPhotoDao.clearAll()
        pendingSyncDao.clearAll()
    }

    override suspend fun simulateConflictOnNextAction(taskId: String) {
        conflictTasks.add(taskId)
    }

    private fun computeSummary(list: List<WorkTask>): WorkerSummary {
        val now = System.currentTimeMillis()
        var newCount = 0
        var inProgressCount = 0
        var completedToday = 0
        var overdue = 0
        for (task in list) {
            when (task.taskStatus) {
                WorkTaskStatus.WORK_ASSIGNED -> newCount++
                WorkTaskStatus.IN_PROGRESS, WorkTaskStatus.REJECTED_BY_OFFICER -> inProgressCount++
                WorkTaskStatus.REPAIRED, WorkTaskStatus.CLOSED -> {
                    val completedAt = reportsMap[task.id]?.workCompletedAt
                    if (completedAt != null && WorkerRules.isDueToday(completedAt, now)) {
                        completedToday++
                    }
                }
            }
            if (WorkerRules.isTaskOverdue(task.deadline, task.taskStatus, now)) {
                overdue++
            }
        }
        return WorkerSummary(newCount, inProgressCount, completedToday, overdue)
    }

    private fun applyFiltersAndSort(
        list: List<WorkTask>,
        statusFilter: String?,
        sort: TaskSortOption,
        search: String?,
        priorityFilter: String?,
    ): List<WorkTask> {
        var result = list
        if (!statusFilter.isNullOrBlank()) {
            val allowed = statusFilter.split(",").map { it.trim().lowercase(Locale.US) }.toSet()
            result = result.filter { it.status.lowercase(Locale.US) in allowed }
        }
        if (!priorityFilter.isNullOrBlank()) {
            result = result.filter { it.priority.equals(priorityFilter, ignoreCase = true) }
        }
        if (!search.isNullOrBlank()) {
            val q = search.trim().lowercase(Locale.US)
            result = result.filter {
                it.complaintCode.lowercase(Locale.US).contains(q) ||
                    it.id.lowercase(Locale.US).contains(q) ||
                    it.area.lowercase(Locale.US).contains(q) ||
                    it.title.lowercase(Locale.US).contains(q)
            }
        }
        return when (sort) {
            TaskSortOption.DEADLINE -> result.sortedBy {
                WorkerRules.parseDeadlineMillis(it.deadline) ?: Long.MAX_VALUE
            }
            TaskSortOption.PRIORITY -> result.sortedWith(
                compareBy<WorkTask> { it.taskPriority?.sortOrder ?: 99 }
                    .thenBy { WorkerRules.parseDeadlineMillis(it.deadline) ?: Long.MAX_VALUE },
            )
        }
    }

    private suspend fun mergePhotos(
        workerId: String,
        taskId: String,
        serverPhotos: List<RepairPhoto>,
        localEntities: List<RepairPhotoEntity>,
    ): List<RepairPhoto> {
        val localPending = localEntities.filter {
            it.syncState != SyncState.SYNCED.apiValue
        }.map { with(WorkerEntityMappers) { it.toModel() } }
        val serverIds = serverPhotos.map { it.id }.toSet()
        val combined = serverPhotos + localPending.filter { it.id !in serverIds }
        if (serverPhotos.isNotEmpty()) {
            val syncedToSave = serverPhotos.filter { s ->
                localEntities.firstOrNull { it.id == s.id }?.syncState != SyncState.PENDING_SYNC.apiValue
            }.map { with(WorkerEntityMappers) { it.toEntity(workerId) } }
            if (syncedToSave.isNotEmpty()) repairPhotoDao.upsertAll(syncedToSave)
        }
        return combined
    }

    private fun isoOffsetHours(hoursOffset: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, hoursOffset) }
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(cal.timeInMillis))
    }
}
