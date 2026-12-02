package com.example.ui.screens.citizen

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.SessionState
import com.example.data.model.CitizenComplaint
import com.example.ui.components.*
import com.example.ui.theme.MarigoldAmber
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.CitizenUiState
import com.example.viewmodel.CitizenViewModel
import java.util.Locale

private enum class CitizenTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    REPORT("Report", Icons.Default.AddAPhoto),
    COMPLAINTS("My Cases", Icons.AutoMirrored.Filled.ListAlt),
    PROFILE("Profile", Icons.Default.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CitizenShell(
    session: SessionState,
    authState: AuthUiState,
    authViewModel: AuthViewModel,
    citizenViewModel: CitizenViewModel
) {
    val uiState by citizenViewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(CitizenTab.HOME) }
    var showLeaderboard by remember { mutableStateOf(false) }

    LaunchedEffect(session.user?.id, session.serverBaseUrl) {
        citizenViewModel.loadComplaints()
        citizenViewModel.loadNotifications()
        citizenViewModel.loadLeaderboard()
    }

    val selected = uiState.selectedComplaint
    if (selected != null) {
        CitizenComplaintDetailScreen(
            complaint = selected,
            uiState = uiState,
            citizenViewModel = citizenViewModel,
            onBack = { citizenViewModel.clearSelectedComplaint() }
        )
        return
    }

    val activeReward = uiState.leaderboard?.claimableReward
    if (uiState.showPrizeClaimDialog && activeReward != null) {
        CashPrizeClaimDialog(
            reward = activeReward,
            isClaiming = uiState.isClaimingPrize,
            errorMessage = uiState.claimPrizeError,
            onDismiss = { citizenViewModel.dismissPrizeClaimDialog() },
            onSubmitClaim = { payoutDetails -> citizenViewModel.claimCashPrize(payoutDetails) }
        )
    }

    if (showLeaderboard) {
        CitizenLeaderboardScreen(
            currentUserId = session.user?.id,
            uiState = uiState,
            citizenViewModel = citizenViewModel,
            onBack = { showLeaderboard = false }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val contentBlock: @Composable (PaddingValues) -> Unit = { innerPadding ->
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
                        onDismiss = citizenViewModel::clearBanner,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    FeedbackBanner(
                        message = uiState.bannerMessage,
                        isError = false,
                        onDismiss = citizenViewModel::clearBanner,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    when (activeTab) {
                        CitizenTab.HOME -> CitizenHomeTab(
                            userName = session.user?.name ?: "Citizen",
                            currentUserId = session.user?.id,
                            uiState = uiState,
                            onGoReport = { activeTab = CitizenTab.REPORT },
                            onOpenLeaderboard = { showLeaderboard = true },
                            onOpenPrizeClaim = { citizenViewModel.openPrizeClaimDialog() },
                            onOpenComplaint = { citizenViewModel.selectComplaint(it) },
                            onRefresh = {
                                citizenViewModel.loadComplaints()
                                citizenViewModel.loadLeaderboard()
                            }
                        )
                        CitizenTab.REPORT -> CitizenReportTab(
                            isBusy = uiState.isBusy,
                            photoRejectionMessage = uiState.photoRejectionMessage,
                            onClearPhotoRejection = citizenViewModel::clearPhotoRejection,
                            onSubmit = { photos, lat, lng, cat, prio, addr, desc ->
                                citizenViewModel.submitComplaint(photos, lat, lng, cat, prio, addr, desc) {
                                    activeTab = CitizenTab.COMPLAINTS
                                }
                            }
                        )
                        CitizenTab.COMPLAINTS -> CitizenComplaintsListTab(
                            uiState = uiState,
                            onOpenComplaint = { citizenViewModel.selectComplaint(it) },
                            onGoReport = { activeTab = CitizenTab.REPORT }
                        )
                        CitizenTab.PROFILE -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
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

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)) {
                    CitizenTab.entries.forEach { tab ->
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
                        CitizenTopBar(
                            onRefresh = {
                                citizenViewModel.loadComplaints()
                                citizenViewModel.loadLeaderboard()
                            }
                        )
                    },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    content = contentBlock
                )
            }
        } else {
            Scaffold(
                topBar = {
                    CitizenTopBar(
                        onRefresh = {
                            citizenViewModel.loadComplaints()
                            citizenViewModel.loadLeaderboard()
                        }
                    )
                },
                bottomBar = {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        CitizenTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("citizen_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                },
                contentWindowInsets = WindowInsets.safeDrawing,
                content = contentBlock
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CitizenTopBar(onRefresh: () -> Unit) {
    TopAppBar(
        title = {
            Column {
                Text("Namma Nagara", style = MaterialTheme.typography.titleLarge)
                Text("Citizen Civic Portal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        actions = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh complaints")
            }
        }
    )
}

@Composable
private fun CitizenHomeTab(
    userName: String,
    currentUserId: String?,
    uiState: CitizenUiState,
    onGoReport: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenPrizeClaim: () -> Unit,
    onOpenComplaint: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val awaitingCount = uiState.complaints.count { it.status == "awaiting_verification" }
    val resolvedCount = uiState.complaints.count { it.status in listOf("verified", "closed", "completed") }
    val myRank = uiState.leaderboard?.resolvedCurrentUserRank(currentUserId)
    val claimableReward = uiState.leaderboard?.claimableReward

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (claimableReward != null && !uiState.showPrizeClaimDialog) {
            item {
                ClaimCashPrizeBanner(
                    reward = claimableReward,
                    onClick = onOpenPrizeClaim
                )
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Namaskara, $userName",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Spot uncollected garbage in Bengaluru? Report it with a photo and GPS pin so the nearest active Collector Unit is dispatched automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Button(
                        onClick = onGoReport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("citizen_report_cta")
                    ) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Report Garbage Now")
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenLeaderboard() }
                    .testTag("citizen_leaderboard_shortcut")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Responsibility Leaderboard",
                                tint = MarigoldAmber
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Responsibility Leaderboard",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (myRank != null) {
                                "Your current monthly rank: #$myRank"
                            } else {
                                "See monthly civic standings & Rank #1 prize"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Open Leaderboard",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricKpiCard(
                    title = "Needs Your Verify",
                    value = awaitingCount.toString(),
                    icon = Icons.AutoMirrored.Filled.FactCheck,
                    tint = MarigoldAmber,
                    modifier = Modifier.weight(1f)
                )
                MetricKpiCard(
                    title = "Resolved Cases",
                    value = resolvedCount.toString(),
                    icon = Icons.Default.Verified,
                    tint = StatusSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Text("Recent Complaints", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        if (uiState.complaints.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Eco,
                    title = "No Complaints Submitted Yet",
                    subtitle = "Your live reported garbage complaints and cleanup verification status will appear here.",
                    actionLabel = "Refresh",
                    onAction = onRefresh
                )
            }
        } else {
            items(uiState.complaints.take(5), key = { it.id }) { complaint ->
                CitizenComplaintCard(complaint = complaint, onClick = { onOpenComplaint(complaint.id) })
            }
        }
    }
}

@Composable
private fun CitizenComplaintsListTab(
    uiState: CitizenUiState,
    onOpenComplaint: (String) -> Unit,
    onGoReport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.complaints.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ReportProblem,
                    title = "No Reports Found",
                    subtitle = "Submit your first geotagged waste report to track municipal cleanup in real time.",
                    actionLabel = "Report Garbage",
                    onAction = onGoReport
                )
            }
        } else {
            items(uiState.complaints, key = { it.id }) { complaint ->
                CitizenComplaintCard(complaint = complaint, onClick = { onOpenComplaint(complaint.id) })
            }
        }
    }
}

