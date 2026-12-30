package com.civiceye.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.WorkerOutlinedButton
import com.civiceye.app.ui.components.WorkerPrimaryButton
import com.civiceye.app.utils.GeoUtils
import com.civiceye.app.utils.WorkerRules
import com.civiceye.app.viewmodel.TaskDetailUiState
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/**
 * Screen 4 (Worker): Task Location.
 * Displays an osmdroid OpenStreetMap with the complaint pin, worker's live GPS pin,
 * Haversine distance to the site, GPS permission/settings handling, and a 56dp Navigate button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskLocationScreen(
    taskId: String,
    uiState: TaskDetailUiState,
    onLoad: (String) -> Unit,
    onFetchLocation: () -> Unit,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showLocationRationale by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) onFetchLocation()
    }

    LaunchedEffect(taskId) {
        onLoad(taskId)
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) onFetchLocation()
    }

    if (showLocationRationale) {
        AlertDialog(
            onDismissRequest = { showLocationRationale = false },
            title = { Text("Location permission needed") },
            text = { Text("CivicEye needs your GPS position to show distance to the repair site and attach location stamps to evidence photos.") },
            confirmButton = {
                TextButton(onClick = {
                    showLocationRationale = false
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showLocationRationale = false
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    )
                }) { Text("Open Settings") }
            },
        )
    }

    if (uiState.gpsDisabled) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Turn on GPS") },
            text = { Text("Your device location service is off. Enable GPS to calculate distance to the site.") },
            confirmButton = {
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }) { Text("Location Settings") }
            },
            dismissButton = {
                TextButton(onClick = onFetchLocation) { Text("Retry") }
            },
        )
    }

    val task = uiState.detail?.task
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(15.5)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            mapView.onDetach()
        }
    }

    LaunchedEffect(task?.latitude, task?.longitude, uiState.workerLat, uiState.workerLng) {
        if (task == null) return@LaunchedEffect
        mapView.overlays.clear()
        val sitePoint = GeoPoint(task.latitude, task.longitude)
        val siteMarker = Marker(mapView).apply {
            position = sitePoint
            title = task.title
            snippet = task.address
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        mapView.overlays.add(siteMarker)

        if (uiState.workerLat != null && uiState.workerLng != null) {
            val workerPoint = GeoPoint(uiState.workerLat, uiState.workerLng)
            val workerMarker = Marker(mapView).apply {
                position = workerPoint
                title = "Your Location"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            mapView.overlays.add(workerMarker)
        }
        mapView.controller.setCenter(sitePoint)
        mapView.invalidate()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Task Location") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("task_location_screen"),
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize(),
            )

            ElevatedCard(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (task != null) {
                        Text(
                            text = "${task.complaintCode} · ${task.area}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = task.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val distText = uiState.distanceFromSiteMeters?.let {
                            "Distance from your position: ${GeoUtils.formatDistance(it)}"
                        } ?: "Tap Refresh GPS to check your distance to this site."
                        Text(
                            text = distText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        if (!uiState.errorMessage.isNullOrBlank()) {
                            StatusBanner(message = uiState.errorMessage, type = BannerType.ERROR)
                        }
                        WorkerOutlinedButton(
                            text = if (uiState.isFetchingLocation) "Locating..." else "Refresh My GPS",
                            icon = Icons.Rounded.MyLocation,
                            enabled = !uiState.isFetchingLocation,
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onFetchLocation() else showLocationRationale = true
                            },
                        )
                        WorkerPrimaryButton(
                            text = "Navigate in Google Maps",
                            icon = Icons.Rounded.Navigation,
                            onClick = {
                                WorkerRules.openGoogleMapsNavigation(context, task.latitude, task.longitude)
                            },
                            testTag = "location_navigate_maps_button",
                        )
                    }
                }
            }
        }
    }
}
