package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.AdminDepartment
import com.civiceye.app.data.models.AdminSummary
import com.civiceye.app.data.models.AiPerformanceStats
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AreaBreakdownItem
import com.civiceye.app.data.models.AuditLogItem
import com.civiceye.app.data.models.CategoryBreakdownItem
import com.civiceye.app.data.models.CreateDepartmentRequest
import com.civiceye.app.data.models.CreateReportRequest
import com.civiceye.app.data.models.CreateUserRequest
import com.civiceye.app.data.models.DepartmentBreakdownItem
import com.civiceye.app.data.models.PasswordResetResult
import com.civiceye.app.data.models.Permission
import com.civiceye.app.data.models.ReportFormat
import com.civiceye.app.data.models.ReportRequest
import com.civiceye.app.data.models.ReportStatus
import com.civiceye.app.data.models.ReportType
import com.civiceye.app.data.models.ResolutionTimeBucket
import com.civiceye.app.data.models.SystemSettings
import com.civiceye.app.data.models.TrendPoint
import com.civiceye.app.data.models.UpdateDepartmentRequest
import com.civiceye.app.data.models.UpdateUserRequest
import com.civiceye.app.data.models.UserAccount
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.AdminAnalyticsQuery
import com.civiceye.app.data.repository.AdminRepository
import com.civiceye.app.utils.AdminRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

// ---- 1. Admin Dashboard & Analytics ----

data class AdminAnalyticsUiState(
    val isLoading: Boolean = false,
    val query: AdminAnalyticsQuery = AdminAnalyticsQuery(),
    val selectedTab: Int = 0,
    val summary: AdminSummary? = null,
    val trend: List<TrendPoint> = emptyList(),
    val byArea: List<AreaBreakdownItem> = emptyList(),
    val byDepartment: List<DepartmentBreakdownItem> = emptyList(),
    val byCategory: List<CategoryBreakdownItem> = emptyList(),
    val resolutionTime: List<ResolutionTimeBucket> = emptyList(),
    val aiPerformance: AiPerformanceStats? = null,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val updatedAtMillis: Long = 0L,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminDashboardViewModel @Inject constructor(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminAnalyticsUiState())
    val uiState: StateFlow<AdminAnalyticsUiState> = _uiState.asStateFlow()

    fun loadAll(period: AdminAnalyticsPeriod = _uiState.value.query.period) {
        val q = _uiState.value.query.copy(period = period)
        _uiState.update { it.copy(query = q, isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val sum = repository.getSummary(q)
            val tr = repository.getTrend(q)
            val area = repository.getByArea(q)
            val dept = repository.getByDepartment(q)
            val cat = repository.getByCategory(q)
            val resT = repository.getResolutionTime(q)
            val ai = repository.getAiPerformance(q)

            val firstErr = listOf(sum, tr, area, dept, cat, resT, ai)
                .filterIsInstance<ApiResult.Error>()
                .firstOrNull()?.message

            val sumFetch = (sum as? ApiResult.Success)?.data
            _uiState.update { s ->
                s.copy(
                    isLoading = false,
                    summary = sumFetch?.data ?: s.summary,
                    trend = (tr as? ApiResult.Success)?.data?.data ?: s.trend,
                    byArea = (area as? ApiResult.Success)?.data?.data ?: s.byArea,
                    byDepartment = (dept as? ApiResult.Success)?.data?.data ?: s.byDepartment,
                    byCategory = (cat as? ApiResult.Success)?.data?.data ?: s.byCategory,
                    resolutionTime = (resT as? ApiResult.Success)?.data?.data ?: s.resolutionTime,
                    aiPerformance = (ai as? ApiResult.Success)?.data?.data ?: s.aiPerformance,
                    fromCache = sumFetch?.fromCache ?: false,
                    offlineMessage = sumFetch?.offlineMessage,
                    updatedAtMillis = sumFetch?.cachedAtMillis ?: s.updatedAtMillis,
                    errorMessage = firstErr,
                )
            }
        }
    }

    fun applyCustomRange(from: String, to: String) {
        _uiState.update { it.copy(query = it.query.copy(period = AdminAnalyticsPeriod.CUSTOM, dateFrom = from, dateTo = to)) }
        loadAll(AdminAnalyticsPeriod.CUSTOM)
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun clearCacheThen(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.clearCacheAndDownloadedFiles()
            _uiState.value = AdminAnalyticsUiState()
            onDone()
        }
    }
}

// ---- 2. User Management ----

data class AdminUsersUiState(
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val users: List<UserAccount> = emptyList(),
    val departments: List<AdminDepartment> = emptyList(),
    val search: String = "",
    val roleFilter: String? = null,
    val activeFilter: Boolean? = null,
    val page: Int = 1,
    val hasMore: Boolean = false,
    val resetResult: PasswordResetResult? = null,
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminUsersViewModel @Inject constructor(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUsersUiState())
    val uiState: StateFlow<AdminUsersUiState> = _uiState.asStateFlow()

    fun load(resetPage: Boolean = true) {
        viewModelScope.launch {
            val s = _uiState.value
            val nextPage = if (resetPage) 1 else s.page + 1
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val deptsRes = repository.getDepartments()
            when (val res = repository.getUsers(s.roleFilter, null, s.activeFilter, s.search.ifBlank { null }, nextPage, 20)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        users = if (resetPage) res.data.items else (it.users + res.data.items).distinctBy { u -> u.id },
                        departments = (deptsRes as? ApiResult.Success)?.data ?: it.departments,
                        page = res.data.page,
                        hasMore = res.data.hasMore,
                    )
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun updateSearch(q: String) {
        _uiState.update { it.copy(search = q) }
        load(resetPage = true)
    }

    fun selectRole(role: String?) {
        _uiState.update { it.copy(roleFilter = role) }
        load(resetPage = true)
    }

    fun selectActive(active: Boolean?) {
        _uiState.update { it.copy(activeFilter = active) }
        load(resetPage = true)
    }

    fun createUser(request: CreateUserRequest, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, message = null) }
            when (val res = repository.createUser(request)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSubmitting = false, message = "Created ${res.data.fullName}. User must change password at first login.") }
                    load(resetPage = true)
                    onSuccess()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
            }
        }
    }

    fun updateUser(id: String, request: UpdateUserRequest, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = repository.updateUser(id, request)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSubmitting = false, message = "Updated ${res.data.fullName}.") }
                    load(resetPage = true)
                    onSuccess()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
            }
        }
    }

    fun setUserStatus(id: String, active: Boolean, reason: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, message = null) }
            when (val res = repository.updateUserStatus(id, active, reason)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            message = "${res.data.fullName} is now ${if (active) "active" else "inactive"}.",
                        )
                    }
                    load(resetPage = true)
                    onDone()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
            }
        }
    }

    fun resetPassword(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = repository.resetUserPassword(id)) {
                is ApiResult.Success -> _uiState.update { it.copy(isSubmitting = false, resetResult = res.data) }
                is ApiResult.Error -> _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
            }
        }
    }

    fun clearResetResult() = _uiState.update { it.copy(resetResult = null) }
    fun clearMessages() = _uiState.update { it.copy(message = null, errorMessage = null) }
}

