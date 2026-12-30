package com.civiceye.app.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.local.NotificationPreferencesStorage
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.NotificationPreferences
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.ReopenStatus
import com.civiceye.app.data.models.TrackedComplaint
import com.civiceye.app.data.repository.TrackingRepository
import com.civiceye.app.notifications.NotificationHelper
import com.civiceye.app.utils.CompressionResult
import com.civiceye.app.utils.ImageCompressor
import com.civiceye.app.utils.TrackingUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

// ---- Track Complaint Screen (with 30s foreground auto-refresh) ----

data class TrackComplaintUiState(
    val query: String = "",
    val tracked: TrackedComplaint? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val errorMessage: String? = null,
    val debugMessage: String? = null,
)

@HiltViewModel
class TrackComplaintViewModel @Inject constructor(
    private val trackingRepository: TrackingRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrackComplaintUiState())
    val uiState: StateFlow<TrackComplaintUiState> = _uiState.asStateFlow()

    private var autoRefreshJob: Job? = null

    fun onQueryChange(value: String) {
        _uiState.update { it.copy(query = value, errorMessage = null, debugMessage = null) }
    }

    fun searchComplaint(codeOverride: String? = null) {
        val code = (codeOverride ?: _uiState.value.query).trim()
        if (code.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Enter a complaint ID (e.g. CE-2026-3006).") }
            return
        }
        _uiState.update { it.copy(query = code) }
        fetchStatus(code = code, silentRefresh = false)
    }

    fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(AUTO_REFRESH_INTERVAL_MS)
                val code = _uiState.value.tracked?.complaintCode ?: continue
                fetchStatus(code = code, silentRefresh = true)
            }
        }
    }

    fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    fun simulateNextStatus() {
        val code = _uiState.value.tracked?.complaintCode ?: return
        viewModelScope.launch {
            when (val res = trackingRepository.simulateStatusChange(code)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            tracked = res.data,
                            fromCache = false,
                            offlineMessage = null,
                            debugMessage = "Simulated update: ${res.data.complaintStatus.label}. Notification sent!",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(debugMessage = res.message) }
                }
            }
        }
    }

    private fun fetchStatus(code: String, silentRefresh: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !silentRefresh && it.tracked?.complaintCode != code.uppercase(Locale.US),
                    isRefreshing = silentRefresh,
                    errorMessage = null,
                )
            }
            when (val res = trackingRepository.trackComplaint(code)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            tracked = res.data.data,
                            fromCache = res.data.fromCache,
                            offlineMessage = res.data.offlineMessage,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            tracked = if (silentRefresh) it.tracked else null,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        stopAutoRefresh()
        super.onCleared()
    }

    companion object {
        const val AUTO_REFRESH_INTERVAL_MS = 30_000L
    }
}

// ---- Notification Centre & Unread Badge ----

data class NotificationsUiState(
    val items: List<AppNotification> = emptyList(),
    val unreadCount: Int = 0,
    val unreadOnly: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val fromCache: Boolean = false,
    val offlineMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val trackingRepository: TrackingRepository,
    private val tokenStorage: SecureTokenStorage,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null
    private var countJob: Job? = null
    private var allItems: List<AppNotification> = emptyList()

    fun bindToCurrentUser() {
        viewModelScope.launch {
            val userId = tokenStorage.getUser()?.id ?: run {
                observeJob?.cancel()
                countJob?.cancel()
                allItems = emptyList()
                _uiState.value = NotificationsUiState()
                return@launch
            }
            observeJob?.cancel()
            observeJob = viewModelScope.launch {
                trackingRepository.observeNotifications(userId).collect { list ->
                    allItems = list
                    _uiState.update { state ->
                        val visible = if (state.unreadOnly) list.filter { !it.isRead } else list
                        state.copy(items = visible, unreadCount = TrackingUtils.computeUnreadCount(list))
                    }
                }
            }
            countJob?.cancel()
            countJob = viewModelScope.launch {
                trackingRepository.observeUnreadCount(userId).collect { count ->
                    _uiState.update { it.copy(unreadCount = count) }
                }
            }
            refresh(isPullToRefresh = false)
        }
    }

    fun refresh(isPullToRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isPullToRefresh && allItems.isEmpty(),
                    isRefreshing = isPullToRefresh,
                    errorMessage = null,
                )
            }
            when (val res = trackingRepository.refreshNotifications(unreadOnly = false)) {
                is ApiResult.Success -> {
                    val list = res.data.data.items
                    allItems = list
                    _uiState.update { state ->
                        state.copy(
                            items = if (state.unreadOnly) list.filter { !it.isRead } else list,
                            unreadCount = res.data.data.unreadCount,
                            fromCache = res.data.fromCache,
                            offlineMessage = res.data.offlineMessage,
                            isLoading = false,
                            isRefreshing = false,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, isRefreshing = false, errorMessage = res.message)
                    }
                }
            }
        }
    }

    fun setUnreadOnly(onlyUnread: Boolean) {
        _uiState.update { state ->
            val visible = if (onlyUnread) allItems.filter { !it.isRead } else allItems
            state.copy(unreadOnly = onlyUnread, items = visible)
        }
    }

    fun markAsRead(notificationId: String) {
        viewModelScope.launch {
            trackingRepository.markAsRead(notificationId)
        }
    }

    fun markAllAsRead() {
        viewModelScope.launch {
            trackingRepository.markAllAsRead()
        }
    }

    fun deleteNotification(notificationId: String) {
        viewModelScope.launch {
            trackingRepository.deleteNotification(notificationId)
        }
    }

    fun simulateDebugNotification() {
        viewModelScope.launch {
            trackingRepository.simulateStatusChange("CE-2026-3006")
        }
    }
}

