package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.DashboardComplaint
import com.civiceye.app.data.models.DashboardComplaintDetail
import com.civiceye.app.data.models.DashboardPeriod
import com.civiceye.app.data.models.DashboardSnapshot
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.data.models.Worker
import com.civiceye.app.data.models.WorkerDetailResponse
import com.civiceye.app.data.repository.DashboardComplaintFilters
import com.civiceye.app.data.repository.DashboardRepository
import com.civiceye.app.data.repository.PriorityRepository
import com.civiceye.app.utils.DashboardRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// =============================================================================
// 1. Officer Dashboard & Department Performance ViewModel (Screens 1 & 7)
// =============================================================================

data class OfficerDashboardUiState(
    val period: DashboardPeriod = DashboardPeriod.DAYS_30,
    val customDateFrom: String = "",
    val customDateTo: String = "",
    val snapshot: DashboardSnapshot? = null,
    val workers: List<Worker> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class OfficerDashboardViewModel @Inject constructor(
    private val repository: DashboardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OfficerDashboardUiState())
    val uiState: StateFlow<OfficerDashboardUiState> = _uiState.asStateFlow()

    init {
        loadDashboard()
    }

    fun selectPeriod(period: DashboardPeriod) {
        _uiState.update { it.copy(period = period) }
        loadDashboard()
    }

    fun applyCustomRange(dateFrom: String, dateTo: String) {
        _uiState.update {
            it.copy(
                period = DashboardPeriod.CUSTOM,
                customDateFrom = dateFrom.trim(),
                customDateTo = dateTo.trim(),
            )
        }
        loadDashboard()
    }

    fun loadDashboard(isRefresh: Boolean = false) {
        viewModelScope.launch {
            val s = _uiState.value
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.snapshot == null,
                    isRefreshing = isRefresh,
                    errorMessage = null,
                )
            }
            when (val res = repository.getDashboardSnapshot(
                period = s.period,
                dateFrom = s.customDateFrom.takeIf { it.isNotBlank() },
                dateTo = s.customDateTo.takeIf { it.isNotBlank() },
            )) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            snapshot = res.data.data,
                            isOffline = res.data.fromCache,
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
            when (val wr = repository.getWorkers()) {
                is ApiResult.Success -> _uiState.update { it.copy(workers = wr.data.data) }
                is ApiResult.Error -> Unit
            }
        }
    }

    fun clearCacheThen(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.clearDashboardCache()
            onDone()
        }
    }
}

// =============================================================================
// 2. Officer All Complaints ViewModel (Screen 2 — pagination + bulk assign)
// =============================================================================

data class OfficerAllComplaintsUiState(
    val filters: DashboardComplaintFilters = DashboardComplaintFilters(),
    val items: List<DashboardComplaint> = emptyList(),
    val workers: List<Worker> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val isSelectionMode: Boolean = false,
    val page: Int = 1,
    val total: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isOffline: Boolean = false,
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
    val showFilterSheet: Boolean = false,
)

