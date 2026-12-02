package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SessionState
import com.example.data.model.AdminComplaintItem
import com.example.data.model.AdminUserItem
import com.example.data.model.RoleWorkspace
import com.example.ui.components.*
import com.example.ui.theme.MarigoldAmber
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.AuthViewModel
import kotlinx.coroutines.launch
import java.util.Locale

private enum class AdminTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Overview", Icons.Default.Analytics),
    ZONES("Zones", Icons.Default.LocationCity),
    USERS("Users", Icons.Default.Group),
    CASES("Cases", Icons.AutoMirrored.Filled.FactCheck),
    AUDIT("Audit", Icons.Default.Security)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminShell(
    session: SessionState,
    authState: AuthUiState,
    authViewModel: AuthViewModel,
    adminViewModel: AdminViewModel
) {
    val uiState by adminViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(AdminTab.DASHBOARD) }
    var showRegisterSheet by remember { mutableStateOf(false) }
    var showAddZoneSheet by remember { mutableStateOf(false) }
    var interveningComplaint by remember { mutableStateOf<AdminComplaintItem?>(null) }
    var togglingUser by remember { mutableStateOf<AdminUserItem?>(null) }
    var removingUser by remember { mutableStateOf<AdminUserItem?>(null) }
    var userSearchQuery by remember { mutableStateOf("") }

    val openRegisterSheet: () -> Unit = {
        if (uiState.zones.isEmpty()) adminViewModel.loadZones()
        showRegisterSheet = true
    }

    LaunchedEffect(session.user?.id, session.serverBaseUrl) {
        adminViewModel.loadDashboard()
        adminViewModel.loadZones()
        adminViewModel.loadUsers()
        adminViewModel.loadComplaints()
        adminViewModel.loadAuditLogs()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val body: @Composable (PaddingValues) -> Unit = { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .fillMaxHeight()
                ) {
                    FeedbackBanner(uiState.errorMessage, true, adminViewModel::clearBanner, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    FeedbackBanner(uiState.bannerMessage, false, adminViewModel::clearBanner, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

                    when (activeTab) {
                        AdminTab.DASHBOARD -> {
                            val m = uiState.dashboard?.metrics
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        MetricKpiCard("Total Cases", (m?.totalComplaints ?: 0).toString(), Icons.Default.Report, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                        MetricKpiCard("Resolution", "${m?.resolutionPercentage ?: 0.0}%", Icons.Default.Verified, StatusSuccess, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        MetricKpiCard("Active Units", "${m?.activeCollectorUnits ?: 0}/${m?.totalCollectorUnits ?: 0}", Icons.Default.LocalShipping, MarigoldAmber, Modifier.weight(1f))
                                        MetricKpiCard("Disputed", (m?.disputedComplaints ?: 0).toString(), Icons.Default.Gavel, StatusDanger, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = openRegisterSheet,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_dashboard_register_button")
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Account")
                                        }
                                        OutlinedButton(
                                            onClick = { showAddZoneSheet = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_dashboard_add_zone_button")
                                        ) {
                                            Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Zone")
                                        }
                                    }
                                }
                                uiState.dashboard?.systemHealth?.let { health ->
                                    item {
                                        Card(
                                            shape = MaterialTheme.shapes.medium,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text("Supabase PostGIS Health", style = MaterialTheme.typography.titleSmall)
                                                    Text("PostGIS ${health.postgisVersion.take(24)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                StatusBadge(health.database)
                                            }
                                        }
                                    }
                                }
                                item {
                                    Text("Zone Performance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                items(uiState.dashboard?.zonePerformance.orEmpty(), key = { it.id }) { zp ->
                                    Card(
                                        shape = MaterialTheme.shapes.medium,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("${zp.name} (${zp.code})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                StatusBadge(if (zp.isActive) "active" else "inactive")
                                            }
                                            Text(
                                                "Cases: ${zp.totalComplaints} • Resolved: ${zp.resolvedComplaints} • Disputed: ${zp.disputedComplaints} • Units: ${zp.unitCount}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AdminTab.ZONES -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (uiState.zones.isEmpty() && !uiState.isLoading) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Default.LocationCity,
                                            title = "No Zonal Offices Configured",
                                            subtitle = "Create a geo-tagged Zonal Office to enable automatic PostGIS task allocation.",
                                            actionLabel = "Add Zonal Office",
                                            onAction = { showAddZoneSheet = true }
                                        )
                                    }
                                } else {
                                    items(uiState.zones, key = { it.id }) { zone ->
                                        Card(
                                            shape = MaterialTheme.shapes.large,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(
                                                        "${zone.name} (${zone.code})",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    StatusBadge(if (zone.isActive) "active" else "inactive")
                                                }
                                                Text("${zone.address}, ${zone.city}", style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    "Staff: ${zone.staffCount} • Units: ${zone.unitCount} • Vehicles: ${zone.vehicleCount} • Complaints: ${zone.complaintCount}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AdminTab.USERS -> {
                            val roleCategories = listOf(
                                "all" to "All",
                                "super_admin" to "Super Admins",
                                "office_staff" to "Zonal Staff",
                                "driver" to "Collectors",
                                "citizen" to "Citizens"
                            )
                            val selectedIndex = roleCategories
                                .indexOfFirst { it.first == uiState.selectedRoleFilter }
                                .coerceAtLeast(0)

                            Column(modifier = Modifier.fillMaxSize()) {
                                PrimaryScrollableTabRow(
                                    selectedTabIndex = selectedIndex,
                                    edgePadding = 16.dp
                                ) {
                                    roleCategories.forEach { (roleKey, label) ->
                                        Tab(
                                            selected = uiState.selectedRoleFilter == roleKey,
                                            onClick = {
                                                adminViewModel.loadUsers(
                                                    role = roleKey,
                                                    search = userSearchQuery.trim().takeIf { it.isNotBlank() }
                                                )
                                            },
                                            text = { Text(label) },
                                            modifier = Modifier.testTag("admin_user_tab_$roleKey")
                                        )
                                    }
                                }

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    item {
                                        OutlinedTextField(
                                            value = userSearchQuery,
                                            onValueChange = { userSearchQuery = it },
                                            label = { Text("Search name or email") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = {
                                                    adminViewModel.loadUsers(
                                                        role = uiState.selectedRoleFilter,
                                                        search = userSearchQuery.trim().takeIf { it.isNotBlank() }
                                                    )
                                                }
                                            ),
                                            trailingIcon = {
                                                Row {
                                                    if (userSearchQuery.isNotBlank()) {
                                                        IconButton(
                                                            onClick = {
                                                                userSearchQuery = ""
                                                                adminViewModel.loadUsers(role = uiState.selectedRoleFilter, search = null)
                                                            }
                                                        ) {
                                                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            adminViewModel.loadUsers(
                                                                role = uiState.selectedRoleFilter,
                                                                search = userSearchQuery.trim().takeIf { it.isNotBlank() }
                                                            )
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Search, contentDescription = "Search users")
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_user_search_input")
                                        )
                                    }

                                    if (uiState.users.isEmpty() && !uiState.isLoading) {
                                        item {
                                            EmptyStateCard(
                                                icon = Icons.Default.GroupOff,
                                                title = "No Accounts Found",
                                                subtitle = "No users match this category or search query.",
                                                actionLabel = "Add Account",
                                                onAction = openRegisterSheet
                                            )
                                        }
                                    } else {
                                        items(uiState.users, key = { "${it.role}_${it.id}" }) { user ->
                                            val currentAdminId = session.user?.id
                                            val isSelf = !currentAdminId.isNullOrBlank() && user.id == currentAdminId
                                            Card(
                                                shape = MaterialTheme.shapes.medium,
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                        Text(user.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        if (!user.zonalOfficeName.isNullOrBlank()) {
                                                            Text(
                                                                "Zone: ${user.zonalOfficeName}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            StatusBadge(RoleWorkspace.displayLabel(user.role))
                                                            StatusBadge(if (user.isActive) "active" else "inactive")
                                                            if (isSelf) {
                                                                StatusBadge("YOU")
                                                            }
                                                        }
                                                    }
                                                    if (!isSelf) {
                                                        HorizontalDivider()
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            OutlinedButton(
                                                                onClick = { togglingUser = user },
                                                                enabled = !uiState.isBusy,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .heightIn(min = 44.dp)
                                                            ) {
                                                                Text(if (user.isActive) "Disable" else "Enable")
                                                            }
                                                            OutlinedButton(
                                                                onClick = { removingUser = user },
                                                                enabled = !uiState.isBusy,
                                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusDanger),
                                                                border = BorderStroke(1.dp, StatusDanger.copy(alpha = 0.5f)),
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .heightIn(min = 44.dp)
                                                                    .testTag("admin_remove_user_${user.id}")
                                                            ) {
                                                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                                                Spacer(Modifier.width(6.dp))
                                                                Text("Remove")
                                                            }
                                                        }
                                                    } else {
                                                        Text(
                                                            "Protected: You cannot disable or remove your active Super Admin account.",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AdminTab.CASES -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(uiState.complaints, key = { it.id }) { item ->
                                    Card(
                                        shape = MaterialTheme.shapes.large,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("#${item.complaintNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                StatusBadge(item.status)
                                            }
                                            Text(item.address ?: item.collectionAreaName ?: "Bengaluru", style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                "Zone: ${item.zonalOfficeName ?: "Unassigned"} • Unit: ${item.unitCode ?: "-"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            OutlinedButton(
                                                onClick = { interveningComplaint = item },
                                                modifier = Modifier.heightIn(min = 44.dp)
                                            ) {
                                                Text("Audited Intervention")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AdminTab.AUDIT -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 40.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                session.user?.let { user ->
                                    item {
                                        AccountAndLogoutSection(
                                            user = user,
                                            themeMode = session.themeMode,
                                            isLoggingOut = authState.isLoggingOut,
                                            onThemeChange = { authViewModel.updatePreferences(themeMode = it) },
                                            onLogout = { authViewModel.logout(false) }
                                        )
                                    }
                                }
                                item {
                                    Text("Immutable Audit Trail", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                items(uiState.auditLogs, key = { it.id }) { log ->
                                    Card(
                                        shape = MaterialTheme.shapes.medium,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(log.action.uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                            Text("${log.actorType} → ${log.entityType}", style = MaterialTheme.typography.bodySmall)
                                            Text(log.createdAt.take(19).replace('T', ' '), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val adminFab: @Composable () -> Unit = {
            when (activeTab) {
                AdminTab.ZONES -> {
                    ExtendedFloatingActionButton(
                        onClick = { showAddZoneSheet = true },
                        icon = { Icon(Icons.Default.AddLocationAlt, contentDescription = null) },
                        text = { Text("Add Zonal Office") },
                        modifier = Modifier.testTag("admin_add_zone_fab")
                    )
                }
                AdminTab.DASHBOARD, AdminTab.USERS -> {
                    ExtendedFloatingActionButton(
                        onClick = openRegisterSheet,
                        icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                        text = { Text("Add Account") },
                        modifier = Modifier.testTag("admin_add_account_fab")
                    )
                }
                else -> Unit
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)) {
                    AdminTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
                Scaffold(
                    topBar = {
                        AdminTopBar {
                            adminViewModel.loadDashboard()
                            adminViewModel.loadZones()
                            adminViewModel.loadUsers()
                            adminViewModel.loadComplaints()
                            adminViewModel.loadAuditLogs()
                        }
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    floatingActionButton = adminFab,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    content = body
                )
            }
        } else {
            Scaffold(
                topBar = {
                    AdminTopBar {
                        adminViewModel.loadDashboard()
                        adminViewModel.loadZones()
                        adminViewModel.loadUsers()
                        adminViewModel.loadComplaints()
                        adminViewModel.loadAuditLogs()
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = adminFab,
                bottomBar = {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        AdminTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                },
                contentWindowInsets = WindowInsets.safeDrawing,
                content = body
            )
        }
    }

    if (showAddZoneSheet) {
        AddZonalOfficeBottomSheet(
            uiState = uiState,
            onDismiss = { showAddZoneSheet = false },
            onSubmit = { request, onError ->
                adminViewModel.createZone(
                    request = request,
                    onError = onError,
                    onSuccess = { msg ->
                        showAddZoneSheet = false
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
            }
        )
    }

    if (showRegisterSheet) {
        RegisterAccountBottomSheet(
            uiState = uiState,
            onDismiss = { showRegisterSheet = false },
            onCreateOfficeStaff = { zonalOfficeId, name, email, password, role, onError ->
                adminViewModel.createOfficeStaff(
                    zonalOfficeId = zonalOfficeId,
                    name = name,
                    email = email,
                    password = password,
                    role = role,
                    onError = onError,
                    onSuccess = { msg ->
                        showRegisterSheet = false
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
            },
            onCreateSuperAdmin = { name, email, password, onError ->
                adminViewModel.createSuperAdmin(
                    name = name,
                    email = email,
                    password = password,
                    onError = onError,
                    onSuccess = { msg ->
                        showRegisterSheet = false
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
            },
            onCreateCitizen = { name, email, phone, password, onError ->
                adminViewModel.createCitizenAccount(
                    name = name,
                    email = email,
                    phone = phone,
                    password = password,
                    onError = onError,
                    onSuccess = { msg ->
                        showRegisterSheet = false
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
            }
        )
    }

    removingUser?.let { user ->
        AlertDialog(
            onDismissRequest = { removingUser = null },
            title = { Text("Remove Account?") },
            text = {
                Text("Permanently remove ${user.name} (${RoleWorkspace.displayLabel(user.role)} • ${user.email})? This action is audited and cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = user
                        removingUser = null
                        adminViewModel.removeUser(target, session.user?.id) { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                    modifier = Modifier.testTag("confirm_admin_remove_user_button")
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { removingUser = null }) { Text("Cancel") }
            }
        )
    }

    togglingUser?.let { user ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { togglingUser = null },
            title = { Text("${if (user.isActive) "Deactivate" else "Activate"} ${user.name}") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Audit Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    adminViewModel.toggleUserStatus(user, reason.ifBlank { "Updated by Super Admin" })
                    togglingUser = null
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { togglingUser = null }) { Text("Cancel") }
            }
        )
    }

    interveningComplaint?.let { complaint ->
        var action by remember { mutableStateOf("reopen") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { interveningComplaint = null },
            title = { Text("Intervene #${complaint.complaintNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("reopen" to "Reopen Case", "force_close" to "Force Close", "escalate" to "Escalate").forEach { (k, label) ->
                        FilterChip(selected = action == k, onClick = { action = k }, label = { Text(label) })
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Mandatory Audit Justification") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminViewModel.interveneComplaint(complaint.id, action, reason) {
                            interveningComplaint = null
                        }
                    },
                    enabled = reason.trim().length >= 5
                ) { Text("Record Intervention") }
            },
            dismissButton = {
                TextButton(onClick = { interveningComplaint = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminTopBar(onRefresh: () -> Unit) {
    TopAppBar(
        title = {
            Column {
                Text("Super Admin", style = MaterialTheme.typography.titleLarge)
                Text("Platform Governance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        actions = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh admin dashboard")
            }
        }
    )
}
