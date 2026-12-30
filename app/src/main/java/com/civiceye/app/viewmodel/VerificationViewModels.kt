package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ChecklistItem
import com.civiceye.app.data.models.CitizenConfirmAnswer
import com.civiceye.app.data.models.CitizenConfirmation
import com.civiceye.app.data.models.CitizenRepairResponse
import com.civiceye.app.data.models.VerificationConfig
import com.civiceye.app.data.models.VerificationDashboardStats
import com.civiceye.app.data.models.VerificationDetailResponse
import com.civiceye.app.data.models.VerificationQueueItem
import com.civiceye.app.data.repository.VerificationQueueFilters
import com.civiceye.app.data.repository.VerificationRepository
import com.civiceye.app.utils.VerificationRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

// ---- Screen 1: Officer Verification Queue & Graph-scoped Stats ----

data class VerificationQueueUiState(
    val isLoading: Boolean = false,
    val items: List<VerificationQueueItem> = emptyList(),
    val filters: VerificationQueueFilters = VerificationQueueFilters(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val total: Int = 0,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val errorMessage: String? = null,
    val dashboardStats: VerificationDashboardStats = VerificationDashboardStats(),
    val workerOutcomeMap: Map<String, String> = emptyMap(),
)

@HiltViewModel
class VerificationQueueViewModel @Inject constructor(
    private val repository: VerificationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VerificationQueueUiState())
    val uiState: StateFlow<VerificationQueueUiState> = _uiState.asStateFlow()

    fun refreshStats() {
        viewModelScope.launch {
            val stats = repository.getDashboardStats()
            val outcomes = repository.getWorkerOutcomeMap()
            _uiState.update { it.copy(dashboardStats = stats, workerOutcomeMap = outcomes) }
        }
    }

    fun loadQueue(resetPage: Boolean = true) {
        viewModelScope.launch {
            val nextPage = if (resetPage) 1 else _uiState.value.page + 1
            val currentFilters = _uiState.value.filters
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getVerificationQueue(currentFilters, page = nextPage, pageSize = 12)) {
                is ApiResult.Success -> {
                    val fetch = res.data
                    val q = fetch.data
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            items = if (resetPage) q.items else (state.items + q.items).distinctBy { it.complaintId },
                            page = q.page,
                            hasMore = q.hasMore,
                            total = q.total,
                            fromCache = fetch.fromCache,
                            offlineMessage = fetch.offlineMessage,
                            dashboardStats = VerificationDashboardStats(
                                waitingForVerification = q.waitingCount,
                                reopenedAfterClose = q.reopenedAfterCloseCount,
                                avgVerifyHours = q.avgVerifyHours,
                            ),
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun updateFilters(filters: VerificationQueueFilters) {
        _uiState.update { it.copy(filters = filters) }
        loadQueue(resetPage = true)
    }

    fun resetFilters() = updateFilters(VerificationQueueFilters())

    fun clearCacheThen(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.clearCache()
            _uiState.value = VerificationQueueUiState()
            onDone()
        }
    }
}

// ---- Screen 2 & 3: Repair Verification Detail ----

data class RepairVerificationUiState(
    val isLoading: Boolean = false,
    val detail: VerificationDetailResponse? = null,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val sliderPosition: Float = 0.5f,
    val checklist: List<ChecklistItem> = VerificationRules.defaultChecklist(),
    val markSiteInspection: Boolean = false,
    val isRerunningAi: Boolean = false,
    val isSubmitting: Boolean = false,
    val actionSuccess: String? = null,
    val errorMessage: String? = null,
    val conflictDetected: Boolean = false,
)

@HiltViewModel
class RepairVerificationViewModel @Inject constructor(
    private val repository: VerificationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RepairVerificationUiState())
    val uiState: StateFlow<RepairVerificationUiState> = _uiState.asStateFlow()

    private var loadedComplaintId: String? = null

    fun load(complaintId: String, forceReload: Boolean = false) {
        if (!forceReload && loadedComplaintId == complaintId && _uiState.value.detail != null) return
        loadedComplaintId = complaintId
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, conflictDetected = false) }
            when (val res = repository.getVerificationDetail(complaintId)) {
                is ApiResult.Success -> {
                    val fetch = res.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            detail = fetch.data,
                            fromCache = fetch.fromCache,
                            offlineMessage = fetch.offlineMessage,
                            markSiteInspection = fetch.data.siteInspectionMarked,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun updateSliderPosition(value: Float) {
        _uiState.update { it.copy(sliderPosition = value.coerceIn(0.05f, 0.95f)) }
    }

    fun toggleChecklist(key: String) {
        _uiState.update { state ->
            state.copy(
                checklist = state.checklist.map {
                    if (it.key == key) it.copy(checked = !it.checked) else it
                },
            )
        }
    }

    fun toggleSiteInspection(checked: Boolean) {
        _uiState.update { it.copy(markSiteInspection = checked) }
    }

    fun rerunAi() {
        val id = _uiState.value.detail?.complaintId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRerunningAi = true, errorMessage = null) }
            when (val res = repository.rerunAiVerification(id)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isRerunningAi = false,
                            detail = state.detail?.copy(aiVerification = res.data),
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isRerunningAi = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun verifyAndClose(officerCheckedPhotos: Boolean, remarks: String, onSuccess: () -> Unit) {
        val detail = _uiState.value.detail ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (
                val res = repository.verifyRepair(
                    complaintId = detail.complaintId,
                    checklist = _uiState.value.checklist,
                    remarks = remarks,
                    markSiteInspection = _uiState.value.markSiteInspection,
                    officerCheckedPhotos = officerCheckedPhotos,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(isSubmitting = false, actionSuccess = "Complaint verified and closed.")
                    }
                    onSuccess()
                }
                is ApiResult.Error -> {
                    val isConflict = res.type == ApiErrorType.CONFLICT
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = res.message,
                            conflictDetected = isConflict,
                        )
                    }
                    if (isConflict) load(detail.complaintId, forceReload = true)
                }
            }
        }
    }

    fun simulateConflict() {
        val id = _uiState.value.detail?.complaintId ?: return
        viewModelScope.launch { repository.simulateConflictOnNextAction(id) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(errorMessage = null, actionSuccess = null) }
    }
}

