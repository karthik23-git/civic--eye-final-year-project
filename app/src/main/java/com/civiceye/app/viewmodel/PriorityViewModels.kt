package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.PriorityConfig
import com.civiceye.app.data.models.PriorityFactorWeight
import com.civiceye.app.data.models.PriorityHistoryEntry
import com.civiceye.app.data.models.PriorityLevel
import com.civiceye.app.data.models.PriorityOverridesResponse
import com.civiceye.app.data.models.PriorityPrediction
import com.civiceye.app.data.models.PriorityPredictionStatus
import com.civiceye.app.data.models.PriorityQueueItem
import com.civiceye.app.data.models.PriorityRecommendation
import com.civiceye.app.data.models.PriorityThresholds
import com.civiceye.app.data.repository.PriorityQueueFilters
import com.civiceye.app.data.repository.PriorityRepository
import com.civiceye.app.utils.PriorityRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---- Priority Queue & Recommendations (graph-scoped for Officer/Admin) ----

data class PriorityQueueUiState(
    val items: List<PriorityQueueItem> = emptyList(),
    val recommendations: List<PriorityRecommendation> = emptyList(),
    val criticalCount: Int = 0,
    val filters: PriorityQueueFilters = PriorityQueueFilters(),
    val page: Int = 1,
    val total: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val isFromCache: Boolean = false,
    val offlineMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class PriorityQueueViewModel @Inject constructor(
    private val repository: PriorityRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PriorityQueueUiState())
    val uiState: StateFlow<PriorityQueueUiState> = _uiState.asStateFlow()

    fun loadQueue(reset: Boolean = true, isRefresh: Boolean = false) {
        val current = _uiState.value
        val nextPage = if (reset) 1 else current.page + 1
        if (!reset && (current.isLoadingMore || !current.hasMore)) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = reset && !isRefresh && it.items.isEmpty(),
                    isRefreshing = isRefresh,
                    isLoadingMore = !reset,
                    errorMessage = null,
                )
            }
            val result = repository.getPriorityQueue(
                filters = current.filters,
                page = nextPage,
                pageSize = 10,
            )
            val criticalCount = repository.getCriticalComplaintCount()
            when (result) {
                is ApiResult.Success -> {
                    val fetch = result.data
                    val merged = if (reset) fetch.data.items else (current.items + fetch.data.items).distinctBy { it.complaintId }
                    _uiState.update {
                        it.copy(
                            items = merged,
                            page = fetch.data.page,
                            total = fetch.data.total,
                            hasMore = fetch.data.hasMore,
                            criticalCount = criticalCount,
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            isFromCache = fetch.fromCache,
                            offlineMessage = fetch.offlineMessage,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun loadRecommendations() {
        viewModelScope.launch {
            val criticalCount = repository.getCriticalComplaintCount()
            when (val result = repository.getRecommendations()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            recommendations = result.data.data,
                            criticalCount = criticalCount,
                            isFromCache = it.isFromCache || result.data.fromCache,
                        )
                    }
                }
                is ApiResult.Error -> Unit
            }
        }
    }

    fun refreshAll() {
        loadRecommendations()
        loadQueue(reset = true, isRefresh = true)
    }

    fun updateFilters(transform: (PriorityQueueFilters) -> PriorityQueueFilters) {
        _uiState.update { it.copy(filters = transform(it.filters)) }
        loadQueue(reset = true)
    }

    fun clearFilters() {
        _uiState.update { it.copy(filters = PriorityQueueFilters()) }
        loadQueue(reset = true)
    }

    fun clearCacheThen(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.clearCache()
            _uiState.value = PriorityQueueUiState()
            onDone()
        }
    }
}

// ---- Per-complaint Priority ViewModel (Officer Review, Officer Detail, Citizen Detail/Track) ----

data class ComplaintPriorityUiState(
    val complaintId: String = "",
    val prediction: PriorityPrediction? = null,
    val history: List<PriorityHistoryEntry> = emptyList(),
    val isLoading: Boolean = false,
    val isActionInProgress: Boolean = false,
    val isFromCache: Boolean = false,
    val offlineMessage: String? = null,
    val errorMessage: String? = null,
    val actionFeedback: String? = null,
)

