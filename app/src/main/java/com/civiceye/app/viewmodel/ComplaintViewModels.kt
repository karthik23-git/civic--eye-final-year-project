package com.civiceye.app.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.AiResultStatus
import com.civiceye.app.data.models.AiSuggestionDecision
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.Category
import com.civiceye.app.data.models.Complaint
import com.civiceye.app.data.models.ComplaintImage
import com.civiceye.app.data.models.ComplaintLocation
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.PhotoPreviewState
import com.civiceye.app.data.models.PredictionPreview
import com.civiceye.app.data.models.ReopenRequest
import com.civiceye.app.data.models.ReopenStatus
import com.civiceye.app.data.models.StatusHistoryItem
import com.civiceye.app.data.models.TrackedComplaint
import com.civiceye.app.data.repository.AiRepository
import com.civiceye.app.data.repository.ComplaintRepository
import com.civiceye.app.data.repository.MapRepository
import com.civiceye.app.data.repository.TrackingRepository
import com.civiceye.app.utils.AiUtils
import com.civiceye.app.utils.ComplaintValidators
import com.civiceye.app.utils.CompressionResult
import com.civiceye.app.utils.GeoUtils
import com.civiceye.app.utils.GpsResult
import com.civiceye.app.utils.ImageCompressor
import com.civiceye.app.utils.LocationHelper
import com.civiceye.app.utils.ReopenEligibility
import com.civiceye.app.utils.TrackingUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import javax.inject.Inject

// ---- Citizen Home ----

data class CitizenHomeUiState(
    val isLoading: Boolean = false,
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val resolvedCount: Int = 0,
    val latestComplaints: List<Complaint> = emptyList(),
    val errorMessage: String? = null,
)

@HiltViewModel
class CitizenHomeViewModel @Inject constructor(
    private val complaintRepository: ComplaintRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CitizenHomeUiState())
    val uiState: StateFlow<CitizenHomeUiState> = _uiState.asStateFlow()

    fun loadHome() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = complaintRepository.getMyComplaints(page = 1, pageSize = 5)) {
                is ApiResult.Success -> {
                    _uiState.value = CitizenHomeUiState(
                        isLoading = false,
                        totalCount = result.data.total,
                        pendingCount = result.data.pendingCount,
                        resolvedCount = result.data.resolvedCount,
                        latestComplaints = result.data.items,
                    )
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = result.message)
                    }
                }
            }
        }
    }
}

// ---- My Complaints List ----

