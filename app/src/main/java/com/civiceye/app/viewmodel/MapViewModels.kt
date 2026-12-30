package com.civiceye.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AreaStat
import com.civiceye.app.data.models.Category
import com.civiceye.app.data.models.Hotspot
import com.civiceye.app.data.models.MapBounds
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.data.repository.ComplaintRepository
import com.civiceye.app.data.repository.MapRepository
import com.civiceye.app.utils.GeoUtils
import com.civiceye.app.utils.GpsResult
import com.civiceye.app.utils.LocationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

// ---- Complaint Map Monitoring ----

data class MapUiState(
    val centerLat: Double = GeoUtils.ERODE_LAT,
    val centerLng: Double = GeoUtils.ERODE_LNG,
    val zoom: Double = GeoUtils.DEFAULT_ZOOM,
    val cameraMoveToken: Int = 0,
    val userLat: Double? = null,
    val userLng: Double? = null,
    val hasCenteredOnUser: Boolean = false,
    val lastBounds: MapBounds? = null,
    val filters: MapFilterState = MapFilterState(),
    val appliedInitialArea: String? = null,
    val categories: List<Category> = emptyList(),
    val areas: List<AreaStat> = emptyList(),
    val complaints: List<MapComplaint> = emptyList(),
    val totalInView: Int = 0,
    val truncated: Boolean = false,
    val hotspots: List<Hotspot> = emptyList(),
    val showHotspots: Boolean = false,
    val selectedComplaint: MapComplaint? = null,
    val showFilterSheet: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingHotspots: Boolean = false,
    val isFetchingLocation: Boolean = false,
    val gpsDisabledNotice: Boolean = false,
    val errorMessage: String? = null,
    val isOfflineError: Boolean = false,
)

/**
 * ViewModel for the Complaint Map Monitoring screen (Module 4).
 *
 * Keeps map center, zoom, filters, and last loaded markers across configuration changes
 * and backgrounding. Debounces viewport pan/zoom queries by ~500 ms so fast gestures do not
 * flood the API.
 *
 * TODO(Module 6 - Priority Engine): Add priority filter once severity scoring is built.
 * TODO(Module 7 - Assignment): Show live officer/worker assignment indicators on markers.
 */