// ---- Reopen Complaint Screen ----

data class ReopenComplaintUiState(
    val complaintId: String = "",
    val reason: String = "",
    val reasonError: String? = null,
    val photos: List<LocalPhotoItem> = emptyList(),
    val isCompressingPhoto: Boolean = false,
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val existingPending: ReopenRequest? = null,
    val submittedSuccess: ReopenRequest? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class ReopenComplaintViewModel @Inject constructor(
    private val trackingRepository: TrackingRepository,
    private val imageCompressor: ImageCompressor,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReopenComplaintUiState())
    val uiState: StateFlow<ReopenComplaintUiState> = _uiState.asStateFlow()

    fun loadExisting(complaintId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(complaintId = complaintId, isLoading = true, errorMessage = null) }
            when (val res = trackingRepository.getReopenRequests(complaintId)) {
                is ApiResult.Success -> {
                    val pending = res.data.firstOrNull { it.reopenStatus == ReopenStatus.PENDING }
                    _uiState.update { it.copy(isLoading = false, existingPending = pending) }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun onReasonChange(value: String) {
        _uiState.update { it.copy(reason = value, reasonError = null, errorMessage = null) }
    }

    fun createCameraOutputFile(): File = imageCompressor.createTempCameraFile()

    fun addPhotosFromUris(uris: List<Uri>) {
        val remaining = TrackingUtils.MAX_REOPEN_PHOTOS - _uiState.value.photos.size
        if (remaining <= 0 || uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCompressingPhoto = true, errorMessage = null) }
            val added = mutableListOf<LocalPhotoItem>()
            var lastError: String? = null
            for (uri in uris.take(remaining)) {
                when (val result = imageCompressor.compressFromUri(uri)) {
                    is CompressionResult.Success -> added += result.photo
                    is CompressionResult.Error -> lastError = result.message
                }
            }
            _uiState.update {
                it.copy(
                    photos = it.photos + added,
                    isCompressingPhoto = false,
                    errorMessage = lastError,
                )
            }
        }
    }

    fun removePhoto(id: String) {
        _uiState.update { state ->
            state.copy(photos = state.photos.filterNot { it.id == id })
        }
    }

    fun submit() {
        val s = _uiState.value
        val err = TrackingUtils.validateReopenReason(s.reason)
        if (err != null) {
            _uiState.update { it.copy(reasonError = err) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = trackingRepository.submitReopenRequest(s.complaintId, s.reason, s.photos)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submittedSuccess = res.data,
                            existingPending = res.data,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = res.message) }
                }
            }
        }
    }
}

// ---- Notification Preferences (Profile Screen) ----

@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val prefsStorage: NotificationPreferencesStorage,
    private val trackingRepository: TrackingRepository,
    private val notificationHelper: NotificationHelper,
    private val tokenStorage: SecureTokenStorage,
) : ViewModel() {

    private val _prefs = MutableStateFlow(NotificationPreferences())
    val prefs: StateFlow<NotificationPreferences> = _prefs.asStateFlow()

    private val _testMessage = MutableStateFlow<String?>(null)
    val testMessage: StateFlow<String?> = _testMessage.asStateFlow()

    init {
        viewModelScope.launch {
            prefsStorage.preferencesFlow.collect { _prefs.value = it }
        }
    }

    fun updatePreferences(updated: NotificationPreferences) {
        viewModelScope.launch {
            prefsStorage.updatePreferences(updated)
        }
    }

    fun sendTestNotification() {
        viewModelScope.launch {
            val userId = tokenStorage.getUser()?.id ?: return@launch
            val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            val testNotif = AppNotification(
                id = "test-${System.currentTimeMillis()}",
                userId = userId,
                complaintId = "CE-2026-3007",
                complaintCode = "CE-2026-3007",
                type = NotificationType.REPAIR_COMPLETED.apiValue,
                title = "CivicEye Test Notification",
                message = "Tap to open CE-2026-3007 details. Lock screen hides this body.",
                isRead = false,
                createdAt = now,
            )
            trackingRepository.saveIncomingNotification(testNotif)
            val posted = notificationHelper.showLocalNotificationIfAllowed(
                notification = testNotif,
                prefs = _prefs.value,
                bypassPreferenceCheck = true,
            )
            _testMessage.value = if (posted) {
                "Test notification sent to notification shade and inbox."
            } else {
                "Saved to Notification Centre (enable notification permission for push alerts)."
            }
        }
    }

    fun hasNotificationPermission(): Boolean = notificationHelper.hasNotificationPermission()

    suspend fun shouldPromptPermissionAfterFirstReport(): Boolean {
        return !notificationHelper.hasNotificationPermission() &&
            !prefsStorage.hasPromptedNotificationPermission()
    }

    fun markPermissionPrompted() {
        viewModelScope.launch {
            prefsStorage.markNotificationPermissionPrompted()
        }
    }
}
