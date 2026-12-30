package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ComplaintDuplicatesResponse
import com.civiceye.app.data.models.DuplicateCandidate
import com.civiceye.app.data.models.DuplicateConfig
import com.civiceye.app.data.models.DuplicateDashboardStats
import com.civiceye.app.data.models.MapDuplicateGroupInfo
import com.civiceye.app.data.models.PublicDuplicateMatch
import com.civiceye.app.data.repository.DuplicateQueueFilters
import com.civiceye.app.data.repository.DuplicateRepository
import com.civiceye.app.utils.DuplicateRules
import com.civiceye.app.utils.GeoUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

// ---- 1. Pre-Submit Duplicate Check (Citizen Report Wizard) ----

data class DuplicateCheckUiState(
    val isChecking: Boolean = false,
    val matches: List<PublicDuplicateMatch> = emptyList(),
    val dismissed: Boolean = false,
    val checkedKey: String? = null,
    val offlineOrErrorMessage: String? = null,
    val demoMode: Boolean = false,
)

@HiltViewModel
class DuplicateCheckViewModel @Inject constructor(
    private val duplicateRepository: DuplicateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DuplicateCheckUiState())
    val uiState: StateFlow<DuplicateCheckUiState> = _uiState.asStateFlow()

    fun checkDuplicates(
        category: String,
        latitude: Double,
        longitude: Double,
        imageFile: File? = null,
        force: Boolean = false,
    ) {
        val key = "${category.lowercase()}|${"%.4f".format(latitude)}|${"%.4f".format(longitude)}"
        if (!force && _uiState.value.checkedKey == key) return
        viewModelScope.launch {
            _uiState.update { it.copy(isChecking = true, offlineOrErrorMessage = null, dismissed = false) }
            when (val res = duplicateRepository.checkDuplicates(category, latitude, longitude, imageFile)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isChecking = false,
                        matches = res.data.matches.take(3),
                        demoMode = res.data.demoMode,
                        checkedKey = key,
                        offlineOrErrorMessage = null,
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    // Never block citizen submission if check fails/times out/offline.
                    it.copy(
                        isChecking = false,
                        matches = emptyList(),
                        checkedKey = key,
                        offlineOrErrorMessage = res.message,
                    )
                }
            }
        }
    }

    fun dismissAsDifferentIssue() {
        _uiState.update { it.copy(dismissed = true) }
    }

    fun reset() {
        _uiState.value = DuplicateCheckUiState()
    }
}

// ---- 2. Add Support ("This is the same issue") ----

data class AddSupportUiState(
    val mainId: String = "",
    val note: String = "",
    val photoPaths: List<String> = emptyList(),
    val latitude: Double = GeoUtils.ERODE_LAT,
    val longitude: Double = GeoUtils.ERODE_LNG,
    val isSubmitting: Boolean = false,
    val submittedSuccessfully: Boolean = false,
    val alreadySupported: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

@HiltViewModel
class AddSupportViewModel @Inject constructor(
    private val duplicateRepository: DuplicateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddSupportUiState())
    val uiState: StateFlow<AddSupportUiState> = _uiState.asStateFlow()

    fun init(mainId: String, lat: Double?, lng: Double?) {
        _uiState.update {
            if (it.mainId == mainId) it else AddSupportUiState(
                mainId = mainId,
                latitude = lat ?: GeoUtils.ERODE_LAT,
                longitude = lng ?: GeoUtils.ERODE_LNG,
            )
        }
        viewModelScope.launch {
            val supported = duplicateRepository.getSupportedComplaintIds()
            if (mainId in supported) {
                _uiState.update { it.copy(alreadySupported = true) }
            }
        }
    }

    fun updateNote(value: String) {
        _uiState.update { it.copy(note = value, errorMessage = null) }
    }

    fun addPhotoPath(path: String) {
        _uiState.update { state ->
            if (state.photoPaths.size >= DuplicateRules.MAX_SUPPORT_PHOTOS) state
            else state.copy(photoPaths = state.photoPaths + path)
        }
    }

    fun removePhotoPath(path: String) {
        _uiState.update { it.copy(photoPaths = it.photoPaths - path) }
    }

    fun submitSupport() {
        val st = _uiState.value
        if (st.isSubmitting || st.submittedSuccessfully || st.mainId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val files = st.photoPaths.map { File(it) }.filter { it.exists() }
            when (
                val res = duplicateRepository.addSupport(
                    mainId = st.mainId,
                    note = st.note,
                    latitude = st.latitude,
                    longitude = st.longitude,
                    photos = files,
                )
            ) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        submittedSuccessfully = true,
                        alreadySupported = true,
                        successMessage = "Support added to ${st.mainId}. We will keep you updated.",
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        alreadySupported = res.type == ApiErrorType.CONFLICT,
                        errorMessage = res.message,
                    )
                }
            }
        }
    }
}

