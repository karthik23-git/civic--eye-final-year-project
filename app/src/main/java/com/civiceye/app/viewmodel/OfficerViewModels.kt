package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ComplaintHistoryItem
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.Department
import com.civiceye.app.data.models.OfficerComplaint
import com.civiceye.app.data.models.OfficerComplaintDetail
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.data.models.RejectionReason
import com.civiceye.app.data.repository.OfficerFilterState
import com.civiceye.app.data.repository.OfficerRepository
import com.civiceye.app.utils.OfficerRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// =============================================================================
// 1. Officer Queue ViewModel (Screen 1)
// =============================================================================

enum class OfficerQueueTab(val label: String, val statusCsv: String) {
    TO_REVIEW("To review", "submitted,ai_detection_completed,under_review,reopened"),
    ASSIGNED("Assigned", "assigned,work_assigned,in_progress,repaired"),
    REJECTED_CLOSED("Rejected / Closed", "rejected,closed,withdrawn"),
}

data class OfficerQueueUiState(
    val selectedTab: OfficerQueueTab = OfficerQueueTab.TO_REVIEW,
    val filters: OfficerFilterState = OfficerFilterState(),
    val items: List<OfficerComplaint> = emptyList(),
    val categories: List<AdminCategory> = emptyList(),
    val availableAreas: List<String> = listOf(
        "Erode Bus Stand", "Perundurai Road", "Mettur Road", "Surampatti",
        "Thindal", "Sathy Road", "Sampath Nagar", "Karungalpalayam", "Veerappanchatram",
    ),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isOffline: Boolean = false,
    val offlineBanner: String? = null,
    val errorMessage: String? = null,
    val showFilterSheet: Boolean = false,
)