@HiltViewModel
class OfficerAllComplaintsViewModel @Inject constructor(
    private val repository: DashboardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OfficerAllComplaintsUiState())
    val uiState: StateFlow<OfficerAllComplaintsUiState> = _uiState.asStateFlow()

    init {
        loadWorkers()
        loadComplaints(resetPage = true)
    }

    private fun loadWorkers() {
        viewModelScope.launch {
            when (val res = repository.getWorkers()) {
                is ApiResult.Success -> _uiState.update { it.copy(workers = res.data.data) }
                is ApiResult.Error -> Unit
            }
        }
    }

    fun onSearchChange(query: String) {
        _uiState.update { it.copy(filters = it.filters.copy(search = query)) }
        loadComplaints(resetPage = true)
    }

    fun onSortChange(sort: OfficerSortOption) {
        _uiState.update { it.copy(filters = it.filters.copy(sort = sort)) }
        loadComplaints(resetPage = true)
    }

    fun setQuickStatus(status: String?, overdueOnly: Boolean? = null, priority: String? = null) {
        _uiState.update {
            it.copy(
                filters = it.filters.copy(
                    status = status,
                    overdueOnly = overdueOnly,
                    priority = priority,
                ),
            )
        }
        loadComplaints(resetPage = true)
    }

    fun openFilterSheet() = _uiState.update { it.copy(showFilterSheet = true) }
    fun dismissFilterSheet() = _uiState.update { it.copy(showFilterSheet = false) }

    fun applyFilters(filters: DashboardComplaintFilters) {
        _uiState.update { it.copy(filters = filters, showFilterSheet = false) }
        loadComplaints(resetPage = true)
    }

    fun resetFilters() {
        _uiState.update { it.copy(filters = DashboardComplaintFilters(), showFilterSheet = false) }
        loadComplaints(resetPage = true)
    }

    fun toggleSelectionMode(enabled: Boolean) {
        _uiState.update {
            it.copy(
                isSelectionMode = enabled,
                selectedIds = if (enabled) it.selectedIds else emptySet(),
            )
        }
    }

    fun toggleSelected(item: DashboardComplaint) {
        if (!DashboardRules.canAssignFirstWorker(item.complaintStatus)) return
        _uiState.update { st ->
            val next = if (item.id in st.selectedIds) {
                st.selectedIds - item.id
            } else if (st.selectedIds.size < DashboardRules.MAX_BULK_ASSIGN) {
                st.selectedIds + item.id
            } else {
                st.selectedIds
            }
            st.copy(selectedIds = next, isSelectionMode = next.isNotEmpty())
        }
    }

    fun clearSelection() = _uiState.update { it.copy(selectedIds = emptySet(), isSelectionMode = false) }

    fun loadComplaints(resetPage: Boolean = true) {
        viewModelScope.launch {
            val s = _uiState.value
            val targetPage = if (resetPage) 1 else s.page + 1
            _uiState.update {
                it.copy(
                    isLoading = resetPage && it.items.isEmpty(),
                    isLoadingMore = !resetPage,
                    errorMessage = null,
                )
            }
            when (val res = repository.getComplaints(s.filters, page = targetPage, pageSize = 8)) {
                is ApiResult.Success -> {
                    val data = res.data.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            items = if (resetPage) data.items else it.items + data.items,
                            page = data.page,
                            total = data.total,
                            hasMore = data.hasMore,
                            isOffline = res.data.fromCache,
                            offlineBanner = res.data.offlineMessage,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, isLoadingMore = false, errorMessage = res.message)
                    }
                }
            }
        }
    }
}

// =============================================================================
// 3. Complaint Detail + Deadline & Priority Dialogs ViewModel (Screens 3 & 6)
// =============================================================================

data class OfficerComplaintDetailUiState(
    val detail: DashboardComplaintDetail? = null,
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val isOffline: Boolean = false,
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val showDeadlineDialog: Boolean = false,
    val showPriorityDialog: Boolean = false,
)

@HiltViewModel
class OfficerComplaintDetailViewModel @Inject constructor(
    private val repository: DashboardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OfficerComplaintDetailUiState())
    val uiState: StateFlow<OfficerComplaintDetailUiState> = _uiState.asStateFlow()

    fun load(complaintId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            when (val res = repository.getComplaintDetail(complaintId)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            detail = res.data.data,
                            isOffline = res.data.fromCache,
                            offlineBanner = res.data.offlineMessage,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun openDeadlineDialog() = _uiState.update { it.copy(showDeadlineDialog = true, errorMessage = null) }
    fun dismissDeadlineDialog() = _uiState.update { it.copy(showDeadlineDialog = false) }
    fun openPriorityDialog() = _uiState.update { it.copy(showPriorityDialog = true, errorMessage = null) }
    fun dismissPriorityDialog() = _uiState.update { it.copy(showPriorityDialog = false) }

    fun updateDeadline(newDeadlineMillis: Long, reason: String) {
        val detail = _uiState.value.detail ?: return
        val asgId = detail.assignment?.id ?: return
        if (_uiState.value.isSubmitting) return
        val err = DashboardRules.validateDeadlineChange(
            currentDeadlineMillis = DashboardRules.parseIsoMillis(detail.assignment.deadline),
            newDeadlineMillis = newDeadlineMillis,
            reason = reason,
        )
        if (err != null) {
            _uiState.update { it.copy(errorMessage = err) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = repository.updateDeadline(asgId, DashboardRules.formatIso(newDeadlineMillis), reason)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        showDeadlineDialog = false,
                        detail = res.data,
                        successMessage = "Deadline updated and worker notified.",
                    )
                }
                is ApiResult.Error -> handleMutationError(detail.complaint.id, res)
            }
        }
    }

    fun updatePriority(newPriority: ManualPriority, remarks: String) {
        val detail = _uiState.value.detail ?: return
        val asgId = detail.assignment?.id ?: return
        if (_uiState.value.isSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = repository.updatePriority(asgId, newPriority, remarks)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        showPriorityDialog = false,
                        detail = res.data,
                        successMessage = "Priority updated to ${newPriority.label}.",
                    )
                }
                is ApiResult.Error -> handleMutationError(detail.complaint.id, res)
            }
        }
    }

    fun simulateConflict() {
        val id = _uiState.value.detail?.complaint?.id ?: return
        viewModelScope.launch {
            repository.simulateConflictOnNextAction(id)
            _uiState.update { it.copy(successMessage = "Next edit will simulate a 409 conflict.") }
        }
    }

    fun simulateWorkerIssue() {
        val id = _uiState.value.detail?.complaint?.id ?: return
        viewModelScope.launch {
            repository.simulateWorkerIssue(id, "Heavy traffic blocking patch truck; requesting barricade support.")
            load(id)
        }
    }

    private fun handleMutationError(complaintId: String, error: ApiResult.Error) {
        _uiState.update {
            it.copy(
                isSubmitting = false,
                showDeadlineDialog = false,
                showPriorityDialog = false,
                errorMessage = error.message,
            )
        }
        if (error.type == ApiErrorType.CONFLICT) {
            load(complaintId)
        }
    }
}

