package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.AuthUser
import com.example.data.model.RoleWorkspace
import com.example.ui.theme.*
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.util.Locale
import kotlin.math.*

// ==================== STATUS BADGES ====================

@Composable
fun StatusBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    val key = label.trim().lowercase()
    val (bg, fg) = when {
        key in listOf("verified", "resolved", "completed", "closed", "available", "on_duty", "active", "connected") ->
            StatusSuccessContainer to StatusSuccess
        key in listOf("disputed", "urgent", "failed", "cancelled", "inactive", "off_duty", "overdue") ->
            StatusDangerContainer to StatusDanger
        key in listOf("awaiting_verification", "pending_verification", "high", "pending", "reopened", "unallocated") ->
            StatusWarningContainer to StatusWarning
        else ->
            StatusInfoContainer to StatusInfo
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = label.replace('_', ' ').uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CollabBadge(
    collaboratorCount: Int,
    modifier: Modifier = Modifier,
    showUnitCount: Boolean = false
) {
    if (collaboratorCount <= 1) return
    val text = if (showUnitCount) "COLLAB · $collaboratorCount UNITS" else "COLLAB"
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = modifier.testTag("collab_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Groups,
                contentDescription = "Collaborative task",
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ==================== METRIC KPI CARD ====================

@Composable
fun MetricKpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ==================== BANNERS & EMPTY STATES ====================

@Composable
fun FeedbackBanner(
    message: String?,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (message.isNullOrBlank()) return
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else StatusSuccessContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else StatusSuccess

    Surface(
        color = bg,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircleOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss message", tint = fg, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun PhotoVerificationErrorDialog(
    message: String,
    onRetakePhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.NoPhotography,
                    contentDescription = "Photo verification failed",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = "Photo Verification Failed",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(14.dp)
                            .testTag("photo_rejection_message")
                    )
                }
                Text(
                    text = "Please capture or upload a clear, valid photo. Your form details will be kept.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onRetakePhoto,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("retake_photo_button")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retake Photo")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dismiss_photo_rejection_button")
            ) {
                Text("Dismiss")
            }
        }
    )
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = onAction,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

// ==================== AUTHENTICATED PHOTO STRIP ====================