// ---- 3. Graph-scoped Officer/Admin Duplicate Queue, Dashboard Stats & Map Groups ----

data class DuplicateQueueUiState(
    val items: List<DuplicateCandidate> = emptyList(),
    val filters: DuplicateQueueFilters = DuplicateQueueFilters(status = "suggested"),
    val page: Int = 1,
    val total: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val errorMessage: String? = null,
    val dashboardStats: DuplicateDashboardStats = DuplicateDashboardStats(),
    val mapGroups: Map<String, MapDuplicateGroupInfo> = emptyMap(),
    val supportedIds: Set<String> = emptySet(),
)

@HiltViewModel
class DuplicateQueueViewModel @Inject constructor(
    private val duplicateRepository: DuplicateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DuplicateQueueUiState())
    val uiState: StateFlow<DuplicateQueueUiState> = _uiState.asStateFlow()

    fun refresh(resetPage: Boolean = true) {
        viewModelScope.launch {
            val targetPage = if (resetPage) 1 else _uiState.value.page
            _uiState.update { it.copy(isLoading = resetPage, errorMessage = null) }
            when (
                val res = duplicateRepository.getOfficerDuplicates(
                    filters = _uiState.value.filters,
                    page = targetPage,
                    pageSize = 10,
                )
            ) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        items = res.data.data.items,
                        page = res.data.data.page,
                        total = res.data.data.total,
                        hasMore = res.data.data.hasMore,
                        isLoading = false,
                        fromCache = res.data.fromCache,
                        offlineMessage = res.data.offlineMessage,
                        dashboardStats = DuplicateDashboardStats(
                            duplicatesToReview = res.data.data.total,
                            totalLinkedReports = res.data.data.totalLinkedReports,
                            actionNeededCount = res.data.data.actionNeededCount,
                        ),
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
            refreshMapGroups()
        }
    }

    fun loadMore() {
        val st = _uiState.value
        if (st.isLoading || st.isLoadingMore || !st.hasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            when (val res = duplicateRepository.getOfficerDuplicates(st.filters, st.page + 1, 10)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        items = (it.items + res.data.data.items).distinctBy { c -> c.id },
                        page = res.data.data.page,
                        total = res.data.data.total,
                        hasMore = res.data.data.hasMore,
                        isLoadingMore = false,
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoadingMore = false, errorMessage = res.message)
                }
            }
        }
    }

    fun updateFilters(filters: DuplicateQueueFilters) {
        _uiState.update { it.copy(filters = filters) }
        refresh(resetPage = true)
    }

    fun refreshStatsAndGroups() {
        viewModelScope.launch {
            val stats = duplicateRepository.getDashboardStats()
            val groups = duplicateRepository.getAllMapGroups()
            val supported = duplicateRepository.getSupportedComplaintIds()
            _uiState.update {
                it.copy(dashboardStats = stats, mapGroups = groups, supportedIds = supported)
            }
        }
    }

    fun refreshMapGroups() {
        viewModelScope.launch {
            val groups = duplicateRepository.getAllMapGroups()
            _uiState.update { it.copy(mapGroups = groups) }
        }
    }

    fun refreshSupportedIds() {
        viewModelScope.launch {
            val supported = duplicateRepository.getSupportedComplaintIds()
            _uiState.update { it.copy(supportedIds = supported) }
        }
    }

    fun clearCacheThen(onDone: () -> Unit) {
        viewModelScope.launch {
            duplicateRepository.clearCache()
            _uiState.value = DuplicateQueueUiState()
            onDone()
        }
    }
}

// ---- 4. Side-by-Side Compare (Confirm / Reject / Choose Main) ----

data class DuplicateCompareUiState(
    val candidate: DuplicateCandidate? = null,
    val isLoading: Boolean = false,
    val isActionRunning: Boolean = false,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val actionCompleted: Boolean = false,
)