// =============================================================================
// 4. Assign / Bulk-Assign / Reassign Worker ViewModel (Screen 4)
// =============================================================================

data class AssignWorkerUiState(
    val complaint: DashboardComplaint? = null,
    val bulkComplaintIds: List<String> = emptyList(),
    val isReassignMode: Boolean = false,
    val currentAssignmentId: String? = null,
    val currentWorkerId: String? = null,
    val workers: List<Worker> = emptyList(),
    val selectedWorkerId: String? = null,
    val priority: ManualPriority = ManualPriority.HIGH,
    val deadlineMillis: Long = DashboardRules.defaultDeadlineMillis(ManualPriority.HIGH),
    val instructions: String = "",
    val reassignReason: String = "",
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
    val doneMessage: String? = null,
)

@HiltViewModel
class AssignWorkerViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val priorityRepository: PriorityRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AssignWorkerUiState())
    val uiState: StateFlow<AssignWorkerUiState> = _uiState.asStateFlow()

    fun loadForSingle(complaintId: String, reassign: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isReassignMode = reassign, errorMessage = null, doneMessage = null) }
            val workersRes = repository.getWorkers()
            val detailRes = repository.getComplaintDetail(complaintId)
            val predictedRes = priorityRepository.getComplaintPriority(complaintId)
            val predictedLevel = (predictedRes as? ApiResult.Success)?.data?.data?.effectiveLevel
            val predictedManual = predictedLevel?.let { ManualPriority.fromApiValue(it.apiValue) }
            val workers = (workersRes as? ApiResult.Success)?.data?.data.orEmpty()
            val isOffline = (workersRes as? ApiResult.Success)?.data?.fromCache == true ||
                (detailRes as? ApiResult.Success)?.data?.fromCache == true
            when (detailRes) {
                is ApiResult.Success -> {
                    val d = detailRes.data.data
                    val initialPriority = d.complaint.manualPriority ?: predictedManual ?: ManualPriority.HIGH
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            complaint = d.complaint,
                            currentAssignmentId = d.assignment?.id,
                            currentWorkerId = d.assignment?.workerId,
                            workers = workers,
                            priority = initialPriority,
                            deadlineMillis = DashboardRules.parseIsoMillis(d.assignment?.deadline)
                                ?: DashboardRules.defaultDeadlineMillis(initialPriority),
                            isOffline = isOffline,
                        )
                    }
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, workers = workers, errorMessage = detailRes.message, isOffline = isOffline) }
            }
        }
    }

    fun loadForBulk(ids: List<String>) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, bulkComplaintIds = ids, isReassignMode = false, errorMessage = null, doneMessage = null) }
            when (val res = repository.getWorkers()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(isLoading = false, workers = res.data.data, isOffline = res.data.fromCache)
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun selectWorker(workerId: String) = _uiState.update { it.copy(selectedWorkerId = workerId, errorMessage = null) }

    fun selectPriority(priority: ManualPriority) {
        _uiState.update {
            it.copy(
                priority = priority,
                deadlineMillis = DashboardRules.defaultDeadlineMillis(priority),
            )
        }
    }

    fun selectDeadline(millis: Long) = _uiState.update { it.copy(deadlineMillis = millis, errorMessage = null) }
    fun onInstructionsChange(text: String) = _uiState.update { it.copy(instructions = text) }
    fun onReassignReasonChange(text: String) = _uiState.update { it.copy(reassignReason = text, errorMessage = null) }

    fun submit(onDone: () -> Unit) {
        val st = _uiState.value
        if (st.isSubmitting) return

        viewModelScope.launch {
            if (st.isReassignMode) {
                val err = DashboardRules.validateReassign(st.currentWorkerId, st.selectedWorkerId, st.reassignReason)
                if (err != null) {
                    _uiState.update { it.copy(errorMessage = err) }
                    return@launch
                }
                val asgId = st.currentAssignmentId ?: return@launch
                _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
                when (val res = repository.reassignWorker(asgId, st.selectedWorkerId!!, st.reassignReason)) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(isSubmitting = false, doneMessage = "Task reassigned and both workers notified.") }
                        onDone()
                    }
                    is ApiResult.Error -> _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            } else if (st.bulkComplaintIds.isNotEmpty()) {
                val err = DashboardRules.validateBulkAssign(st.bulkComplaintIds, st.selectedWorkerId, st.deadlineMillis)
                if (err != null) {
                    _uiState.update { it.copy(errorMessage = err) }
                    return@launch
                }
                _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
                when (val res = repository.bulkAssign(
                    complaintIds = st.bulkComplaintIds,
                    workerId = st.selectedWorkerId!!,
                    priority = st.priority,
                    deadlineIso = DashboardRules.formatIso(st.deadlineMillis),
                    instructions = st.instructions,
                )) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(isSubmitting = false, doneMessage = "Assigned ${res.data.assignedCount} complaints.") }
                        onDone()
                    }
                    is ApiResult.Error -> _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            } else {
                val complaint = st.complaint ?: return@launch
                val err = DashboardRules.validateAssign(complaint.complaintStatus, st.selectedWorkerId, st.deadlineMillis)
                if (err != null) {
                    _uiState.update { it.copy(errorMessage = err) }
                    return@launch
                }
                _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
                when (val res = repository.assignWorker(
                    complaintId = complaint.id,
                    workerId = st.selectedWorkerId!!,
                    priority = st.priority,
                    deadlineIso = DashboardRules.formatIso(st.deadlineMillis),
                    instructions = st.instructions,
                )) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(isSubmitting = false, doneMessage = "Worker assigned and notified.") }
                        onDone()
                    }
                    is ApiResult.Error -> _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            }
        }
    }
}