@Composable
fun AuthenticatedPhotoStrip(
    title: String,
    resolvedUrls: List<String>,
    imageLoader: ImageLoader,
    modifier: Modifier = Modifier
) {
    if (resolvedUrls.isEmpty()) return
    var zoomedUrl by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(resolvedUrls) { url ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .size(116.dp)
                        .clickable { zoomedUrl = url }
                ) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(url)
                            .crossfade(true)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        loading = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        },
                        error = {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Default.BrokenImage,
                                    contentDescription = "Photo unavailable",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    "Tap to inspect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (zoomedUrl != null) {
        Dialog(onDismissRequest = { zoomedUrl = null }) {
            Card(shape = MaterialTheme.shapes.large) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(zoomedUrl).build(),
                        imageLoader = imageLoader,
                        contentDescription = "Full photo evidence",
                        contentScale = ContentScale.Fit,
                        loading = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(260.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        },
                        error = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Default.BrokenImage,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Could not load image from server",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 440.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    TextButton(
                        onClick = { zoomedUrl = null },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

// ==================== FREE NATIVE OSMDROID MAP + GOOGLE MAPS HANDOFF ====================

private fun configureOsmdroid(context: Context) {
    val appCtx = context.applicationContext
    val config = Configuration.getInstance()
    config.userAgentValue = appCtx.packageName.ifBlank { "com.aistudio.nammanagara" }
    val baseDir = File(appCtx.cacheDir, "osmdroid").apply { mkdirs() }
    val tileDir = File(baseDir, "tiles").apply { mkdirs() }
    config.osmdroidBasePath = baseDir
    config.osmdroidTileCache = tileDir
}

private fun createMapPinDrawable(context: Context, fillHex: Int, haloHex: Int): Drawable {
    val density = context.resources.displayMetrics.density
    val sizePx = (34f * density).toInt().coerceAtLeast(36)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = haloHex
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillHex
        style = Paint.Style.FILL
    }

    canvas.drawCircle(cx, cy, sizePx * 0.46f, haloPaint)
    canvas.drawCircle(cx, cy, sizePx * 0.34f, borderPaint)
    canvas.drawCircle(cx, cy, sizePx * 0.25f, fillPaint)
    return BitmapDrawable(context.resources, bitmap)
}

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OpenStreetMapPreviewCard(
    latitude: Double,
    longitude: Double,
    label: String,
    originLat: Double? = null,
    originLng: Double? = null,
    isInteractivePicker: Boolean = false,
    showNavigateButton: Boolean = true,
    recenterTrigger: Int = 0,
    onLocationPicked: ((Double, Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnPicked by rememberUpdatedState(onLocationPicked)

    val safeLat = if (latitude in -85.0..85.0 && (latitude != 0.0 || longitude != 0.0)) latitude else 12.9716
    val safeLng = if (longitude in -180.0..180.0 && (latitude != 0.0 || longitude != 0.0)) longitude else 77.5946

    val distanceKm = remember(safeLat, safeLng, originLat, originLng) {
        if (originLat != null && originLng != null) {
            haversineKm(originLat, originLng, safeLat, safeLng)
        } else null
    }

    // Configure osmdroid paths & User-Agent BEFORE constructing MapView
    val mapView = remember(context) {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(15.5)
            controller.setCenter(GeoPoint(safeLat, safeLng))
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
        }
    }

    var lastCenteredSignature by remember { mutableStateOf("") }
    var lastRecenterTrigger by remember { mutableIntStateOf(recenterTrigger) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("osmdroid_map_view"),
                    factory = { mapView },
                    update = { view ->
                        view.overlays.clear()

                        if (isInteractivePicker) {
                            view.overlays.add(
                                MapEventsOverlay(object : MapEventsReceiver {
                                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                                        if (p != null) {
                                            currentOnPicked?.invoke(p.latitude, p.longitude)
                                            return true
                                        }
                                        return false
                                    }

                                    override fun longPressHelper(p: GeoPoint?): Boolean = false
                                })
                            )
                        }

                        // Collector / User current GPS marker (blue) when provided
                        if (originLat != null && originLng != null) {
                            val gpsMarker = Marker(view).apply {
                                position = GeoPoint(originLat, originLng)
                                title = "Your GPS Location"
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                icon = createMapPinDrawable(
                                    context = context,
                                    fillHex = android.graphics.Color.parseColor("#2563EB"),
                                    haloHex = android.graphics.Color.parseColor("#4D2563EB")
                                )
                            }
                            view.overlays.add(gpsMarker)
                        }

                        // Complaint / Task Destination marker (red/amber-accented civic pin)
                        val targetMarker = Marker(view).apply {
                            position = GeoPoint(safeLat, safeLng)
                            title = label
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = createMapPinDrawable(
                                context = context,
                                fillHex = android.graphics.Color.parseColor("#DC2626"),
                                haloHex = android.graphics.Color.parseColor("#4DDC2626")
                            )
                        }
                        view.overlays.add(targetMarker)

                        val signature = "$safeLat,$safeLng,$originLat,$originLng,$recenterTrigger"
                        if (signature != lastCenteredSignature) {
                            val isExplicitRecenter = recenterTrigger != lastRecenterTrigger
                            lastCenteredSignature = signature
                            lastRecenterTrigger = recenterTrigger
                            if (originLat != null && originLng != null && !isInteractivePicker) {
                                val minLat = minOf(safeLat, originLat)
                                val maxLat = maxOf(safeLat, originLat)
                                val minLng = minOf(safeLng, originLng)
                                val maxLng = maxOf(safeLng, originLng)
                                val spanLat = (maxLat - minLat).coerceAtLeast(0.005)
                                val spanLng = (maxLng - minLng).coerceAtLeast(0.005)
                                val box = BoundingBox(
                                    (maxLat + spanLat * 0.35).coerceAtMost(85.0),
                                    (maxLng + spanLng * 0.35).coerceAtMost(180.0),
                                    (minLat - spanLat * 0.35).coerceAtLeast(-85.0),
                                    (minLng - spanLng * 0.35).coerceAtLeast(-180.0)
                                )
                                view.post {
                                    runCatching { view.zoomToBoundingBox(box, true, 64) }
                                        .onFailure { view.controller.setCenter(GeoPoint(safeLat, safeLng)) }
                                }
                            } else if (isExplicitRecenter) {
                                if (view.zoomLevelDouble < 13.0) {
                                    view.controller.setZoom(14.5)
                                }
                                view.controller.setCenter(GeoPoint(safeLat, safeLng))
                            } else {
                                view.controller.animateTo(GeoPoint(safeLat, safeLng))
                            }
                        }

                        view.invalidate()
                    }
                )

                // Coordinate pill badge
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isInteractivePicker) {
                                "Tap map to pin • ${String.format(Locale.US, "%.4f, %.4f", safeLat, safeLng)}"
                            } else {
                                "OSM • ${String.format(Locale.US, "%.4f, %.4f", safeLat, safeLng)}"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                // Compact Map Zoom Controls (Top Right)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = { mapView.controller.zoomIn() },
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Zoom in map", modifier = Modifier.size(18.dp))
                    }
                    SmallFloatingActionButton(
                        onClick = { mapView.controller.zoomOut() },
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Zoom out map", modifier = Modifier.size(18.dp))
                    }
                }

                // Legend pill when dual Collector GPS + Task pin are shown
                if (originLat != null && originLng != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Blue: You  •  Red: Task Spot",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (distanceKm != null) {
                        Text(
                            text = String.format(Locale.US, "Approx. %.2f km away", distanceKm),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (isInteractivePicker) {
                        Text(
                            text = "Tap anywhere on the map above to adjust the pin",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (showNavigateButton) {
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { openExternalGoogleMaps(context, safeLat, safeLng, label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_google_maps_button")
                    ) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Navigate")
                    }
                }
            }
        }
    }
}