data class MyComplaintsUiState(
    val items: List<Complaint> = emptyList(),
    val selectedStatus: String? = null,
    val searchQuery: String = "",
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class MyComplaintsViewModel @Inject constructor(
    private val complaintRepository: ComplaintRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyComplaintsUiState())
    val uiState: StateFlow<MyComplaintsUiState> = _uiState.asStateFlow()

    fun loadInitial() {
        if (_uiState.value.items.isNotEmpty() || _uiState.value.isLoading) return
        fetchPage(page = 1, isRefresh = false, append = false)
    }

    fun refresh() {
        fetchPage(page = 1, isRefresh = true, append = false)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        fetchPage(page = 1, isRefresh = false, append = false)
    }

    fun onStatusFilterSelected(statusApiValue: String?) {
        _uiState.update { it.copy(selectedStatus = statusApiValue) }
        fetchPage(page = 1, isRefresh = false, append = false)
    }

    fun loadNextPage() {
        val s = _uiState.value
        if (!s.hasMore || s.isLoadingMore || s.isLoading || s.isRefreshing) return
        fetchPage(page = s.page + 1, isRefresh = false, append = true)
    }

    private fun fetchPage(page: Int, isRefresh: Boolean, append: Boolean) {
        val s = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && !append,
                    isRefreshing = isRefresh,
                    isLoadingMore = append,
                    errorMessage = null,
                )
            }
            when (
                val result = complaintRepository.getMyComplaints(
                    status = s.selectedStatus,
                    search = s.searchQuery,
                    page = page,
                    pageSize = PAGE_SIZE,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { current ->
                        val merged = if (append) {
                            (current.items + result.data.items).distinctBy { it.id }
                        } else {
                            result.data.items
                        }
                        current.copy(
                            items = merged,
                            page = result.data.page,
                            hasMore = result.data.hasMore,
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = null,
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

    private companion object {
        const val PAGE_SIZE = 4
    }
}

// ---- Report / Edit Complaint Wizard ----

data class ReportFormUiState(
    val editingComplaintId: String? = null,
    val currentStep: Int = 1, // 1=Category, 2=Details & Photos, 3=Location, 4=Review
    val categories: List<Category> = emptyList(),
    val isLoadingCategories: Boolean = false,
    val selectedCategoryId: String? = null,
    val description: String = "",
    val photos: List<LocalPhotoItem> = emptyList(),
    val isCompressingPhoto: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String = "",
    val area: String = "",
    val district: String = "",
    val isFetchingLocation: Boolean = false,
    val isGeocoding: Boolean = false,
    val gpsDisabledNotice: Boolean = false,
    val nearbyComplaints: List<MapComplaint> = emptyList(),
    val isLoadingNearby: Boolean = false,
    val categoryError: String? = null,
    val descriptionError: String? = null,
    val photoError: String? = null,
    val locationError: String? = null,
    val submitError: String? = null,
    val photoPreviews: Map<String, PhotoPreviewState> = emptyMap(),
    val aiSuggestionDecision: AiSuggestionDecision = AiSuggestionDecision.NONE,
    val isSubmitting: Boolean = false,
    val submittedComplaintId: String? = null,
) {
    val isEditMode: Boolean
        get() = editingComplaintId != null

    val selectedCategory: Category?
        get() = categories.firstOrNull { it.id == selectedCategoryId }

    /** Highest-confidence usable preview across all attached photos. */
    val bestAiPreview: Pair<String, PredictionPreview>?
        get() {
            val succeeded = photoPreviews.mapNotNull { (id, state) ->
                if (state is PhotoPreviewState.Success) id to state.preview else null
            }.toMap()
            return AiUtils.pickBestPreview(succeeded)
        }
}

/**
 * Shared ViewModel for both Report New Issue and Edit Complaint.
 * Keeping form data & AI preview results in the ViewModel preserves inputs across rotation,
 * backgrounding, and failed/offline submit attempts so the user never loses work.
 */
@HiltViewModel
class ReportComplaintViewModel @Inject constructor(
    private val complaintRepository: ComplaintRepository,
    private val mapRepository: MapRepository,
    private val aiRepository: AiRepository,
    private val imageCompressor: ImageCompressor,
    private val locationHelper: LocationHelper,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportFormUiState())
    val uiState: StateFlow<ReportFormUiState> = _uiState.asStateFlow()

    // Tracks active AI preview calls so we cancel on photo removal / screen close and never duplicate calls.
    private val previewJobs = mutableMapOf<String, Job>()
    private val requestedPreviewPhotoIds = mutableSetOf<String>()

    init {
        loadCategories()
    }

    fun loadCategories() {
        if (_uiState.value.categories.isNotEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCategories = true) }
            when (val result = complaintRepository.getCategories()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(categories = result.data, isLoadingCategories = false)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoadingCategories = false, submitError = result.message)
                    }
                }
            }
        }
    }

    /** Initializes fresh report mode with the citizen's default district. */
    fun startNewReport(defaultDistrict: String) {
        if (_uiState.value.editingComplaintId != null || _uiState.value.submittedComplaintId != null) {
            cancelAllAiPreviews()
            val cachedCategories = _uiState.value.categories
            _uiState.value = ReportFormUiState(
                categories = cachedCategories,
                district = defaultDistrict,
            )
            loadCategories()
        } else if (_uiState.value.district.isBlank()) {
            _uiState.update { it.copy(district = defaultDistrict) }
        }
    }

    /** Loads an existing "submitted" complaint into the reusable wizard form for editing. */
    fun startEditReport(complaintId: String) {
        if (_uiState.value.editingComplaintId == complaintId) return
        viewModelScope.launch {
            loadCategories()
            when (val result = complaintRepository.getComplaintById(complaintId)) {
                is ApiResult.Success -> {
                    val c = result.data
                    _uiState.value = ReportFormUiState(
                        editingComplaintId = c.id,
                        currentStep = 1,
                        categories = _uiState.value.categories,
                        selectedCategoryId = c.categoryId,
                        description = c.description,
                        photos = c.images.map {
                            LocalPhotoItem(
                                id = it.id,
                                uriString = it.url,
                                existingImageId = it.id,
                            )
                        },
                        latitude = c.location.latitude,
                        longitude = c.location.longitude,
                        address = c.location.address,
                        area = c.location.area,
                        district = c.location.district,
                    )
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(submitError = result.message) }
                }
            }
        }
    }

    fun selectCategory(categoryId: String) {
        _uiState.update {
            it.copy(selectedCategoryId = categoryId, categoryError = null, submitError = null)
        }
    }

    fun onDescriptionChange(value: String) {
        _uiState.update {
            it.copy(description = value, descriptionError = null, submitError = null)
        }
    }

    fun onAddressChange(value: String) {
        _uiState.update { it.copy(address = value, locationError = null) }
    }

    fun onAreaChange(value: String) {
        _uiState.update { it.copy(area = value, locationError = null) }
    }

    fun onDistrictChange(value: String) {
        _uiState.update { it.copy(district = value, locationError = null) }
    }

    fun createCameraOutputFile(): File = imageCompressor.createTempCameraFile()

    /** Validates and compresses each selected gallery or camera URI. */
    fun addPhotosFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val remainingSlots = ComplaintValidators.MAX_PHOTOS - _uiState.value.photos.size
        if (remainingSlots <= 0) {
            _uiState.update {
                it.copy(photoError = "You can attach up to ${ComplaintValidators.MAX_PHOTOS} photos only.")
            }
            return
        }

        val toProcess = uris.take(remainingSlots)
        viewModelScope.launch {
            _uiState.update { it.copy(isCompressingPhoto = true, photoError = null) }
            val added = mutableListOf<LocalPhotoItem>()
            var lastError: String? = null

            for (uri in toProcess) {
                when (val result = imageCompressor.compressFromUri(uri)) {
                    is CompressionResult.Success -> added += result.photo
                    is CompressionResult.Error -> lastError = result.message
                }
            }

            _uiState.update { state ->
                val skippedMessage = if (uris.size > remainingSlots) {
                    "Only ${ComplaintValidators.MAX_PHOTOS} photos allowed; extra images were skipped."
                } else {
                    lastError
                }
                state.copy(
                    photos = state.photos + added,
                    isCompressingPhoto = false,
                    photoError = skippedMessage,
                    aiSuggestionDecision = if (added.isNotEmpty()) AiSuggestionDecision.NONE else state.aiSuggestionDecision,
                )
            }

            // Trigger optional AI detection preview once for each newly compressed photo (new reports only).
            if (!_uiState.value.isEditMode) {
                added.forEach { photo -> requestAiPreviewIfNeeded(photo) }
            }
        }
    }

    fun removePhoto(photoId: String) {
        // Cancel any in-flight AI preview request for the removed photo.
        previewJobs.remove(photoId)?.cancel()
        requestedPreviewPhotoIds.remove(photoId)
        _uiState.update { state ->
            state.copy(
                photos = state.photos.filterNot { it.id == photoId },
                photoPreviews = state.photoPreviews - photoId,
                photoError = null,
                aiSuggestionDecision = AiSuggestionDecision.NONE,
            )
        }
    }

    /** Retries the AI preview for a specific photo after failure, timeout, or returning online. */
    fun retryAiPreview(photoId: String) {
        val photo = _uiState.value.photos.firstOrNull { it.id == photoId } ?: return
        previewJobs.remove(photoId)?.cancel()
        requestedPreviewPhotoIds.remove(photoId)
        requestAiPreviewIfNeeded(photo)
    }

    /** Called ONLY when the citizen explicitly taps "Use AI suggestion". */
    fun useAiSuggestion(categoryId: String) {
        _uiState.update {
            it.copy(
                selectedCategoryId = categoryId,
                categoryError = null,
                aiSuggestionDecision = AiSuggestionDecision.ACCEPTED,
            )
        }
    }

    /** Called when the citizen taps "Keep my choice" — leaves selected category untouched. */
    fun keepMyCategoryChoice() {
        _uiState.update { it.copy(aiSuggestionDecision = AiSuggestionDecision.KEPT_OWN) }
    }

    private fun requestAiPreviewIfNeeded(photo: LocalPhotoItem) {
        if (!requestedPreviewPhotoIds.add(photo.id)) return // Never call the API twice for the same photo.

        _uiState.update { state ->
            state.copy(photoPreviews = state.photoPreviews + (photo.id to PhotoPreviewState.Loading))
        }

        val job = viewModelScope.launch {
            try {
                // Hard 15-second timeout so a slow backend never stalls reporting.
                val result = withTimeoutOrNull(AiUtils.PREVIEW_TIMEOUT_MS) {
                    aiRepository.predictPreview(photo)
                }
                val nextState = when (result) {
                    null -> PhotoPreviewState.Error("AI check unavailable (timed out). You can still continue.")
                    is ApiResult.Success -> PhotoPreviewState.Success(result.data)
                    is ApiResult.Error -> PhotoPreviewState.Error(
                        message = if (result.type == ApiErrorType.NETWORK) {
                            "AI preview needs internet"
                        } else {
                            "AI check unavailable"
                        },
                        isOffline = result.type == ApiErrorType.NETWORK,
                    )
                }
                _uiState.update { state ->
                    if (state.photos.any { it.id == photo.id }) {
                        state.copy(photoPreviews = state.photoPreviews + (photo.id to nextState))
                    } else {
                        state
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                previewJobs.remove(photo.id)
            }
        }
        previewJobs[photo.id] = job
    }

    private fun cancelAllAiPreviews() {
        previewJobs.values.forEach { it.cancel() }
        previewJobs.clear()
        requestedPreviewPhotoIds.clear()
    }

    fun fetchCurrentLocation() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isFetchingLocation = true, gpsDisabledNotice = false, locationError = null)
            }
            when (val gps = locationHelper.fetchCurrentLocation()) {
                is GpsResult.Success -> {
                    updatePinLocation(gps.latitude, gps.longitude)
                    _uiState.update { it.copy(isFetchingLocation = false) }
                }
                is GpsResult.GpsDisabled -> {
                    _uiState.update {
                        it.copy(
                            isFetchingLocation = false,
                            gpsDisabledNotice = true,
                            locationError = "GPS is turned off. Turn on location services or drag the pin on the map.",
                        )
                    }
                }
                is GpsResult.Error -> {
                    _uiState.update {
                        it.copy(isFetchingLocation = false, locationError = gps.message)
                    }
                }
            }
        }
    }

    fun dismissGpsNotice() {
        _uiState.update { it.copy(gpsDisabledNotice = false) }
    }

    /** Called when GPS succeeds or the user drags/taps the pin on the osmdroid map. */
    fun updatePinLocation(latitude: Double, longitude: Double) {
        val fallbackDistrict = _uiState.value.district
        val coordText = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
        _uiState.update {
            it.copy(
                latitude = latitude,
                longitude = longitude,
                address = it.address.ifBlank { coordText },
                isGeocoding = true,
                isLoadingNearby = true,
                locationError = null,
                gpsDisabledNotice = false,
            )
        }
        viewModelScope.launch {
            val resolved = locationHelper.reverseGeocode(latitude, longitude, fallbackDistrict)
            _uiState.update {
                it.copy(
                    address = resolved.address,
                    area = resolved.area.ifBlank { it.area },
                    district = resolved.district.ifBlank { it.district },
                    isGeocoding = false,
                )
            }
        }
        // Non-blocking lookup of nearby public complaints within 500 m (info only).
        // TODO(Module 10 - Duplicate Detection): Offer merge/upvote when a duplicate is detected.
        viewModelScope.launch {
            when (
                val nearby = mapRepository.getNearbyComplaints(
                    latitude = latitude,
                    longitude = longitude,
                    radiusMeters = GeoUtils.DEFAULT_NEARBY_RADIUS_METERS,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(nearbyComplaints = nearby.data, isLoadingNearby = false)
                    }
                }
                is ApiResult.Error -> {
                    // Never block reporting if nearby lookup fails.
                    _uiState.update { it.copy(isLoadingNearby = false) }
                }
            }
        }
    }

    fun goToStep(step: Int) {
        _uiState.update { it.copy(currentStep = step.coerceIn(1, 4), submitError = null) }
    }

    fun goBackStep() {
        _uiState.update { it.copy(currentStep = (it.currentStep - 1).coerceAtLeast(1), submitError = null) }
    }

    /** Validates the active step before advancing the wizard. */
    fun validateAndAdvance() {
        val s = _uiState.value
        when (s.currentStep) {
            1 -> {
                val err = ComplaintValidators.validateCategory(s.selectedCategoryId)
                if (err != null) {
                    _uiState.update { it.copy(categoryError = err) }
                } else {
                    _uiState.update { it.copy(currentStep = 2, categoryError = null) }
                }
            }
            2 -> {
                val descErr = ComplaintValidators.validateDescription(s.description)
                val photoErr = if (s.isEditMode) null else ComplaintValidators.validatePhotoCount(s.photos.size)
                if (descErr != null || photoErr != null) {
                    _uiState.update { it.copy(descriptionError = descErr, photoError = photoErr) }
                } else {
                    _uiState.update { it.copy(currentStep = 3, descriptionError = null, photoError = null) }
                }
            }
            3 -> {
                val locErr = ComplaintValidators.validateLocation(s.latitude, s.longitude, s.district)
                if (locErr != null) {
                    _uiState.update { it.copy(locationError = locErr) }
                } else {
                    _uiState.update { it.copy(currentStep = 4, locationError = null) }
                }
            }
        }
    }

    fun submitComplaint() {
        val s = _uiState.value
        if (s.isSubmitting) return // Prevent double submission.

        val catErr = ComplaintValidators.validateCategory(s.selectedCategoryId)
        val descErr = ComplaintValidators.validateDescription(s.description)
        val photoErr = if (s.isEditMode) null else ComplaintValidators.validatePhotoCount(s.photos.size)
        val locErr = ComplaintValidators.validateLocation(s.latitude, s.longitude, s.district)

        if (catErr != null || descErr != null || photoErr != null || locErr != null) {
            _uiState.update {
                it.copy(
                    categoryError = catErr,
                    descriptionError = descErr,
                    photoError = photoErr,
                    locationError = locErr,
                    submitError = catErr ?: descErr ?: photoErr ?: locErr,
                )
            }
            return
        }

        val lat = s.latitude ?: return
        val lng = s.longitude ?: return
        val catId = s.selectedCategoryId ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, submitError = null) }
            val result = if (s.editingComplaintId != null) {
                complaintRepository.updateComplaint(
                    id = s.editingComplaintId,
                    categoryId = catId,
                    description = s.description,
                    latitude = lat,
                    longitude = lng,
                    address = s.address,
                    area = s.area,
                    district = s.district,
                )
            } else {
                complaintRepository.submitComplaint(
                    categoryId = catId,
                    description = s.description,
                    latitude = lat,
                    longitude = lng,
                    address = s.address,
                    area = s.area,
                    district = s.district,
                    photos = s.photos,
                )
            }

            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submittedComplaintId = result.data.id,
                            submitError = null,
                        )
                    }
                }
                is ApiResult.Error -> {
                    // Keep all filled form fields intact so the user can retry after fixing connectivity.
                    _uiState.update {
                        it.copy(isSubmitting = false, submitError = result.message)
                    }
                }
            }
        }
    }

    fun clearSubmittedState() {
        cancelAllAiPreviews()
        val cached = _uiState.value.categories
        _uiState.value = ReportFormUiState(categories = cached)
    }

    override fun onCleared() {
        cancelAllAiPreviews()
        super.onCleared()
    }
}