@HiltViewModel
class OfficerQueueViewModel @Inject constructor(
    private val officerRepository: OfficerRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OfficerQueueUiState())
    val uiState: StateFlow<OfficerQueueUiState> = _uiState.asStateFlow()

    init {
        loadCategories()
        loadQueue(resetPage = true)
    }

    private fun loadCategories() {
        viewModelScope.launch {
            when (val res = officerRepository.getAdminCategories()) {
                is ApiResult.Success -> _uiState.update { it.copy(categories = res.data) }
                is ApiResult.Error -> Unit
            }
        }
    }

    fun selectTab(tab: OfficerQueueTab) {
        if (_uiState.value.selectedTab == tab) return
        _uiState.update { it.copy(selectedTab = tab) }
        loadQueue(resetPage = true)
    }

    fun onSearchChange(query: String) {
        _uiState.update { it.copy(filters = it.filters.copy(search = query)) }
        loadQueue(resetPage = true)
    }

    fun onSortChange(sort: OfficerSortOption) {
        _uiState.update { it.copy(filters = it.filters.copy(sort = sort)) }
        loadQueue(resetPage = true)
    }

    fun openFilterSheet() = _uiState.update { it.copy(showFilterSheet = true) }
    fun dismissFilterSheet() = _uiState.update { it.copy(showFilterSheet = false) }

    fun applyFilters(
        categoryId: String?,
        area: String?,
        needsManualReviewOnly: Boolean,
    ) {
        _uiState.update {
            it.copy(
                showFilterSheet = false,
                filters = it.filters.copy(
                    categoryId = categoryId,
                    area = area,
                    needsManualReviewOnly = needsManualReviewOnly,
                ),
            )
        }
        loadQueue(resetPage = true)
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                showFilterSheet = false,
                filters = OfficerFilterState(sort = it.filters.sort),
            )
        }
        loadQueue(resetPage = true)
    }

    fun loadQueue(resetPage: Boolean = true, isRefresh: Boolean = false) {
        viewModelScope.launch {
            val s = _uiState.value
            val targetPage = if (resetPage) 1 else s.page + 1
            _uiState.update {
                it.copy(
                    isLoading = resetPage && !isRefresh && it.items.isEmpty(),
                    isRefreshing = isRefresh,
                    isLoadingMore = !resetPage,
                    errorMessage = null,
                )
            }
            val effectiveFilters = s.filters.copy(status = s.selectedTab.statusCsv)
            when (val res = officerRepository.getComplaints(effectiveFilters, page = targetPage, pageSize = 6)) {
                is ApiResult.Success -> {
                    val fetched = res.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            items = if (resetPage) fetched.data.items else it.items + fetched.data.items,
                            page = fetched.data.page,
                            hasMore = fetched.data.hasMore,
                            isOffline = fetched.fromCache,
                            offlineBanner = fetched.offlineMessage,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun clearOfficerCacheThen(onDone: () -> Unit) {
        viewModelScope.launch {
            officerRepository.clearOfficerCache()
            onDone()
        }
    }
}

// =============================================================================
// 2. Officer Review / Approve / Reject / Reroute / History ViewModel (Screens 2–6)
// =============================================================================

data class OfficerReviewUiState(
    val isLoading: Boolean = true,
    val detail: OfficerComplaintDetail? = null,
    val departments: List<Department> = emptyList(),
    val categories: List<AdminCategory> = emptyList(),
    val selectedFinalCategoryId: String = "",
    val selectedDepartmentId: String = "",
    val showAnnotatedAi: Boolean = false,
    val isOffline: Boolean = false,
    val offlineBanner: String? = null,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    // Screen 3: Approve confirmation dialog
    val showApproveDialog: Boolean = false,
    val approveRemarks: String = "",
    // Screen 4: Reject form
    val rejectReason: RejectionReason? = null,
    val rejectRemarks: String = "",
    val showRejectConfirmDialog: Boolean = false,
    val rejectCompleted: Boolean = false,
    // Screen 5: Reroute form
    val rerouteDepartmentId: String = "",
    val rerouteReason: String = "",
    val rerouteCompleted: Boolean = false,
    // Screen 6: Full history
    val fullHistory: List<ComplaintHistoryItem> = emptyList(),
)

@HiltViewModel
class OfficerReviewViewModel @Inject constructor(
    private val officerRepository: OfficerRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OfficerReviewUiState())
    val uiState: StateFlow<OfficerReviewUiState> = _uiState.asStateFlow()

    private var activeId: String? = null

    fun loadComplaint(complaintId: String, autoStartReview: Boolean = true) {
        val changed = activeId != complaintId
        activeId = complaintId
        if (changed) {
            _uiState.value = OfficerReviewUiState(isLoading = true)
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.detail == null, errorMessage = null) }
            val deptsRes = officerRepository.getDepartments()
            val catsRes = officerRepository.getAdminCategories()
            val depts = (deptsRes as? ApiResult.Success)?.data.orEmpty()
            val cats = (catsRes as? ApiResult.Success)?.data.orEmpty()

            when (val res = officerRepository.getComplaintDetail(complaintId)) {
                is ApiResult.Success -> {
                    val fetched = res.data
                    val initial = fetched.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            detail = initial,
                            fullHistory = initial.history,
                            departments = depts,
                            categories = cats,
                            selectedFinalCategoryId = initial.complaint.finalCategoryId ?: initial.complaint.citizenCategoryId,
                            selectedDepartmentId = initial.complaint.departmentId,
                            rerouteDepartmentId = depts.firstOrNull { d -> d.id != initial.complaint.departmentId }?.id.orEmpty(),
                            isOffline = fetched.fromCache,
                            offlineBanner = fetched.offlineMessage,
                        )
                    }
                    // Automatically transition submitted / ai_detection_completed -> under_review when online.
                    if (autoStartReview && !fetched.fromCache && OfficerRules.shouldAutoStartReview(initial.complaint.complaintStatus)) {
                        when (val started = officerRepository.startReview(complaintId)) {
                            is ApiResult.Success -> {
                                _uiState.update {
                                    it.copy(
                                        detail = started.data,
                                        fullHistory = started.data.history,
                                        successMessage = "Review started — status updated to Under Review.",
                                    )
                                }
                            }
                            is ApiResult.Error -> {
                                _uiState.update { it.copy(errorMessage = started.message) }
                            }
                        }
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun toggleAnnotatedAi() = _uiState.update { it.copy(showAnnotatedAi = !it.showAnnotatedAi) }
    fun clearMessages() = _uiState.update { it.copy(errorMessage = null, successMessage = null) }

    /** Updates final category and AUTOMATICALLY updates department from the linked category. */
    fun onFinalCategorySelected(category: AdminCategory) {
        _uiState.update {
            it.copy(
                selectedFinalCategoryId = category.id,
                selectedDepartmentId = category.departmentId,
            )
        }
    }

    fun onDepartmentSelected(dept: Department) {
        _uiState.update { it.copy(selectedDepartmentId = dept.id) }
    }

    // ---- Screen 3: Approve & Route ----
    fun openApproveDialog() = _uiState.update { it.copy(showApproveDialog = true, approveRemarks = "") }
    fun dismissApproveDialog() = _uiState.update { it.copy(showApproveDialog = false) }
    fun onApproveRemarksChange(value: String) = _uiState.update { it.copy(approveRemarks = value) }

    fun confirmApprove() {
        val id = activeId ?: return
        val s = _uiState.value
        if (s.isBusy || s.isOffline) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (
                val res = officerRepository.approveComplaint(
                    id = id,
                    finalCategoryId = s.selectedFinalCategoryId,
                    departmentId = s.selectedDepartmentId,
                    remarks = s.approveRemarks,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            showApproveDialog = false,
                            detail = res.data,
                            fullHistory = res.data.history,
                            successMessage = "Approved and routed to ${res.data.complaint.departmentName}. Citizen notified.",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isBusy = false, showApproveDialog = false, errorMessage = res.message) }
                    if (res.type == ApiErrorType.CONFLICT) loadComplaint(id, autoStartReview = false)
                }
            }
        }
    }

    // ---- Screen 4: Reject ----
    fun onRejectReasonSelected(reason: RejectionReason) = _uiState.update { it.copy(rejectReason = reason, errorMessage = null) }
    fun onRejectRemarksChange(value: String) = _uiState.update { it.copy(rejectRemarks = value) }
    fun dismissRejectConfirmDialog() = _uiState.update { it.copy(showRejectConfirmDialog = false) }

    fun attemptOpenRejectConfirm() {
        val s = _uiState.value
        val err = OfficerRules.validateRejection(s.rejectReason, s.rejectRemarks)
        if (err != null) {
            _uiState.update { it.copy(errorMessage = err) }
            return
        }
        _uiState.update { it.copy(showRejectConfirmDialog = true, errorMessage = null) }
    }

    fun confirmReject() {
        val id = activeId ?: return
        val s = _uiState.value
        val reason = s.rejectReason ?: return
        if (s.isBusy || s.isOffline) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, showRejectConfirmDialog = false, errorMessage = null) }
            when (val res = officerRepository.rejectComplaint(id, reason, s.rejectRemarks)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            detail = res.data,
                            fullHistory = res.data.history,
                            rejectCompleted = true,
                            successMessage = "Complaint rejected. Citizen notified with reason.",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                    if (res.type == ApiErrorType.CONFLICT) loadComplaint(id, autoStartReview = false)
                }
            }
        }
    }

    // ---- Screen 5: Reroute ----
    fun onRerouteDepartmentSelected(dept: Department) = _uiState.update { it.copy(rerouteDepartmentId = dept.id, errorMessage = null) }
    fun onRerouteReasonChange(value: String) = _uiState.update { it.copy(rerouteReason = value) }

    fun submitReroute() {
        val id = activeId ?: return
        val s = _uiState.value
        val currentDeptId = s.detail?.complaint?.departmentId.orEmpty()
        if (s.isBusy || s.isOffline) return
        val err = OfficerRules.validateReroute(currentDeptId, s.rerouteDepartmentId, s.rerouteReason)
        if (err != null) {
            _uiState.update { it.copy(errorMessage = err) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val res = officerRepository.rerouteComplaint(id, s.rerouteDepartmentId, s.rerouteReason)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            detail = res.data,
                            fullHistory = res.data.history,
                            rerouteCompleted = true,
                            successMessage = "Rerouted to ${res.data.complaint.departmentName}. Officer notified.",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                    if (res.type == ApiErrorType.CONFLICT) loadComplaint(id, autoStartReview = false)
                }
            }
        }
    }

    // ---- Debug helpers for reviewer verification ----
    fun simulateConflict() {
        val id = activeId ?: return
        viewModelScope.launch {
            officerRepository.simulateConflictOnNextAction(id)
            _uiState.update { it.copy(successMessage = "Conflict armed: next Approve / Reject / Reroute simulates 409 conflict.") }
        }
    }

    fun simulateWithdrawn() {
        val id = activeId ?: return
        viewModelScope.launch {
            officerRepository.simulateWithdrawnByCitizen(id)
            loadComplaint(id, autoStartReview = false)
        }
    }
}