// ---- Screen 4: Rework Form ----

data class ReworkUiState(
    val reason: String = "",
    val photoPath: String? = null,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class ReworkViewModel @Inject constructor(
    private val repository: VerificationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReworkUiState())
    val uiState: StateFlow<ReworkUiState> = _uiState.asStateFlow()

    fun updateReason(text: String) {
        _uiState.update { it.copy(reason = text, errorMessage = null) }
    }

    fun setPhotoPath(path: String?) {
        _uiState.update { it.copy(photoPath = path) }
    }

    fun submit(complaintId: String, onSuccess: () -> Unit) {
        val current = _uiState.value
        VerificationRules.validateReworkReason(current.reason)?.let { msg ->
            _uiState.update { it.copy(errorMessage = msg) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val photo = current.photoPath?.let { File(it) }
            when (val res = repository.sendBackForRework(complaintId, current.reason, photo)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSubmitting = false) }
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            }
        }
    }
}

// ---- Screen 6: Citizen Confirm / Dispute Repair ----

data class CitizenRepairUiState(
    val isLoading: Boolean = false,
    val repair: CitizenRepairResponse? = null,
    val answer: CitizenConfirmAnswer? = null,
    val note: String = "",
    val photoPaths: List<String> = emptyList(),
    val isSubmitting: Boolean = false,
    val submitted: CitizenConfirmation? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class CitizenRepairViewModel @Inject constructor(
    private val repository: VerificationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CitizenRepairUiState())
    val uiState: StateFlow<CitizenRepairUiState> = _uiState.asStateFlow()

    fun load(complaintId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getCitizenRepairView(complaintId)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, repair = res.data.data) }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun selectAnswer(answer: CitizenConfirmAnswer) {
        _uiState.update { it.copy(answer = answer, errorMessage = null) }
    }

    fun updateNote(text: String) {
        _uiState.update { it.copy(note = text, errorMessage = null) }
    }

    fun addPhoto(path: String) {
        _uiState.update { state ->
            if (state.photoPaths.size >= VerificationRules.MAX_CONFIRM_PHOTOS) state
            else state.copy(photoPaths = (state.photoPaths + path).distinct())
        }
    }

    fun removePhoto(path: String) {
        _uiState.update { state -> state.copy(photoPaths = state.photoPaths - path) }
    }

    fun submit(complaintId: String, onDone: (CitizenConfirmation) -> Unit) {
        val s = _uiState.value
        val selected = s.answer ?: run {
            _uiState.update { it.copy(errorMessage = "Please select Yes or No.") }
            return
        }
        if (selected == CitizenConfirmAnswer.NOT_FIXED) {
            VerificationRules.validateDisputeNote(s.note)?.let { msg ->
                _uiState.update { it.copy(errorMessage = msg) }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val files = s.photoPaths.map { File(it) }
            when (val res = repository.submitCitizenConfirmation(complaintId, selected, s.note, files)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSubmitting = false, submitted = res.data) }
                    onDone(res.data)
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            }
        }
    }
}