// ---- Complaint Details & Withdraw ----

data class ComplaintDetailUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val complaint: Complaint? = null,
    val isTrackedFallback: Boolean = false,
    val isOwner: Boolean = true,
    val reopenEligibility: ReopenEligibility? = null,
    val pendingReopenRequest: ReopenRequest? = null,
    val aiResult: AiResult? = null,
    val isAiLoading: Boolean = false,
    val aiErrorMessage: String? = null,
    val aiPollingStopped: Boolean = false,
    val offlineMessage: String? = null,
    val debugMessage: String? = null,
    val errorMessage: String? = null,
    val withdrawReason: String = "",
    val withdrawReasonError: String? = null,
    val isWithdrawing: Boolean = false,
    val showWithdrawDialog: Boolean = false,
    val actionSuccess: String? = null,
)

@HiltViewModel
class ComplaintDetailViewModel @Inject constructor(
    private val complaintRepository: ComplaintRepository,
    private val mapRepository: MapRepository,
    private val trackingRepository: TrackingRepository,
    private val aiRepository: AiRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ComplaintDetailUiState())
    val uiState: StateFlow<ComplaintDetailUiState> = _uiState.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var aiPollJob: Job? = null
    private val simulatedOverrides = mutableMapOf<String, TrackedComplaint>()

    fun loadComplaint(id: String, silentRefresh: Boolean = false) {
        viewModelScope.launch {
            val isSame = _uiState.value.complaint?.id.equals(id, ignoreCase = true)
            if (!isSame && !silentRefresh) {
                stopAiPolling()
            }
            _uiState.update { state ->
                state.copy(
                    isLoading = !silentRefresh && !isSame,
                    isRefreshing = silentRefresh,
                    complaint = if (isSame || silentRefresh) state.complaint else null,
                    isTrackedFallback = if (isSame || silentRefresh) state.isTrackedFallback else false,
                    isOwner = if (isSame || silentRefresh) state.isOwner else true,
                    reopenEligibility = if (isSame || silentRefresh) state.reopenEligibility else null,
                    pendingReopenRequest = if (isSame || silentRefresh) state.pendingReopenRequest else null,
                    aiResult = if (isSame || silentRefresh) state.aiResult else null,
                    aiErrorMessage = if (isSame || silentRefresh) state.aiErrorMessage else null,
                    aiPollingStopped = if (isSame || silentRefresh) state.aiPollingStopped else false,
                    offlineMessage = if (isSame || silentRefresh) state.offlineMessage else null,
                    debugMessage = if (isSame || silentRefresh) state.debugMessage else null,
                    errorMessage = null,
                )
            }
            if (!silentRefresh) {
                loadAiResult(id)
            }
            when (val result = complaintRepository.getComplaintById(id)) {
                is ApiResult.Success -> {
                    val raw = result.data
                    val override = simulatedOverrides[raw.id.uppercase(Locale.US)]
                    val c = if (override != null &&
                        TrackingUtils.stageIndexFor(override.complaintStatus) >
                        TrackingUtils.stageIndexFor(raw.complaintStatus)
                    ) {
                        mergeTrackedOntoComplaint(raw, override)
                    } else {
                        raw
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            complaint = c,
                            isTrackedFallback = false,
                            isOwner = c.citizenId.isNotBlank(),
                            offlineMessage = null,
                            errorMessage = null,
                        )
                    }
                    loadReopenInfo(c)
                }
                is ApiResult.Error -> {
                    // Fallback 1: check Module 8 tracking endpoint (supports CE-2026-30xx, offline Room cache, and public codes).
                    val trackedRes = trackingRepository.trackComplaint(id)
                    if (trackedRes is ApiResult.Success) {
                        val cached = trackedRes.data
                        val complaint = mapTrackedToComplaint(cached.data)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                complaint = complaint,
                                isTrackedFallback = true,
                                isOwner = cached.data.isOwner,
                                offlineMessage = cached.offlineMessage,
                                errorMessage = null,
                            )
                        }
                        loadReopenInfo(complaint)
                        return@launch
                    }

                    // Fallback 2: read-only privacy-safe summary for Module 4 map markers.
                    val fallback = findMapComplaintFallback(id)
                    if (fallback != null) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                complaint = fallback,
                                isTrackedFallback = true,
                                isOwner = false,
                                offlineMessage = null,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = if (silentRefresh) null else result.message,
                            )
                        }
                    }
                }
            }
        }
    }

    /** Periodically refreshes complaint status every 30 s while the screen stays in foreground. */
    fun startAutoRefresh(id: String) {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(AUTO_REFRESH_INTERVAL_MS)
                loadComplaint(id, silentRefresh = true)
            }
        }
    }

    fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
        stopAiPolling()
    }

    /** Manually retries loading the AI detection result and restarts polling if still pending. */
    fun retryAiResult(id: String) {
        stopAiPolling()
        loadAiResult(id)
    }

    private fun loadAiResult(id: String, fromPoll: Boolean = false) {
        viewModelScope.launch {
            if (!fromPoll) {
                _uiState.update {
                    it.copy(isAiLoading = it.aiResult == null, aiErrorMessage = null, aiPollingStopped = false)
                }
            }
            when (val res = aiRepository.getAiResult(id)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            aiResult = res.data,
                            isAiLoading = false,
                            aiErrorMessage = null,
                        )
                    }
                    if (res.data.aiStatus == AiResultStatus.PENDING && !fromPoll) {
                        startAiPendingPolling(id)
                    } else if (res.data.aiStatus != AiResultStatus.PENDING) {
                        stopAiPolling()
                    }
                }
                is ApiResult.Error -> {
                    if (!fromPoll) {
                        _uiState.update {
                            it.copy(
                                isAiLoading = false,
                                aiErrorMessage = if (res.type == ApiErrorType.NETWORK) {
                                    "AI preview needs internet"
                                } else {
                                    "AI check failed, an officer will review it."
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    /** Polls GET /complaints/{id}/ai-result every 10 s while pending, stopping after 2 minutes. */
    private fun startAiPendingPolling(id: String) {
        aiPollJob?.cancel()
        aiPollJob = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            while (isActive && System.currentTimeMillis() - startedAt < AiUtils.PENDING_POLL_MAX_DURATION_MS) {
                delay(AiUtils.PENDING_POLL_INTERVAL_MS)
                val current = _uiState.value.aiResult
                if (current == null || current.aiStatus != AiResultStatus.PENDING) return@launch
                loadAiResult(id, fromPoll = true)
            }
            if (_uiState.value.aiResult?.aiStatus == AiResultStatus.PENDING) {
                _uiState.update { it.copy(aiPollingStopped = true) }
            }
        }
    }

    private fun stopAiPolling() {
        aiPollJob?.cancel()
        aiPollJob = null
    }

    /** Debug-only simulator that advances status in mock mode and triggers a notification. */
    fun simulateNextStatus(id: String) {
        val existing = _uiState.value.complaint
        val code = existing?.id ?: id
        viewModelScope.launch {
            when (val res = trackingRepository.simulateStatusChange(code)) {
                is ApiResult.Success -> {
                    simulatedOverrides[res.data.complaintCode.uppercase(Locale.US)] = res.data
                    val updated = if (existing != null && !_uiState.value.isTrackedFallback) {
                        mergeTrackedOntoComplaint(existing, res.data)
                    } else {
                        mapTrackedToComplaint(res.data)
                    }
                    _uiState.update {
                        it.copy(
                            complaint = updated,
                            offlineMessage = null,
                            debugMessage = "Simulated update: ${updated.complaintStatus.label}. Notification sent!",
                        )
                    }
                    loadReopenInfo(updated)
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(debugMessage = res.message) }
                }
            }
        }
    }

    private fun mergeTrackedOntoComplaint(base: Complaint, tracked: TrackedComplaint): Complaint =
        base.copy(
            status = tracked.status,
            statusHistory = tracked.statusHistory,
            completedAt = tracked.completedAt ?: base.completedAt,
            updatedAt = tracked.updatedAt,
            rejectionReason = tracked.rejectionReason ?: base.rejectionReason,
        )

    private suspend fun loadReopenInfo(complaint: Complaint) {
        val requests = when (val res = trackingRepository.getReopenRequests(complaint.id)) {
            is ApiResult.Success -> res.data
            is ApiResult.Error -> emptyList()
        }
        val pending = requests.firstOrNull { it.reopenStatus == ReopenStatus.PENDING }
        val refTimestamp = complaint.completedAt
            ?: complaint.statusHistory.lastOrNull {
                it.complaintStatus == ComplaintStatus.REPAIRED ||
                    it.complaintStatus == ComplaintStatus.CLOSED
            }?.timestamp
            ?: complaint.updatedAt
        val eligibility = TrackingUtils.checkReopenEligibility(
            status = complaint.complaintStatus,
            referenceTimestamp = refTimestamp,
            existingRequests = requests,
        )
        _uiState.update {
            it.copy(
                reopenEligibility = eligibility,
                pendingReopenRequest = pending,
            )
        }
    }

    private fun mapTrackedToComplaint(t: TrackedComplaint): Complaint {
        val firstTimestamp = t.statusHistory.firstOrNull()?.timestamp ?: t.updatedAt
        val summary = if (t.isOwner) {
            "Tracked status for your ${t.category} report in ${t.area}${if (t.district.isNotBlank()) ", ${t.district}" else ""}."
        } else {
            "Public status view for ${t.category} in ${t.area}${if (t.district.isNotBlank()) ", ${t.district}" else ""}. Personal details are hidden."
        }
        return Complaint(
            id = t.complaintCode,
            citizenId = if (t.isOwner) "owner" else "",
            categoryId = "",
            categoryName = t.category,
            description = summary,
            status = t.status,
            location = ComplaintLocation(
                latitude = 11.3410,
                longitude = 77.7172,
                address = listOf(t.area, t.district).filter { it.isNotBlank() }.joinToString(", "),
                area = t.area,
                district = t.district,
            ),
            images = emptyList(),
            statusHistory = t.statusHistory,
            createdAt = firstTimestamp,
            updatedAt = t.updatedAt,
            rejectionReason = t.rejectionReason,
            completedAt = t.completedAt,
        )
    }

    private suspend fun findMapComplaintFallback(id: String): Complaint? {
        val mapRes = mapRepository.getMapComplaints() as? ApiResult.Success ?: return null
        val item = mapRes.data.items.firstOrNull {
            it.id == id || it.complaintCode == id
        } ?: return null
        return Complaint(
            id = item.complaintCode,
            citizenId = "",
            categoryId = item.categoryId,
            categoryName = item.category,
            description = "Summary view from Map Monitoring in ${item.area}, ${item.district}. Full field notes will appear once Officer/Worker modules connect.",
            status = item.status,
            location = ComplaintLocation(
                latitude = item.latitude,
                longitude = item.longitude,
                address = "${item.area}, ${item.district}",
                area = item.area,
                district = item.district,
            ),
            images = listOfNotNull(
                item.thumbnailUrl?.let { url ->
                    ComplaintImage(id = "map-${item.id}", url = url, caption = item.category)
                },
            ),
            statusHistory = listOf(
                StatusHistoryItem(
                    status = item.status,
                    note = "Current status recorded in ${item.area}.",
                    timestamp = item.createdAt,
                    updatedBy = "CivicEye System",
                ),
            ),
            createdAt = item.createdAt,
            updatedAt = item.createdAt,
        )
    }

    fun openWithdrawDialog() {
        _uiState.update {
            it.copy(showWithdrawDialog = true, withdrawReasonError = null, errorMessage = null)
        }
    }

    fun dismissWithdrawDialog() {
        _uiState.update { it.copy(showWithdrawDialog = false, withdrawReasonError = null) }
    }

    fun onWithdrawReasonChange(reason: String) {
        _uiState.update { it.copy(withdrawReason = reason, withdrawReasonError = null) }
    }

    fun confirmWithdraw() {
        val complaint = _uiState.value.complaint ?: return
        val reason = _uiState.value.withdrawReason
        val err = ComplaintValidators.validateWithdrawReason(reason)
        if (err != null) {
            _uiState.update { it.copy(withdrawReasonError = err) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isWithdrawing = true, withdrawReasonError = null) }
            when (val result = complaintRepository.withdrawComplaint(complaint.id, reason)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isWithdrawing = false,
                            showWithdrawDialog = false,
                            withdrawReason = "",
                            complaint = result.data,
                            actionSuccess = "Complaint ${result.data.id} has been withdrawn.",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isWithdrawing = false, withdrawReasonError = result.message)
                    }
                }
            }
        }
    }

    fun canEdit(complaint: Complaint): Boolean =
        complaint.complaintStatus == ComplaintStatus.SUBMITTED && !_uiState.value.isTrackedFallback

    fun canWithdraw(complaint: Complaint): Boolean =
        complaint.complaintStatus == ComplaintStatus.SUBMITTED && !_uiState.value.isTrackedFallback

    override fun onCleared() {
        stopAutoRefresh()
        super.onCleared()
    }

    companion object {
        const val AUTO_REFRESH_INTERVAL_MS = 30_000L
    }
}
