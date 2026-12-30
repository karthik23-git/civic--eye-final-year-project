package com.civiceye.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.ui.components.OfficerPrioritySection
import com.civiceye.app.ui.components.TopBar
import com.civiceye.app.ui.components.UnreadBadge
import com.civiceye.app.ui.screens.AccessDeniedScreen
import com.civiceye.app.ui.screens.AdminCategoriesScreen
import com.civiceye.app.ui.screens.AdminHomeScreen
import com.civiceye.app.ui.screens.AdminPrioritySettingsScreen
import com.civiceye.app.ui.screens.AreaOverviewScreen
import com.civiceye.app.ui.screens.AssignWorkerScreen
import com.civiceye.app.ui.screens.AssignedTasksScreen
import com.civiceye.app.ui.screens.CitizenDashboardScreen
import com.civiceye.app.ui.screens.ComplaintDetailScreen
import com.civiceye.app.ui.screens.ComplaintHistoryScreen
import com.civiceye.app.ui.screens.ComplaintMapScreen
import com.civiceye.app.ui.screens.CompleteRepairScreen
import com.civiceye.app.ui.screens.DepartmentPerformanceScreen
import com.civiceye.app.ui.screens.ForgotPasswordScreen
import com.civiceye.app.ui.screens.LoginScreen
import com.civiceye.app.ui.screens.MyComplaintsScreen
import com.civiceye.app.ui.screens.NotificationCentreScreen
import com.civiceye.app.ui.screens.OfficerAllComplaintsScreen
import com.civiceye.app.ui.screens.OfficerComplaintDetailScreen
import com.civiceye.app.ui.screens.OfficerDashboardScreen
import com.civiceye.app.ui.screens.OfficerQueueScreen
import com.civiceye.app.ui.screens.OfficerReviewScreen
import com.civiceye.app.ui.screens.PriorityQueueScreen
import com.civiceye.app.ui.screens.ProfileScreen
import com.civiceye.app.ui.screens.RegisterScreen
import com.civiceye.app.ui.screens.RejectComplaintScreen
import com.civiceye.app.ui.screens.ReopenComplaintScreen
import com.civiceye.app.ui.screens.ReportComplaintScreen
import com.civiceye.app.ui.screens.ReportTaskIssueScreen
import com.civiceye.app.ui.screens.RerouteComplaintScreen
import com.civiceye.app.ui.screens.ResetPasswordScreen
import com.civiceye.app.ui.screens.SplashScreen
import com.civiceye.app.ui.screens.TaskDetailScreen
import com.civiceye.app.ui.screens.TaskLocationScreen
import com.civiceye.app.ui.screens.TrackComplaintScreen
import com.civiceye.app.ui.screens.UploadEvidenceScreen
import com.civiceye.app.ui.screens.WelcomeScreen
import com.civiceye.app.ui.screens.WorkHistoryScreen
import com.civiceye.app.ui.screens.WorkerDetailScreen
import com.civiceye.app.ui.screens.WorkerHomeScreen
import com.civiceye.app.ui.screens.WorkerListScreen
import com.civiceye.app.ui.theme.CivicTealContainer
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.civiceye.app.viewmodel.AdminCategoriesViewModel
import com.civiceye.app.viewmodel.AdminPrioritySettingsViewModel
import com.civiceye.app.viewmodel.AreaOverviewViewModel
import com.civiceye.app.viewmodel.AssignWorkerViewModel
import com.civiceye.app.viewmodel.AssignedTasksTab
import com.civiceye.app.viewmodel.AssignedTasksViewModel
import com.civiceye.app.viewmodel.AuthNavEvent
import com.civiceye.app.viewmodel.AuthViewModel
import com.civiceye.app.viewmodel.CitizenHomeViewModel
import com.civiceye.app.ui.components.CitizenDuplicateBanner
import com.civiceye.app.ui.components.OfficerDuplicatesSection
import com.civiceye.app.ui.components.PublicDuplicateMatchCard
import com.civiceye.app.ui.screens.AddSupportScreen
import com.civiceye.app.ui.screens.AdminDuplicateSettingsScreen
import com.civiceye.app.ui.screens.DuplicateCompareScreen
import com.civiceye.app.ui.screens.DuplicateReviewQueueScreen
import com.civiceye.app.viewmodel.AddSupportViewModel
import com.civiceye.app.viewmodel.AdminDuplicateSettingsViewModel
import com.civiceye.app.viewmodel.ComplaintDetailViewModel
import com.civiceye.app.viewmodel.ComplaintDuplicatesViewModel
import com.civiceye.app.viewmodel.ComplaintMapViewModel
import com.civiceye.app.viewmodel.ComplaintPriorityViewModel
import com.civiceye.app.viewmodel.DuplicateCheckViewModel
import com.civiceye.app.viewmodel.DuplicateCompareViewModel
import com.civiceye.app.viewmodel.DuplicateQueueViewModel
import com.civiceye.app.viewmodel.MyComplaintsViewModel
import com.civiceye.app.viewmodel.NotificationSettingsViewModel
import com.civiceye.app.viewmodel.NotificationsViewModel
import com.civiceye.app.viewmodel.OfficerAllComplaintsViewModel
import com.civiceye.app.viewmodel.OfficerComplaintDetailViewModel
import com.civiceye.app.viewmodel.OfficerDashboardViewModel
import com.civiceye.app.viewmodel.OfficerQueueViewModel
import com.civiceye.app.viewmodel.OfficerReviewViewModel
import com.civiceye.app.viewmodel.PriorityQueueViewModel
import com.civiceye.app.viewmodel.ProfileViewModel
import com.civiceye.app.viewmodel.ReopenComplaintViewModel
import com.civiceye.app.viewmodel.ReportComplaintViewModel
import com.civiceye.app.viewmodel.TaskDetailViewModel
import com.civiceye.app.viewmodel.TrackComplaintViewModel
import com.civiceye.app.viewmodel.WorkerHomeViewModel
import com.civiceye.app.viewmodel.WorkersViewModel
import com.civiceye.app.ui.components.CitizenRepairSection
import com.civiceye.app.ui.screens.verification.AdminVerificationSettingsScreen
import com.civiceye.app.ui.screens.verification.ConfirmRepairScreen
import com.civiceye.app.ui.screens.verification.RepairVerificationScreen
import com.civiceye.app.ui.screens.verification.ReworkScreen
import com.civiceye.app.ui.screens.verification.VerificationQueueScreen
import com.civiceye.app.viewmodel.AdminVerificationSettingsViewModel
import com.civiceye.app.viewmodel.CitizenRepairViewModel
import com.civiceye.app.viewmodel.RepairVerificationViewModel
import com.civiceye.app.viewmodel.ReworkViewModel
import com.civiceye.app.viewmodel.VerificationQueueViewModel
import com.civiceye.app.ui.screens.admin.AdminAnalyticsScreen
import com.civiceye.app.ui.screens.admin.AdminAuditLogScreen
import com.civiceye.app.ui.screens.admin.AdminDashboardScreen
import com.civiceye.app.ui.screens.admin.AdminDepartmentsScreen
import com.civiceye.app.ui.screens.admin.AdminPermissionsScreen
import com.civiceye.app.ui.screens.admin.AdminReportsScreen
import com.civiceye.app.ui.screens.admin.AdminSystemSettingsScreen
import com.civiceye.app.ui.screens.admin.AdminUsersScreen
import com.civiceye.app.viewmodel.AdminAuditLogViewModel
import com.civiceye.app.viewmodel.AdminDashboardViewModel
import com.civiceye.app.viewmodel.AdminDepartmentsViewModel
import com.civiceye.app.viewmodel.AdminPermissionsViewModel
import com.civiceye.app.viewmodel.AdminReportsViewModel
import com.civiceye.app.viewmodel.AdminSystemSettingsViewModel
import com.civiceye.app.viewmodel.AdminUsersViewModel

/**
 * Root Navigation Compose graph for CivicEye (Module 1 + Module 2).
 *
 * Reuses Module 1's session events, 401 redirect, and [RoleGuard] protection,
 * adding Citizen-only routes for Report, Edit, My Complaints, and Complaint Details.
 */
