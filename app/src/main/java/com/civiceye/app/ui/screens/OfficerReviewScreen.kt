package com.civiceye.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.Department
import com.civiceye.app.ui.components.BannerType
import com.civiceye.app.ui.components.CategoryCompareRow
import com.civiceye.app.ui.components.DepartmentPicker
import com.civiceye.app.ui.components.HistoryTimeline
import com.civiceye.app.ui.components.OfficerStatusChip
import com.civiceye.app.ui.components.ReviewActionBar
import com.civiceye.app.ui.components.StatusBanner
import com.civiceye.app.ui.components.ZoomablePhotoDialog
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.utils.OfficerRules
import com.civiceye.app.viewmodel.OfficerReviewUiState
import com.example.BuildConfig
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/**
 * Screen 2 (Officer): Complaint Review + Screen 3 (Approve & Route confirmation dialog).
 *
 * - Photos carousel with pinch-to-zoom and Original / Annotated AI toggle
 * - Embedded OpenStreetMap pin
 * - Citizen's category vs AI category side by side with confidence + Final category dropdown
 * - Department picker (auto-updates from selected final category, still overridable)
 * - Read-only complaint history preview + link to full Screen 6 history
 * - Sticky ReviewActionBar (Approve & Route / Reject / Reroute) respecting offline, withdrawn,
 *   rejected, and conflict states
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficerReviewScreen(
    complaintId: String,
    uiState: OfficerReviewUiState,
    onLoad: (String) -> Unit,
    onToggleAnnotatedAi: () -> Unit,
    onFinalCategorySelected: (AdminCategory) -> Unit,
    onDepartmentSelected: (Department) -> Unit,
    onOpenApproveDialog: () -> Unit,
    onDismissApproveDialog: () -> Unit,
    onApproveRemarksChange: (String) -> Unit,
    onConfirmApprove: () -> Unit,
    onRejectClick: () -> Unit,
    onRerouteClick: () -> Unit,
    onOpenFullHistory: () -> Unit,
    onSimulateConflict: () -> Unit,
    onSimulateWithdrawn: () -> Unit,
    onClearMessages: () -> Unit,
    onBackClick: () -> Unit,
    prioritySection: @Composable () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var zoomedUrl by remember { mutableStateOf<String?>(null) }
    var debugMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(complaintId) {
        onLoad(complaintId)
    }
    LaunchedEffect(uiState.successMessage, uiState.errorMessage) {
        uiState.successMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearMessages()
        }
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearMessages()
        }
    }

    val complaint = uiState.detail?.complaint
    val isWithdrawn = complaint?.complaintStatus == ComplaintStatus.WITHDRAWN
    val canApprove = complaint != null && OfficerRules.canApprove(complaint.complaintStatus)
    val canReject = complaint != null && OfficerRules.canReject(complaint.complaintStatus)
    val canReroute = complaint != null && OfficerRules.canReroute(complaint.complaintStatus)
    val controlsEnabled = canApprove && !uiState.isOffline && !uiState.isBusy && !isWithdrawn

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(complaint?.complaintCode ?: "Complaint Review") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (BuildConfig.USE_MOCK_API && complaint != null) {
                        Box {
                            IconButton(onClick = { debugMenuExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Debug options")
                            }
                            DropdownMenu(
                                expanded = debugMenuExpanded,
                                onDismissRequest = { debugMenuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
                                    text = { Text("Debug: Simulate 409 Conflict") },
                                    onClick = {
                                        debugMenuExpanded = false
                                        onSimulateConflict()
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
                                    text = { Text("Debug: Simulate Citizen Withdrawn") },
                                    onClick = {
                                        debugMenuExpanded = false
                                        onSimulateWithdrawn()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (complaint != null) {
                ReviewActionBar(
                    canApprove = canApprove,
                    canReject = canReject,
                    canReroute = canReroute,
                    isBusy = uiState.isBusy,
                    isOffline = uiState.isOffline,
                    onApproveClick = onOpenApproveDialog,
                    onRejectClick = onRejectClick,
                    onRerouteClick = onRerouteClick,
                )
            }
        },
    ) { innerPadding ->
        if (uiState.isLoading && complaint == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CivicTealPrimary)
            }
            return@Scaffold
        }
        if (complaint == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Unable to load complaint details.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("officer_review_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.offlineBanner != null) {
                StatusBanner(message = uiState.offlineBanner, type = BannerType.INFO)
            }
            if (isWithdrawn) {
                StatusBanner(
                    message = "Withdrawn by citizen — review actions are disabled.",
                    type = BannerType.ERROR,
                )
            }
            if (complaint.complaintStatus == ComplaintStatus.REJECTED) {
                StatusBanner(
                    message = "Rejected: ${complaint.rejectionReason ?: "See history for reason."}. Only the citizen can request reopening (Module 8).",
                    type = BannerType.ERROR,
                )
            }

            // Status & metadata header (NO citizen phone or email!)
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(complaint.complaintCode, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        OfficerStatusChip(status = complaint.complaintStatus)
                    }
                    Text(
                        text = "Reported by ${complaint.citizenName} · ${complaint.createdAt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = CivicTealPrimary)
                        Text("${complaint.area}, ${complaint.district}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    Text(complaint.description, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Photo carousel + Original / Annotated AI toggle
            if (complaint.photoUrls.isNotEmpty()) {
                val displayUrls = if (uiState.showAnnotatedAi && !complaint.annotatedPhotoUrl.isNullOrBlank()) {
                    listOf(complaint.annotatedPhotoUrl) + complaint.photoUrls.drop(1)
                } else {
                    complaint.photoUrls
                }
                val pagerState = rememberPagerState(pageCount = { displayUrls.size })

                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Photos (tap to zoom)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (!complaint.annotatedPhotoUrl.isNullOrBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = !uiState.showAnnotatedAi,
                                        onClick = { if (uiState.showAnnotatedAi) onToggleAnnotatedAi() },
                                        label = { Text("Original") },
                                    )
                                    FilterChip(
                                        selected = uiState.showAnnotatedAi,
                                        onClick = { if (!uiState.showAnnotatedAi) onToggleAnnotatedAi() },
                                        label = { Text("AI Annotated") },
                                    )
                                }
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        ) { page ->
                            val url = displayUrls[page]
                            AsyncImage(
                                model = url,
                                contentDescription = "Complaint photo ${page + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { zoomedUrl = url },
                            )
                        }
                    }
                }
            }

            // Category comparison + final category + department picker
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Category Verification", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    CategoryCompareRow(
                        citizenCategory = complaint.citizenCategory,
                        aiCategory = complaint.aiCategory,
                        aiConfidence = complaint.aiConfidence,
                        needsManualReview = complaint.needsManualReview,
                        categories = uiState.categories,
                        selectedFinalCategoryId = uiState.selectedFinalCategoryId,
                        enabled = controlsEnabled,
                        onFinalCategorySelected = onFinalCategorySelected,
                    )
                    DepartmentPicker(
                        departments = uiState.departments,
                        selectedDepartmentId = uiState.selectedDepartmentId,
                        label = "Assigned department",
                        enabled = controlsEnabled,
                        onDepartmentSelected = onDepartmentSelected,
                    )
                }
            }

            // Module 9: AI Priority Prediction section
            prioritySection()

            // Embedded OpenStreetMap pin
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Complaint Location", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    EmbeddedReviewMap(
                        latitude = complaint.latitude,
                        longitude = complaint.longitude,
                        title = complaint.complaintCode,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }

            // Immutable history preview + link to Screen 6
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = onOpenFullHistory, modifier = Modifier.testTag("view_full_history_button")) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("View all")
                        }
                    }
                    HistoryTimeline(items = uiState.fullHistory.take(3))
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    // Screen 3: Approve & Route Confirmation Dialog
    if (uiState.showApproveDialog && complaint != null) {
        val finalCatName = uiState.categories.firstOrNull { it.id == uiState.selectedFinalCategoryId }?.name
            ?: complaint.finalCategory
        val deptName = uiState.departments.firstOrNull { it.id == uiState.selectedDepartmentId }?.name
            ?: complaint.departmentName

        AlertDialog(
            onDismissRequest = onDismissApproveDialog,
            title = { Text("Confirm Approve & Route") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Complaint: ${complaint.complaintCode}", fontWeight = FontWeight.SemiBold)
                    Text("Final category: $finalCatName")
                    Text("Department: $deptName")
                    Text(
                        "The citizen's original category ('${complaint.citizenCategory}') stays saved separately. The citizen will be notified.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = uiState.approveRemarks,
                        onValueChange = onApproveRemarksChange,
                        label = { Text("Remarks (optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("approve_remarks_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmApprove,
                    enabled = !uiState.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = CivicTealPrimary, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_approve_button"),
                ) {
                    Text(if (uiState.isBusy) "Approving…" else "Approve & Route")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissApproveDialog) {
                    Text("Cancel")
                }
            },
        )
    }

    zoomedUrl?.let { url ->
        ZoomablePhotoDialog(
            imageModel = url,
            title = complaint?.complaintCode ?: "Photo",
            onDismiss = { zoomedUrl = null },
        )
    }
}

@Composable
private fun EmbeddedReviewMap(
    latitude: Double,
    longitude: Double,
    title: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mapView = remember {
        Configuration.getInstance().userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(16.0)
        }
    }
    DisposableEffect(Unit) {
        mapView.onResume()
        onDispose { mapView.onPause() }
    }
    AndroidView(
        factory = { mapView },
        update = { mv ->
            val point = GeoPoint(latitude, longitude)
            mv.controller.setCenter(point)
            mv.overlays.clear()
            mv.overlays.add(
                Marker(mv).apply {
                    position = point
                    this.title = title
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                },
            )
            mv.invalidate()
        },
        modifier = modifier,
    )
}
