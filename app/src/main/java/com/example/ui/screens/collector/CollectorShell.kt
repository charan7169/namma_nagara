package com.example.ui.screens.collector

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SessionState
import com.example.data.model.DriverTaskSummary
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.CollectorUiState
import com.example.viewmodel.CollectorViewModel
import java.util.Locale

private enum class CollectorTab(val label: String, val icon: ImageVector) {
    HOME("Duty", Icons.Default.Home),
    TASKS("Tasks", Icons.AutoMirrored.Filled.Assignment),
    HISTORY("History", Icons.Default.History),
    PROFILE("Profile", Icons.Default.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectorShell(
    session: SessionState,
    authState: AuthUiState,
    authViewModel: AuthViewModel,
    collectorViewModel: CollectorViewModel
) {
    val uiState by collectorViewModel.uiState.collectAsStateWithLifecycle()
    val pendingOffline by collectorViewModel.pendingOfflineCount.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var activeTab by remember { mutableStateOf(CollectorTab.HOME) }

    LaunchedEffect(session.user?.id, session.serverBaseUrl) {
        collectorViewModel.loadDashboard()
        collectorViewModel.loadHistory()
        collectorViewModel.loadProfile()
    }

    val startDutyWithLocation: () -> Unit = {
        fetchCurrentLocation(
            context = context,
            onResult = { lat, lng, acc -> collectorViewModel.startDuty(lat, lng, acc) },
            onFallbackBengaluru = { collectorViewModel.startDuty(12.9716, 77.5946, null) }
        )
    }

    val dutyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasLoc = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (hasLoc) {
            startDutyWithLocation()
        } else {
            collectorViewModel.startDuty(null, null, null)
        }
    }

    val requestStartDuty: () -> Unit = {
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted && notifGranted) {
            startDutyWithLocation()
        } else {
            val perms = buildList {
                if (!fineGranted) {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            dutyPermissionLauncher.launch(perms)
        }
    }

    // If a task is opened, show full TaskDetailScreen with BackHandler
    val selectedTask = uiState.selectedTask
    if (selectedTask != null) {
        CollectorTaskDetailScreen(
            task = selectedTask,
            uiState = uiState,
            collectorViewModel = collectorViewModel,
            onBack = { collectorViewModel.clearSelectedTask() }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val mainContent: @Composable (PaddingValues) -> Unit = { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .fillMaxHeight()
                ) {
                    FeedbackBanner(
                        message = uiState.errorMessage,
                        isError = true,
                        onDismiss = collectorViewModel::clearBanner,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    FeedbackBanner(
                        message = uiState.bannerMessage,
                        isError = false,
                        onDismiss = collectorViewModel::clearBanner,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    when (activeTab) {
                        CollectorTab.HOME -> CollectorHomeContent(
                            uiState = uiState,
                            pendingOffline = pendingOffline,
                            onStartDuty = requestStartDuty,
                            onEndDuty = { collectorViewModel.endDuty() },
                            onSyncQueue = { collectorViewModel.syncOfflineQueueNow() },
                            onOpenTask = { collectorViewModel.loadTaskDetail(it) },
                            onRefresh = { collectorViewModel.loadDashboard() },
                            onNavigateDisposal = { lat, lng, label ->
                                openExternalGoogleMaps(context, lat, lng, label)
                            },
                            onDismissDisposal = { collectorViewModel.dismissDisposalWindow() }
                        )
                        CollectorTab.TASKS -> CollectorTasksListContent(
                            uiState = uiState,
                            onOpenTask = { collectorViewModel.loadTaskDetail(it) },
                            onRefresh = { collectorViewModel.loadDashboard() }
                        )
                        CollectorTab.HISTORY -> CollectorHistoryContent(
                            uiState = uiState,
                            onSelectRange = { collectorViewModel.loadHistory(it) }
                        )
                        CollectorTab.PROFILE -> CollectorProfileContent(
                            session = session,
                            authState = authState,
                            uiState = uiState,
                            onToggleHighAccuracy = { authViewModel.updatePreferences(highAccuracyGps = it) },
                            onThemeChange = { authViewModel.updatePreferences(themeMode = it) },
                            onLogout = { endDutyFirst -> authViewModel.logout(endDutyFirst) }
                        )
                    }
                }
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
                ) {
                    Spacer(Modifier.height(12.dp))
                    CollectorTab.entries.forEach { tab ->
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
                        CollectorTopBar(
                            unitCode = uiState.dashboard?.unit?.unitCode,
                            pendingOffline = pendingOffline,
                            onSyncClick = { collectorViewModel.syncOfflineQueueNow() },
                            onRefreshClick = {
                                collectorViewModel.loadDashboard()
                                collectorViewModel.loadHistory()
                                collectorViewModel.loadProfile()
                            }
                        )
                    },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    content = mainContent
                )
            }
        } else {
            Scaffold(
                topBar = {
                    CollectorTopBar(
                        unitCode = uiState.dashboard?.unit?.unitCode,
                        pendingOffline = pendingOffline,
                        onSyncClick = { collectorViewModel.syncOfflineQueueNow() },
                        onRefreshClick = {
                            collectorViewModel.loadDashboard()
                            collectorViewModel.loadHistory()
                            collectorViewModel.loadProfile()
                        }
                    )
                },
                bottomBar = {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        CollectorTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("collector_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                },
                contentWindowInsets = WindowInsets.safeDrawing,
                content = mainContent
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectorTopBar(
    unitCode: String?,
    pendingOffline: Int,
    onSyncClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                Text("Collector Operations", style = MaterialTheme.typography.titleLarge)
                if (!unitCode.isNullOrBlank()) {
                    Text(
                        text = "Unit $unitCode",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        actions = {
            if (pendingOffline > 0) {
                AssistChip(
                    onClick = onSyncClick,
                    label = { Text("$pendingOffline Queued") },
                    leadingIcon = {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            IconButton(
                onClick = onRefreshClick,
                modifier = Modifier.testTag("collector_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh dashboard")
            }
        }
    )
}

@Composable
private fun CollectorHomeContent(
    uiState: CollectorUiState,
    pendingOffline: Int,
    onStartDuty: () -> Unit,
    onEndDuty: () -> Unit,
    onSyncQueue: () -> Unit,
    onOpenTask: (String) -> Unit,
    onRefresh: () -> Unit,
    onNavigateDisposal: (Double, Double, String) -> Unit,
    onDismissDisposal: () -> Unit
) {
    val dash = uiState.dashboard
    val onDuty = uiState.isOnDuty

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Duty Hero Control Card
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = if (onDuty) {
                                    listOf(CivicEmerald, CivicCanopy)
                                } else {
                                    listOf(Color(0xFF334155), Color(0xFF1E293B))
                                }
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (onDuty) "ON ACTIVE DUTY" else "OFF DUTY",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (onDuty) "Live GPS active • Auto-dispatch enabled"
                                    else "GPS paused • Start duty to receive tasks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.86f)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (onDuty) Icons.Default.GpsFixed else Icons.Default.GpsOff,
                                    contentDescription = null,
                                    tint = if (onDuty) Color(0xFFA7F3D0) else Color(0xFFFDE68A)
                                )
                            }
                        }

                        dash?.unit?.let { unit ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.LocalShipping,
                                    contentDescription = null,
                                    tint = Color(0xFFFEF3C7),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${unit.unitName} • ${unit.vehicle?.registrationNumber ?: "Vehicle Assigned"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFFEF3C7)
                                )
                            }
                        }

                        Button(
                            onClick = { if (onDuty) onEndDuty() else onStartDuty() },
                            enabled = !uiState.isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (onDuty) Color(0xFFDC2626) else Color(0xFFF59E0B),
                                contentColor = Color.White
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("duty_toggle_button")
                        ) {
                            if (uiState.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Icon(
                                if (onDuty) Icons.Default.StopCircle else Icons.Default.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (onDuty) "End Duty & Stop GPS" else "Start Duty & Enable GPS")
                        }
                    }
                }
            }
        }

        // Active Waste Disposal Countdown Card after task completion
        uiState.activeDisposalWindow?.let { disposal ->
            item {
                WasteDisposalCountdownCard(
                    disposalWindow = disposal,
                    bonusAwarded = uiState.lastBonusAwarded,
                    receivedAtMs = uiState.disposalReceivedAtMs,
                    onNavigate = {
                        onNavigateDisposal(
                            disposal.latitude,
                            disposal.longitude,
                            disposal.targetLabel.ifBlank { "Waste Disposal Area" }
                        )
                    },
                    onDismiss = onDismissDisposal
                )
            }
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricKpiCard(
                    title = "Completed Today",
                    value = (dash?.stats?.completedToday ?: 0).toString(),
                    icon = Icons.Default.TaskAlt,
                    tint = StatusSuccess,
                    modifier = Modifier.weight(1f)
                )
                MetricKpiCard(
                    title = "Pending Queue",
                    value = (dash?.stats?.pendingCount ?: 0).toString(),
                    icon = Icons.Default.PendingActions,
                    tint = MarigoldAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (pendingOffline > 0) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StatusWarningContainer),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$pendingOffline Offline Update(s) Queued",
                                style = MaterialTheme.typography.titleSmall,
                                color = StatusWarning
                            )
                            Text(
                                "Saved locally in Room database for deduplicated sync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusWarning
                            )
                        }
                        TextButton(onClick = onSyncQueue) { Text("Sync Now") }
                    }
                }
            }
        }

        // Current Active Task
        item {
            Text(
                text = "Current Assigned Task",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (uiState.isLoading && dash == null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (dash?.currentTask != null) {
            item {
                TaskSummaryCard(
                    task = dash.currentTask,
                    fetchedAtMs = uiState.dashboardFetchedAtMs,
                    highlighted = true,
                    onClick = { onOpenTask(dash.currentTask.id) }
                )
            }
        } else {
            item {
                EmptyStateCard(
                    icon = Icons.Default.CheckCircle,
                    title = "No Active Task Right Now",
                    subtitle = if (onDuty) "You are online and ready. New complaints in your collection area will be auto-dispatched here."
                    else "Start your duty shift above so the automatic dispatch engine can assign nearby complaints.",
                    actionLabel = "Refresh Tasks",
                    onAction = onRefresh
                )
            }
        }

        val upcoming = dash?.upcomingTasks.orEmpty()
        if (upcoming.isNotEmpty()) {
            item {
                Text(
                    text = "Upcoming Tasks (${upcoming.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(upcoming, key = { it.id }) { task ->
                TaskSummaryCard(
                    task = task,
                    fetchedAtMs = uiState.dashboardFetchedAtMs,
                    highlighted = false,
                    onClick = { onOpenTask(task.id) }
                )
            }
        }
    }
}

@Composable
private fun CollectorTasksListContent(
    uiState: CollectorUiState,
    onOpenTask: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val allTasks = buildList {
        uiState.dashboard?.currentTask?.let { add(it) }
        addAll(uiState.dashboard?.upcomingTasks.orEmpty())
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (allTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.AssignmentTurnedIn,
                    title = "All Caught Up",
                    subtitle = "No assigned or queued collection tasks right now.",
                    actionLabel = "Refresh",
                    onAction = onRefresh
                )
            }
        } else {
            items(allTasks, key = { it.id }) { task ->
                TaskSummaryCard(
                    task = task,
                    fetchedAtMs = uiState.dashboardFetchedAtMs,
                    highlighted = task.id == uiState.dashboard?.currentTask?.id,
                    onClick = { onOpenTask(task.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskSummaryCard(
    task: DriverTaskSummary,
    fetchedAtMs: Long,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("task_card_${task.complaintNumber}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (highlighted) 2.dp else 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#${task.complaintNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (task.collaboratorCount > 1) {
                        CollabBadge(
                            collaboratorCount = task.collaboratorCount,
                            showUnitCount = false
                        )
                    }
                    StatusBadge(task.priority)
                    StatusBadge(task.status)
                }
            }

            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = task.address?.takeIf { it.isNotBlank() }
                        ?: "${task.collectionAreaName ?: "Bengaluru"} (${String.format(Locale.US, "%.4f, %.4f", task.latitude, task.longitude)})",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            task.timeAttack?.let { ta ->
                TimeAttackCountdownCard(
                    timeAttack = ta,
                    fetchedAtMs = fetchedAtMs,
                    compact = true
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${task.wasteCategory.replace('_', ' ').uppercase(Locale.getDefault())} • ${task.citizenName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (task.distanceKm != null) {
                        Text(
                            text = String.format(Locale.US, "%.1f km", task.distanceKm),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Open task details",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectorHistoryContent(
    uiState: CollectorUiState,
    onSelectRange: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("today" to "Today", "week" to "7 Days", "month" to "30 Days").forEach { (key, label) ->
                    FilterChip(
                        selected = uiState.historyRange == key,
                        onClick = { onSelectRange(key) },
                        label = { Text(label) }
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricKpiCard(
                    title = "Total Completed",
                    value = uiState.historySummary.total.toString(),
                    icon = Icons.Default.DoneAll,
                    modifier = Modifier.weight(1f)
                )
                MetricKpiCard(
                    title = "Citizen Verified",
                    value = uiState.historySummary.verifiedCount.toString(),
                    icon = Icons.Default.Verified,
                    tint = StatusSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (uiState.history.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.History,
                    title = "No Completed Tasks Yet",
                    subtitle = "Completed pickups and citizen verification results for this period will appear here."
                )
            }
        } else {
            items(uiState.history, key = { it.id }) { item ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#${item.complaintNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusBadge(item.verificationStatus)
                        }
                        Text(
                            text = item.address ?: "Collection location",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${item.wasteCategory.replace('_', ' ')} • ${item.completedAt.take(16).replace('T', ' ')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectorProfileContent(
    session: SessionState,
    authState: AuthUiState,
    uiState: CollectorUiState,
    onToggleHighAccuracy: (Boolean) -> Unit,
    onThemeChange: (String) -> Unit,
    onLogout: (Boolean) -> Unit
) {
    val authUser = session.user
    val driver = uiState.profile?.driver
    val unit = uiState.profile?.unit

    // Always fall back cleanly to AuthUser when offline so Profile never renders blank or generic "Driver"
    val mergedUser = authUser?.copy(
        name = driver?.name?.takeIf { it.isNotBlank() } ?: authUser.name,
        email = driver?.email?.takeIf { it.isNotBlank() } ?: authUser.email,
        phone = driver?.phone?.takeIf { it.isNotBlank() } ?: authUser.phone
    ) ?: return

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (driver != null || unit != null) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Collector Unit & Performance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricKpiCard(
                                title = "Total Collections",
                                value = (driver?.totalCollections ?: 0).toString(),
                                icon = Icons.Default.Recycling,
                                modifier = Modifier.weight(1f)
                            )
                            MetricKpiCard(
                                title = "Incentive Points",
                                value = (driver?.incentivePoints ?: 0).toString(),
                                icon = Icons.Default.Star,
                                tint = MarigoldAmber,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (unit != null) {
                            Text(
                                text = "Unit: ${unit.unitCode} (${unit.unitName})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            unit.vehicle?.let { v ->
                                Text(
                                    text = "Vehicle: ${v.registrationNumber} • ${v.vehicleType.replace('_', ' ')}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (unit.areas.isNotEmpty()) {
                                Text(
                                    text = "Areas: ${unit.areas.joinToString(", ") { it.name }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("High-Accuracy Field GPS", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Uses GPS satellite precision while on active duty.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = session.highAccuracyGps,
                        onCheckedChange = onToggleHighAccuracy
                    )
                }
            }
        }

        item {
            AccountAndLogoutSection(
                user = mergedUser,
                themeMode = session.themeMode,
                isLoggingOut = authState.isLoggingOut,
                isActiveDutyRunning = uiState.isOnDuty,
                onThemeChange = onThemeChange,
                onLogout = onLogout
            )
        }
    }
}