@HiltViewModel
class ComplaintPriorityViewModel @Inject constructor(
    private val repository: PriorityRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ComplaintPriorityUiState())
    val uiState: StateFlow<ComplaintPriorityUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null

    fun load(complaintId: String, allowPolling: Boolean = true) {
        if (complaintId.isBlank()) return
        pollJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    complaintId = complaintId,
                    isLoading = it.prediction == null || it.complaintId != complaintId,
                    errorMessage = null,
                    actionFeedback = null,
                )
            }
            fetchInternal(complaintId, allowPolling = allowPolling, pollAttemptsLeft = 3)
        }
    }

    private suspend fun fetchInternal(
        complaintId: String,
        allowPolling: Boolean,
        pollAttemptsLeft: Int,
    ) {
        val result = repository.getComplaintPriority(complaintId)
        val history = repository.getPriorityHistory(complaintId)
        when (result) {
            is ApiResult.Success -> {
                val fetch = result.data
                _uiState.update {
                    it.copy(
                        prediction = fetch.data,
                        history = history,
                        isLoading = false,
                        isFromCache = fetch.fromCache,
                        offlineMessage = fetch.offlineMessage,
                    )
                }
                if (
                    allowPolling &&
                    !fetch.fromCache &&
                    fetch.data.predictionStatus == PriorityPredictionStatus.PENDING &&
                    pollAttemptsLeft > 0
                ) {
                    pollJob = viewModelScope.launch {
                        delay(3_000L)
                        fetchInternal(complaintId, allowPolling = true, pollAttemptsLeft = pollAttemptsLeft - 1)
                    }
                }
            }
            is ApiResult.Error -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.message,
                    )
                }
            }
        }
    }

    fun confirm(onChanged: (() -> Unit)? = null) {
        val id = _uiState.value.complaintId
        if (id.isBlank() || _uiState.value.isActionInProgress) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null, actionFeedback = null) }
            when (val res = repository.confirmPriority(id)) {
                is ApiResult.Success -> {
                    val history = repository.getPriorityHistory(id)
                    _uiState.update {
                        it.copy(
                            prediction = res.data,
                            history = history,
                            isActionInProgress = false,
                            actionFeedback = "Priority confirmed.",
                        )
                    }
                    onChanged?.invoke()
                }
                is ApiResult.Error -> {
                    handleActionError(id, res)
                }
            }
        }
    }

    fun overridePriority(
        newLevel: PriorityLevel,
        reason: String,
        onChanged: (() -> Unit)? = null,
    ) {
        val id = _uiState.value.complaintId
        if (id.isBlank() || _uiState.value.isActionInProgress) return
        val validation = PriorityRules.validateOverride(reason)
        if (validation != null) {
            _uiState.update { it.copy(errorMessage = validation) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null, actionFeedback = null) }
            when (val res = repository.overridePriority(id, newLevel, reason)) {
                is ApiResult.Success -> {
                    val history = repository.getPriorityHistory(id)
                    _uiState.update {
                        it.copy(
                            prediction = res.data,
                            history = history,
                            isActionInProgress = false,
                            actionFeedback = "Priority updated to ${newLevel.label}.",
                        )
                    }
                    onChanged?.invoke()
                }
                is ApiResult.Error -> {
                    handleActionError(id, res)
                }
            }
        }
    }

    private suspend fun handleActionError(complaintId: String, error: ApiResult.Error) {
        val isConflict = error.type == ApiErrorType.CONFLICT
        val refreshed = if (isConflict) repository.getComplaintPriority(complaintId) else null
        val history = if (isConflict) repository.getPriorityHistory(complaintId) else _uiState.value.history
        _uiState.update { state ->
            state.copy(
                prediction = if (refreshed is ApiResult.Success) refreshed.data.data else state.prediction,
                history = history,
                isActionInProgress = false,
                errorMessage = if (isConflict) {
                    "Another officer updated this priority. Showing the latest state."
                } else {
                    error.message
                },
            )
        }
    }

    fun simulateRecalculate() {
        val id = _uiState.value.complaintId
        if (id.isBlank() || _uiState.value.isActionInProgress) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null, actionFeedback = null) }
            val result = repository.simulateNewSignalRecalculation(id, "New repeated report arrived nearby.")
            val history = repository.getPriorityHistory(id)
            when (result) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        prediction = result.data,
                        history = history,
                        isActionInProgress = false,
                        actionFeedback = if (result.data.suggestedChange != null) {
                            "New data received — suggested priority update added without overwriting your override."
                        } else {
                            "Priority recalculated from latest signals."
                        },
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isActionInProgress = false, errorMessage = result.message)
                }
                null -> _uiState.update { it.copy(isActionInProgress = false) }
            }
        }
    }

    fun simulateConflict() {
        val id = _uiState.value.complaintId
        if (id.isBlank()) return
        viewModelScope.launch {
            repository.simulateConflictOnNextAction(id)
            _uiState.update {
                it.copy(actionFeedback = "Next Confirm/Override will simulate a 409 conflict and refresh automatically.")
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        pollJob?.cancel()
        super.onCleared()
    }
}

// ---- Admin Priority Settings ViewModel ----

data class AdminPrioritySettingsUiState(
    val config: PriorityConfig = PriorityRules.defaultConfig(),
    val overrides: PriorityOverridesResponse = PriorityOverridesResponse(emptyList()),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isDirty: Boolean = false,
    val validationError: String? = null,
    val errorMessage: String? = null,
    val saveSuccessMessage: String? = null,
) {
    val totalWeight: Int get() = config.factors.sumOf { it.maxPoints }
}

@HiltViewModel
class AdminPrioritySettingsViewModel @Inject constructor(
    private val repository: PriorityRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminPrioritySettingsUiState())
    val uiState: StateFlow<AdminPrioritySettingsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, saveSuccessMessage = null) }
            val cfgRes = repository.getPriorityConfig()
            val ovRes = repository.getOverrides()
            _uiState.update { state ->
                state.copy(
                    config = if (cfgRes is ApiResult.Success) cfgRes.data else state.config,
                    overrides = if (ovRes is ApiResult.Success) ovRes.data else state.overrides,
                    isLoading = false,
                    isDirty = false,
                    errorMessage = (cfgRes as? ApiResult.Error)?.message ?: (ovRes as? ApiResult.Error)?.message,
                    validationError = if (cfgRes is ApiResult.Success) PriorityRules.validateConfig(cfgRes.data) else null,
                )
            }
        }
    }

    fun updateFactorWeight(key: String, newPoints: Int) {
        val safePoints = newPoints.coerceIn(0, 100)
        _uiState.update { state ->
            val updated = state.config.copy(
                factors = state.config.factors.map { f: PriorityFactorWeight ->
                    if (f.key == key) f.copy(maxPoints = safePoints) else f
                },
            )
            state.copy(
                config = updated,
                isDirty = true,
                saveSuccessMessage = null,
                validationError = PriorityRules.validateConfig(updated),
            )
        }
    }

    fun updateThresholds(
        mediumMin: Int = _uiState.value.config.thresholds.mediumMin,
        highMin: Int = _uiState.value.config.thresholds.highMin,
        criticalMin: Int = _uiState.value.config.thresholds.criticalMin,
    ) {
        _uiState.update { state ->
            val updated = state.config.copy(
                thresholds = PriorityThresholds(
                    mediumMin = mediumMin.coerceIn(0, 100),
                    highMin = highMin.coerceIn(0, 100),
                    criticalMin = criticalMin.coerceIn(0, 100),
                ),
            )
            state.copy(
                config = updated,
                isDirty = true,
                saveSuccessMessage = null,
                validationError = PriorityRules.validateConfig(updated),
            )
        }
    }

    fun resetToDefault() {
        val defaultCfg = PriorityRules.defaultConfig()
        _uiState.update {
            it.copy(
                config = defaultCfg,
                isDirty = true,
                saveSuccessMessage = "Reset to defaults. Tap Save to apply.",
                validationError = null,
            )
        }
    }

    fun save() {
        val cfg = _uiState.value.config
        val validation = PriorityRules.validateConfig(cfg)
        if (validation != null) {
            _uiState.update { it.copy(validationError = validation) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, saveSuccessMessage = null) }
            when (val res = repository.updatePriorityConfig(cfg)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        config = res.data,
                        isSaving = false,
                        isDirty = false,
                        validationError = null,
                        saveSuccessMessage = "Priority settings saved.",
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isSaving = false, errorMessage = res.message)
                }
            }
        }
    }
}