// ---- 3. Departments ----

data class AdminDepartmentsUiState(
    val isLoading: Boolean = false,
    val departments: List<AdminDepartment> = emptyList(),
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminDepartmentsViewModel @Inject constructor(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminDepartmentsUiState())
    val uiState: StateFlow<AdminDepartmentsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getDepartments()) {
                is ApiResult.Success -> _uiState.update { it.copy(isLoading = false, departments = res.data) }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun create(name: String, description: String) {
        viewModelScope.launch {
            when (val res = repository.createDepartment(CreateDepartmentRequest(name, description))) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(message = "Created department ${res.data.name}.", errorMessage = null) }
                    load()
                }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun update(id: String, name: String, description: String) {
        viewModelScope.launch {
            when (val res = repository.updateDepartment(id, UpdateDepartmentRequest(name, description))) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(message = "Updated ${res.data.name}.", errorMessage = null) }
                    load()
                }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun setStatus(id: String, active: Boolean) {
        viewModelScope.launch {
            when (val res = repository.updateDepartmentStatus(id, active)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(message = "Updated ${res.data.name} status.", errorMessage = null) }
                    load()
                }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun clearMessages() = _uiState.update { it.copy(message = null, errorMessage = null) }
}

// ---- 4. Roles & Permissions ----

data class AdminPermissionsUiState(
    val isLoading: Boolean = false,
    val selectedRole: UserRole = UserRole.OFFICER,
    val allPermissions: List<Permission> = emptyList(),
    val enabledKeys: Set<String> = emptySet(),
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminPermissionsViewModel @Inject constructor(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminPermissionsUiState())
    val uiState: StateFlow<AdminPermissionsUiState> = _uiState.asStateFlow()

    fun load(role: UserRole = _uiState.value.selectedRole) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, selectedRole = role, errorMessage = null) }
            val perms = repository.getPermissions()
            val rolePerms = repository.getRolePermissions(role.apiValue)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    allPermissions = (perms as? ApiResult.Success)?.data ?: it.allPermissions,
                    enabledKeys = (rolePerms as? ApiResult.Success)?.data?.permissionKeys?.toSet() ?: emptySet(),
                    errorMessage = (rolePerms as? ApiResult.Error)?.message,
                )
            }
        }
    }

    fun togglePermission(key: String, enable: Boolean) {
        val role = _uiState.value.selectedRole
        if (AdminRules.isPermissionLocked(role, key)) return
        val next = _uiState.value.enabledKeys.toMutableSet().apply {
            if (enable) add(key) else remove(key)
        }
        viewModelScope.launch {
            when (val res = repository.updateRolePermissions(role.apiValue, next.toList())) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        enabledKeys = res.data.permissionKeys.toSet(),
                        message = "Updated permissions for ${role.displayName}.",
                        errorMessage = null,
                    )
                }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }
}

