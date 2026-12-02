package com.example.ui.screens.zonal

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CreateZonalAreaRequest
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.NominatimLocationSearchBar
import com.example.ui.components.OpenStreetMapPreviewCard
import com.example.ui.components.fetchCurrentLocation
import com.example.viewmodel.ZonalUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSubAreaBottomSheet(
    uiState: ZonalUiState,
    onDismiss: () -> Unit,
    onSubmit: (request: CreateZonalAreaRequest, onError: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var wardNumber by remember { mutableStateOf("") }
    var latitude by remember { mutableDoubleStateOf(12.9716) }
    var longitude by remember { mutableDoubleStateOf(77.5946) }
    var pinnedPlaceLabel by remember { mutableStateOf("") }
    var radiusText by remember { mutableStateOf("1500") }
    var recenterTick by remember { mutableIntStateOf(0) }
    var localError by remember { mutableStateOf<String?>(null) }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            fetchCurrentLocation(context, { lat, lng, _ ->
                latitude = lat
                longitude = lng
                recenterTick++
            }, {})
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Add Zone Sub-Area",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Pin the sub-area center on OpenStreetMap to register its dispatch coverage radius.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close sub-area sheet")
                }
            }

            FeedbackBanner(
                message = localError,
                isError = true,
                onDismiss = { localError = null }
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Sub-Area Name *") },
                placeholder = { Text("Indiranagar 100ft Road") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("zonal_area_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Area Code *") },
                    placeholder = { Text("IND-01") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("zonal_area_code_input")
                )
                OutlinedTextField(
                    value = wardNumber,
                    onValueChange = { wardNumber = it },
                    label = { Text("Ward No.") },
                    placeholder = { Text("80") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("zonal_area_ward_input")
                )
            }

            Text(
                "Search Location or Tap Map to Pin Sub-Area",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            NominatimLocationSearchBar(
                onPlaceSelected = { place ->
                    latitude = place.latitude
                    longitude = place.longitude
                    pinnedPlaceLabel = place.displayName
                    recenterTick++
                    localError = null
                },
                testTagPrefix = "zonal_area_location_search"
            )

            OpenStreetMapPreviewCard(
                latitude = latitude,
                longitude = longitude,
                label = name.ifBlank { pinnedPlaceLabel.ifBlank { "Sub-Area Center Pin" } },
                isInteractivePicker = true,
                showNavigateButton = false,
                recenterTrigger = recenterTick,
                onLocationPicked = { lat, lng ->
                    latitude = lat
                    longitude = lng
                }
            )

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
                            recenterTick++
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
                Text("Snap Pin to My Current GPS")
            }

            OutlinedTextField(
                value = radiusText,
                onValueChange = { radiusText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Coverage Radius (meters) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("zonal_area_radius_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(500, 1000, 1500, 2500, 3000).forEach { meters ->
                    FilterChip(
                        selected = radiusText == meters.toString(),
                        onClick = { radiusText = meters.toString() },
                        label = { Text("${meters}m") }
                    )
                }
            }

            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanCode = code.trim()
                    val radius = radiusText.toIntOrNull()
                    if (cleanName.length < 2) {
                        localError = "Enter a sub-area name (at least 2 characters)."
                        return@Button
                    }
                    if (cleanCode.length < 2) {
                        localError = "Enter a short area code (e.g., IND-01)."
                        return@Button
                    }
                    if (radius == null || radius < 100 || radius > 25000) {
                        localError = "Radius must be between 100 and 25,000 meters."
                        return@Button
                    }
                    localError = null
                    onSubmit(
                        CreateZonalAreaRequest(
                            name = cleanName,
                            code = cleanCode.uppercase(),
                            wardNumber = wardNumber.trim().takeIf { it.isNotBlank() },
                            latitude = latitude,
                            longitude = longitude,
                            radiusMeters = radius
                        )
                    ) { err -> localError = err }
                },
                enabled = !uiState.isBusy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("submit_add_sub_area_button")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Creating Sub-Area...")
                } else {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Sub-Area")
                }
            }
        }
    }
}