// =============================================================================
// 3. Admin Categories & Departments Management ViewModel (Screen 7)
// =============================================================================

data class AdminCategoriesUiState(
    val isLoading: Boolean = true,
    val categories: List<AdminCategory> = emptyList(),
    val departments: List<Department> = emptyList(),
    val showEditDialog: Boolean = false,
    val editingCategoryId: String? = null,
    val editName: String = "",
    val editDepartmentId: String = "",
    val editIsActive: Boolean = true,
    val isSaving: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminCategoriesViewModel @Inject constructor(
    private val officerRepository: OfficerRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminCategoriesUiState())
    val uiState: StateFlow<AdminCategoriesUiState> = _uiState.asStateFlow()

    init {
        loadAll()
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val deptsRes = officerRepository.getDepartments()
            val catsRes = officerRepository.getAdminCategories()
            val depts = (deptsRes as? ApiResult.Success)?.data.orEmpty()
            when (catsRes) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        departments = depts,
                        categories = catsRes.data,
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoading = false, departments = depts, errorMessage = catsRes.message)
                }
            }
        }
    }

    fun openAddDialog() {
        val defaultDept = _uiState.value.departments.firstOrNull()?.id.orEmpty()
        _uiState.update {
            it.copy(
                showEditDialog = true,
                editingCategoryId = null,
                editName = "",
                editDepartmentId = defaultDept,
                editIsActive = true,
                errorMessage = null,
            )
        }
    }

    fun openEditDialog(category: AdminCategory) {
        _uiState.update {
            it.copy(
                showEditDialog = true,
                editingCategoryId = category.id,
                editName = category.name,
                editDepartmentId = category.departmentId,
                editIsActive = category.isActive,
                errorMessage = null,
            )
        }
    }

    fun dismissDialog() = _uiState.update { it.copy(showEditDialog = false) }
    fun onNameChange(value: String) = _uiState.update { it.copy(editName = value) }
    fun onDepartmentSelected(dept: Department) = _uiState.update { it.copy(editDepartmentId = dept.id) }
    fun onActiveChange(active: Boolean) = _uiState.update { it.copy(editIsActive = active) }
    fun clearMessage() = _uiState.update { it.copy(message = null, errorMessage = null) }

    fun saveCategory() {
        val s = _uiState.value
        if (s.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val res = if (s.editingCategoryId == null) {
                officerRepository.createCategory(s.editName, s.editDepartmentId, s.editIsActive)
            } else {
                officerRepository.updateCategory(s.editingCategoryId, s.editName, s.editDepartmentId, s.editIsActive)
            }
            when (res) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            showEditDialog = false,
                            message = if (s.editingCategoryId == null) "Category '${res.data.name}' added." else "Category '${res.data.name}' updated.",
                        )
                    }
                    loadAll()
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isSaving = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun toggleCategoryActive(category: AdminCategory) {
        viewModelScope.launch {
            when (val res = officerRepository.updateCategory(category.id, category.name, category.departmentId, !category.isActive)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            message = if (res.data.isActive) "'${res.data.name}' activated." else "'${res.data.name}' deactivated.",
                        )
                    }
                    loadAll()
                }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }
}
