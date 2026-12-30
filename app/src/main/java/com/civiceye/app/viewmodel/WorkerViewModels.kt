package com.civiceye.app.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.RepairImageType
import com.civiceye.app.data.models.RepairPhoto
import com.civiceye.app.data.models.RepairReport
import com.civiceye.app.data.models.TaskPriority
import com.civiceye.app.data.models.TaskSortOption
import com.civiceye.app.data.models.WorkTask
import com.civiceye.app.data.models.WorkTaskDetail
import com.civiceye.app.data.models.WorkTaskStatus
import com.civiceye.app.data.models.WorkerIssueReason
import com.civiceye.app.data.models.WorkerSummary
import com.civiceye.app.data.repository.AiRepository
import com.civiceye.app.data.repository.WorkerRepository
import com.civiceye.app.utils.CompressionResult
import com.civiceye.app.utils.GpsResult
import com.civiceye.app.utils.ImageCompressor
import com.civiceye.app.utils.LocationHelper
import com.civiceye.app.utils.WorkerRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

// =============================================================================
// 1. Worker Home ViewModel
// =============================================================================

data class WorkerHomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val summary: WorkerSummary = WorkerSummary(),
    val todaysTasks: List<WorkTask> = emptyList(),
    val pendingSyncCount: Int = 0,
    val pendingTaskIds: Set<String> = emptySet(),
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class WorkerHomeViewModel @Inject constructor(
    private val workerRepository: WorkerRepository,
    private val tokenStorage: SecureTokenStorage,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkerHomeUiState())
    val uiState: StateFlow<WorkerHomeUiState> = _uiState.asStateFlow()

    private var boundWorkerId: String? = null
    private var pendingCountJob: Job? = null
    private var pendingIdsJob: Job? = null

    init {
        bindToCurrentWorker()
    }

    /**
     * Re-binds the Room pending-sync observers strictly to the active worker account.
     * Needed because [WorkerHomeViewModel] is scoped to the root NavGraph and may be
     * created while logged out or switching from another role account.
     */
    fun bindToCurrentWorker() {
        viewModelScope.launch {
            val workerId = tokenStorage.getUser()?.id
            if (workerId.isNullOrBlank()) {
                boundWorkerId = null
                pendingCountJob?.cancel()
                pendingIdsJob?.cancel()
                pendingCountJob = null
                pendingIdsJob = null
                _uiState.value = WorkerHomeUiState(isLoading = false)
                return@launch
            }
            if (boundWorkerId == workerId && pendingCountJob?.isActive == true) {
                return@launch
            }
            boundWorkerId = workerId
            pendingCountJob?.cancel()
            pendingIdsJob?.cancel()
            pendingCountJob = viewModelScope.launch {
                workerRepository.observePendingSyncCount(workerId).collectLatest { count ->
                    _uiState.update { it.copy(pendingSyncCount = count) }
                }
            }
            pendingIdsJob = viewModelScope.launch {
                workerRepository.observePendingTaskIds(workerId).collectLatest { ids ->
                    _uiState.update { it.copy(pendingTaskIds = ids) }
                }
            }
            loadHome()
        }
    }

    fun loadHome(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.todaysTasks.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null,
                )
            }
            val summaryRes = workerRepository.getSummary()
            val tasksRes = workerRepository.getTasks(sort = TaskSortOption.DEADLINE, page = 1, pageSize = 50)
            val now = System.currentTimeMillis()

            val summary = (summaryRes as? ApiResult.Success)?.data?.data ?: _uiState.value.summary
            val offlineMsg = (summaryRes as? ApiResult.Success)?.data?.offlineMessage
                ?: (tasksRes as? ApiResult.Success)?.data?.offlineMessage

            val todays = when (tasksRes) {
                is ApiResult.Success -> {
                    tasksRes.data.data.items.filter { task ->
                        task.taskStatus.isActive &&
                            (WorkerRules.isDueToday(task.deadline, now) ||
                                WorkerRules.isTaskOverdue(task.deadline, task.taskStatus, now))
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(errorMessage = tasksRes.message) }
                    _uiState.value.todaysTasks
                }
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    summary = summary,
                    todaysTasks = todays,
                    offlineBanner = offlineMsg,
                )
            }
        }
    }

    fun triggerSync() {
        workerRepository.triggerQueueSync()
        loadHome(isRefresh = true)
    }

    fun clearWorkerCacheThen(onComplete: () -> Unit) {
        viewModelScope.launch {
            workerRepository.clearWorkerCache()
            onComplete()
        }
    }
}

