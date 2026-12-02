package com.example.ui.screens.zonal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SessionState
import com.example.data.model.ZonalCollectorUnit
import com.example.data.model.ZonalComplaintSummary
import com.example.data.model.ZonalDisputeItem
import com.example.ui.components.*
import com.example.ui.theme.MarigoldAmber
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.ZonalViewModel
import kotlinx.coroutines.launch

private enum class ZonalTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Default.Dashboard),
    COMPLAINTS("Cases", Icons.Default.Report),
    FLEET("Units", Icons.Default.LocalShipping),
    DISPUTES("Disputes", Icons.Default.Gavel),
    PROFILE("Profile", Icons.Default.Person)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ZonalShell(
    session: SessionState,
    authState: AuthUiState,
    authViewModel: AuthViewModel,
    zonalViewModel: ZonalViewModel
) {
    val uiState by zonalViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(ZonalTab.OVERVIEW) }
    var showAddUnitSheet by remember { mutableStateOf(false) }
    var showAddSubAreaSheet by remember { mutableStateOf(false) }
    var assigningComplaint by remember { mutableStateOf<ZonalComplaintSummary?>(null) }
    var adjudicatingDispute by remember { mutableStateOf<ZonalDisputeItem?>(null) }
    var removingUnit by remember { mutableStateOf<ZonalCollectorUnit?>(null) }
    var removingDriver by remember { mutableStateOf<Pair<String, String>?>(null) }

    val openAddUnitSheet: () -> Unit = {
        zonalViewModel.loadUnitOnboardingResources()
        showAddUnitSheet = true
    }

    LaunchedEffect(session.user?.id, session.serverBaseUrl) {
        zonalViewModel.loadAll()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val mainBody: @Composable (PaddingValues) -> Unit = { innerPadding ->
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
                    FeedbackBanner(uiState.errorMessage, true, zonalViewModel::clearBanner, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    FeedbackBanner(uiState.bannerMessage, false, zonalViewModel::clearBanner, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

                    when (activeTab) {
                        ZonalTab.OVERVIEW -> {
                            val ov = uiState.overview
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Text(
                                        session.user?.zonalOfficeName ?: "Zonal Operations Overview",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        MetricKpiCard("Pending Cases", (ov?.pendingComplaints ?: 0).toString(), Icons.Default.PendingActions, MarigoldAmber, Modifier.weight(1f))
                                        MetricKpiCard("In Progress", (ov?.inProgressComplaints ?: 0).toString(), Icons.Default.Sync, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        MetricKpiCard("Unallocated", (ov?.unallocatedComplaints ?: 0).toString(), Icons.Default.LocationOff, StatusDanger, Modifier.weight(1f))
                                        MetricKpiCard("Disputes", (ov?.disputedComplaints ?: 0).toString(), Icons.Default.Gavel, StatusDanger, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        MetricKpiCard("Units On Duty", "${ov?.onDutyCollectorUnits ?: 0}/${ov?.activeCollectorUnits ?: 0}", Icons.Default.LocalShipping, StatusSuccess, Modifier.weight(1f))
                                        MetricKpiCard("Completed", (ov?.completedComplaints ?: 0).toString(), Icons.Default.Verified, StatusSuccess, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = openAddUnitSheet,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("zonal_overview_add_unit_button")
                                        ) {
                                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Unit")
                                        }
                                        OutlinedButton(
                                            onClick = { showAddSubAreaSheet = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("zonal_overview_add_sub_area_button")
                                        ) {
                                            Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Sub-Area")
                                        }
                                    }
                                }
                                item {
                                    Text("Active Tasks (${uiState.tasks.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                items(uiState.tasks.take(6), key = { it.id }) { task ->
                                    Card(
                                        shape = MaterialTheme.shapes.medium,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("#${task.complaintNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                StatusBadge(task.status)
                                            }
                                            Text(
                                                "Unit: ${task.unitCode ?: "Pending"} • ${task.driverName ?: "Unassigned"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(task.address ?: task.collectionAreaName ?: "Bengaluru", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }

                        ZonalTab.COMPLAINTS -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = !uiState.unallocatedOnly,
                                            onClick = { zonalViewModel.loadComplaints(false) },
                                            label = { Text("All Zone Cases") }
                                        )
                                        FilterChip(
                                            selected = uiState.unallocatedOnly,
                                            onClick = { zonalViewModel.loadComplaints(true) },
                                            label = { Text("Unallocated Exceptions") }
                                        )
                                    }
                                }
                                if (uiState.complaints.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Default.CheckCircleOutline,
                                            title = "No Complaints Matching Filter",
                                            subtitle = "All complaints in this view are currently clear."
                                        )
                                    }
                                } else {
                                    items(uiState.complaints, key = { it.id }) { item ->
                                        Card(
                                            shape = MaterialTheme.shapes.large,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("#${item.complaintNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    StatusBadge(item.status)
                                                }
                                                Text(item.address ?: item.collectionAreaName ?: "Bengaluru", style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    "Area: ${item.collectionAreaName ?: "Unallocated"} • Unit: ${item.assignedUnitCode ?: "Pending"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (item.requiresGeographicAllocation || item.collectionAreaId == null) {
                                                    FilledTonalButton(
                                                        onClick = { assigningComplaint = item },
                                                        modifier = Modifier.heightIn(min = 44.dp)
                                                    ) {
                                                        Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Assign Collection Area")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ZonalTab.FLEET -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Zone Sub-Areas (${uiState.areas.size})",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        FilledTonalButton(
                                            onClick = { showAddSubAreaSheet = true },
                                            modifier = Modifier
                                                .heightIn(min = 44.dp)
                                                .testTag("zonal_add_sub_area_button")
                                        ) {
                                            Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Sub-Area")
                                        }
                                    }
                                }

                                item {
                                    if (uiState.areas.isEmpty()) {
                                        Card(
                                            shape = MaterialTheme.shapes.medium,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Text(
                                                "No sub-areas added yet. Tap Add Sub-Area to pin coverage zones on OpenStreetMap.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            uiState.areas.forEach { area ->
                                                Surface(
                                                    shape = MaterialTheme.shapes.medium,
                                                    color = MaterialTheme.colorScheme.surface,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.PinDrop,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Column {
                                                            Text(
                                                                "${area.name} (${area.code})",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                            if (!area.wardNumber.isNullOrBlank()) {
                                                                Text(
                                                                    "Ward ${area.wardNumber}",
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

                                item {
                                    Text(
                                        "Collector Units (${uiState.units.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (uiState.units.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Default.LocalShipping,
                                            title = "No Collector Units Registered",
                                            subtitle = "Collector Units paired in your Zonal Office will appear here."
                                        )
                                    }
                                } else {
                                    items(uiState.units, key = { it.id }) { unit ->
                                        Card(
                                            shape = MaterialTheme.shapes.large,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(
                                                        "${unit.unitCode} • ${unit.name}",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    StatusBadge(unit.dutyStatus)
                                                }
                                                Text("Driver: ${unit.driver?.name ?: "Unassigned"} (${unit.driver?.phone ?: "-"})", style = MaterialTheme.typography.bodySmall)
                                                Text("Vehicle: ${unit.vehicle?.registrationNumber ?: "Unassigned"} • ${unit.vehicle?.vehicleType ?: ""}", style = MaterialTheme.typography.bodySmall)
                                                if (unit.areas.isNotEmpty()) {
                                                    Text(
                                                        "Areas: ${unit.areas.joinToString(", ") { it.name }}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Text(
                                                    "Pending: ${unit.pendingTasks} • Completed: ${unit.completedTasks}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    val driverRef = unit.driver
                                                    if (driverRef != null && driverRef.id.isNotBlank()) {
                                                        OutlinedButton(
                                                            onClick = { removingDriver = driverRef.id to driverRef.name },
                                                            enabled = !uiState.isBusy,
                                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusDanger),
                                                            border = BorderStroke(1.dp, StatusDanger.copy(alpha = 0.5f)),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 44.dp)
                                                                .testTag("remove_driver_${unit.unitCode}")
                                                        ) {
                                                            Icon(Icons.Default.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(6.dp))
                                                            Text("Remove Driver")
                                                        }
                                                    }
                                                    OutlinedButton(
                                                        onClick = { removingUnit = unit },
                                                        enabled = !uiState.isBusy,
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusDanger),
                                                        border = BorderStroke(1.dp, StatusDanger.copy(alpha = 0.5f)),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 44.dp)
                                                            .testTag("remove_unit_${unit.unitCode}")
                                                    ) {
                                                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Remove Unit")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ZonalTab.DISPUTES -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (uiState.disputes.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Default.Gavel,
                                            title = "No Open Disputes",
                                            subtitle = "Citizen-disputed cleanups requiring zonal review appear here."
                                        )
                                    }
                                } else {
                                    items(uiState.disputes, key = { it.complaintId }) { dispute ->
                                        val compUrls = dispute.completionPhotos.map {
                                            zonalViewModel.repository.resolvePhotoUrl(it, "/api/v1/zonal/complaints/${dispute.complaintId}/photos")
                                        }
                                        val dispUrls = dispute.disputePhotos.map {
                                            zonalViewModel.repository.resolvePhotoUrl(it, "/api/v1/zonal/complaints/${dispute.complaintId}/photos")
                                        }
                                        Card(
                                            shape = MaterialTheme.shapes.large,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("#${dispute.complaintNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                    StatusBadge(dispute.status)
                                                }
                                                Text("Citizen: ${dispute.citizenName}", style = MaterialTheme.typography.bodySmall)
                                                if (!dispute.disputeReason.isNullOrBlank()) {
                                                    Text("Dispute Reason: ${dispute.disputeReason}", style = MaterialTheme.typography.bodyMedium)
                                                }
                                                if (compUrls.isNotEmpty()) {
                                                    AuthenticatedPhotoStrip("Collector Completion Proof", compUrls, zonalViewModel.repository.apiProvider.authenticatedImageLoader)
                                                }
                                                if (dispUrls.isNotEmpty()) {
                                                    AuthenticatedPhotoStrip("Citizen Dispute Photos", dispUrls, zonalViewModel.repository.apiProvider.authenticatedImageLoader)
                                                }
                                                Button(
                                                    onClick = { adjudicatingDispute = dispute },
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                                ) {
                                                    Text("Adjudicate Dispute")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ZonalTab.PROFILE -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 40.dp)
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
                        }
                    }
                }
            }
        }

        val zonalFab: @Composable () -> Unit = {
            if (activeTab == ZonalTab.OVERVIEW || activeTab == ZonalTab.FLEET) {
                ExtendedFloatingActionButton(
                    onClick = openAddUnitSheet,
                    icon = { Icon(Icons.Default.GroupAdd, contentDescription = null) },
                    text = { Text("Add Collector Unit") },
                    modifier = Modifier.testTag("zonal_add_unit_fab")
                )
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)) {
                    ZonalTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
                Scaffold(
                    topBar = { ZonalTopBar { zonalViewModel.loadAll() } },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    floatingActionButton = zonalFab,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    content = mainBody
                )
            }
        } else {
            Scaffold(
                topBar = { ZonalTopBar { zonalViewModel.loadAll() } },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = zonalFab,
                bottomBar = {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        ZonalTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("zonal_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                },
                contentWindowInsets = WindowInsets.safeDrawing,
                content = mainBody
            )
        }
    }

    if (showAddUnitSheet) {
        AddCollectorUnitBottomSheet(
            uiState = uiState,
            onDismiss = { showAddUnitSheet = false },
            onSubmit = { request, onError ->
                zonalViewModel.createCollectorUnit(
                    request = request,
                    onError = onError,
                    onSuccess = { msg ->
                        showAddUnitSheet = false
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                )
            }
        )
    }

    if (showAddSubAreaSheet) {
        AddSubAreaBottomSheet(
            uiState = uiState,
            onDismiss = { showAddSubAreaSheet = false },
            onSubmit = { request, onError ->
                zonalViewModel.createSubArea(
                    request = request,
                    onError = onError,
                    onSuccess = { msg ->
                        showAddSubAreaSheet = false
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                )
            }
        )
    }

    removingUnit?.let { unit ->
        AlertDialog(
            onDismissRequest = { removingUnit = null },
            title = { Text("Remove Collector Unit?") },
            text = {
                Text("Remove unit ${unit.unitCode} (${unit.name}) from your Zonal Office? Any active tasks will be safely handled by the server.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetId = unit.id
                        removingUnit = null
                        zonalViewModel.removeUnit(targetId) { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                    modifier = Modifier.testTag("confirm_remove_unit_button")
                ) {
                    Text("Remove Unit")
                }
            },
            dismissButton = {
                TextButton(onClick = { removingUnit = null }) { Text("Cancel") }
            }
        )
    }

    removingDriver?.let { (driverId, driverName) ->
        AlertDialog(
            onDismissRequest = { removingDriver = null },
            title = { Text("Remove Driver?") },
            text = {
                Text("Remove driver \"$driverName\" from your Zonal Office? They will no longer be able to start duty or receive tasks.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        removingDriver = null
                        zonalViewModel.removeDriver(driverId) { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                    modifier = Modifier.testTag("confirm_remove_driver_button")
                ) {
                    Text("Remove Driver")
                }
            },
            dismissButton = {
                TextButton(onClick = { removingDriver = null }) { Text("Cancel") }
            }
        )
    }

    // Assign Collection Area Modal
    assigningComplaint?.let { complaint ->
        AlertDialog(
            onDismissRequest = { assigningComplaint = null },
            title = { Text("Assign Area to #${complaint.complaintNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.areas.isEmpty()) {
                        Text("No active collection areas available in your zone.")
                    } else {
                        uiState.areas.forEach { area ->
                            OutlinedButton(
                                onClick = {
                                    zonalViewModel.assignArea(complaint.id, area.id)
                                    assigningComplaint = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${area.name} (${area.code})")
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { assigningComplaint = null }) { Text("Close") }
            }
        )
    }

    // Adjudicate Dispute Modal
    adjudicatingDispute?.let { dispute ->
        var decision by remember { mutableStateOf("reopen") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjudicatingDispute = null },
            title = { Text("Review Dispute #${dispute.complaintNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "accept_completion" to "Accept Collector Proof",
                        "reopen" to "Reopen for Recollection",
                        "needs_inspection" to "Mark Needs Inspection"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = decision == key,
                            onClick = { decision = key },
                            label = { Text(label) }
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Officer Review Notes (Required)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        zonalViewModel.adjudicateDispute(dispute.complaintId, decision, notes) {
                            adjudicatingDispute = null
                        }
                    },
                    enabled = !uiState.isBusy && notes.trim().length >= 3
                ) {
                    Text("Record Decision")
                }
            },
            dismissButton = {
                TextButton(onClick = { adjudicatingDispute = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZonalTopBar(onRefresh: () -> Unit) {
    TopAppBar(
        title = {
            Column {
                Text("Zonal Office", style = MaterialTheme.typography.titleLarge)
                Text("Operational Command", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        actions = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh zonal data")
            }
        }
    )
}