@HiltViewModel
class DuplicateCompareViewModel @Inject constructor(
    private val duplicateRepository: DuplicateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DuplicateCompareUiState())
    val uiState: StateFlow<DuplicateCompareUiState> = _uiState.asStateFlow()

    fun load(candidateId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            when (val res = duplicateRepository.getCandidateById(candidateId)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        candidate = res.data.data,
                        isLoading = false,
                        fromCache = res.data.fromCache,
                        offlineMessage = res.data.offlineMessage,
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun confirm(candidateId: String) {
        if (_uiState.value.isActionRunning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionRunning = true, errorMessage = null) }
            when (val res = duplicateRepository.confirmDuplicate(candidateId)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isActionRunning = false,
                        actionCompleted = true,
                        successMessage = "Confirmed link under ${res.data.mainComplaintId} (${res.data.affectedCount} citizens affected).",
                    )
                }
                is ApiResult.Error -> handleActionError(candidateId, res)
            }
        }
    }

    fun reject(candidateId: String, reason: String?) {
        if (_uiState.value.isActionRunning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionRunning = true, errorMessage = null) }
            when (val res = duplicateRepository.rejectDuplicate(candidateId, reason)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isActionRunning = false,
                        candidate = res.data,
                        actionCompleted = true,
                        successMessage = "Marked as separate issue.",
                    )
                }
                is ApiResult.Error -> handleActionError(candidateId, res)
            }
        }
    }

    fun chooseMain(candidateId: String, newMainId: String) {
        if (_uiState.value.isActionRunning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionRunning = true, errorMessage = null) }
            when (val res = duplicateRepository.chooseMainComplaint(candidateId, newMainId)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isActionRunning = false,
                        actionCompleted = true,
                        successMessage = "Set ${res.data.mainComplaintId} as the main complaint.",
                    )
                }
                is ApiResult.Error -> handleActionError(candidateId, res)
            }
        }
    }

    private fun handleActionError(candidateId: String, err: ApiResult.Error) {
        _uiState.update { it.copy(isActionRunning = false, errorMessage = err.message) }
        if (err.type == ApiErrorType.CONFLICT) {
            load(candidateId)
        }
    }
}

// ---- 5. Per-Complaint Duplicate Details (Citizen Banner / Officer Section) ----

data class ComplaintDuplicatesUiState(
    val data: ComplaintDuplicatesResponse? = null,
    val isLoading: Boolean = false,
    val isUnlinking: Boolean = false,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class ComplaintDuplicatesViewModel @Inject constructor(
    private val duplicateRepository: DuplicateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ComplaintDuplicatesUiState())
    val uiState: StateFlow<ComplaintDuplicatesUiState> = _uiState.asStateFlow()

    fun load(complaintId: String) {
        if (complaintId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = duplicateRepository.getComplaintDuplicates(complaintId)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        data = res.data.data,
                        isLoading = false,
                        fromCache = res.data.fromCache,
                        offlineMessage = res.data.offlineMessage,
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun unlink(targetComplaintId: String, refreshForId: String, reason: String) {
        if (_uiState.value.isUnlinking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUnlinking = true, errorMessage = null, feedbackMessage = null) }
            when (val res = duplicateRepository.unlinkComplaint(targetComplaintId, reason)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isUnlinking = false,
                            feedbackMessage = "Unlinked $targetComplaintId as a separate complaint.",
                        )
                    }
                    load(refreshForId)
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isUnlinking = false, errorMessage = res.message)
                }
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null, errorMessage = null) }
    }
}

// ---- 6. Admin Duplicate Detection Settings ----

data class AdminDuplicateSettingsUiState(
    val config: DuplicateConfig = DuplicateRules.defaultConfig(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

@HiltViewModel
class AdminDuplicateSettingsViewModel @Inject constructor(
    private val duplicateRepository: DuplicateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminDuplicateSettingsUiState())
    val uiState: StateFlow<AdminDuplicateSettingsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            when (val res = duplicateRepository.getDuplicateConfig()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        config = res.data,
                        isLoading = false,
                        validationError = DuplicateRules.validateConfig(res.data),
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun updateDraft(next: DuplicateConfig) {
        _uiState.update {
            it.copy(
                config = next,
                validationError = DuplicateRules.validateConfig(next),
                successMessage = null,
                errorMessage = null,
            )
        }
    }

    fun resetToDefault() {
        val current = _uiState.value.config
        val reset = DuplicateRules.defaultConfig().copy(
            confirmedCount = current.confirmedCount,
            rejectedCount = current.rejectedCount,
            updatedByName = current.updatedByName,
            updatedAt = current.updatedAt,
        )
        updateDraft(reset)
    }

    fun save() {
        val st = _uiState.value
        val err = DuplicateRules.validateConfig(st.config)
        if (err != null) {
            _uiState.update { it.copy(validationError = err) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            when (val res = duplicateRepository.updateDuplicateConfig(st.config)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        config = res.data,
                        isSaving = false,
                        validationError = null,
                        successMessage = "Duplicate detection settings saved.",
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isSaving = false, errorMessage = res.message)
                }
            }
        }
    }
}