// =============================================================================
// 5. Workers List & Details ViewModel (Screen 5)
// =============================================================================

data class WorkersUiState(
    val workers: List<Worker> = emptyList(),
    val selectedDetail: WorkerDetailResponse? = null,
    val availableOnly: Boolean = false,
    val search: String = "",
    val isLoading: Boolean = true,
    val isOffline: Boolean = false,
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class WorkersViewModel @Inject constructor(
    private val repository: DashboardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkersUiState())
    val uiState: StateFlow<WorkersUiState> = _uiState.asStateFlow()

    init {
        loadWorkers()
    }

    fun toggleAvailableOnly(enabled: Boolean) {
        _uiState.update { it.copy(availableOnly = enabled) }
        loadWorkers()
    }

    fun onSearchChange(query: String) {
        _uiState.update { it.copy(search = query) }
        loadWorkers()
    }

    fun loadWorkers() {
        viewModelScope.launch {
            val s = _uiState.value
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getWorkers(s.availableOnly, s.search)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        workers = res.data.data,
                        isOffline = res.data.fromCache,
                        offlineBanner = res.data.offlineMessage,
                    )
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun loadWorkerDetail(workerId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getWorkerDetail(workerId)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        selectedDetail = res.data.data,
                        isOffline = res.data.fromCache,
                        offlineBanner = res.data.offlineMessage,
                    )
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }
}