fun openExternalGoogleMaps(context: Context, lat: Double, lng: Double, label: String) {
    val navUri = Uri.parse("google.navigation:q=$lat,$lng")
    val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
        setPackage("com.google.android.apps.maps")
    }
    val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
    val fallbackWeb = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng")
    val chosen = when {
        navIntent.resolveActivity(context.packageManager) != null -> navIntent
        Intent(Intent.ACTION_VIEW, geoUri).resolveActivity(context.packageManager) != null ->
            Intent(Intent.ACTION_VIEW, geoUri)
        else -> Intent(Intent.ACTION_VIEW, fallbackWeb)
    }
    runCatching { context.startActivity(chosen) }
}

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2.0) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
    return 2 * r * asin(sqrt(a))
}

// ==================== SHARED ACCOUNT & INSTANT LOGOUT SECTION ====================

@Composable
fun AccountAndLogoutSection(
    user: AuthUser,
    themeMode: String,
    isLoggingOut: Boolean,
    isActiveDutyRunning: Boolean = false,
    onThemeChange: (String) -> Unit,
    onLogout: (endDutyFirst: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDutyLogoutDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = user.name.take(1).uppercase(Locale.getDefault()).ifBlank { "U" },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.name.ifBlank { "Signed-in User" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = user.email.ifBlank { user.phone.orEmpty() },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(RoleWorkspace.displayLabel(user.role))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("system" to "Auto", "light" to "Day", "dark" to "Night").forEach { (key, label) ->
                        FilterChip(
                            selected = themeMode == key,
                            onClick = { onThemeChange(key) },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                if (isActiveDutyRunning) showDutyLogoutDialog = true else onLogout(false)
            },
            enabled = !isLoggingOut,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("logout_button")
        ) {
            if (isLoggingOut) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onError,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text("Signing Out...")
            } else {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Log Out", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showDutyLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showDutyLogoutDialog = false },
            title = { Text("Active Duty is Running") },
            text = {
                Text("You are currently on active duty with GPS tracking enabled. Would you like to end duty automatically and log out now?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDutyLogoutDialog = false
                        onLogout(true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("End Duty & Log Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDutyLogoutDialog = false }) { Text("Cancel") }
            }
        )
    }
}

// ==================== DEVICE HELPERS (GPS & CAMERA FILEPROVIDER) ====================

@SuppressLint("MissingPermission")
fun fetchCurrentLocation(
    context: Context,
    onResult: (Double, Double, Double?) -> Unit,
    onFallbackBengaluru: () -> Unit
) {
    val client = LocationServices.getFusedLocationProviderClient(context)
    val cts = CancellationTokenSource()
    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
        .addOnSuccessListener { loc ->
            if (loc != null) {
                onResult(loc.latitude, loc.longitude, loc.accuracy.toDouble())
            } else {
                client.lastLocation
                    .addOnSuccessListener { last ->
                        if (last != null) {
                            onResult(last.latitude, last.longitude, last.accuracy.toDouble())
                        } else {
                            onFallbackBengaluru()
                        }
                    }
                    .addOnFailureListener { onFallbackBengaluru() }
            }
        }
        .addOnFailureListener { onFallbackBengaluru() }
}

fun createTempCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "captures").apply { mkdirs() }
    val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