// ---- 5. Reports (with 5s polling up to 5 minutes) ----

data class AdminReportsUiState(
    val isLoading: Boolean = false,
    val isCreating: Boolean = false,
    val reports: List<ReportRequest> = emptyList(),
    val downloadedFiles: Map<String, File> = emptyMap(),
    val downloadingIds: Set<String> = emptySet(),
    val pollingTimedOut: Boolean = false,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminReportsViewModel @Inject constructor(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminReportsUiState())
    val uiState: StateFlow<AdminReportsUiState> = _uiState.asStateFlow()
    private var pollJob: Job? = null

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getReports()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            reports = res.data.data,
                            fromCache = res.data.fromCache,
                            offlineMessage = res.data.offlineMessage,
                        )
                    }
                    startPollingIfNeeded()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun startPollingIfNeeded() {
        pollJob?.cancel()
        val pending = _uiState.value.reports.filter {
            it.reportStatus == ReportStatus.QUEUED || it.reportStatus == ReportStatus.GENERATING
        }
        if (pending.isEmpty() || _uiState.value.fromCache) return
        pollJob = viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            var attempts = 0
            while (AdminRules.shouldContinuePolling(System.currentTimeMillis() - startMs, attempts)) {
                delay(AdminRules.REPORT_POLL_INTERVAL_MS)
                attempts++
                var stillPending = false
                val currentList = _uiState.value.reports.toMutableList()
                currentList.forEachIndexed { idx, rep ->
                    if (rep.reportStatus == ReportStatus.QUEUED || rep.reportStatus == ReportStatus.GENERATING) {
                        val updated = (repository.getReport(rep.id) as? ApiResult.Success)?.data
                        if (updated != null) {
                            currentList[idx] = updated
                            if (updated.reportStatus == ReportStatus.QUEUED || updated.reportStatus == ReportStatus.GENERATING) {
                                stillPending = true
                            }
                        } else {
                            stillPending = true
                        }
                    }
                }
                _uiState.update { it.copy(reports = currentList, pollingTimedOut = false) }
                if (!stillPending) return@launch
            }
            _uiState.update { it.copy(pollingTimedOut = true, message = "Still generating, check later.") }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    fun createReport(
        type: ReportType,
        format: ReportFormat,
        period: AdminAnalyticsPeriod,
        customFrom: String?,
        customTo: String?,
        filters: Map<String, String>,
        onCreated: () -> Unit,
    ) {
        AdminRules.validateReportRequest(period, customFrom, customTo)?.let { msg ->
            _uiState.update { it.copy(errorMessage = msg) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCreating = true, errorMessage = null, message = null) }
            val req = CreateReportRequest(
                type = type.apiValue,
                format = format.apiValue,
                period = period.apiValue,
                dateFrom = customFrom?.takeIf { it.isNotBlank() },
                dateTo = customTo?.takeIf { it.isNotBlank() },
                filters = filters,
            )
            when (val res = repository.createReport(req)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isCreating = false, message = "Report requested (${res.data.reportFormat.label}).") }
                    load()
                    onCreated()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isCreating = false, errorMessage = res.message) }
            }
        }
    }

    fun download(report: ReportRequest) {
        viewModelScope.launch {
            _uiState.update { it.copy(downloadingIds = it.downloadingIds + report.id, errorMessage = null) }
            when (val res = repository.downloadReport(report)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        downloadingIds = it.downloadingIds - report.id,
                        downloadedFiles = it.downloadedFiles + (report.id to res.data),
                        message = "Downloaded ${report.reportType.label}.",
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(
                        downloadingIds = it.downloadingIds - report.id,
                        errorMessage = res.message,
                    )
                }
            }
        }
    }

    fun delete(reportId: String) {
        viewModelScope.launch {
            when (val res = repository.deleteReport(reportId)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            downloadedFiles = it.downloadedFiles - reportId,
                            message = "Report and local file deleted.",
                        )
                    }
                    load()
                }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun clearMessages() = _uiState.update { it.copy(message = null, errorMessage = null) }
}

