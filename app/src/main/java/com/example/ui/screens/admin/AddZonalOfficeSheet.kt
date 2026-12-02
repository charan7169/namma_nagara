package com.example.ui.screens.admin

import android.Manifest
import android.content.pm.PackageManager
import android.util.Patterns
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CreateAdminZoneRequest
import com.example.data.model.InitialZoneManagerPayload
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.NominatimLocationSearchBar
import com.example.ui.components.OpenStreetMapPreviewCard
import com.example.ui.components.fetchCurrentLocation
import com.example.viewmodel.AdminUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddZonalOfficeBottomSheet(
    uiState: AdminUiState,
    onDismiss: () -> Unit,
    onSubmit: (request: CreateAdminZoneRequest, onError: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("Bengaluru") }
    var state by remember { mutableStateOf("Karnataka") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }

    var latitude by remember { mutableDoubleStateOf(12.9716) }
    var longitude by remember { mutableDoubleStateOf(77.5946) }
    var pinnedPlaceLabel by remember { mutableStateOf("") }
    var radiusText by remember { mutableStateOf("3000") }
    var recenterTick by remember { mutableIntStateOf(0) }

    var includeInitialManager by remember { mutableStateOf(false) }
    var managerName by remember { mutableStateOf("") }
    var managerEmail by remember { mutableStateOf("") }
    var managerPassword by remember { mutableStateOf("") }
    var showManagerPassword by remember { mutableStateOf(false) }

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
                        "Add Zonal Office",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Geo-tag the zone center and radius so PostGIS auto-generates its polygon for task dispatch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close add zone sheet")
                }
            }

            FeedbackBanner(
                message = localError,
                isError = true,
                onDismiss = { localError = null }
            )

            Text("1. Zonal Office Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Zone Name *") },
                placeholder = { Text("East Zone — Indiranagar") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_zone_name_input")
            )

            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Zone Code *") },
                placeholder = { Text("BLR-EAST") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_zone_code_input")
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Office Address *") },
                placeholder = { Text("12th Main, HAL 2nd Stage, Indiranagar") },
                modifier = Modifier.fillMaxWidth().testTag("admin_zone_address_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("City") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state,
                    onValueChange = { state = it },
                    label = { Text("State") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (Opt.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email (Opt.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider()

            Text("2. Map Geo-Tagging & Coverage Radius", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            NominatimLocationSearchBar(
                onPlaceSelected = { place ->
                    latitude = place.latitude
                    longitude = place.longitude
                    pinnedPlaceLabel = place.displayName
                    recenterTick++
                    localError = null
                },
                testTagPrefix = "admin_zone_location_search"
            )

            OpenStreetMapPreviewCard(
                latitude = latitude,
                longitude = longitude,
                label = name.ifBlank { pinnedPlaceLabel.ifBlank { "New Zonal Office Center" } },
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
                Text("Use My Current GPS as Zone Center")
            }

            OutlinedTextField(
                value = radiusText,
                onValueChange = { radiusText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Zone Radius (meters) *") },
                supportingText = { Text("Backend generates a PostGIS zone polygon using center + radiusMeters.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_zone_radius_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(1500, 3000, 5000, 8000).forEach { meters ->
                    FilterChip(
                        selected = radiusText == meters.toString(),
                        onClick = { radiusText = meters.toString() },
                        label = { Text("${meters}m") }
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Assign Initial Zonal Manager", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Optional: create the first manager account with this zone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includeInitialManager,
                    onCheckedChange = { includeInitialManager = it }
                )
            }

            if (includeInitialManager) {
                OutlinedTextField(
                    value = managerName,
                    onValueChange = { managerName = it },
                    label = { Text("Manager Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = managerEmail,
                    onValueChange = { managerEmail = it },
                    label = { Text("Manager Email *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = managerPassword,
                    onValueChange = { managerPassword = it },
                    label = { Text("Manager Password * (min 8 chars)") },
                    visualTransformation = if (showManagerPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showManagerPassword = !showManagerPassword }) {
                            Icon(
                                if (showManagerPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanCode = code.trim()
                    val cleanAddress = address.trim()
                    val radius = radiusText.toIntOrNull()

                    if (cleanName.length < 2) {
                        localError = "Enter a Zonal Office name (at least 2 characters)."
                        return@Button
                    }
                    if (cleanCode.length < 2) {
                        localError = "Enter a unique zone code (e.g., BLR-EAST)."
                        return@Button
                    }
                    if (cleanAddress.length < 4) {
                        localError = "Enter the Zonal Office street address."
                        return@Button
                    }
                    if (radius == null || radius < 250 || radius > 50000) {
                        localError = "Radius must be between 250 and 50,000 meters."
                        return@Button
                    }
                    val managerPayload = if (includeInitialManager) {
                        if (managerName.trim().length < 2) {
                            localError = "Manager name must be at least 2 characters."
                            return@Button
                        }
                        if (!Patterns.EMAIL_ADDRESS.matcher(managerEmail.trim()).matches()) {
                            localError = "Enter a valid manager email."
                            return@Button
                        }
                        if (managerPassword.length < 8) {
                            localError = "Manager password must be at least 8 characters."
                            return@Button
                        }
                        InitialZoneManagerPayload(
                            name = managerName.trim(),
                            email = managerEmail.trim(),
                            password = managerPassword
                        )
                    } else null

                    localError = null
                    onSubmit(
                        CreateAdminZoneRequest(
                            name = cleanName,
                            code = cleanCode.uppercase(),
                            address = cleanAddress,
                            city = city.trim().ifBlank { "Bengaluru" },
                            state = state.trim().ifBlank { "Karnataka" },
                            phone = phone.trim().takeIf { it.isNotBlank() },
                            email = email.trim().takeIf { it.isNotBlank() },
                            latitude = latitude,
                            longitude = longitude,
                            radiusMeters = radius,
                            initialManager = managerPayload
                        )
                    ) { err -> localError = err }
                },
                enabled = !uiState.isBusy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("submit_add_zone_button")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Creating Zonal Office...")
                } else {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create Zonal Office")
                }
            }
        }
    }
}