@Composable
private fun CitizenComplaintCard(complaint: CitizenComplaint, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("#${complaint.complaintNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StatusBadge(complaint.status)
            }
            Text(
                text = complaint.address?.takeIf { it.isNotBlank() }
                    ?: complaint.collectionAreaName ?: "Bengaluru",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = complaint.wasteCategory.replace('_', ' ').uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (complaint.status == "awaiting_verification") {
                    Text(
                        text = "Tap to Verify Proof →",
                        style = MaterialTheme.typography.labelMedium,
                        color = MarigoldAmber
                    )
                }
            }
        }
    }
}

@Composable
private fun CitizenReportTab(
    isBusy: Boolean,
    photoRejectionMessage: String?,
    onClearPhotoRejection: () -> Unit,
    onSubmit: (List<Uri>, Double, Double, String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var latitude by remember { mutableDoubleStateOf(12.9716) }
    var longitude by remember { mutableDoubleStateOf(77.5946) }
    var mapRecenterTick by remember { mutableIntStateOf(0) }
    var wasteCategory by remember { mutableStateOf("mixed") }
    var priority by remember { mutableStateOf("medium") }
    var address by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fetchCurrentLocation(context, { lat, lng, _ ->
                latitude = lat
                longitude = lng
                mapRecenterTick++
            }, {})
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            fetchCurrentLocation(context, { lat, lng, _ ->
                latitude = lat
                longitude = lng
                mapRecenterTick++
            }, {})
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(3)
    ) { uris ->
        if (uris.isNotEmpty()) photos = (photos + uris).distinct().take(3)
    }

    val takePic = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) photos = (photos + uri).distinct().take(3)
    }

    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            val uri = createTempCameraUri(context)
            pendingCameraUri = uri
            takePic.launch(uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Report Garbage Spot", style = MaterialTheme.typography.headlineSmall)
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. Attach Garbage Photos (1–3 Required)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    val uri = createTempCameraUri(context)
                                    pendingCameraUri = uri
                                    takePic.launch(uri)
                                } else {
                                    camPerm.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Camera")
                        }
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Photo Picker")
                        }
                    }
                    if (photos.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(photos) { uri ->
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Complaint photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(80.dp).clip(MaterialTheme.shapes.small)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            OpenStreetMapPreviewCard(
                latitude = latitude,
                longitude = longitude,
                label = address.ifBlank { "Selected Complaint Location" },
                isInteractivePicker = true,
                showNavigateButton = false,
                recenterTrigger = mapRecenterTick,
                onLocationPicked = { pickedLat, pickedLng ->
                    latitude = pickedLat
                    longitude = pickedLng
                }
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        fetchCurrentLocation(context, { lat, lng, _ ->
                            latitude = lat
                            longitude = lng
                            mapRecenterTick++
                        }, {})
                    } else {
                        locPermLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Use My Current GPS Location")
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. Waste Category", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("mixed", "organic", "dry", "hazardous", "construction", "e_waste", "bulk")) { cat ->
                        FilterChip(
                            selected = wasteCategory == cat,
                            onClick = { wasteCategory = cat },
                            label = { Text(cat.replace('_', ' ').uppercase(Locale.getDefault())) }
                        )
                    }
                }
                Text("3. Urgency", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("low", "medium", "high", "urgent").forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Street / Landmark (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            Button(
                onClick = { onSubmit(photos, latitude, longitude, wasteCategory, priority, address, description) },
                enabled = !isBusy && photos.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("submit_complaint_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Submitting...")
                } else {
                    Text("Submit Garbage Complaint")
                }
            }
        }
    }

    if (!photoRejectionMessage.isNullOrBlank()) {
        PhotoVerificationErrorDialog(
            message = photoRejectionMessage,
            onRetakePhoto = {
                photos = emptyList()
                onClearPhotoRejection()
            },
            onDismiss = onClearPhotoRejection
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CitizenComplaintDetailScreen(
    complaint: CitizenComplaint,
    uiState: CitizenUiState,
    citizenViewModel: CitizenViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var showDisputeDialog by remember { mutableStateOf(false) }

    val origUrls = remember(complaint.photos) {
        complaint.photos.map {
            citizenViewModel.repository.resolvePhotoUrl(it, "/api/v1/citizen/complaints/${complaint.id}/photos")
        }.filter { it.isNotBlank() }
    }
    val compUrls = remember(complaint.completionPhotos) {
        complaint.completionPhotos.map {
            citizenViewModel.repository.resolvePhotoUrl(it, "/api/v1/citizen/complaints/${complaint.id}/photos")
        }.filter { it.isNotBlank() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Case #${complaint.complaintNumber}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FeedbackBanner(uiState.errorMessage, true, citizenViewModel::clearBanner)
                FeedbackBanner(uiState.bannerMessage, false, citizenViewModel::clearBanner)
            }

            item {
                OpenStreetMapPreviewCard(
                    latitude = complaint.location.latitude,
                    longitude = complaint.location.longitude,
                    label = complaint.address ?: complaint.collectionAreaName ?: "Complaint Location"
                )
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Resolution Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            StatusBadge(complaint.status)
                        }
                        if (!complaint.description.isNullOrBlank()) {
                            Text(complaint.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        complaint.collectorUnit?.let { unit ->
                            Text(
                                text = "Assigned Collector Unit: ${unit.unitCode} (${unit.unitName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        complaint.verification?.officerNotes?.let { notes ->
                            Text("Zonal Officer Review: $notes", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (origUrls.isNotEmpty()) {
                item {
                    AuthenticatedPhotoStrip(
                        title = "Your Reported Photos",
                        resolvedUrls = origUrls,
                        imageLoader = citizenViewModel.repository.apiProvider.authenticatedImageLoader
                    )
                }
            }
            if (compUrls.isNotEmpty()) {
                item {
                    AuthenticatedPhotoStrip(
                        title = "Collector Completion Proof",
                        resolvedUrls = compUrls,
                        imageLoader = citizenViewModel.repository.apiProvider.authenticatedImageLoader
                    )
                }
            }

            // Two-Stage Completion Verification Controls
            if (complaint.status == "awaiting_verification") {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Verify Cleanup Completion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Inspect the collector's completion photos above. Confirm if the spot is cleanly cleared, or dispute to escalate to the Zonal Office.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { citizenViewModel.confirmResolution(complaint.id) },
                                    enabled = !uiState.isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                                ) {
                                    Text("YES, RESOLVED")
                                }
                                Button(
                                    onClick = { showDisputeDialog = true },
                                    enabled = !uiState.isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                                ) {
                                    Text("NO, DISPUTE")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDisputeDialog) {
        var reason by remember { mutableStateOf("") }
        var disputePhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(2)) {
            if (it.isNotEmpty()) disputePhotos = it
        }
        AlertDialog(
            onDismissRequest = { showDisputeDialog = false },
            title = { Text("Dispute Cleanup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This dispute will be reviewed by the Zonal Office before any action is taken.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason (Required)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text(if (disputePhotos.isEmpty()) "Attach Evidence Photo (Optional)" else "${disputePhotos.size} photo(s) attached")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        citizenViewModel.submitDispute(complaint.id, reason, disputePhotos) {
                            showDisputeDialog = false
                        }
                    },
                    enabled = !uiState.isBusy && reason.trim().length >= 5,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger)
                ) {
                    Text("Escalate Dispute")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisputeDialog = false }) { Text("Cancel") }
            }
        )
    }
}