// ---- 6. Audit Log ----

data class AdminAuditLogUiState(
    val isLoading: Boolean = false,
    val items: List<AuditLogItem> = emptyList(),
    val actorSearch: String = "",
    val entityFilter: String? = null,
    val page: Int = 1,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminAuditLogViewModel @Inject constructor(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminAuditLogUiState())
    val uiState: StateFlow<AdminAuditLogUiState> = _uiState.asStateFlow()

    fun load(resetPage: Boolean = true) {
        viewModelScope.launch {
            val s = _uiState.value
            val nextPage = if (resetPage) 1 else s.page + 1
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getAuditLog(actor = s.actorSearch.ifBlank { null }, entity = s.entityFilter, page = nextPage, pageSize = 25)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        items = if (resetPage) res.data.items else (it.items + res.data.items).distinctBy { r -> r.id },
                        page = res.data.page,
                        hasMore = res.data.hasMore,
                    )
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun updateSearch(q: String) {
        _uiState.update { it.copy(actorSearch = q) }
        load(resetPage = true)
    }

    fun selectEntity(entity: String?) {
        _uiState.update { it.copy(entityFilter = entity) }
        load(resetPage = true)
    }
}

// ---- 7. System Settings ----

data class AdminSystemSettingsUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val settings: SystemSettings = AdminRules.defaultSettings(),
    val reopenDaysText: String = "15",
    val confirmDaysText: String = "15",
    val criticalHoursText: String = "24",
    val highHoursText: String = "72",
    val mediumHoursText: String = "168",
    val expiryDaysText: String = "7",
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminSystemSettingsViewModel @Inject constructor(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminSystemSettingsUiState())
    val uiState: StateFlow<AdminSystemSettingsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, message = null) }
            when (val res = repository.getSystemSettings()) {
                is ApiResult.Success -> {
                    val s = res.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            settings = s,
                            reopenDaysText = s.reopenWindowDays.toString(),
                            confirmDaysText = s.confirmWindowDays.toString(),
                            criticalHoursText = s.overdueHoursCritical.toString(),
                            highHoursText = s.overdueHoursHigh.toString(),
                            mediumHoursText = s.overdueHoursMedium.toString(),
                            expiryDaysText = s.reportExpiryDays.toString(),
                        )
                    }
                }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun updateField(block: AdminSystemSettingsUiState.() -> AdminSystemSettingsUiState) {
        _uiState.update { it.block().copy(message = null, errorMessage = null) }
    }

    fun resetToDefaults() {
        val d = AdminRules.defaultSettings()
        _uiState.update {
            it.copy(
                reopenDaysText = d.reopenWindowDays.toString(),
                confirmDaysText = d.confirmWindowDays.toString(),
                criticalHoursText = d.overdueHoursCritical.toString(),
                highHoursText = d.overdueHoursHigh.toString(),
                mediumHoursText = d.overdueHoursMedium.toString(),
                expiryDaysText = d.reportExpiryDays.toString(),
                message = "Defaults loaded — tap Save to apply.",
                errorMessage = null,
            )
        }
    }

    fun save() {
        val s = _uiState.value
        val candidate = SystemSettings(
            reopenWindowDays = s.reopenDaysText.toIntOrNull() ?: -1,
            confirmWindowDays = s.confirmDaysText.toIntOrNull() ?: -1,
            overdueHoursCritical = s.criticalHoursText.toIntOrNull() ?: -1,
            overdueHoursHigh = s.highHoursText.toIntOrNull() ?: -1,
            overdueHoursMedium = s.mediumHoursText.toIntOrNull() ?: -1,
            reportExpiryDays = s.expiryDaysText.toIntOrNull() ?: -1,
        )
        AdminRules.validateSystemSettings(candidate)?.let { msg ->
            _uiState.update { it.copy(errorMessage = msg) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, message = null) }
            when (val res = repository.updateSystemSettings(candidate)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(isSaving = false, settings = res.data, message = "System settings saved and logged.")
                }
                is ApiResult.Error -> _uiState.update { it.copy(isSaving = false, errorMessage = res.message) }
            }
        }
    }
}
