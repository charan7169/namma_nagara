package com.example.ui.screens.collector

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.DriverTaskDetailData
import com.example.ui.components.*
import com.example.viewmodel.CollectorUiState
import com.example.viewmodel.CollectorViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CollectorTaskDetailScreen(
    task: DriverTaskDetailData,
    uiState: CollectorUiState,
    collectorViewModel: CollectorViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showCompletionSheet by remember { mutableStateOf(false) }
    var collectorLat by remember { mutableStateOf<Double?>(null) }
    var collectorLng by remember { mutableStateOf<Double?>(null) }

    LaunchedEffect(task.id) {
        if (ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fetchCurrentLocation(
                context = context,
                onResult = { lat, lng, _ ->
                    collectorLat = lat
                    collectorLng = lng
                },
                onFallbackBengaluru = {}
            )
        }
    }

    val resolvedOriginalPhotos = remember(task.photos) {
        task.photos.map {
            collectorViewModel.repository.resolvePhotoUrl(
                rawPath = it,
                fallbackPrefix = "/api/v1/driver/tasks/${task.id}/photos"
            )
        }.filter { it.isNotBlank() }
    }

    val resolvedCompletionPhotos = remember(task.completionPhotos) {
        task.completionPhotos.map {
            collectorViewModel.repository.resolvePhotoUrl(
                rawPath = it,
                fallbackPrefix = "/api/v1/driver/tasks/${task.id}/photos"
            )
        }.filter { it.isNotBlank() }
    }

    val nextAction: Pair<String, String>? = when (task.status.lowercase()) {
        "assigned" -> "en_route" to "Start En Route"
        "en_route" -> "arrived" to "Mark Arrived at Location"
        "arrived" -> "in_progress" to "Start Waste Collection"
        "in_progress" -> "complete" to "Upload Completion Proof"
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Task #${task.complaintNumber}") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("task_detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to tasks")
                    }
                },
                actions = {
                    IconButton(onClick = { collectorViewModel.loadTaskDetail(task.id) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload task")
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
                FeedbackBanner(
                    message = uiState.errorMessage,
                    isError = true,
                    onDismiss = collectorViewModel::clearBanner
                )
                FeedbackBanner(
                    message = uiState.bannerMessage,
                    isError = false,
                    onDismiss = collectorViewModel::clearBanner
                )
            }

            uiState.activeDisposalWindow?.let { disposal ->
                item {
                    WasteDisposalCountdownCard(
                        disposalWindow = disposal,
                        bonusAwarded = uiState.lastBonusAwarded,
                        receivedAtMs = uiState.disposalReceivedAtMs,
                        onNavigate = {
                            openExternalGoogleMaps(
                                context,
                                disposal.latitude,
                                disposal.longitude,
                                disposal.targetLabel.ifBlank { "Waste Disposal Area" }
                            )
                        },
                        onDismiss = { collectorViewModel.dismissDisposalWindow() }
                    )
                }
            }

            val taskTimeAttack = task.timeAttack
            if (taskTimeAttack != null && task.status.lowercase() !in listOf("completed", "verified", "closed")) {
                item {
                    TimeAttackCountdownCard(
                        timeAttack = taskTimeAttack,
                        fetchedAtMs = uiState.selectedTaskFetchedAtMs,
                        compact = false
                    )
                }
            }

            // Free Native OpenStreetMap Preview (Collector GPS + Task Pin) + External Google Maps Turn-by-Turn Handoff
            item {
                OpenStreetMapPreviewCard(
                    latitude = task.latitude,
                    longitude = task.longitude,
                    label = task.address?.takeIf { it.isNotBlank() }
                        ?: task.collectionAreaName ?: "Complaint Location",
                    originLat = collectorLat,
                    originLng = collectorLng
                )
            }

            // Task Metadata Card
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Complaint Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (task.collaboratorCount > 1) {
                                    CollabBadge(
                                        collaboratorCount = task.collaboratorCount,
                                        showUnitCount = true
                                    )
                                }
                                StatusBadge(task.priority)
                                StatusBadge(task.status)
                            }
                        }
                        if (task.collaboratorCount > 1) {
                            val unitSummary = if (task.collaboratorUnitCodes.isNotEmpty()) {
                                "Collaborating units: ${task.collaboratorUnitCodes.joinToString(", ")}"
                            } else {
                                "Shared task across ${task.collaboratorCount} collection units"
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("collab_units_text")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Groups,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = unitSummary,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Category: ${task.wasteCategory.replace('_', ' ').uppercase(Locale.getDefault())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Reported by: ${task.citizenName}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!task.collectionAreaName.isNullOrBlank()) {
                            Text(
                                text = "Collection Area: ${task.collectionAreaName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!task.description.isNullOrBlank()) {
                            Text(
                                text = task.description,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            // Authenticated Complaint Photos (Fixed URL resolution)
            if (resolvedOriginalPhotos.isNotEmpty()) {
                item {
                    AuthenticatedPhotoStrip(
                        title = "Original Complaint Photos (${resolvedOriginalPhotos.size})",
                        resolvedUrls = resolvedOriginalPhotos,
                        imageLoader = collectorViewModel.repository.apiProvider.authenticatedImageLoader
                    )
                }
            }

            if (resolvedCompletionPhotos.isNotEmpty()) {
                item {
                    AuthenticatedPhotoStrip(
                        title = "Submitted Completion Proof (${resolvedCompletionPhotos.size})",
                        resolvedUrls = resolvedCompletionPhotos,
                        imageLoader = collectorViewModel.repository.apiProvider.authenticatedImageLoader
                    )
                }
            }

            // Strict Sequential Task Action Button
            if (nextAction != null) {
                item {
                    val (actionKey, actionLabel) = nextAction
                    Button(
                        onClick = {
                            if (actionKey == "complete") {
                                showCompletionSheet = true
                            } else {
                                fetchCurrentLocation(
                                    context = context,
                                    onResult = { lat, lng, _ ->
                                        collectorViewModel.advanceTaskStatus(task.id, actionKey, lat, lng)
                                    },
                                    onFallbackBengaluru = {
                                        collectorViewModel.advanceTaskStatus(task.id, actionKey, task.latitude, task.longitude)
                                    }
                                )
                            }
                        },
                        enabled = !uiState.isBusy,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("task_next_action_button")
                    ) {
                        if (uiState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Icon(
                            if (actionKey == "complete") Icons.Default.CameraAlt else Icons.Default.CheckCircle,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(actionLabel)
                    }
                }
            }

            // Timeline
            if (task.timeline.isNotEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Task Timeline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            task.timeline.forEach { step ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = step.status.replace('_', ' ').uppercase(Locale.getDefault()),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = step.changedAt.take(16).replace('T', ' '),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!step.notes.isNullOrBlank()) {
                                    Text(
                                        text = step.notes,
                                        style = MaterialTheme.typography.bodySmall,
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

    if (showCompletionSheet) {
        CompletionEvidenceDialog(
            taskLat = task.latitude,
            taskLng = task.longitude,
            isBusy = uiState.isBusy,
            photoRejectionMessage = uiState.photoRejectionMessage,
            onClearPhotoRejection = collectorViewModel::clearPhotoRejection,
            onDismiss = { showCompletionSheet = false },
            onSubmit = { uris, lat, lng, notes ->
                collectorViewModel.submitCompletionProof(task.id, uris, lat, lng, notes) {
                    showCompletionSheet = false
                }
            }
        )
    } else if (!uiState.photoRejectionMessage.isNullOrBlank()) {
        PhotoVerificationErrorDialog(
            message = uiState.photoRejectionMessage,
            onRetakePhoto = {
                collectorViewModel.clearPhotoRejection()
                showCompletionSheet = true
            },
            onDismiss = collectorViewModel::clearPhotoRejection
        )
    }
}

@Composable
private fun CompletionEvidenceDialog(
    taskLat: Double,
    taskLng: Double,
    isBusy: Boolean,
    photoRejectionMessage: String?,
    onClearPhotoRejection: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (List<Uri>, Double, Double, String) -> Unit
) {
    val context = LocalContext.current
    var selectedPhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var notes by remember { mutableStateOf("") }
    var capturedLat by remember { mutableDoubleStateOf(taskLat) }
    var capturedLng by remember { mutableDoubleStateOf(taskLng) }

    LaunchedEffect(Unit) {
        fetchCurrentLocation(
            context = context,
            onResult = { lat, lng, _ ->
                capturedLat = lat
                capturedLng = lng
            },
            onFallbackBengaluru = {}
        )
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedPhotos = (selectedPhotos + uris).distinct().take(3)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            selectedPhotos = (selectedPhotos + uri).distinct().take(3)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempCameraUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit Completion Proof") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Capture or pick 1–3 clear photos of the cleaned area. Citizen will review this proof to verify resolution.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val uri = createTempCameraUri(context)
                                pendingCameraUri = uri
                                takePictureLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Camera")
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery")
                    }
                }

                if (selectedPhotos.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selectedPhotos) { uri ->
                            Box(modifier = Modifier.size(72.dp)) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Selected completion photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(MaterialTheme.shapes.small)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = String.format(Locale.US, "GPS Proof: %.5f, %.5f", capturedLat, capturedLng),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Completion Notes (Optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedPhotos, capturedLat, capturedLng, notes) },
                enabled = !isBusy && selectedPhotos.isNotEmpty(),
                modifier = Modifier.testTag("submit_completion_proof_button")
            ) {
                Text(if (isBusy) "Uploading..." else "Submit Proof")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (!photoRejectionMessage.isNullOrBlank()) {
        PhotoVerificationErrorDialog(
            message = photoRejectionMessage,
            onRetakePhoto = {
                selectedPhotos = emptyList()
                onClearPhotoRejection()
            },
            onDismiss = onClearPhotoRejection
        )
    }
}