@HiltViewModel
class ComplaintMapViewModel @Inject constructor(
    private val mapRepository: MapRepository,
    private val complaintRepository: ComplaintRepository,
    private val locationHelper: LocationHelper,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var viewportDebounceJob: Job? = null

    init {
        loadFilterMetadata()
        loadComplaintsInternal(bounds = null, showLoading = true)
    }

    private fun loadFilterMetadata() {
        viewModelScope.launch {
            when (val cats = complaintRepository.getCategories()) {
                is ApiResult.Success -> _uiState.update { it.copy(categories = cats.data) }
                is ApiResult.Error -> Unit
            }
        }
        viewModelScope.launch {
            when (val areaResult = mapRepository.getAreas()) {
                is ApiResult.Success -> _uiState.update { it.copy(areas = areaResult.data) }
                is ApiResult.Error -> Unit
            }
        }
    }

    /** Applies an area filter when navigated from the Area Overview screen. */
    fun applyInitialAreaIfNeeded(area: String?) {
        val clean = area?.trim()?.takeIf { it.isNotBlank() } ?: return
        if (_uiState.value.appliedInitialArea == clean) return

        val updatedFilters = _uiState.value.filters.copy(area = clean)
        _uiState.update {
            it.copy(
                appliedInitialArea = clean,
                filters = updatedFilters,
                showHotspots = false,
            )
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isOfflineError = false) }
            when (val result = mapRepository.getMapComplaints(filters = updatedFilters, bounds = null)) {
                is ApiResult.Success -> {
                    val first = result.data.items.firstOrNull()
                    _uiState.update { state ->
                        state.copy(
                            complaints = result.data.items,
                            totalInView = result.data.total,
                            truncated = result.data.truncated,
                            isLoading = false,
                            centerLat = first?.latitude ?: state.centerLat,
                            centerLng = first?.longitude ?: state.centerLng,
                            zoom = if (first != null) 14.8 else state.zoom,
                            cameraMoveToken = if (first != null) state.cameraMoveToken + 1 else state.cameraMoveToken,
                        )
                    }
                }
                is ApiResult.Error -> handleMapError(result)
            }
        }
    }

    /** Called by the osmdroid MapListener as the user pans or zooms. Debounced by ~500 ms. */
    fun onViewportChanged(
        bounds: MapBounds,
        centerLat: Double,
        centerLng: Double,
        zoom: Double,
    ) {
        val prev = _uiState.value.lastBounds
        val unchanged = prev != null &&
            abs(prev.minLat - bounds.minLat) < BOUNDS_EPSILON &&
            abs(prev.maxLat - bounds.maxLat) < BOUNDS_EPSILON &&
            abs(prev.minLng - bounds.minLng) < BOUNDS_EPSILON &&
            abs(prev.maxLng - bounds.maxLng) < BOUNDS_EPSILON

        _uiState.update {
            it.copy(
                centerLat = centerLat,
                centerLng = centerLng,
                zoom = zoom,
                lastBounds = bounds,
            )
        }

        if (unchanged && _uiState.value.errorMessage == null) return

        viewportDebounceJob?.cancel()
        viewportDebounceJob = viewModelScope.launch {
            delay(VIEWPORT_DEBOUNCE_MS)
            loadComplaintsInternal(bounds = bounds, showLoading = true)
        }
    }

    fun retryLastLoad() {
        val bounds = if (_uiState.value.filters.area != null) null else _uiState.value.lastBounds
        loadComplaintsInternal(bounds = bounds, showLoading = true)
        if (_uiState.value.areas.isEmpty()) loadFilterMetadata()
        if (_uiState.value.showHotspots && _uiState.value.hotspots.isEmpty()) loadHotspots()
    }

    fun openFilterSheet() {
        _uiState.update { it.copy(showFilterSheet = true) }
    }

    fun dismissFilterSheet() {
        _uiState.update { it.copy(showFilterSheet = false) }
    }

    fun applyFilters(newFilters: MapFilterState) {
        viewportDebounceJob?.cancel()
        _uiState.update {
            it.copy(
                filters = newFilters,
                showFilterSheet = false,
            )
        }
        // When filtering by area or resetting filters, query without tight bounds if needed so matches show.
        val boundsToUse = if (!newFilters.area.isNullOrBlank()) null else _uiState.value.lastBounds
        loadComplaintsInternal(bounds = boundsToUse, showLoading = true)
    }

    fun resetFilters() {
        viewportDebounceJob?.cancel()
        _uiState.update {
            it.copy(
                filters = MapFilterState(),
                appliedInitialArea = null,
                showFilterSheet = false,
            )
        }
        loadComplaintsInternal(bounds = _uiState.value.lastBounds, showLoading = true)
    }

    fun selectComplaint(complaint: MapComplaint?) {
        _uiState.update { it.copy(selectedComplaint = complaint) }
    }

    fun toggleHotspots(enabled: Boolean) {
        _uiState.update { it.copy(showHotspots = enabled) }
        if (enabled && _uiState.value.hotspots.isEmpty()) {
            loadHotspots()
        }
    }

    private fun loadHotspots() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHotspots = true) }
            when (val result = mapRepository.getHotspots(minCount = 5)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(hotspots = result.data, isLoadingHotspots = false)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoadingHotspots = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun focusHotspot(hotspot: Hotspot) {
        _uiState.update {
            it.copy(
                centerLat = hotspot.centerLatitude,
                centerLng = hotspot.centerLongitude,
                zoom = 15.6,
                cameraMoveToken = it.cameraMoveToken + 1,
                selectedComplaint = null,
            )
        }
    }

    fun fetchUserLocation(forceAnimate: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingLocation = true, gpsDisabledNotice = false) }
            when (val gps = locationHelper.fetchCurrentLocation()) {
                is GpsResult.Success -> {
                    _uiState.update { state ->
                        val shouldMove = forceAnimate || !state.hasCenteredOnUser
                        state.copy(
                            userLat = gps.latitude,
                            userLng = gps.longitude,
                            hasCenteredOnUser = true,
                            isFetchingLocation = false,
                            gpsDisabledNotice = false,
                            centerLat = if (shouldMove) gps.latitude else state.centerLat,
                            centerLng = if (shouldMove) gps.longitude else state.centerLng,
                            zoom = if (shouldMove) 15.0 else state.zoom,
                            cameraMoveToken = if (shouldMove) state.cameraMoveToken + 1 else state.cameraMoveToken,
                        )
                    }
                }
                is GpsResult.GpsDisabled -> {
                    _uiState.update {
                        it.copy(isFetchingLocation = false, gpsDisabledNotice = true)
                    }
                }
                is GpsResult.Error -> {
                    _uiState.update {
                        it.copy(isFetchingLocation = false, errorMessage = gps.message)
                    }
                }
            }
        }
    }

    fun dismissGpsNotice() {
        _uiState.update { it.copy(gpsDisabledNotice = false) }
    }

    private fun loadComplaintsInternal(bounds: MapBounds?, showLoading: Boolean) {
        val currentFilters = _uiState.value.filters
        viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null, isOfflineError = false) }
            }
            when (val result = mapRepository.getMapComplaints(filters = currentFilters, bounds = bounds)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            complaints = result.data.items,
                            totalInView = result.data.total,
                            truncated = result.data.truncated,
                            isLoading = false,
                            errorMessage = null,
                            isOfflineError = false,
                        )
                    }
                }
                is ApiResult.Error -> handleMapError(result)
            }
        }
    }

    private fun handleMapError(error: ApiResult.Error) {
        // Keep the last loaded markers on screen so offline users still have situational awareness.
        _uiState.update {
            it.copy(
                isLoading = false,
                errorMessage = error.message,
                isOfflineError = error.type == ApiErrorType.NETWORK,
            )
        }
    }

    companion object {
        private const val VIEWPORT_DEBOUNCE_MS = 500L
        private const val BOUNDS_EPSILON = 0.00025
    }
}

// ---- Area Overview (Officer & Admin) ----

data class AreaOverviewUiState(
    val allAreas: List<AreaStat> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
) {
    val filteredAreas: List<AreaStat>
        get() {
            val q = searchQuery.trim()
            val base = if (q.isEmpty()) {
                allAreas
            } else {
                allAreas.filter { it.area.contains(q, ignoreCase = true) }
            }
            return base.sortedByDescending { it.total }
        }
}

@HiltViewModel
class AreaOverviewViewModel @Inject constructor(
    private val mapRepository: MapRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AreaOverviewUiState())
    val uiState: StateFlow<AreaOverviewUiState> = _uiState.asStateFlow()

    init {
        loadAreas(isRefresh = false)
    }

    fun loadAreas(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.allAreas.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null,
                )
            }
            when (val result = mapRepository.getAreas()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            allAreas = result.data.sortedByDescending { stat -> stat.total },
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }
}