// ---- Screen 8: Admin Verification Settings ----

data class AdminVerificationSettingsUiState(
    val isLoading: Boolean = false,
    val config: VerificationConfig = VerificationRules.defaultConfig(),
    val radiusText: String = "100",
    val windowDaysText: String = "15",
    val minConfidenceText: String = "0.55",
    val isSaving: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminVerificationSettingsViewModel @Inject constructor(
    private val repository: VerificationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminVerificationSettingsUiState())
    val uiState: StateFlow<AdminVerificationSettingsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, message = null) }
            when (val res = repository.getVerificationConfig()) {
                is ApiResult.Success -> {
                    val c = res.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            config = c,
                            radiusText = c.locationRadiusM.toString(),
                            windowDaysText = c.confirmWindowDays.toString(),
                            minConfidenceText = c.minAiConfidence.toString(),
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun updateRadius(text: String) = _uiState.update { it.copy(radiusText = text, message = null, errorMessage = null) }
    fun updateWindowDays(text: String) = _uiState.update { it.copy(windowDaysText = text, message = null, errorMessage = null) }
    fun updateMinConfidence(text: String) = _uiState.update { it.copy(minConfidenceText = text, message = null, errorMessage = null) }

    fun resetToDefaults() {
        val d = VerificationRules.defaultConfig()
        _uiState.update {
            it.copy(
                radiusText = d.locationRadiusM.toString(),
                windowDaysText = d.confirmWindowDays.toString(),
                minConfidenceText = d.minAiConfidence.toString(),
                message = "Defaults loaded — tap Save to apply.",
                errorMessage = null,
            )
        }
    }

    fun save() {
        val s = _uiState.value
        val radius = s.radiusText.toIntOrNull()
        val window = s.windowDaysText.toIntOrNull()
        val conf = s.minConfidenceText.toDoubleOrNull()
        if (radius == null || window == null || conf == null) {
            _uiState.update { it.copy(errorMessage = "Please enter valid numeric values.") }
            return
        }
        val candidate = s.config.copy(
            locationRadiusM = radius,
            confirmWindowDays = window,
            minAiConfidence = conf,
        )
        VerificationRules.validateConfig(candidate)?.let { msg ->
            _uiState.update { it.copy(errorMessage = msg) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, message = null) }
            when (val res = repository.updateVerificationConfig(candidate)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            config = res.data,
                            message = "Verification settings saved.",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isSaving = false, errorMessage = res.message) }
                }
            }
        }
    }
}
