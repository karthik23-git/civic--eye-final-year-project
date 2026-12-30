package com.civiceye.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.ui.components.RoleBadge
import com.civiceye.app.ui.theme.CivicTealDark
import com.civiceye.app.ui.theme.CivicTealPrimary
import com.example.BuildConfig

@Composable
fun CitizenHomeScreen(
    user: User,
    onTryRestrictedRoute: (UserRole) -> Unit,
    onSimulate401: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RoleHomeContent(
        user = user,
        role = UserRole.CITIZEN,
        icon = Icons.Rounded.Person,
        subtitle = "Your citizen workspace is ready. Future modules for reporting and tracking civic issues will appear here.",
        restrictedRoleToTest = UserRole.ADMIN,
        onTryRestrictedRoute = onTryRestrictedRoute,
        onSimulate401 = onSimulate401,
        modifier = modifier.testTag("citizen_home_screen"),
    )
}

@Composable
fun OfficerHomeScreen(
    user: User,
    onTryRestrictedRoute: (UserRole) -> Unit,
    onSimulate401: () -> Unit,
    onOpenMap: () -> Unit = {},
    onOpenAreaOverview: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    RoleHomeContent(
        user = user,
        role = UserRole.OFFICER,
        icon = Icons.Rounded.Badge,
        subtitle = "Review department complaints, compare citizen vs AI categories, approve/route, reject, or reroute reports.",
        restrictedRoleToTest = UserRole.ADMIN,
        onTryRestrictedRoute = onTryRestrictedRoute,
        onSimulate401 = onSimulate401,
        onOpenMap = onOpenMap,
        onOpenAreaOverview = onOpenAreaOverview,
        primaryActionLabel = "Open Complaint Queue",
        onPrimaryAction = onOpenQueue,
        modifier = modifier.testTag("officer_home_screen"),
    )
}

@Composable
fun AdminHomeScreen(
    user: User,
    onTryRestrictedRoute: (UserRole) -> Unit,
    onSimulate401: () -> Unit,
    onOpenMap: () -> Unit = {},
    onOpenAreaOverview: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenPerformance: () -> Unit = {},
    onOpenPrioritySettings: () -> Unit = {},
    onOpenDuplicateSettings: () -> Unit = {},
    onOpenVerificationSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    RoleHomeContent(
        user = user,
        role = UserRole.ADMIN,
        icon = Icons.Rounded.AdminPanelSettings,
        subtitle = "Oversee all complaints across departments, manage categories & department mappings, and monitor hotspots.",
        restrictedRoleToTest = UserRole.WORKER,
        onTryRestrictedRoute = onTryRestrictedRoute,
        onSimulate401 = onSimulate401,
        onOpenMap = onOpenMap,
        onOpenAreaOverview = onOpenAreaOverview,
        primaryActionLabel = "Open All-Dept Queue",
        onPrimaryAction = onOpenQueue,
        secondaryActionLabel = "Manage Categories & Departments",
        onSecondaryAction = onOpenCategories,
        tertiaryActionLabel = "Department Comparison",
        onTertiaryAction = onOpenPerformance,
        quaternaryActionLabel = "Priority Settings",
        onQuaternaryAction = onOpenPrioritySettings,
        quinaryActionLabel = "Duplicate Settings",
        onQuinaryAction = onOpenDuplicateSettings,
        senaryActionLabel = "Verification Settings",
        onSenaryAction = onOpenVerificationSettings,
        modifier = modifier.testTag("admin_home_screen"),
    )
}

@Composable
private fun RoleHomeContent(
    user: User,
    role: UserRole,
    icon: ImageVector,
    subtitle: String,
    restrictedRoleToTest: UserRole,
    onTryRestrictedRoute: (UserRole) -> Unit,
    onSimulate401: () -> Unit,
    onOpenMap: (() -> Unit)? = null,
    onOpenAreaOverview: (() -> Unit)? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    tertiaryActionLabel: String? = null,
    onTertiaryAction: (() -> Unit)? = null,
    quaternaryActionLabel: String? = null,
    onQuaternaryAction: (() -> Unit)? = null,
    quinaryActionLabel: String? = null,
    onQuinaryAction: (() -> Unit)? = null,
    senaryActionLabel: String? = null,
    onSenaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Teal welcome banner card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(CivicTealPrimary, CivicTealDark),
                        ),
                        shape = RoundedCornerShape(22.dp),
                    )
                    .padding(22.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                        ) {
                            Text(
                                text = role.displayName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CivicTealPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }

                    Text(
                        text = "Welcome, ${user.fullName}",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                    )
                    Text(
                        text = "Signed in as ${role.displayName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationCity,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = user.district,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                }
            }

            // Placeholder card for upcoming modules
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${role.displayName} Home",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        RoleBadge(role = role)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Module 4 Map Monitoring is live • Open the Map tab below to monitor complaints and hotspots.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (onPrimaryAction != null || onSecondaryAction != null) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Complaint Management",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (onPrimaryAction != null && primaryActionLabel != null) {
                            Button(
                                onClick = onPrimaryAction,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CivicTealPrimary,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_open_queue_button"),
                            ) {
                                Text(primaryActionLabel)
                            }
                        }
                        if (onSecondaryAction != null && secondaryActionLabel != null) {
                            OutlinedButton(
                                onClick = onSecondaryAction,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_manage_categories_button"),
                            ) {
                                Text(secondaryActionLabel)
                            }
                        }
                        if (onTertiaryAction != null && tertiaryActionLabel != null) {
                            OutlinedButton(
                                onClick = onTertiaryAction,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_department_comparison_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BarChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(tertiaryActionLabel)
                            }
                        }
                        if (onQuaternaryAction != null && quaternaryActionLabel != null) {
                            OutlinedButton(
                                onClick = onQuaternaryAction,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_priority_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(quaternaryActionLabel)
                            }
                        }
                        if (onQuinaryAction != null && quinaryActionLabel != null) {
                            OutlinedButton(
                                onClick = onQuinaryAction,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_duplicate_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(quinaryActionLabel)
                            }
                        }
                        if (onSenaryAction != null && senaryActionLabel != null) {
                            OutlinedButton(
                                onClick = onSenaryAction,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_verification_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(senaryActionLabel)
                            }
                        }
                    }
                }
            }

            if (onOpenMap != null || onOpenAreaOverview != null) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Map Monitoring",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (onOpenMap != null) {
                            Button(
                                onClick = onOpenMap,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CivicTealPrimary,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_open_map_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Map,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Open Complaint Map")
                            }
                        }
                        if (onOpenAreaOverview != null) {
                            OutlinedButton(
                                onClick = onOpenAreaOverview,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("role_home_area_overview_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BarChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("View Area Overview")
                            }
                        }
                    }
                }
            }

            // Interactive verification card for testing Role Guard (Access Denied) & 401 expiry
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Access Control Check",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Verify that role-based route protection blocks unauthorized access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { onTryRestrictedRoute(restrictedRoleToTest) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("test_access_denied_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Try Opening ${restrictedRoleToTest.displayName} Home")
                    }

                    if (BuildConfig.USE_MOCK_API) {
                        OutlinedButton(
                            onClick = onSimulate401,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("test_401_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TimerOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Simulate 401 Expired Session")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