// =============================================================================
// 2. Assigned Tasks & Work History ViewModel
// =============================================================================

enum class AssignedTasksTab(val label: String, val statusFilter: String) {
    NEW("New", "work_assigned"),
    IN_PROGRESS("In Progress", "in_progress,rejected_by_officer"),
    COMPLETED("Completed", "repaired,closed"),
}

data class AssignedTasksUiState(
    val selectedTab: AssignedTasksTab = AssignedTasksTab.NEW,
    val searchQuery: String = "",
    val priorityFilter: TaskPriority? = null,
    val sortOption: TaskSortOption = TaskSortOption.DEADLINE,
    val items: List<WorkTask> = emptyList(),
    val pendingTaskIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AssignedTasksViewModel @Inject constructor(
    private val workerRepository: WorkerRepository,
    private val tokenStorage: SecureTokenStorage,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AssignedTasksUiState())
    val uiState: StateFlow<AssignedTasksUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val workerId = tokenStorage.getUser()?.id
            if (!workerId.isNullOrBlank()) {
                workerRepository.observePendingTaskIds(workerId).collectLatest { ids ->
                    _uiState.update { it.copy(pendingTaskIds = ids) }
                }
            }
        }
    }

    fun selectTab(tab: AssignedTasksTab) {
        if (_uiState.value.selectedTab == tab) return
        _uiState.update { it.copy(selectedTab = tab) }
        loadTasks()
    }

    fun onSearchChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadTasks()
    }

    fun onPriorityFilterChange(priority: TaskPriority?) {
        _uiState.update { it.copy(priorityFilter = priority) }
        loadTasks()
    }

    fun onSortChange(sort: TaskSortOption) {
        _uiState.update { it.copy(sortOption = sort) }
        loadTasks()
    }

    fun loadTasks(isRefresh: Boolean = false, forcedStatusFilter: String? = null) {
        viewModelScope.launch {
            val s = _uiState.value
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.items.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null,
                )
            }
            when (
                val res = workerRepository.getTasks(
                    statusFilter = forcedStatusFilter ?: s.selectedTab.statusFilter,
                    sort = s.sortOption,
                    search = s.searchQuery.takeIf { it.isNotBlank() },
                    priorityFilter = s.priorityFilter?.apiValue,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            items = res.data.data.items,
                            offlineBanner = res.data.offlineMessage,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = res.message,
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// 3. Task Details + Start Work + Evidence + Complete Repair + Location + Issue
// =============================================================================

data class TaskDetailUiState(
    val isLoading: Boolean = true,
    val detail: WorkTaskDetail? = null,
    val aiResult: AiResult? = null,
    val hasPendingSync: Boolean = false,
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val showSafetyReminder: Boolean = true,
    // Start Work dialog (Screen 5)
    val showStartDialog: Boolean = false,
    val startRemarks: String = "",
    val isStartingWork: Boolean = false,
    // Evidence upload (Screen 6)
    val isCompressingPhoto: Boolean = false,
    val photoError: String? = null,
    // Complete Repair (Screen 7)
    val repairDescription: String = "",
    val materialsUsed: String = "",
    val confirmCompleted: Boolean = false,
    val workerLat: Double? = null,
    val workerLng: Double? = null,
    val distanceFromSiteMeters: Double? = null,
    val isFetchingLocation: Boolean = false,
    val gpsDisabled: Boolean = false,
    val showFarFromSiteWarning: Boolean = false,
    val isSubmittingCompletion: Boolean = false,
    val completedReport: RepairReport? = null,
    // Report Issue (Screen 8)
    val issueReason: WorkerIssueReason = WorkerIssueReason.CANNOT_ACCESS_LOCATION,
    val issueRemarks: String = "",
    val issuePhoto: LocalPhotoItem? = null,
    val isSubmittingIssue: Boolean = false,
    val issueSubmittedMessage: String? = null,
)

@HiltViewModel
class TaskDetailViewModel @Inject constructor(
    private val workerRepository: WorkerRepository,
    private val aiRepository: AiRepository,
    private val imageCompressor: ImageCompressor,
    private val locationHelper: LocationHelper,
    private val tokenStorage: SecureTokenStorage,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaskDetailUiState())
    val uiState: StateFlow<TaskDetailUiState> = _uiState.asStateFlow()

    private var activeTaskId: String? = null

    fun loadTask(taskId: String) {
        val changed = activeTaskId != taskId
        activeTaskId = taskId
        if (changed) {
            _uiState.value = TaskDetailUiState(isLoading = true)
            observeTaskPhotosAndSync(taskId)
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.detail == null, errorMessage = null) }
            when (val res = workerRepository.getTaskDetail(taskId)) {
                is ApiResult.Success -> {
                    val detail = res.data.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            detail = detail,
                            offlineBanner = res.data.offlineMessage,
                            showSafetyReminder = it.showSafetyReminder && WorkerRules.isRoadWorkCategory(detail.task.category),
                        )
                    }
                    loadReadOnlyAiSummary(detail.task.complaintCode)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = res.message)
                    }
                }
            }
        }
    }

    private fun observeTaskPhotosAndSync(taskId: String) {
        viewModelScope.launch {
            val workerId = tokenStorage.getUser()?.id
            if (!workerId.isNullOrBlank()) {
                workerRepository.observePendingTaskIds(workerId).collectLatest { ids ->
                    _uiState.update { it.copy(hasPendingSync = taskId in ids) }
                }
            }
        }
        viewModelScope.launch {
            workerRepository.observePhotosForTask(taskId).collectLatest { photos ->
                _uiState.update { state ->
                    val current = state.detail ?: return@update state
                    state.copy(
                        detail = current.copy(
                            beforePhotos = photos.filter { it.repairImageType == RepairImageType.BEFORE },
                            afterPhotos = photos.filter { it.repairImageType == RepairImageType.AFTER },
                        ),
                    )
                }
            }
        }
    }

    private fun loadReadOnlyAiSummary(complaintCode: String) {
        viewModelScope.launch {
            when (val res = aiRepository.getAiResult(complaintCode)) {
                is ApiResult.Success -> _uiState.update { it.copy(aiResult = res.data) }
                is ApiResult.Error -> Unit // Read-only summary is non-blocking on worker screen
            }
        }
    }

    fun dismissSafetyReminder() = _uiState.update { it.copy(showSafetyReminder = false) }
    fun clearMessages() = _uiState.update { it.copy(infoMessage = null, errorMessage = null, photoError = null) }

    // ---- Screen 5: Start Work ----
    fun openStartDialog() = _uiState.update { it.copy(showStartDialog = true, startRemarks = "") }
    fun dismissStartDialog() = _uiState.update { it.copy(showStartDialog = false) }
    fun onStartRemarksChange(value: String) = _uiState.update { it.copy(startRemarks = value) }

    fun confirmStartWork() {
        val taskId = activeTaskId ?: return
        if (_uiState.value.isStartingWork) return // double-submit guard
        viewModelScope.launch {
            _uiState.update { it.copy(isStartingWork = true, errorMessage = null) }
            when (val res = workerRepository.startWork(taskId, _uiState.value.startRemarks)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isStartingWork = false,
                            showStartDialog = false,
                            detail = res.data,
                            infoMessage = "Work started and timestamp saved.",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isStartingWork = false,
                            showStartDialog = false,
                            errorMessage = res.message,
                        )
                    }
                    if (res.type == ApiErrorType.CONFLICT) loadTask(taskId)
                }
            }
        }
    }

    // ---- Screen 6: Upload Repair Evidence ----
    fun createTempCameraFile(): File = imageCompressor.createTempCameraFile()

    fun addEvidencePhoto(
        uri: Uri,
        imageType: RepairImageType,
        isFromGallery: Boolean,
    ) {
        val taskId = activeTaskId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isCompressingPhoto = true, photoError = null) }
            val compression = imageCompressor.compressFromUri(uri)
            when (compression) {
                is CompressionResult.Error -> {
                    _uiState.update { it.copy(isCompressingPhoto = false, photoError = compression.message) }
                }
                is CompressionResult.Success -> {
                    val path = compression.photo.filePath.orEmpty()
                    val lat = _uiState.value.workerLat
                    val lng = _uiState.value.workerLng
                    when (
                        val res = workerRepository.addEvidencePhoto(
                            taskId = taskId,
                            imageType = imageType,
                            sourceFilePath = path,
                            latitude = lat,
                            longitude = lng,
                            capturedAt = WorkerRules.nowIsoTimestamp(),
                            isFromGallery = isFromGallery,
                        )
                    ) {
                        is ApiResult.Success -> {
                            _uiState.update {
                                it.copy(
                                    isCompressingPhoto = false,
                                    infoMessage = "${imageType.label} photo saved (${res.data.syncStatus.label}).",
                                )
                            }
                        }
                        is ApiResult.Error -> {
                            _uiState.update { it.copy(isCompressingPhoto = false, photoError = res.message) }
                        }
                    }
                }
            }
        }
    }

    fun removeEvidencePhoto(photo: RepairPhoto) {
        val taskId = activeTaskId ?: return
        viewModelScope.launch {
            workerRepository.removeEvidencePhoto(taskId, photo.id)
        }
    }

    // ---- Screen 4 & 7: GPS Location Check ----
    fun fetchWorkerLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingLocation = true, gpsDisabled = false, errorMessage = null) }
            when (val gps = locationHelper.fetchCurrentLocation()) {
                is GpsResult.Success -> {
                    val site = _uiState.value.detail?.task
                    val dist = if (site != null) {
                        WorkerRules.checkSiteDistance(gps.latitude, gps.longitude, site.latitude, site.longitude).distanceMeters
                    } else null
                    _uiState.update {
                        it.copy(
                            isFetchingLocation = false,
                            workerLat = gps.latitude,
                            workerLng = gps.longitude,
                            distanceFromSiteMeters = dist,
                        )
                    }
                }
                is GpsResult.GpsDisabled -> {
                    _uiState.update { it.copy(isFetchingLocation = false, gpsDisabled = true) }
                }
                is GpsResult.Error -> {
                    _uiState.update { it.copy(isFetchingLocation = false, errorMessage = gps.message) }
                }
            }
        }
    }

    // ---- Screen 7: Complete Repair ----
    fun onRepairDescriptionChange(value: String) = _uiState.update { it.copy(repairDescription = value) }
    fun onMaterialsUsedChange(value: String) = _uiState.update { it.copy(materialsUsed = value) }
    fun onConfirmCompletedChange(checked: Boolean) = _uiState.update { it.copy(confirmCompleted = checked) }
    fun dismissFarWarning() = _uiState.update { it.copy(showFarFromSiteWarning = false) }

    fun attemptCompleteRepair() {
        val s = _uiState.value
        val detail = s.detail ?: return
        if (s.isSubmittingCompletion) return
        if (!WorkerRules.canSubmitCompletion(
                status = detail.task.taskStatus,
                beforePhotoCount = detail.beforePhotos.size,
                afterPhotoCount = detail.afterPhotos.size,
                description = s.repairDescription,
                confirmed = s.confirmCompleted,
            )
        ) {
            _uiState.update {
                it.copy(errorMessage = "Add at least 1 before and 1 after photo, a 10+ character description, and check the confirmation box.")
            }
            return
        }

        // Check Haversine distance if we have worker GPS coordinates.
        if (s.workerLat != null && s.workerLng != null) {
            val check = WorkerRules.checkSiteDistance(s.workerLat, s.workerLng, detail.task.latitude, detail.task.longitude)
            _uiState.update { it.copy(distanceFromSiteMeters = check.distanceMeters) }
            if (check.isFarFromSite) {
                _uiState.update { it.copy(showFarFromSiteWarning = true) }
                return
            }
        }
        submitCompletionConfirmed()
    }

    fun submitCompletionConfirmed() {
        val taskId = activeTaskId ?: return
        val s = _uiState.value
        if (s.isSubmittingCompletion) return // double-submit guard
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmittingCompletion = true,
                    showFarFromSiteWarning = false,
                    errorMessage = null,
                )
            }
            when (
                val res = workerRepository.completeRepair(
                    taskId = taskId,
                    repairDescription = s.repairDescription,
                    materialsUsed = s.materialsUsed,
                    completionLatitude = s.workerLat,
                    completionLongitude = s.workerLng,
                    distanceFromSiteMeters = s.distanceFromSiteMeters,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingCompletion = false,
                            completedReport = res.data,
                            infoMessage = "Repair report submitted for officer verification.",
                        )
                    }
                    loadTask(taskId)
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isSubmittingCompletion = false, errorMessage = res.message) }
                    if (res.type == ApiErrorType.CONFLICT) loadTask(taskId)
                }
            }
        }
    }

    // ---- Screen 8: Report Issue ----
    fun onIssueReasonChange(reason: WorkerIssueReason) = _uiState.update { it.copy(issueReason = reason) }
    fun onIssueRemarksChange(value: String) = _uiState.update { it.copy(issueRemarks = value) }
    fun removeIssuePhoto() = _uiState.update { it.copy(issuePhoto = null) }

    fun attachIssuePhoto(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCompressingPhoto = true, photoError = null) }
            when (val res = imageCompressor.compressFromUri(uri)) {
                is CompressionResult.Success -> _uiState.update { it.copy(isCompressingPhoto = false, issuePhoto = res.photo) }
                is CompressionResult.Error -> _uiState.update { it.copy(isCompressingPhoto = false, photoError = res.message) }
            }
        }
    }

    fun submitIssueReport() {
        val taskId = activeTaskId ?: return
        val s = _uiState.value
        if (s.isSubmittingIssue) return
        if (s.issueRemarks.trim().length < 5) {
            _uiState.update { it.copy(errorMessage = "Please enter at least a short remark describing the issue.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingIssue = true, errorMessage = null) }
            when (
                val res = workerRepository.reportIssue(
                    taskId = taskId,
                    reason = s.issueReason,
                    remarks = s.issueRemarks,
                    photoFilePath = s.issuePhoto?.filePath,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingIssue = false,
                            issueSubmittedMessage = "Issue reported to officer. Task status remains unchanged.",
                            issueRemarks = "",
                            issuePhoto = null,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isSubmittingIssue = false, errorMessage = res.message) }
                }
            }
        }
    }

    /** Debug helper for verifying 409 officer-reassignment conflict handling without crashing. */
    fun simulateOfficerConflict() {
        val taskId = activeTaskId ?: return
        viewModelScope.launch {
            workerRepository.simulateConflictOnNextAction(taskId)
            _uiState.update { it.copy(infoMessage = "Conflict armed: next Start or Complete will simulate officer reassignment.") }
        }
    }
}