@Composable
fun CivicEyeNavGraph(
    deepLinkComplaintCode: String? = null,
    deepLinkTaskId: String? = null,
    deepLinkReviewId: String? = null,
    deepLinkOfficerComplaintId: String? = null,
    deepLinkOpenReports: Boolean = false,
    deepLinkNotificationId: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    authViewModel: AuthViewModel = hiltViewModel(),
    notificationsViewModel: NotificationsViewModel = hiltViewModel(),
    notificationSettingsViewModel: NotificationSettingsViewModel = hiltViewModel(),
    workerHomeViewModel: WorkerHomeViewModel = hiltViewModel(),
    officerQueueViewModel: OfficerQueueViewModel = hiltViewModel(),
    officerDashboardViewModel: OfficerDashboardViewModel = hiltViewModel(),
    officerAllComplaintsViewModel: OfficerAllComplaintsViewModel = hiltViewModel(),
    priorityQueueViewModel: PriorityQueueViewModel = hiltViewModel(),
    duplicateQueueViewModel: DuplicateQueueViewModel = hiltViewModel(),
    verificationQueueViewModel: VerificationQueueViewModel = hiltViewModel(),
    adminDashboardViewModel: AdminDashboardViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()
    val loginState by authViewModel.loginState.collectAsStateWithLifecycle()
    val registerState by authViewModel.registerState.collectAsStateWithLifecycle()
    val forgotState by authViewModel.forgotState.collectAsStateWithLifecycle()
    val resetState by authViewModel.resetState.collectAsStateWithLifecycle()
    val notificationsState by notificationsViewModel.uiState.collectAsStateWithLifecycle()
    val notificationPrefs by notificationSettingsViewModel.prefs.collectAsStateWithLifecycle()
    val testNotifMessage by notificationSettingsViewModel.testMessage.collectAsStateWithLifecycle()
    val workerHomeState by workerHomeViewModel.uiState.collectAsStateWithLifecycle()

    val currentUser = sessionState.currentUser

    // Bind Room notification stream strictly to the active signed-in user (multi-account isolation).
    LaunchedEffect(currentUser?.id, currentUser?.userRole) {
        notificationsViewModel.bindToCurrentUser()
        if (currentUser?.userRole == UserRole.WORKER) {
            workerHomeViewModel.bindToCurrentWorker()
            verificationQueueViewModel.refreshStats()
        }
        if (currentUser?.userRole == UserRole.OFFICER || currentUser?.userRole == UserRole.ADMIN) {
            officerDashboardViewModel.loadDashboard(isRefresh = false)
            officerAllComplaintsViewModel.loadComplaints(resetPage = true)
            priorityQueueViewModel.loadRecommendations()
            duplicateQueueViewModel.refreshStatsAndGroups()
            verificationQueueViewModel.refreshStats()
        } else if (currentUser?.userRole == UserRole.CITIZEN) {
            duplicateQueueViewModel.refreshSupportedIds()
            duplicateQueueViewModel.refreshMapGroups()
        }
    }

    // Handle notification / civiceye://complaint/{code}, civiceye://task/{taskId}, civiceye://review/{id}, civiceye://dashboard/{id} deep links.
    LaunchedEffect(deepLinkComplaintCode, deepLinkTaskId, deepLinkReviewId, deepLinkOfficerComplaintId, deepLinkOpenReports, currentUser?.id, currentRoute) {
        if (deepLinkComplaintCode.isNullOrBlank() &&
            deepLinkTaskId.isNullOrBlank() &&
            deepLinkReviewId.isNullOrBlank() &&
            deepLinkOfficerComplaintId.isNullOrBlank() &&
            !deepLinkOpenReports
        ) return@LaunchedEffect
        if (currentUser != null) {
            if (currentRoute != null && currentRoute !in Routes.preHomeRoutes) {
                if (!deepLinkNotificationId.isNullOrBlank()) {
                    notificationsViewModel.markAsRead(deepLinkNotificationId)
                }
                val openReports = deepLinkOpenReports
                val taskId = deepLinkTaskId
                val reviewId = deepLinkReviewId
                val officerComplaintId = deepLinkOfficerComplaintId
                val code = deepLinkComplaintCode
                onDeepLinkConsumed()
                when {
                    openReports && currentUser.userRole == UserRole.ADMIN -> navController.navigate(Routes.ADMIN_REPORTS) { launchSingleTop = true }
                    !officerComplaintId.isNullOrBlank() -> navController.navigate(Routes.officerComplaintDetail(officerComplaintId)) { launchSingleTop = true }
                    !reviewId.isNullOrBlank() -> navController.navigate(Routes.officerReview(reviewId)) { launchSingleTop = true }
                    !taskId.isNullOrBlank() -> navController.navigate(Routes.workerTaskDetail(taskId)) { launchSingleTop = true }
                    !code.isNullOrBlank() -> navController.navigate(Routes.complaintDetail(code)) { launchSingleTop = true }
                }
            }
        } else if (currentRoute == Routes.WELCOME) {
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    LaunchedEffect(Unit) {
        authViewModel.navEvents.collect { event ->
            when (event) {
                is AuthNavEvent.ToWelcome -> {
                    if (!deepLinkComplaintCode.isNullOrBlank() ||
                        !deepLinkTaskId.isNullOrBlank() ||
                        !deepLinkReviewId.isNullOrBlank() ||
                        !deepLinkOfficerComplaintId.isNullOrBlank() ||
                        deepLinkOpenReports
                    ) {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        navController.navigate(Routes.WELCOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
                is AuthNavEvent.ToRoleHome -> {
                    val target = Routes.homeForRole(event.user.userRole)
                    navController.navigate(target) {
                        popUpTo(0) { inclusive = true }
                    }
                }
                is AuthNavEvent.ToResetPassword -> {
                    navController.navigate(Routes.resetPassword(event.identifier))
                }
                is AuthNavEvent.ToLogin -> {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }
    }

    val showBottomBar = currentUser != null && currentRoute in Routes.authenticatedRoutes
    val isHomeRoute = currentRoute == Routes.CITIZEN_HOME ||
        currentRoute == Routes.OFFICER_HOME ||
        currentRoute == Routes.WORKER_HOME ||
        currentRoute == Routes.ADMIN_HOME

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (showBottomBar) {
                val title = when (currentRoute) {
                    Routes.PROFILE -> "Profile"
                    Routes.MY_COMPLAINTS -> "My Complaints"
                    Routes.OFFICER_QUEUE -> "Complaint Queue"
                    Routes.WORKER_TASKS -> "Assigned Tasks"
                    Routes.WORKER_HISTORY -> "Work History"
                    Routes.MAP, Routes.MAP_WITH_AREA -> "Complaint Map"
                    Routes.CITIZEN_HOME -> "CivicEye"
                    Routes.WORKER_HOME -> "Worker Home"
                    else -> "${currentUser?.userRole?.displayName.orEmpty()} Home"
                }
                TopBar(
                    title = title,
                    actions = {
                        if (isHomeRoute) {
                            UnreadBadge(
                                unreadCount = notificationsState.unreadCount,
                                onClick = { navController.navigate(Routes.NOTIFICATIONS) },
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (showBottomBar && currentUser != null) {
                CivicEyeBottomBar(
                    currentRoute = currentRoute,
                    showComplaintsTab = currentUser.userRole == UserRole.CITIZEN,
                    showOfficerQueueTab = currentUser.userRole == UserRole.OFFICER || currentUser.userRole == UserRole.ADMIN,
                    showWorkerTabs = currentUser.userRole == UserRole.WORKER,
                    onHomeClick = {
                        val homeRoute = Routes.homeForRole(currentUser.userRole)
                        if (currentRoute != homeRoute) {
                            navController.navigate(homeRoute) {
                                popUpTo(homeRoute) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                    onComplaintsClick = {
                        if (currentRoute != Routes.MY_COMPLAINTS) {
                            navController.navigate(Routes.MY_COMPLAINTS) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onOfficerQueueClick = {
                        if (currentRoute != Routes.OFFICER_QUEUE) {
                            navController.navigate(Routes.OFFICER_QUEUE) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onWorkerTasksClick = {
                        if (currentRoute != Routes.WORKER_TASKS) {
                            navController.navigate(Routes.WORKER_TASKS) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onWorkerHistoryClick = {
                        if (currentRoute != Routes.WORKER_HISTORY) {
                            navController.navigate(Routes.WORKER_HISTORY) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onMapClick = {
                        if (currentRoute != Routes.MAP && currentRoute != Routes.MAP_WITH_AREA) {
                            navController.navigate(Routes.mapWithArea(null)) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onProfileClick = {
                        if (currentRoute != Routes.PROFILE) {
                            navController.navigate(Routes.PROFILE) {
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.padding(if (showBottomBar) innerPadding else PaddingValues())) {
            NavHost(
                navController = navController,
                startDestination = Routes.SPLASH,
            ) {
                composable(Routes.SPLASH) {
                    SplashScreen()
                }

                composable(Routes.WELCOME) {
                    WelcomeScreen(
                        onLoginClick = { navController.navigate(Routes.LOGIN) },
                        onRegisterClick = { navController.navigate(Routes.REGISTER) },
                    )
                }

                composable(Routes.LOGIN) {
                    LoginScreen(
                        uiState = loginState,
                        onIdentifierChange = authViewModel::onLoginIdentifierChange,
                        onPasswordChange = authViewModel::onLoginPasswordChange,
                        onTogglePasswordVisibility = authViewModel::toggleLoginPasswordVisibility,
                        onSubmitLogin = authViewModel::submitLogin,
                        onForgotPasswordClick = { navController.navigate(Routes.FORGOT_PASSWORD) },
                        onRegisterClick = { navController.navigate(Routes.REGISTER) },
                        onBackClick = {
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.WELCOME) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        },
                        onFillDemoCredentials = authViewModel::fillDemoCredentials,
                    )
                }

                composable(Routes.REGISTER) {
                    RegisterScreen(
                        uiState = registerState,
                        onFullNameChange = authViewModel::onRegisterFullNameChange,
                        onEmailChange = authViewModel::onRegisterEmailChange,
                        onMobileChange = authViewModel::onRegisterMobileChange,
                        onDistrictChange = authViewModel::onRegisterDistrictChange,
                        onPasswordChange = authViewModel::onRegisterPasswordChange,
                        onConfirmPasswordChange = authViewModel::onRegisterConfirmPasswordChange,
                        onTogglePasswordVisibility = authViewModel::toggleRegisterPasswordVisibility,
                        onToggleConfirmPasswordVisibility = authViewModel::toggleRegisterConfirmPasswordVisibility,
                        onSubmitRegister = authViewModel::submitRegister,
                        onLoginClick = { navController.navigate(Routes.LOGIN) },
                        onBackClick = { navController.popBackStack() },
                    )
                }

                composable(Routes.FORGOT_PASSWORD) {
                    ForgotPasswordScreen(
                        uiState = forgotState,
                        onIdentifierChange = authViewModel::onForgotIdentifierChange,
                        onSubmit = authViewModel::submitForgotPassword,
                        onBackClick = { navController.popBackStack() },
                    )
                }

                composable(
                    route = Routes.RESET_PASSWORD,
                    arguments = listOf(navArgument("identifier") { type = NavType.StringType }),
                ) { entry ->
                    val identifier = entry.arguments?.getString("identifier").orEmpty()
                    LaunchedEffect(identifier) {
                        authViewModel.prepareResetScreen(identifier)
                    }
                    ResetPasswordScreen(
                        uiState = resetState,
                        onResetCodeChange = authViewModel::onResetCodeChange,
                        onNewPasswordChange = authViewModel::onResetNewPasswordChange,
                        onConfirmPasswordChange = authViewModel::onResetConfirmPasswordChange,
                        onToggleNewPasswordVisibility = authViewModel::toggleResetNewPasswordVisibility,
                        onToggleConfirmPasswordVisibility = authViewModel::toggleResetConfirmPasswordVisibility,
                        onSubmit = authViewModel::submitResetPassword,
                        onBackClick = { navController.popBackStack() },
                    )
                }

                // ---- Module 2: Citizen Home ----
                composable(Routes.CITIZEN_HOME) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.CITIZEN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) { user ->
                        val homeViewModel: CitizenHomeViewModel = hiltViewModel()
                        val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                        CitizenDashboardScreen(
                            user = user,
                            uiState = homeState,
                            onLoadHome = homeViewModel::loadHome,
                            onReportIssueClick = { navController.navigate(Routes.REPORT_COMPLAINT) },
                            onTrackComplaintClick = { navController.navigate(Routes.trackComplaint(null)) },
                            onViewAllComplaintsClick = { navController.navigate(Routes.MY_COMPLAINTS) },
                            onComplaintClick = { id ->
                                navController.navigate(Routes.complaintDetail(id))
                            },
                            onTryRestrictedRoute = { target ->
                                navController.navigate(Routes.homeForRole(target))
                            },
                            onSimulate401 = authViewModel::simulateExpiredSession,
                        )
                    }
                }

                // ---- Module 2: My Complaints ----
                composable(Routes.MY_COMPLAINTS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.CITIZEN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val listViewModel: MyComplaintsViewModel = hiltViewModel()
                        val listState by listViewModel.uiState.collectAsStateWithLifecycle()
                        val dupState by duplicateQueueViewModel.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) { duplicateQueueViewModel.refreshSupportedIds() }
                        MyComplaintsScreen(
                            uiState = listState,
                            supportedComplaintIds = dupState.supportedIds,
                            onLoadInitial = listViewModel::loadInitial,
                            onRefresh = listViewModel::refresh,
                            onSearchQueryChange = listViewModel::onSearchQueryChange,
                            onStatusSelected = listViewModel::onStatusFilterSelected,
                            onLoadMore = listViewModel::loadNextPage,
                            onComplaintClick = { id ->
                                navController.navigate(Routes.complaintDetail(id))
                            },
                        )
                    }
                }

                // ---- Module 2: Report New Issue ----
                composable(Routes.REPORT_COMPLAINT) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.CITIZEN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) { user ->
                        val reportViewModel: ReportComplaintViewModel = hiltViewModel()
                        val reportState by reportViewModel.uiState.collectAsStateWithLifecycle()
                        val dupCheckVm: DuplicateCheckViewModel = hiltViewModel()
                        val dupCheckState by dupCheckVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(reportState.currentStep, reportState.selectedCategoryId, reportState.latitude, reportState.longitude) {
                            val lat = reportState.latitude
                            val lng = reportState.longitude
                            if (reportState.currentStep == 4 && lat != null && lng != null && !reportState.isEditMode) {
                                val firstPhoto = reportState.photos.firstOrNull()?.filePath?.let { java.io.File(it) }
                                val catName = reportState.categories
                                    .firstOrNull { it.id == reportState.selectedCategoryId }
                                    ?.name
                                    ?: reportState.selectedCategoryId.orEmpty()
                                dupCheckVm.checkDuplicates(
                                    category = catName,
                                    latitude = lat,
                                    longitude = lng,
                                    imageFile = firstPhoto,
                                )
                            }
                        }
                        ReportComplaintScreen(
                            uiState = reportState,
                            defaultDistrict = user.district,
                            editingComplaintId = null,
                            onInitNew = reportViewModel::startNewReport,
                            onInitEdit = reportViewModel::startEditReport,
                            onSelectCategory = reportViewModel::selectCategory,
                            onDescriptionChange = reportViewModel::onDescriptionChange,
                            onAddPhotos = reportViewModel::addPhotosFromUris,
                            onRemovePhoto = reportViewModel::removePhoto,
                            onCreateCameraFile = reportViewModel::createCameraOutputFile,
                            onFetchLocation = reportViewModel::fetchCurrentLocation,
                            onPinMoved = reportViewModel::updatePinLocation,
                            onAddressChange = reportViewModel::onAddressChange,
                            onAreaChange = reportViewModel::onAreaChange,
                            onDistrictChange = reportViewModel::onDistrictChange,
                            onNextStep = reportViewModel::validateAndAdvance,
                            onBackStep = reportViewModel::goBackStep,
                            onJumpToStep = reportViewModel::goToStep,
                            onSubmit = reportViewModel::submitComplaint,
                            onTrackComplaint = { newId ->
                                reportViewModel.clearSubmittedState()
                                navController.navigate(Routes.complaintDetail(newId)) {
                                    popUpTo(Routes.CITIZEN_HOME)
                                }
                            },
                            onDoneHome = {
                                reportViewModel.clearSubmittedState()
                                navController.navigate(Routes.CITIZEN_HOME) {
                                    popUpTo(Routes.CITIZEN_HOME) { inclusive = true }
                                }
                            },
                            onExit = { navController.popBackStack() },
                            duplicateCheckSection = {
                                if (!dupCheckState.dismissed && dupCheckState.matches.isNotEmpty()) {
                                    androidx.compose.material3.Card(
                                        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                        colors = androidx.compose.material3.CardDefaults.cardColors(
                                            containerColor = androidx.compose.ui.graphics.Color(0xFFFFF7E6),
                                        ),
                                    ) {
                                        androidx.compose.foundation.layout.Column(
                                            modifier = androidx.compose.ui.Modifier.padding(14.dp),
                                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                                        ) {
                                            androidx.compose.material3.Text(
                                                text = "Similar issue already reported",
                                                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                                color = androidx.compose.ui.graphics.Color(0xFFB45309),
                                            )
                                            androidx.compose.material3.Text(
                                                text = "Add your support to help prioritize it, or continue if yours is a different issue.",
                                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                            )
                                            dupCheckState.matches.forEach { match ->
                                                PublicDuplicateMatchCard(
                                                    match = match,
                                                    onSameIssue = {
                                                        navController.navigate(Routes.addSupport(match.id))
                                                    },
                                                )
                                            }
                                            androidx.compose.material3.OutlinedButton(
                                                onClick = dupCheckVm::dismissAsDifferentIssue,
                                                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                                            ) {
                                                androidx.compose.material3.Text("This is a different issue")
                                            }
                                        }
                                    }
                                }
                            },
                            onShouldPromptNotifications = notificationSettingsViewModel::shouldPromptPermissionAfterFirstReport,
                            onMarkNotificationPermissionPrompted = notificationSettingsViewModel::markPermissionPrompted,
                            onRetryAiPreview = reportViewModel::retryAiPreview,
                            onUseAiSuggestion = reportViewModel::useAiSuggestion,
                            onKeepCategoryChoice = reportViewModel::keepMyCategoryChoice,
                        )
                    }
                }

                // ---- Module 2: Edit Complaint (reuses ReportComplaintScreen) ----
                composable(
                    route = Routes.EDIT_COMPLAINT,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.CITIZEN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) { user ->
                        val reportViewModel: ReportComplaintViewModel = hiltViewModel()
                        val reportState by reportViewModel.uiState.collectAsStateWithLifecycle()
                        ReportComplaintScreen(
                            uiState = reportState,
                            defaultDistrict = user.district,
                            editingComplaintId = complaintId,
                            onInitNew = reportViewModel::startNewReport,
                            onInitEdit = reportViewModel::startEditReport,
                            onSelectCategory = reportViewModel::selectCategory,
                            onDescriptionChange = reportViewModel::onDescriptionChange,
                            onAddPhotos = reportViewModel::addPhotosFromUris,
                            onRemovePhoto = reportViewModel::removePhoto,
                            onCreateCameraFile = reportViewModel::createCameraOutputFile,
                            onFetchLocation = reportViewModel::fetchCurrentLocation,
                            onPinMoved = reportViewModel::updatePinLocation,
                            onAddressChange = reportViewModel::onAddressChange,
                            onAreaChange = reportViewModel::onAreaChange,
                            onDistrictChange = reportViewModel::onDistrictChange,
                            onNextStep = reportViewModel::validateAndAdvance,
                            onBackStep = reportViewModel::goBackStep,
                            onJumpToStep = reportViewModel::goToStep,
                            onSubmit = reportViewModel::submitComplaint,
                            onTrackComplaint = { updatedId ->
                                reportViewModel.clearSubmittedState()
                                navController.navigate(Routes.complaintDetail(updatedId)) {
                                    popUpTo(Routes.CITIZEN_HOME)
                                }
                            },
                            onDoneHome = {
                                reportViewModel.clearSubmittedState()
                                navController.navigate(Routes.CITIZEN_HOME) {
                                    popUpTo(Routes.CITIZEN_HOME) { inclusive = true }
                                }
                            },
                            onExit = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 2 + 4: Complaint Details (read-only for Officer/Worker/Admin) ----
                composable(
                    route = Routes.COMPLAINT_DETAIL,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        }
                    } else {
                        val detailViewModel: ComplaintDetailViewModel = hiltViewModel()
                        val detailState by detailViewModel.uiState.collectAsStateWithLifecycle()
                        val priorityVm: ComplaintPriorityViewModel = hiltViewModel()
                        val priorityState by priorityVm.uiState.collectAsStateWithLifecycle()
                        val dupDetailVm: ComplaintDuplicatesViewModel = hiltViewModel()
                        val dupDetailState by dupDetailVm.uiState.collectAsStateWithLifecycle()
                        val citizenRepairVm: CitizenRepairViewModel = hiltViewModel()
                        val citizenRepairState by citizenRepairVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(complaintId) {
                            priorityVm.load(complaintId, allowPolling = false)
                            dupDetailVm.load(complaintId)
                            citizenRepairVm.load(complaintId)
                        }
                        ComplaintDetailScreen(
                            complaintId = complaintId,
                            uiState = detailState,
                            allowModify = currentUser.userRole == UserRole.CITIZEN,
                            priorityLevel = priorityState.prediction?.effectiveLevel,
                            duplicateSection = {
                                dupDetailState.data?.let { resp ->
                                    CitizenDuplicateBanner(
                                        response = resp,
                                        onOpenMain = { mainId ->
                                            navController.navigate(Routes.trackComplaint(mainId))
                                        },
                                    )
                                }
                            },
                            repairSection = {
                                citizenRepairState.repair?.let { repair ->
                                    CitizenRepairSection(
                                        repair = repair,
                                        onOpenConfirm = {
                                            navController.navigate(Routes.confirmRepair(repair.complaintId))
                                        },
                                    )
                                }
                            },
                            onLoad = { id -> detailViewModel.loadComplaint(id) },
                            onEditClick = { id ->
                                navController.navigate(Routes.editComplaint(id))
                            },
                            onOpenWithdrawDialog = detailViewModel::openWithdrawDialog,
                            onDismissWithdrawDialog = detailViewModel::dismissWithdrawDialog,
                            onWithdrawReasonChange = detailViewModel::onWithdrawReasonChange,
                            onConfirmWithdraw = detailViewModel::confirmWithdraw,
                            onReopenClick = { id ->
                                navController.navigate(Routes.reopenComplaint(id))
                            },
                            onStartAutoRefresh = detailViewModel::startAutoRefresh,
                            onStopAutoRefresh = detailViewModel::stopAutoRefresh,
                            onSimulateNextStatus = detailViewModel::simulateNextStatus,
                            onRetryAiResult = detailViewModel::retryAiResult,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 8: Track Complaint ----
                composable(
                    route = Routes.TRACK_COMPLAINT_WITH_CODE,
                    arguments = listOf(
                        navArgument("code") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    val codeArg = entry.arguments?.getString("code")
                    if (currentUser == null) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        }
                    } else {
                        val trackViewModel: TrackComplaintViewModel = hiltViewModel()
                        val trackState by trackViewModel.uiState.collectAsStateWithLifecycle()
                        val trackPriorityVm: ComplaintPriorityViewModel = hiltViewModel()
                        val trackPriorityState by trackPriorityVm.uiState.collectAsStateWithLifecycle()
                        val trackedCode = trackState.tracked?.complaintCode
                        LaunchedEffect(trackedCode) {
                            if (!trackedCode.isNullOrBlank()) {
                                trackPriorityVm.load(trackedCode, allowPolling = false)
                            }
                        }
                        TrackComplaintScreen(
                            uiState = trackState,
                            initialCode = codeArg,
                            priorityLevel = if (!trackedCode.isNullOrBlank()) trackPriorityState.prediction?.effectiveLevel else null,
                            onQueryChange = trackViewModel::onQueryChange,
                            onSearch = trackViewModel::searchComplaint,
                            onStartAutoRefresh = trackViewModel::startAutoRefresh,
                            onStopAutoRefresh = trackViewModel::stopAutoRefresh,
                            onOpenDetails = { code ->
                                navController.navigate(Routes.complaintDetail(code))
                            },
                            onSimulateStatusChange = trackViewModel::simulateNextStatus,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 8: Reopen Complaint ----
                composable(
                    route = Routes.REOPEN_COMPLAINT,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.CITIZEN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val reopenViewModel: ReopenComplaintViewModel = hiltViewModel()
                        val reopenState by reopenViewModel.uiState.collectAsStateWithLifecycle()
                        ReopenComplaintScreen(
                            complaintId = complaintId,
                            uiState = reopenState,
                            onLoad = reopenViewModel::loadExisting,
                            onReasonChange = reopenViewModel::onReasonChange,
                            onAddPhotos = reopenViewModel::addPhotosFromUris,
                            onRemovePhoto = reopenViewModel::removePhoto,
                            onCreateCameraFile = reopenViewModel::createCameraOutputFile,
                            onSubmit = reopenViewModel::submit,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 8: Notification Centre ----
                composable(Routes.NOTIFICATIONS) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        }
                    } else {
                        NotificationCentreScreen(
                            uiState = notificationsState,
                            hasNotificationPermission = notificationSettingsViewModel.hasNotificationPermission(),
                            onBindAndLoad = notificationsViewModel::bindToCurrentUser,
                            onRefresh = { notificationsViewModel.refresh(isPullToRefresh = true) },
                            onToggleUnreadOnly = notificationsViewModel::setUnreadOnly,
                            onMarkAllRead = notificationsViewModel::markAllAsRead,
                            onNotificationClick = { notification ->
                                notificationsViewModel.markAsRead(notification.id)
                                when {
                                    currentUser.userRole == UserRole.ADMIN &&
                                        (notification.notificationType == NotificationType.REPORT_READY ||
                                            notification.notificationType == NotificationType.REPORT_FAILED ||
                                            notification.notificationType == NotificationType.SYSTEM_ALERT) -> {
                                        navController.navigate(Routes.ADMIN_REPORTS)
                                    }
                                    (currentUser.userRole == UserRole.OFFICER || currentUser.userRole == UserRole.ADMIN) &&
                                        (notification.notificationType == NotificationType.VERIFICATION_WAITING ||
                                            notification.notificationType == NotificationType.REPAIR_DISPUTED) -> {
                                        navController.navigate(Routes.verificationDetail(notification.complaintId))
                                    }
                                    (currentUser.userRole == UserRole.OFFICER || currentUser.userRole == UserRole.ADMIN) &&
                                        (notification.notificationType == NotificationType.TASK_OVERDUE ||
                                            notification.notificationType == NotificationType.WORKER_ISSUE ||
                                            notification.notificationType == NotificationType.CRITICAL_COMPLAINT ||
                                            notification.notificationType == NotificationType.PRIORITY_RAISED ||
                                            notification.notificationType == NotificationType.SUPPORTERS_MILESTONE) -> {
                                        navController.navigate(Routes.officerComplaintDetail(notification.complaintId))
                                    }
                                    (currentUser.userRole == UserRole.OFFICER || currentUser.userRole == UserRole.ADMIN) &&
                                        notification.notificationType == NotificationType.DUPLICATE_SUGGESTED -> {
                                        navController.navigate(Routes.OFFICER_DUPLICATES)
                                    }
                                    (currentUser.userRole == UserRole.OFFICER || currentUser.userRole == UserRole.ADMIN) &&
                                        (notification.notificationType == NotificationType.NEW_COMPLAINT ||
                                            notification.notificationType == NotificationType.REROUTED_COMPLAINT) -> {
                                        navController.navigate(Routes.officerReview(notification.complaintId))
                                    }
                                    currentUser.userRole == UserRole.WORKER &&
                                        (notification.notificationType == NotificationType.TASK_ASSIGNED ||
                                            notification.notificationType == NotificationType.TASK_REASSIGNED ||
                                            notification.notificationType == NotificationType.DEADLINE_CHANGED ||
                                            notification.notificationType == NotificationType.REWORK_NEEDED ||
                                            notification.notificationType == NotificationType.TASK_VERIFIED ||
                                            notification.complaintId.startsWith("WT-")) -> {
                                        navController.navigate(Routes.workerTaskDetail(notification.complaintId))
                                    }
                                    currentUser.userRole == UserRole.CITIZEN &&
                                        (notification.notificationType == NotificationType.REPAIR_CONFIRM_REQUEST ||
                                            notification.notificationType == NotificationType.CONFIRM_REMINDER) -> {
                                        navController.navigate(Routes.confirmRepair(notification.complaintId))
                                    }
                                    else -> {
                                        navController.navigate(Routes.complaintDetail(notification.complaintCode))
                                    }
                                }
                            },
                            onDeleteNotification = notificationsViewModel::deleteNotification,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 4: Complaint Map Monitoring (all roles, role-scoped data) ----
                composable(
                    route = Routes.MAP_WITH_AREA,
                    arguments = listOf(
                        navArgument("area") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    val areaArg = entry.arguments?.getString("area")
                    if (currentUser == null) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        }
                    } else {
                        val mapViewModel: ComplaintMapViewModel = hiltViewModel()
                        val mapState by mapViewModel.uiState.collectAsStateWithLifecycle()
                        val dupQueueState by duplicateQueueViewModel.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) { duplicateQueueViewModel.refreshMapGroups() }
                        ComplaintMapScreen(
                            uiState = mapState,
                            userRole = currentUser.userRole,
                            initialAreaFilter = areaArg,
                            duplicateGroups = dupQueueState.mapGroups,
                            onApplyInitialArea = mapViewModel::applyInitialAreaIfNeeded,
                            onViewportChanged = mapViewModel::onViewportChanged,
                            onRetry = mapViewModel::retryLastLoad,
                            onOpenFilterSheet = mapViewModel::openFilterSheet,
                            onDismissFilterSheet = mapViewModel::dismissFilterSheet,
                            onApplyFilters = mapViewModel::applyFilters,
                            onResetFilters = mapViewModel::resetFilters,
                            onToggleHotspots = mapViewModel::toggleHotspots,
                            onFocusHotspot = mapViewModel::focusHotspot,
                            onSelectComplaint = mapViewModel::selectComplaint,
                            onViewDetails = { mapComplaint ->
                                navController.navigate(Routes.complaintDetail(mapComplaint.complaintCode))
                            },
                            onRequestMyLocation = mapViewModel::fetchUserLocation,
                            onDismissGpsNotice = mapViewModel::dismissGpsNotice,
                            onOpenAreaOverview = {
                                navController.navigate(Routes.AREA_OVERVIEW)
                            },
                        )
                    }
                }

                // ---- Module 4: Area Overview (Officer & Admin only) ----
                composable(Routes.AREA_OVERVIEW) {
                    when {
                        currentUser == null -> {
                            LaunchedEffect(Unit) {
                                navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                            }
                        }
                        currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN -> {
                            AccessDeniedScreen(
                                currentRole = currentUser.userRole,
                                requiredRole = UserRole.OFFICER,
                                onReturnHome = {
                                    navController.navigate(Routes.homeForRole(currentUser.userRole)) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                },
                            )
                        }
                        else -> {
                            val areaViewModel: AreaOverviewViewModel = hiltViewModel()
                            val areaState by areaViewModel.uiState.collectAsStateWithLifecycle()
                            AreaOverviewScreen(
                                uiState = areaState,
                                onSearchQueryChange = areaViewModel::onSearchQueryChange,
                                onRefresh = { areaViewModel.loadAreas(isRefresh = true) },
                                onAreaClick = { areaName ->
                                    navController.navigate(Routes.mapWithArea(areaName))
                                },
                                onBackClick = { navController.popBackStack() },
                            )
                        }
                    }
                }

                // ---- Module 6: Officer Dashboard (replaces placeholder Officer Home) ----
                composable(Routes.OFFICER_HOME) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.OFFICER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) { user ->
                        val dashboardState by officerDashboardViewModel.uiState.collectAsStateWithLifecycle()
                        val priorityQueueState by priorityQueueViewModel.uiState.collectAsStateWithLifecycle()
                        val dupQueueState by duplicateQueueViewModel.uiState.collectAsStateWithLifecycle()
                        val verifQueueState by verificationQueueViewModel.uiState.collectAsStateWithLifecycle()
                        OfficerDashboardScreen(
                            user = user,
                            uiState = dashboardState,
                            recommendations = priorityQueueState.recommendations,
                            predictedCriticalCount = priorityQueueState.criticalCount,
                            onOpenPriorityQueue = { navController.navigate(Routes.OFFICER_PRIORITY_QUEUE) },
                            duplicateStats = dupQueueState.dashboardStats,
                            onOpenDuplicateQueue = { navController.navigate(Routes.OFFICER_DUPLICATES) },
                            verificationStats = verifQueueState.dashboardStats,
                            onOpenVerificationQueue = { navController.navigate(Routes.OFFICER_VERIFICATIONS) },
                            onSelectPeriod = officerDashboardViewModel::selectPeriod,
                            onApplyCustomRange = officerDashboardViewModel::applyCustomRange,
                            onRefresh = {
                                officerDashboardViewModel.loadDashboard(isRefresh = true)
                                priorityQueueViewModel.refreshAll()
                                duplicateQueueViewModel.refreshStatsAndGroups()
                                verificationQueueViewModel.refreshStats()
                            },
                            onOpenAllComplaints = { status, overdueOnly, priority ->
                                officerAllComplaintsViewModel.setQuickStatus(
                                    status = status,
                                    overdueOnly = overdueOnly,
                                    priority = priority,
                                )
                                navController.navigate(Routes.OFFICER_ALL_COMPLAINTS)
                            },
                            onOpenComplaintDetail = { id ->
                                navController.navigate(Routes.officerComplaintDetail(id))
                            },
                            onOpenWorkers = { navController.navigate(Routes.OFFICER_WORKERS) },
                            onOpenPerformance = { navController.navigate(Routes.OFFICER_PERFORMANCE) },
                            onOpenReviewQueue = { navController.navigate(Routes.OFFICER_QUEUE) },
                            onOpenMap = { navController.navigate(Routes.mapWithArea(null)) },
                        )
                    }
                }

                // ---- Module 9: AI Priority Queue (Officer & Admin) ----
                composable(Routes.OFFICER_PRIORITY_QUEUE) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        PriorityQueueScreen(
                            viewModel = priorityQueueViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenComplaint = { id -> navController.navigate(Routes.officerComplaintDetail(id)) },
                        )
                    }
                }

                // ---- Module 9: Admin Priority Settings (Admin only) ----
                composable(Routes.ADMIN_PRIORITY_SETTINGS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val settingsVm: AdminPrioritySettingsViewModel = hiltViewModel()
                        AdminPrioritySettingsScreen(
                            viewModel = settingsVm,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 10: Add Support ("This is the same issue") ----
                composable(
                    route = Routes.ADD_SUPPORT,
                    arguments = listOf(navArgument("mainId") { type = NavType.StringType }),
                ) { entry ->
                    val mainId = entry.arguments?.getString("mainId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else {
                        val supportVm: AddSupportViewModel = hiltViewModel()
                        AddSupportScreen(
                            mainId = mainId,
                            viewModel = supportVm,
                            onNavigateBack = { navController.popBackStack() },
                            onTrackComplaint = { id ->
                                duplicateQueueViewModel.refreshSupportedIds()
                                navController.navigate(Routes.trackComplaint(id)) {
                                    popUpTo(Routes.CITIZEN_HOME)
                                }
                            },
                        )
                    }
                }

                // ---- Module 10: Duplicate Review Queue (Officer & Admin) ----
                composable(Routes.OFFICER_DUPLICATES) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        DuplicateReviewQueueScreen(
                            viewModel = duplicateQueueViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onOpenCompare = { candId ->
                                navController.navigate(Routes.officerDuplicateCompare(candId))
                            },
                        )
                    }
                }

                // ---- Module 10: Side-by-Side Duplicate Compare (Officer & Admin) ----
                composable(
                    route = Routes.OFFICER_DUPLICATE_COMPARE,
                    arguments = listOf(navArgument("candidateId") { type = NavType.StringType }),
                ) { entry ->
                    val candidateId = entry.arguments?.getString("candidateId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val compareVm: DuplicateCompareViewModel = hiltViewModel()
                        DuplicateCompareScreen(
                            candidateId = candidateId,
                            viewModel = compareVm,
                            onNavigateBack = { navController.popBackStack() },
                            onOpenComplaint = { id -> navController.navigate(Routes.officerComplaintDetail(id)) },
                            onActionCompleted = {
                                duplicateQueueViewModel.refresh(resetPage = true)
                                duplicateQueueViewModel.refreshStatsAndGroups()
                            },
                        )
                    }
                }

                // ---- Module 10: Admin Duplicate Settings (Admin only) ----
                composable(Routes.ADMIN_DUPLICATE_SETTINGS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val dupSettingsVm: AdminDuplicateSettingsViewModel = hiltViewModel()
                        AdminDuplicateSettingsScreen(
                            viewModel = dupSettingsVm,
                            onNavigateBack = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 11: Repair Verification System ----
                composable(Routes.OFFICER_VERIFICATIONS) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        VerificationQueueScreen(
                            viewModel = verificationQueueViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenDetail = { id -> navController.navigate(Routes.verificationDetail(id)) },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_VERIFICATION_DETAIL,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val verifVm: RepairVerificationViewModel = hiltViewModel()
                        RepairVerificationScreen(
                            complaintId = complaintId,
                            viewModel = verifVm,
                            onBack = { navController.popBackStack() },
                            onOpenRework = { id -> navController.navigate(Routes.officerRework(id)) },
                            onVerifiedSuccess = {
                                verificationQueueViewModel.loadQueue(resetPage = true)
                                verificationQueueViewModel.refreshStats()
                                navController.popBackStack()
                            },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_REWORK,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val reworkVm: ReworkViewModel = hiltViewModel()
                        ReworkScreen(
                            complaintId = complaintId,
                            viewModel = reworkVm,
                            onBack = { navController.popBackStack() },
                            onSubmitted = {
                                verificationQueueViewModel.loadQueue(resetPage = true)
                                verificationQueueViewModel.refreshStats()
                                navController.popBackStack(Routes.OFFICER_VERIFICATIONS, inclusive = false)
                            },
                        )
                    }
                }

                composable(
                    route = Routes.CONFIRM_REPAIR,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else {
                        val confirmVm: CitizenRepairViewModel = hiltViewModel()
                        ConfirmRepairScreen(
                            complaintId = complaintId,
                            viewModel = confirmVm,
                            onBack = { navController.popBackStack() },
                            onSubmitted = {
                                verificationQueueViewModel.refreshStats()
                                navController.popBackStack()
                            },
                        )
                    }
                }

                composable(Routes.ADMIN_VERIFICATION_SETTINGS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val settingsVm: AdminVerificationSettingsViewModel = hiltViewModel()
                        AdminVerificationSettingsScreen(
                            viewModel = settingsVm,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 6: Officer / Admin Dashboard Sub-Screens ----
                composable(Routes.OFFICER_ALL_COMPLAINTS) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val listState by officerAllComplaintsViewModel.uiState.collectAsStateWithLifecycle()
                        OfficerAllComplaintsScreen(
                            uiState = listState,
                            onBack = { navController.popBackStack() },
                            onSearchChange = officerAllComplaintsViewModel::onSearchChange,
                            onSortChange = officerAllComplaintsViewModel::onSortChange,
                            onOpenFilters = officerAllComplaintsViewModel::openFilterSheet,
                            onDismissFilters = officerAllComplaintsViewModel::dismissFilterSheet,
                            onApplyFilters = officerAllComplaintsViewModel::applyFilters,
                            onResetFilters = officerAllComplaintsViewModel::resetFilters,
                            onLoadMore = { officerAllComplaintsViewModel.loadComplaints(resetPage = false) },
                            onToggleSelectMode = officerAllComplaintsViewModel::toggleSelectionMode,
                            onToggleSelected = officerAllComplaintsViewModel::toggleSelected,
                            onClearSelection = officerAllComplaintsViewModel::clearSelection,
                            onBulkAssign = { ids -> navController.navigate(Routes.officerBulkAssign(ids)) },
                            onComplaintClick = { id -> navController.navigate(Routes.officerComplaintDetail(id)) },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_COMPLAINT_DETAIL,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val detailVm: OfficerComplaintDetailViewModel = hiltViewModel()
                        val detailState by detailVm.uiState.collectAsStateWithLifecycle()
                        val priorityVm: ComplaintPriorityViewModel = hiltViewModel()
                        val priorityState by priorityVm.uiState.collectAsStateWithLifecycle()
                        val dupDetailVm: ComplaintDuplicatesViewModel = hiltViewModel()
                        val dupDetailState by dupDetailVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(complaintId) {
                            priorityVm.load(complaintId)
                            dupDetailVm.load(complaintId)
                        }
                        OfficerComplaintDetailScreen(
                            complaintId = complaintId,
                            uiState = detailState,
                            onLoad = detailVm::load,
                            onBack = { navController.popBackStack() },
                            onAssignWorker = { id -> navController.navigate(Routes.officerAssignWorker(id)) },
                            onReassignWorker = { id -> navController.navigate(Routes.officerReassignWorker(id)) },
                            onOpenDeadlineDialog = detailVm::openDeadlineDialog,
                            onDismissDeadlineDialog = detailVm::dismissDeadlineDialog,
                            onSubmitDeadline = { millis, reason ->
                                detailVm.updateDeadline(millis, reason)
                                officerDashboardViewModel.loadDashboard(isRefresh = true)
                            },
                            onOpenPriorityDialog = detailVm::openPriorityDialog,
                            onDismissPriorityDialog = detailVm::dismissPriorityDialog,
                            onSubmitPriority = { priority, remarks ->
                                detailVm.updatePriority(priority, remarks)
                                officerDashboardViewModel.loadDashboard(isRefresh = true)
                            },
                            onSimulateConflict = detailVm::simulateConflict,
                            onSimulateWorkerIssue = detailVm::simulateWorkerIssue,
                            prioritySection = {
                                OfficerPrioritySection(
                                    prediction = priorityState.prediction,
                                    history = priorityState.history,
                                    isLoading = priorityState.isLoading,
                                    isActionInProgress = priorityState.isActionInProgress,
                                    isFromCache = priorityState.isFromCache,
                                    offlineMessage = priorityState.offlineMessage,
                                    errorMessage = priorityState.errorMessage,
                                    actionFeedback = priorityState.actionFeedback,
                                    onConfirm = { priorityVm.confirm { priorityQueueViewModel.refreshAll() } },
                                    onOverride = { level, reason ->
                                        priorityVm.overridePriority(level, reason) { priorityQueueViewModel.refreshAll() }
                                    },
                                    onRetry = { priorityVm.load(complaintId) },
                                    onSimulateRecalculate = priorityVm::simulateRecalculate,
                                    onSimulateConflict = priorityVm::simulateConflict,
                                    onClearError = priorityVm::clearError,
                                )
                            },
                            duplicateSection = {
                                dupDetailState.data?.let { resp ->
                                    OfficerDuplicatesSection(
                                        response = resp,
                                        isBusy = dupDetailState.isUnlinking,
                                        isOffline = dupDetailState.fromCache,
                                        onUnlinkConfirmed = { targetId, reason ->
                                            dupDetailVm.unlink(targetId, complaintId, reason)
                                            duplicateQueueViewModel.refreshStatsAndGroups()
                                        },
                                        onOpenMain = { mainId ->
                                            navController.navigate(Routes.officerComplaintDetail(mainId))
                                        },
                                        onOpenCompare = { candId ->
                                            navController.navigate(Routes.officerDuplicateCompare(candId))
                                        },
                                    )
                                }
                            },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_ASSIGN_WORKER,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val assignVm: AssignWorkerViewModel = hiltViewModel()
                        val assignState by assignVm.uiState.collectAsStateWithLifecycle()
                        val dupQueueState by duplicateQueueViewModel.uiState.collectAsStateWithLifecycle()
                        val grpInfo = dupQueueState.mapGroups[complaintId]
                        val linkedParent = grpInfo?.takeIf { it.mainComplaintId != complaintId }?.mainComplaintId
                        AssignWorkerScreen(
                            complaintId = complaintId,
                            bulkIds = emptyList(),
                            reassign = false,
                            uiState = assignState,
                            linkedParentMainId = linkedParent,
                            linkedMemberCodes = grpInfo?.memberIds.orEmpty(),
                            onOpenMainComplaint = { mainId ->
                                navController.navigate(Routes.officerComplaintDetail(mainId))
                            },
                            onLoadSingle = assignVm::loadForSingle,
                            onLoadBulk = assignVm::loadForBulk,
                            onSelectWorker = assignVm::selectWorker,
                            onSelectPriority = assignVm::selectPriority,
                            onSelectDeadline = assignVm::selectDeadline,
                            onInstructionsChange = assignVm::onInstructionsChange,
                            onReassignReasonChange = assignVm::onReassignReasonChange,
                            onConfirm = {
                                assignVm.submit {
                                    officerDashboardViewModel.loadDashboard(isRefresh = true)
                                    officerAllComplaintsViewModel.loadComplaints(resetPage = true)
                                    navController.popBackStack()
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_BULK_ASSIGN,
                    arguments = listOf(navArgument("ids") { type = NavType.StringType }),
                ) { entry ->
                    val ids = entry.arguments?.getString("ids").orEmpty()
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val assignVm: AssignWorkerViewModel = hiltViewModel()
                        val assignState by assignVm.uiState.collectAsStateWithLifecycle()
                        AssignWorkerScreen(
                            complaintId = null,
                            bulkIds = ids,
                            reassign = false,
                            uiState = assignState,
                            onLoadSingle = assignVm::loadForSingle,
                            onLoadBulk = assignVm::loadForBulk,
                            onSelectWorker = assignVm::selectWorker,
                            onSelectPriority = assignVm::selectPriority,
                            onSelectDeadline = assignVm::selectDeadline,
                            onInstructionsChange = assignVm::onInstructionsChange,
                            onReassignReasonChange = assignVm::onReassignReasonChange,
                            onConfirm = {
                                assignVm.submit {
                                    officerAllComplaintsViewModel.clearSelection()
                                    officerDashboardViewModel.loadDashboard(isRefresh = true)
                                    officerAllComplaintsViewModel.loadComplaints(resetPage = true)
                                    navController.popBackStack()
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_REASSIGN_WORKER,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val assignVm: AssignWorkerViewModel = hiltViewModel()
                        val assignState by assignVm.uiState.collectAsStateWithLifecycle()
                        AssignWorkerScreen(
                            complaintId = complaintId,
                            bulkIds = emptyList(),
                            reassign = true,
                            uiState = assignState,
                            onLoadSingle = assignVm::loadForSingle,
                            onLoadBulk = assignVm::loadForBulk,
                            onSelectWorker = assignVm::selectWorker,
                            onSelectPriority = assignVm::selectPriority,
                            onSelectDeadline = assignVm::selectDeadline,
                            onInstructionsChange = assignVm::onInstructionsChange,
                            onReassignReasonChange = assignVm::onReassignReasonChange,
                            onConfirm = {
                                assignVm.submit {
                                    officerDashboardViewModel.loadDashboard(isRefresh = true)
                                    officerAllComplaintsViewModel.loadComplaints(resetPage = true)
                                    navController.popBackStack()
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(Routes.OFFICER_WORKERS) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val workersVm: WorkersViewModel = hiltViewModel()
                        val workersState by workersVm.uiState.collectAsStateWithLifecycle()
                        WorkerListScreen(
                            uiState = workersState,
                            onBack = { navController.popBackStack() },
                            onSearchChange = workersVm::onSearchChange,
                            onToggleAvailable = workersVm::toggleAvailableOnly,
                            onWorkerClick = { workerId -> navController.navigate(Routes.officerWorkerDetail(workerId)) },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_WORKER_DETAIL,
                    arguments = listOf(navArgument("workerId") { type = NavType.StringType }),
                ) { entry ->
                    val workerId = entry.arguments?.getString("workerId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val workersVm: WorkersViewModel = hiltViewModel()
                        val workersState by workersVm.uiState.collectAsStateWithLifecycle()
                        WorkerDetailScreen(
                            workerId = workerId,
                            uiState = workersState,
                            onLoad = workersVm::loadWorkerDetail,
                            onBack = { navController.popBackStack() },
                            onComplaintClick = { id -> navController.navigate(Routes.officerComplaintDetail(id)) },
                        )
                    }
                }

                composable(Routes.OFFICER_PERFORMANCE) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val dashboardState by officerDashboardViewModel.uiState.collectAsStateWithLifecycle()
                        DepartmentPerformanceScreen(
                            role = currentUser.userRole,
                            uiState = dashboardState,
                            onBack = { navController.popBackStack() },
                            onWorkerClick = { workerId -> navController.navigate(Routes.officerWorkerDetail(workerId)) },
                        )
                    }
                }

                // ---- Module 5: Officer / Admin Complaint Queue & Review Screens ----
                composable(Routes.OFFICER_QUEUE) {
                    if (currentUser == null) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = {
                                navController.navigate(Routes.homeForRole(currentUser.userRole)) {
                                    popUpTo(0) { inclusive = true }
                                }
                            },
                        )
                    } else {
                        val qState by officerQueueViewModel.uiState.collectAsStateWithLifecycle()
                        OfficerQueueScreen(
                            uiState = qState,
                            onRefresh = { officerQueueViewModel.loadQueue(resetPage = true, isRefresh = true) },
                            onLoadMore = { officerQueueViewModel.loadQueue(resetPage = false) },
                            onTabSelected = officerQueueViewModel::selectTab,
                            onSearchChange = officerQueueViewModel::onSearchChange,
                            onSortChange = officerQueueViewModel::onSortChange,
                            onOpenFilters = officerQueueViewModel::openFilterSheet,
                            onDismissFilters = officerQueueViewModel::dismissFilterSheet,
                            onApplyFilters = officerQueueViewModel::applyFilters,
                            onResetFilters = officerQueueViewModel::resetFilters,
                            onComplaintClick = { id -> navController.navigate(Routes.officerReview(id)) },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_REVIEW,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = {
                                navController.navigate(Routes.homeForRole(currentUser.userRole)) {
                                    popUpTo(0) { inclusive = true }
                                }
                            },
                        )
                    } else {
                        val vm: OfficerReviewViewModel = hiltViewModel()
                        val st by vm.uiState.collectAsStateWithLifecycle()
                        val priorityVm: ComplaintPriorityViewModel = hiltViewModel()
                        val priorityState by priorityVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(complaintId) {
                            priorityVm.load(complaintId)
                        }
                        OfficerReviewScreen(
                            complaintId = complaintId,
                            uiState = st,
                            onLoad = { vm.loadComplaint(it, autoStartReview = true) },
                            onToggleAnnotatedAi = vm::toggleAnnotatedAi,
                            onFinalCategorySelected = vm::onFinalCategorySelected,
                            onDepartmentSelected = vm::onDepartmentSelected,
                            onOpenApproveDialog = vm::openApproveDialog,
                            onDismissApproveDialog = vm::dismissApproveDialog,
                            onApproveRemarksChange = vm::onApproveRemarksChange,
                            onConfirmApprove = vm::confirmApprove,
                            onRejectClick = { navController.navigate(Routes.officerReject(complaintId)) },
                            onRerouteClick = { navController.navigate(Routes.officerReroute(complaintId)) },
                            onOpenFullHistory = { navController.navigate(Routes.officerHistory(complaintId)) },
                            onSimulateConflict = vm::simulateConflict,
                            onSimulateWithdrawn = vm::simulateWithdrawn,
                            onClearMessages = vm::clearMessages,
                            onBackClick = { navController.popBackStack() },
                            prioritySection = {
                                OfficerPrioritySection(
                                    prediction = priorityState.prediction,
                                    history = priorityState.history,
                                    isLoading = priorityState.isLoading,
                                    isActionInProgress = priorityState.isActionInProgress,
                                    isFromCache = priorityState.isFromCache,
                                    offlineMessage = priorityState.offlineMessage,
                                    errorMessage = priorityState.errorMessage,
                                    actionFeedback = priorityState.actionFeedback,
                                    onConfirm = { priorityVm.confirm { priorityQueueViewModel.refreshAll() } },
                                    onOverride = { level, reason ->
                                        priorityVm.overridePriority(level, reason) { priorityQueueViewModel.refreshAll() }
                                    },
                                    onRetry = { priorityVm.load(complaintId) },
                                    onSimulateRecalculate = priorityVm::simulateRecalculate,
                                    onSimulateConflict = priorityVm::simulateConflict,
                                    onClearError = priorityVm::clearError,
                                )
                            },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_REJECT,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val vm: OfficerReviewViewModel = hiltViewModel()
                        val st by vm.uiState.collectAsStateWithLifecycle()
                        RejectComplaintScreen(
                            complaintId = complaintId,
                            uiState = st,
                            onLoad = { vm.loadComplaint(it, autoStartReview = false) },
                            onReasonSelected = vm::onRejectReasonSelected,
                            onRemarksChange = vm::onRejectRemarksChange,
                            onSubmitClick = vm::attemptOpenRejectConfirm,
                            onConfirmReject = vm::confirmReject,
                            onDismissConfirm = vm::dismissRejectConfirmDialog,
                            onCompleted = { navController.popBackStack() },
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_REROUTE,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val vm: OfficerReviewViewModel = hiltViewModel()
                        val st by vm.uiState.collectAsStateWithLifecycle()
                        RerouteComplaintScreen(
                            complaintId = complaintId,
                            uiState = st,
                            onLoad = { vm.loadComplaint(it, autoStartReview = false) },
                            onDepartmentSelected = vm::onRerouteDepartmentSelected,
                            onReasonChange = vm::onRerouteReasonChange,
                            onSubmit = vm::submitReroute,
                            onCompleted = {
                                navController.navigate(Routes.OFFICER_QUEUE) {
                                    popUpTo(Routes.OFFICER_QUEUE) { inclusive = true }
                                }
                            },
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.OFFICER_HISTORY,
                    arguments = listOf(navArgument("complaintId") { type = NavType.StringType }),
                ) { entry ->
                    val complaintId = entry.arguments?.getString("complaintId").orEmpty()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                    } else if (currentUser.userRole != UserRole.OFFICER && currentUser.userRole != UserRole.ADMIN) {
                        AccessDeniedScreen(
                            currentRole = currentUser.userRole,
                            requiredRole = UserRole.OFFICER,
                            onReturnHome = { navController.navigate(Routes.homeForRole(currentUser.userRole)) { popUpTo(0) { inclusive = true } } },
                        )
                    } else {
                        val vm: OfficerReviewViewModel = hiltViewModel()
                        val st by vm.uiState.collectAsStateWithLifecycle()
                        ComplaintHistoryScreen(
                            complaintId = complaintId,
                            uiState = st,
                            onLoad = { vm.loadComplaint(it, autoStartReview = false) },
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(Routes.ADMIN_CATEGORIES) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        val vm: AdminCategoriesViewModel = hiltViewModel()
                        val st by vm.uiState.collectAsStateWithLifecycle()
                        AdminCategoriesScreen(
                            uiState = st,
                            onAddClick = vm::openAddDialog,
                            onEditClick = vm::openEditDialog,
                            onToggleActive = vm::toggleCategoryActive,
                            onNameChange = vm::onNameChange,
                            onDepartmentSelected = vm::onDepartmentSelected,
                            onActiveDialogChange = vm::onActiveChange,
                            onSave = vm::saveCategory,
                            onDismissDialog = vm::dismissDialog,
                            onClearMessage = vm::clearMessage,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 7: Field Worker Home & Screens ----
                composable(Routes.WORKER_HOME) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) { user ->
                        WorkerHomeScreen(
                            user = user,
                            uiState = workerHomeState,
                            onLoadHome = { workerHomeViewModel.loadHome(isRefresh = false) },
                            onRefresh = { workerHomeViewModel.loadHome(isRefresh = true) },
                            onSyncNow = workerHomeViewModel::triggerSync,
                            onTaskClick = { taskId -> navController.navigate(Routes.workerTaskDetail(taskId)) },
                            onViewAllTasks = { navController.navigate(Routes.WORKER_TASKS) },
                            onViewHistory = { navController.navigate(Routes.WORKER_HISTORY) },
                            onOpenMap = { navController.navigate(Routes.mapWithArea(null)) },
                        )
                    }
                }

                composable(Routes.WORKER_TASKS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val tasksVm: AssignedTasksViewModel = hiltViewModel()
                        val tasksState by tasksVm.uiState.collectAsStateWithLifecycle()
                        AssignedTasksScreen(
                            uiState = tasksState,
                            onLoad = { tasksVm.loadTasks(isRefresh = false) },
                            onRefresh = { tasksVm.loadTasks(isRefresh = true) },
                            onTabSelected = tasksVm::selectTab,
                            onSearchChange = tasksVm::onSearchChange,
                            onPriorityFilterChange = tasksVm::onPriorityFilterChange,
                            onSortChange = tasksVm::onSortChange,
                            onTaskClick = { taskId -> navController.navigate(Routes.workerTaskDetail(taskId)) },
                        )
                    }
                }

                composable(Routes.WORKER_HISTORY) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val historyVm: AssignedTasksViewModel = hiltViewModel()
                        val historyState by historyVm.uiState.collectAsStateWithLifecycle()
                        val verifQueueState by verificationQueueViewModel.uiState.collectAsStateWithLifecycle()
                        WorkHistoryScreen(
                            uiState = historyState,
                            onLoad = { historyVm.loadTasks(isRefresh = false, forcedStatusFilter = AssignedTasksTab.COMPLETED.statusFilter) },
                            onRefresh = { historyVm.loadTasks(isRefresh = true, forcedStatusFilter = AssignedTasksTab.COMPLETED.statusFilter) },
                            onTaskClick = { taskId -> navController.navigate(Routes.workerTaskDetail(taskId)) },
                            verificationOutcomes = verifQueueState.workerOutcomeMap,
                        )
                    }
                }

                composable(
                    route = Routes.WORKER_TASK_DETAIL,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val taskVm: TaskDetailViewModel = hiltViewModel()
                        val taskState by taskVm.uiState.collectAsStateWithLifecycle()
                        TaskDetailScreen(
                            taskId = taskId,
                            uiState = taskState,
                            onLoad = taskVm::loadTask,
                            onDismissSafety = taskVm::dismissSafetyReminder,
                            onNavigateClick = { navController.navigate(Routes.workerTaskLocation(taskId)) },
                            onOpenStartDialog = taskVm::openStartDialog,
                            onDismissStartDialog = taskVm::dismissStartDialog,
                            onStartRemarksChange = taskVm::onStartRemarksChange,
                            onConfirmStartWork = taskVm::confirmStartWork,
                            onAddPhotosClick = { navController.navigate(Routes.workerTaskEvidence(taskId)) },
                            onCompleteRepairClick = { navController.navigate(Routes.workerTaskComplete(taskId)) },
                            onReportIssueClick = { navController.navigate(Routes.workerTaskIssue(taskId)) },
                            onSimulateConflict = taskVm::simulateOfficerConflict,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.WORKER_TASK_LOCATION,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val taskVm: TaskDetailViewModel = hiltViewModel()
                        val taskState by taskVm.uiState.collectAsStateWithLifecycle()
                        TaskLocationScreen(
                            taskId = taskId,
                            uiState = taskState,
                            onLoad = taskVm::loadTask,
                            onFetchLocation = taskVm::fetchWorkerLocation,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.WORKER_TASK_EVIDENCE,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val taskVm: TaskDetailViewModel = hiltViewModel()
                        val taskState by taskVm.uiState.collectAsStateWithLifecycle()
                        UploadEvidenceScreen(
                            taskId = taskId,
                            uiState = taskState,
                            onLoad = taskVm::loadTask,
                            onCreateCameraFile = taskVm::createTempCameraFile,
                            onAddPhoto = taskVm::addEvidencePhoto,
                            onRemovePhoto = taskVm::removeEvidencePhoto,
                            onFetchLocation = taskVm::fetchWorkerLocation,
                            onDoneClick = { navController.popBackStack() },
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.WORKER_TASK_COMPLETE,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val taskVm: TaskDetailViewModel = hiltViewModel()
                        val taskState by taskVm.uiState.collectAsStateWithLifecycle()
                        CompleteRepairScreen(
                            taskId = taskId,
                            uiState = taskState,
                            onLoad = taskVm::loadTask,
                            onDescriptionChange = taskVm::onRepairDescriptionChange,
                            onMaterialsChange = taskVm::onMaterialsUsedChange,
                            onConfirmCheckedChange = taskVm::onConfirmCompletedChange,
                            onFetchLocation = taskVm::fetchWorkerLocation,
                            onAddPhotosClick = { navController.navigate(Routes.workerTaskEvidence(taskId)) },
                            onAttemptSubmit = taskVm::attemptCompleteRepair,
                            onConfirmSubmitAwayFromSite = taskVm::submitCompletionConfirmed,
                            onDismissFarWarning = taskVm::dismissFarWarning,
                            onDoneToHome = {
                                navController.navigate(Routes.WORKER_HOME) {
                                    popUpTo(Routes.WORKER_HOME) { inclusive = true }
                                }
                            },
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.WORKER_TASK_ISSUE,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.WORKER,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) {
                        val taskVm: TaskDetailViewModel = hiltViewModel()
                        val taskState by taskVm.uiState.collectAsStateWithLifecycle()
                        ReportTaskIssueScreen(
                            taskId = taskId,
                            uiState = taskState,
                            onLoad = taskVm::loadTask,
                            onReasonChange = taskVm::onIssueReasonChange,
                            onRemarksChange = taskVm::onIssueRemarksChange,
                            onCreateCameraFile = taskVm::createTempCameraFile,
                            onAttachPhoto = taskVm::attachIssuePhoto,
                            onRemovePhoto = taskVm::removeIssuePhoto,
                            onSubmit = taskVm::submitIssueReport,
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                // ---- Module 12: Admin Dashboard & Sub-Screens ----
                composable(Routes.ADMIN_HOME) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        },
                        onReturnHome = { role ->
                            navController.navigate(Routes.homeForRole(role)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    ) { user ->
                        AdminDashboardScreen(
                            user = user,
                            viewModel = adminDashboardViewModel,
                            onOpenUsers = { navController.navigate(Routes.ADMIN_USERS) },
                            onOpenDepartments = { navController.navigate(Routes.ADMIN_DEPARTMENTS) },
                            onOpenCategories = { navController.navigate(Routes.ADMIN_CATEGORIES) },
                            onOpenPermissions = { navController.navigate(Routes.ADMIN_PERMISSIONS) },
                            onOpenAnalytics = { navController.navigate(Routes.ADMIN_ANALYTICS) },
                            onOpenReports = { navController.navigate(Routes.ADMIN_REPORTS) },
                            onOpenAuditLog = { navController.navigate(Routes.ADMIN_AUDIT_LOG) },
                            onOpenSystemSettings = { navController.navigate(Routes.ADMIN_SYSTEM_SETTINGS) },
                            onOpenQueue = { navController.navigate(Routes.OFFICER_QUEUE) },
                        )
                    }
                }

                composable(Routes.ADMIN_USERS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        val vm: AdminUsersViewModel = hiltViewModel()
                        AdminUsersScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }
                }

                composable(Routes.ADMIN_DEPARTMENTS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        val vm: AdminDepartmentsViewModel = hiltViewModel()
                        AdminDepartmentsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }
                }

                composable(Routes.ADMIN_PERMISSIONS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        val vm: AdminPermissionsViewModel = hiltViewModel()
                        AdminPermissionsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }
                }

                composable(Routes.ADMIN_ANALYTICS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        AdminAnalyticsScreen(
                            viewModel = adminDashboardViewModel,
                            onOpenMapForArea = { area -> navController.navigate(Routes.mapWithArea(area)) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(Routes.ADMIN_REPORTS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        val vm: AdminReportsViewModel = hiltViewModel()
                        AdminReportsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }
                }

                composable(Routes.ADMIN_AUDIT_LOG) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        val vm: AdminAuditLogViewModel = hiltViewModel()
                        AdminAuditLogScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }
                }

                composable(Routes.ADMIN_SYSTEM_SETTINGS) {
                    RoleGuard(
                        currentUser = currentUser,
                        requiredRole = UserRole.ADMIN,
                        onRedirectToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                        onReturnHome = { role -> navController.navigate(Routes.homeForRole(role)) { popUpTo(0) { inclusive = true } } },
                    ) {
                        val vm: AdminSystemSettingsViewModel = hiltViewModel()
                        AdminSystemSettingsScreen(
                            viewModel = vm,
                            onOpenPrioritySettings = { navController.navigate(Routes.ADMIN_PRIORITY_SETTINGS) },
                            onOpenDuplicateSettings = { navController.navigate(Routes.ADMIN_DUPLICATE_SETTINGS) },
                            onOpenVerificationSettings = { navController.navigate(Routes.ADMIN_VERIFICATION_SETTINGS) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(Routes.PROFILE) {
                    val profileViewModel: ProfileViewModel = hiltViewModel()
                    val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
                    if (currentUser == null) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                        }
                    } else {
                        ProfileScreen(
                            uiState = profileState,
                            onLoadProfile = profileViewModel::loadProfile,
                            onFullNameChange = profileViewModel::onFullNameChange,
                            onMobileChange = profileViewModel::onMobileChange,
                            onAddressChange = profileViewModel::onAddressChange,
                            onDistrictChange = profileViewModel::onDistrictChange,
                            onSaveProfile = {
                                profileViewModel.saveProfile { updated ->
                                    authViewModel.onUserUpdated(updated)
                                }
                            },
                            onCurrentPasswordChange = profileViewModel::onCurrentPasswordChange,
                            onNewPasswordChange = profileViewModel::onNewPasswordChange,
                            onConfirmPasswordChange = profileViewModel::onConfirmPasswordChange,
                            onToggleCurrentPasswordVisibility = profileViewModel::toggleCurrentPasswordVisibility,
                            onToggleNewPasswordVisibility = profileViewModel::toggleNewPasswordVisibility,
                            onToggleConfirmPasswordVisibility = profileViewModel::toggleConfirmPasswordVisibility,
                            onChangePassword = profileViewModel::changePassword,
                            onLogoutConfirmed = {
                                when (currentUser.userRole) {
                                    UserRole.WORKER -> workerHomeViewModel.clearWorkerCacheThen(authViewModel::logout)
                                    UserRole.ADMIN -> adminDashboardViewModel.clearCacheThen {
                                        officerDashboardViewModel.clearCacheThen {
                                            priorityQueueViewModel.clearCacheThen {
                                                duplicateQueueViewModel.clearCacheThen {
                                                    verificationQueueViewModel.clearCacheThen {
                                                        officerQueueViewModel.clearOfficerCacheThen(authViewModel::logout)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    UserRole.OFFICER -> officerDashboardViewModel.clearCacheThen {
                                        priorityQueueViewModel.clearCacheThen {
                                            duplicateQueueViewModel.clearCacheThen {
                                                verificationQueueViewModel.clearCacheThen {
                                                    officerQueueViewModel.clearOfficerCacheThen(authViewModel::logout)
                                                }
                                            }
                                        }
                                    }
                                    else -> verificationQueueViewModel.clearCacheThen {
                                        duplicateQueueViewModel.clearCacheThen {
                                            priorityQueueViewModel.clearCacheThen(authViewModel::logout)
                                        }
                                    }
                                }
                            },
                            notificationPrefs = notificationPrefs,
                            hasNotificationPermission = notificationSettingsViewModel.hasNotificationPermission(),
                            testNotificationMessage = testNotifMessage,
                            onUpdateNotificationPrefs = notificationSettingsViewModel::updatePreferences,
                            onSendTestNotification = notificationSettingsViewModel::sendTestNotification,
                            unsyncedUploadCount = if (currentUser.userRole == UserRole.WORKER) {
                                workerHomeState.pendingSyncCount
                            } else 0,
                        )
                    }
                }

                composable(
                    route = Routes.ACCESS_DENIED,
                    arguments = listOf(navArgument("requiredRole") { type = NavType.StringType }),
                ) { entry ->
                    val required = UserRole.fromApiValue(entry.arguments?.getString("requiredRole"))
                    val actual = currentUser?.userRole ?: UserRole.CITIZEN
                    AccessDeniedScreen(
                        currentRole = actual,
                        requiredRole = required,
                        onReturnHome = {
                            navController.navigate(Routes.homeForRole(actual)) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Ensures only users with [requiredRole] can view a role-specific screen. */
@Composable
private fun RoleGuard(
    currentUser: User?,
    requiredRole: UserRole,
    onRedirectToLogin: () -> Unit,
    onReturnHome: (UserRole) -> Unit,
    content: @Composable (User) -> Unit,
) {
    when {
        currentUser == null -> {
            LaunchedEffect(Unit) { onRedirectToLogin() }
        }
        currentUser.userRole != requiredRole -> {
            AccessDeniedScreen(
                currentRole = currentUser.userRole,
                requiredRole = requiredRole,
                onReturnHome = { onReturnHome(currentUser.userRole) },
            )
        }
        else -> content(currentUser)
    }
}

@Composable
private fun CivicEyeBottomBar(
    currentRoute: String?,
    showComplaintsTab: Boolean,
    showOfficerQueueTab: Boolean,
    showWorkerTabs: Boolean,
    onHomeClick: () -> Unit,
    onComplaintsClick: () -> Unit,
    onOfficerQueueClick: () -> Unit,
    onWorkerTasksClick: () -> Unit,
    onWorkerHistoryClick: () -> Unit,
    onMapClick: () -> Unit,
    onProfileClick: () -> Unit,
) {
    val isMapSelected = currentRoute == Routes.MAP || currentRoute == Routes.MAP_WITH_AREA
    val isComplaintsSelected = currentRoute == Routes.MY_COMPLAINTS
    val isOfficerQueueSelected = currentRoute == Routes.OFFICER_QUEUE
    val isWorkerTasksSelected = currentRoute == Routes.WORKER_TASKS
    val isWorkerHistorySelected = currentRoute == Routes.WORKER_HISTORY
    val isProfileSelected = currentRoute == Routes.PROFILE
    val isHomeSelected = !isMapSelected && !isComplaintsSelected && !isOfficerQueueSelected &&
        !isWorkerTasksSelected && !isWorkerHistorySelected && !isProfileSelected

    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        NavigationBarItem(
            selected = isHomeSelected,
            onClick = onHomeClick,
            icon = {
                Icon(
                    imageVector = if (isHomeSelected) Icons.Rounded.Home else Icons.Outlined.Home,
                    contentDescription = "Home",
                )
            },
            label = { Text("Home") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CivicTealPrimary,
                selectedTextColor = CivicTealPrimary,
                indicatorColor = CivicTealContainer,
            ),
            modifier = Modifier.testTag("bottom_nav_home"),
        )
        if (showComplaintsTab) {
            NavigationBarItem(
                selected = isComplaintsSelected,
                onClick = onComplaintsClick,
                icon = {
                    Icon(
                        imageVector = if (isComplaintsSelected) {
                            Icons.Rounded.Assignment
                        } else {
                            Icons.Outlined.Assignment
                        },
                        contentDescription = "Complaints",
                    )
                },
                label = { Text("Complaints") },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CivicTealPrimary,
                    selectedTextColor = CivicTealPrimary,
                    indicatorColor = CivicTealContainer,
                ),
                modifier = Modifier.testTag("bottom_nav_complaints"),
            )
        }
        if (showOfficerQueueTab) {
            NavigationBarItem(
                selected = isOfficerQueueSelected,
                onClick = onOfficerQueueClick,
                icon = {
                    Icon(
                        imageVector = if (isOfficerQueueSelected) {
                            Icons.Rounded.Assignment
                        } else {
                            Icons.Outlined.Assignment
                        },
                        contentDescription = "Queue",
                    )
                },
                label = { Text("Queue") },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CivicTealPrimary,
                    selectedTextColor = CivicTealPrimary,
                    indicatorColor = CivicTealContainer,
                ),
                modifier = Modifier.testTag("bottom_nav_officer_queue"),
            )
        }
        if (showWorkerTabs) {
            NavigationBarItem(
                selected = isWorkerTasksSelected,
                onClick = onWorkerTasksClick,
                icon = {
                    Icon(
                        imageVector = if (isWorkerTasksSelected) {
                            Icons.Rounded.Assignment
                        } else {
                            Icons.Outlined.Assignment
                        },
                        contentDescription = "Tasks",
                    )
                },
                label = { Text("Tasks") },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CivicTealPrimary,
                    selectedTextColor = CivicTealPrimary,
                    indicatorColor = CivicTealContainer,
                ),
                modifier = Modifier.testTag("bottom_nav_worker_tasks"),
            )
        }
        NavigationBarItem(
            selected = isMapSelected,
            onClick = onMapClick,
            icon = {
                Icon(
                    imageVector = if (isMapSelected) Icons.Rounded.Map else Icons.Outlined.Map,
                    contentDescription = "Map",
                )
            },
            label = { Text("Map") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CivicTealPrimary,
                selectedTextColor = CivicTealPrimary,
                indicatorColor = CivicTealContainer,
            ),
            modifier = Modifier.testTag("bottom_nav_map"),
        )
        if (showWorkerTabs) {
            NavigationBarItem(
                selected = isWorkerHistorySelected,
                onClick = onWorkerHistoryClick,
                icon = {
                    Icon(
                        imageVector = if (isWorkerHistorySelected) {
                            Icons.Rounded.History
                        } else {
                            Icons.Outlined.History
                        },
                        contentDescription = "History",
                    )
                },
                label = { Text("History") },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CivicTealPrimary,
                    selectedTextColor = CivicTealPrimary,
                    indicatorColor = CivicTealContainer,
                ),
                modifier = Modifier.testTag("bottom_nav_worker_history"),
            )
        }
        NavigationBarItem(
            selected = isProfileSelected,
            onClick = onProfileClick,
            icon = {
                Icon(
                    imageVector = if (isProfileSelected) Icons.Rounded.Person else Icons.Outlined.Person,
                    contentDescription = "Profile",
                )
            },
            label = { Text("Profile") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CivicTealPrimary,
                selectedTextColor = CivicTealPrimary,
                indicatorColor = CivicTealContainer,
            ),
            modifier = Modifier.testTag("bottom_nav_profile"),
        )
    }
}
