package com.civiceye.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.civiceye.app.data.models.Hotspot
import com.civiceye.app.data.models.MapBounds
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.ui.components.ComplaintPreviewSheet
import com.civiceye.app.ui.components.MapFilterSheet
import com.civiceye.app.ui.components.MapLegendRow
import com.civiceye.app.ui.components.PermissionDialog
import com.civiceye.app.ui.components.StatusMarker
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.MapUiState
import org.osmdroid.bonuspack.clustering.RadiusMarkerClusterer
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

/**
 * Interactive OpenStreetMap monitoring screen shared by all roles with role-scoped visibility.
 *
 * - Uses osmdroid + osmbonuspack `RadiusMarkerClusterer` for zooming/clustering.
 * - Debounces viewport loads (~500 ms) via [onViewportChanged].
 * - Keeps previous markers visible when offline and provides Retry.
 * - Shows Hotspots toggle & Area Overview button ONLY for Officers and Admins.
 * - Contains NO personal citizen information on markers or preview sheets.
 */
@Composable
fun ComplaintMapScreen(
    uiState: MapUiState,
    userRole: UserRole,
    initialAreaFilter: String?,
    onApplyInitialArea: (String?) -> Unit,
    onViewportChanged: (MapBounds, Double, Double, Double) -> Unit,
    onRetry: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onDismissFilterSheet: () -> Unit,
    onApplyFilters: (MapFilterState) -> Unit,
    onResetFilters: () -> Unit,
    onToggleHotspots: (Boolean) -> Unit,
    onFocusHotspot: (Hotspot) -> Unit,
    onSelectComplaint: (MapComplaint?) -> Unit,
    onViewDetails: (MapComplaint) -> Unit,
    onRequestMyLocation: (Boolean) -> Unit,
    onDismissGpsNotice: () -> Unit,
    onOpenAreaOverview: () -> Unit,
    duplicateGroups: Map<String, com.civiceye.app.data.models.MapDuplicateGroupInfo> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val canViewHotspotsAndAreas = userRole == UserRole.OFFICER || userRole == UserRole.ADMIN

    var showLocationRationale by remember { mutableStateOf(false) }
    var showLocationSettingsDialog by remember { mutableStateOf(false) }
    var lastAppliedMoveToken by remember { mutableIntStateOf(-1) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onRequestMyLocation(true)
        } else {
            val permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                )
            if (permanentlyDenied) {
                showLocationSettingsDialog = true
            }
        }
    }

    fun requestLocationWithRationale() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onRequestMyLocation(true)
        } else {
            showLocationRationale = true
        }
    }

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    LaunchedEffect(initialAreaFilter) {
        if (!initialAreaFilter.isNullOrBlank()) {
            onApplyInitialArea(initialAreaFilter)
        }
    }

    // Center on user location automatically ONLY if permission is already granted.
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted && initialAreaFilter.isNullOrBlank() && !uiState.hasCenteredOnUser) {
            onRequestMyLocation(false)
        }
    }

    if (showLocationRationale) {
        PermissionDialog(
            title = "Location Permission Needed",
            message = "CivicEye uses your device GPS to center the map on your current neighborhood. If you decline, the map starts centered on Erode.",
            confirmText = "Allow Location",
            onConfirm = {
                showLocationRationale = false
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            },
            onDismiss = { showLocationRationale = false },
        )
    }

    if (showLocationSettingsDialog) {
        PermissionDialog(
            title = "Location Permission Disabled",
            message = "Location permission was permanently denied. Open App Settings to enable it, or continue browsing the Erode map manually.",
            confirmText = "Open Settings",
            onConfirm = {
                showLocationSettingsDialog = false
                openAppSettings()
            },
            onDismiss = { showLocationSettingsDialog = false },
        )
    }

    if (uiState.showFilterSheet) {
        MapFilterSheet(
            currentFilters = uiState.filters,
            categories = uiState.categories,
            areas = uiState.areas,
            onApply = onApplyFilters,
            onReset = onResetFilters,
            onDismiss = onDismissFilterSheet,
        )
    }

    val selected = uiState.selectedComplaint
    if (selected != null) {
        ComplaintPreviewSheet(
            complaint = selected,
            duplicateGroup = duplicateGroups[selected.id] ?: duplicateGroups[selected.complaintCode],
            onViewDetails = {
                onSelectComplaint(null)
                onViewDetails(it)
            },
            onDismiss = { onSelectComplaint(null) },
        )
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            minZoomLevel = 6.0
            maxZoomLevel = 19.5
            controller.setZoom(uiState.zoom)
            controller.setCenter(GeoPoint(uiState.centerLat, uiState.centerLng))
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    val clusterIcon = remember { StatusMarker.createClusterIcon(context.resources) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("complaint_map_screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            AndroidView(
                factory = {
                    mapView.addMapListener(object : MapListener {
                        private fun reportViewport() {
                            val box = mapView.boundingBox ?: return
                            val center = mapView.mapCenter ?: return
                            onViewportChanged(
                                MapBounds(
                                    minLat = box.latSouth,
                                    maxLat = box.latNorth,
                                    minLng = box.lonWest,
                                    maxLng = box.lonEast,
                                ),
                                center.latitude,
                                center.longitude,
                                mapView.zoomLevelDouble,
                            )
                        }

                        override fun onScroll(event: ScrollEvent?): Boolean {
                            reportViewport()
                            return false
                        }

                        override fun onZoom(event: ZoomEvent?): Boolean {
                            reportViewport()
                            return false
                        }
                    })
                    mapView
                },
                update = { view ->
                    // Move camera ONLY when explicitly requested (e.g., My Location, Hotspot tap, initial area)
                    if (lastAppliedMoveToken != uiState.cameraMoveToken) {
                        lastAppliedMoveToken = uiState.cameraMoveToken
                        view.controller.setZoom(uiState.zoom)
                        view.controller.animateTo(GeoPoint(uiState.centerLat, uiState.centerLng))
                    }

                    // Rebuild overlays cleanly for updated complaints / hotspots
                    view.overlays.clear()

                    // Hotspot circles (Officer & Admin only)
                    if (canViewHotspotsAndAreas && uiState.showHotspots) {
                        uiState.hotspots.forEach { spot ->
                            val circle = Polygon(view).apply {
                                points = Polygon.pointsAsCircle(
                                    GeoPoint(spot.centerLatitude, spot.centerLongitude),
                                    spot.radiusMeters,
                                )
                                fillPaint.color = AndroidColor.argb(48, 220, 38, 38)
                                outlinePaint.color = AndroidColor.argb(200, 220, 38, 38)
                                outlinePaint.strokeWidth = 3f
                                setOnClickListener { _, _, _ ->
                                    onFocusHotspot(spot)
                                    true
                                }
                            }
                            view.overlays.add(circle)

                            val countBadge = Marker(view).apply {
                                position = GeoPoint(spot.centerLatitude, spot.centerLongitude)
                                icon = StatusMarker.createHotspotLabelBitmap(
                                    context.resources,
                                    spot.complaintCount,
                                )
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                setOnMarkerClickListener { _, _ ->
                                    onFocusHotspot(spot)
                                    true
                                }
                            }
                            view.overlays.add(countBadge)
                        }
                    }

                    // Clustered status-colored complaint markers
                    val clusterer = RadiusMarkerClusterer(context).apply {
                        setIcon(clusterIcon)
                        setRadius(100)
                        setMaxClusteringZoomLevel(16)
                        textPaint.color = AndroidColor.WHITE
                        textPaint.textSize = 13f * context.resources.displayMetrics.density
                        textPaint.isFakeBoldText = true
                    }
                    uiState.complaints.forEach { complaint ->
                        val grp = duplicateGroups[complaint.id] ?: duplicateGroups[complaint.complaintCode]
                        // Collapse linked non-main complaints when their main complaint is also visible.
                        val mainVisible = grp != null && uiState.complaints.any { it.id == grp.mainComplaintId || it.complaintCode == grp.mainComplaintId }
                        if (grp != null && grp.mainComplaintId != complaint.id && grp.mainComplaintId != complaint.complaintCode && mainVisible) {
                            return@forEach
                        }
                        val marker = Marker(view).apply {
                            position = GeoPoint(complaint.latitude, complaint.longitude)
                            icon = StatusMarker.createPinDrawable(
                                context.resources,
                                complaint.complaintStatus,
                                priority = if (canViewHotspotsAndAreas) complaint.priority else null,
                            )
                            title = if (grp != null && grp.memberIds.size > 1) {
                                "${complaint.complaintCode} (x${grp.memberIds.size})"
                            } else {
                                complaint.complaintCode
                            }
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            setOnMarkerClickListener { _, _ ->
                                onSelectComplaint(complaint)
                                true
                            }
                        }
                        clusterer.add(marker)
                    }
                    view.overlays.add(clusterer)

                    // Subtle blue dot for current user location if available
                    if (uiState.userLat != null && uiState.userLng != null) {
                        val userMarker = Marker(view).apply {
                            position = GeoPoint(uiState.userLat, uiState.userLng)
                            icon = StatusMarker.createClusterIcon(context.resources, "#1D4ED8").let {
                                android.graphics.drawable.BitmapDrawable(context.resources, it)
                            }
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            title = "Your location"
                            setInfoWindow(null)
                        }
                        view.overlays.add(userMarker)
                    }

                    view.invalidate()
                },
                modifier = Modifier.fillMaxSize(),
            )

            // ---- Top Control Overlay ----
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val activeCount = uiState.filters.activeFilterCount
                    FilterChip(
                        selected = activeCount > 0,
                        onClick = onOpenFilterSheet,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "Open map filters",
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = {
                            Text(if (activeCount > 0) "Filters ($activeCount)" else "Filters")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            selectedContainerColor = CivicTealContainer,
                            selectedLabelColor = CivicTealPrimary,
                            selectedLeadingIconColor = CivicTealPrimary,
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (activeCount > 0) CivicTealPrimary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .testTag("map_filter_button"),
                    )

                    if (canViewHotspotsAndAreas) {
                        FilterChip(
                            selected = uiState.showHotspots,
                            onClick = { onToggleHotspots(!uiState.showHotspots) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = "Toggle hotspots",
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            label = { Text("Hotspots") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                selectedContainerColor = Color(0xFFFEE2E2),
                                selectedLabelColor = Color(0xFFB91C1C),
                                selectedLeadingIconColor = Color(0xFFB91C1C),
                            ),
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("map_hotspots_toggle"),
                        )

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clickable(onClick = onOpenAreaOverview)
                                .testTag("map_area_overview_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BarChart,
                                    contentDescription = "Area Overview",
                                    tint = CivicTealPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Areas",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CivicTealPrimary,
                                )
                            }
                        }
                    }
                }

                if (canViewHotspotsAndAreas) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val waitingOn = uiState.filters.status == "assigned"
                        val overdueOn = uiState.filters.overdueOnly
                        val criticalOn = uiState.filters.priority == "critical"
                        FilterChip(
                            selected = waitingOn,
                            onClick = {
                                onApplyFilters(uiState.filters.copy(status = if (waitingOn) null else "assigned"))
                            },
                            label = { Text("Waiting to assign") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("map_chip_waiting"),
                        )
                        FilterChip(
                            selected = overdueOn,
                            onClick = {
                                onApplyFilters(uiState.filters.copy(overdueOnly = !overdueOn))
                            },
                            label = { Text("Overdue") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("map_chip_overdue"),
                        )
                        FilterChip(
                            selected = criticalOn,
                            onClick = {
                                onApplyFilters(uiState.filters.copy(priority = if (criticalOn) null else "critical"))
                            },
                            label = { Text("Critical only") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("map_chip_critical"),
                        )
                    }
                }

                MapLegendRow()

                // Offline / error banner keeping last loaded markers intact
                if (!uiState.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (uiState.isOfflineError) {
                                    "Offline: showing last loaded markers."
                                } else {
                                    uiState.errorMessage
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(
                                onClick = onRetry,
                                modifier = Modifier.testTag("map_retry_button"),
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }

                // GPS turned off notice
                if (uiState.gpsDisabledNotice) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 3.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = CivicTealPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "GPS is turned off.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    onDismissGpsNotice()
                                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                },
                            ) {
                                Text("Turn on")
                            }
                            TextButton(onClick = onDismissGpsNotice) {
                                Text("Dismiss")
                            }
                        }
                    }
                }

                // >500 marker truncation warning
                if (uiState.truncated) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFEDD5),
                        border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                    ) {
                        Text(
                            text = "Showing first 500 of ${uiState.totalInView} complaints. Zoom in or filter to narrow results.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9A3412),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Loading indicator pill
            if (uiState.isLoading || uiState.isLoadingHotspots) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, bottom = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = CivicTealPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Updating map...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else if (uiState.complaints.isEmpty() && uiState.errorMessage == null) {
                // Friendly empty state when no complaints match the visible bounds / filters
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, bottom = 16.dp, end = 84.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (uiState.filters.hasActiveFilters) {
                                "No complaints match your filters."
                            } else {
                                "No complaints found in this area."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (uiState.filters.hasActiveFilters) {
                            TextButton(onClick = onResetFilters) {
                                Text("Reset")
                            }
                        }
                    }
                }
            } else {
                // Compact visible marker count pill
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, bottom = 16.dp),
                ) {
                    Text(
                        text = "${uiState.complaints.size} issue${if (uiState.complaints.size == 1) "" else "s"} in view",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // "My location" & refresh buttons
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                FloatingActionButton(
                    onClick = onRetry,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = CivicTealPrimary,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_refresh_fab"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh map markers",
                    )
                }
                FloatingActionButton(
                    onClick = { requestLocationWithRationale() },
                    containerColor = CivicTealPrimary,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier.testTag("map_my_location_fab"),
                ) {
                    if (uiState.isFetchingLocation) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = "Center on my location",
                        )
                    }
                }
            }
        }

        // ---- Hotspots List Below Map (Officer & Admin only) ----
        if (canViewHotspotsAndAreas && uiState.showHotspots) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .testTag("map_hotspots_list"),
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Complaint Hotspots (${uiState.hotspots.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Tap to zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    if (uiState.hotspots.isEmpty() && !uiState.isLoadingHotspots) {
                        Text(
                            text = "No hotspot clusters detected for your department.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(uiState.hotspots) { spot ->
                                ElevatedCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onFocusHotspot(spot) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.elevatedCardColors(
                                        containerColor = Color(0xFFFEF2F2),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFDC2626)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = spot.complaintCount.toString(),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = spot.label.ifBlank { "Cluster zone" },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "Top issue: ${spot.topCategory} • ${spot.radiusMeters.toInt()} m radius",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Zoom",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFB91C1C),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
