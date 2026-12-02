package com.example.ui.screens.zonal

import android.util.Patterns
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.CreateCollectorUnitRequest
import com.example.data.model.NewDriverPayload
import com.example.data.model.NewVehiclePayload
import com.example.ui.components.FeedbackBanner
import com.example.viewmodel.ZonalUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddCollectorUnitBottomSheet(
    uiState: ZonalUiState,
    onDismiss: () -> Unit,
    onSubmit: (request: CreateCollectorUnitRequest, onError: (String) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var unitCode by remember { mutableStateOf("") }
    var unitName by remember { mutableStateOf("") }

    var useExistingDriver by remember { mutableStateOf(false) }
    var selectedDriverId by remember { mutableStateOf("") }
    var driverName by remember { mutableStateOf("") }
    var driverPhone by remember { mutableStateOf("") }
    var driverEmail by remember { mutableStateOf("") }
    var driverLicense by remember { mutableStateOf("") }
    var driverPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var useExistingVehicle by remember { mutableStateOf(false) }
    var selectedVehicleId by remember { mutableStateOf("") }
    var vehicleReg by remember { mutableStateOf("") }
    var vehicleType by remember { mutableStateOf("auto") }
    var vehicleCapacity by remember { mutableStateOf("750") }

    var selectedAreaIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.availableDrivers) {
        if (selectedDriverId.isBlank() && uiState.availableDrivers.isNotEmpty()) {
            selectedDriverId = uiState.availableDrivers.first().id
        }
    }
    LaunchedEffect(uiState.availableVehicles) {
        if (selectedVehicleId.isBlank() && uiState.availableVehicles.isNotEmpty()) {
            selectedVehicleId = uiState.availableVehicles.first().id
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
                        "Register Collection Team",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Pair a Driver, Vehicle & Authorized Collection Areas into a Collector Unit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close sheet")
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.small
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        "Zonal scope: Only Collection Teams (Driver + Vehicle) can be created here.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            FeedbackBanner(
                message = localError,
                isError = true,
                onDismiss = { localError = null }
            )

            // Unit Identity
            Text("1. Collector Unit Identity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = unitCode,
                onValueChange = { unitCode = it },
                label = { Text("Unit Code *") },
                placeholder = { Text("CU-BLR-02") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("zonal_unit_code_input")
            )
            OutlinedTextField(
                value = unitName,
                onValueChange = { unitName = it },
                label = { Text("Unit Name *") },
                placeholder = { Text("Indiranagar Unit 02") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("zonal_unit_name_input")
            )

            HorizontalDivider()

            // Driver Assignment (New or Existing)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("2. Assigned Driver", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (uiState.isLoadingResources) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !useExistingDriver,
                    onClick = { useExistingDriver = false },
                    label = { Text("Create New Driver") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = useExistingDriver,
                    onClick = { useExistingDriver = true },
                    enabled = uiState.availableDrivers.isNotEmpty(),
                    label = { Text("Existing (${uiState.availableDrivers.size})") },
                    modifier = Modifier.weight(1f)
                )
            }

            if (useExistingDriver) {
                if (uiState.availableDrivers.isEmpty()) {
                    Text(
                        "No unassigned drivers available right now. Switch to Create New Driver.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.availableDrivers.forEach { d ->
                            val selected = selectedDriverId == d.id
                            OutlinedCard(
                                onClick = { selectedDriverId = d.id },
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(d.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${d.phone} • ${d.email}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    RadioButton(selected = selected, onClick = { selectedDriverId = d.id })
                                }
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = driverName,
                    onValueChange = { driverName = it },
                    label = { Text("Driver Full Name * (min 2 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("zonal_driver_name_input")
                )
                OutlinedTextField(
                    value = driverPhone,
                    onValueChange = { driverPhone = it },
                    label = { Text("Phone * (min 8 digits)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("zonal_driver_phone_input")
                )
                OutlinedTextField(
                    value = driverEmail,
                    onValueChange = { driverEmail = it },
                    label = { Text("Driver Email *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("zonal_driver_email_input")
                )
                OutlinedTextField(
                    value = driverLicense,
                    onValueChange = { driverLicense = it },
                    label = { Text("License Number * (min 3 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("zonal_driver_license_input")
                )
                OutlinedTextField(
                    value = driverPassword,
                    onValueChange = { driverPassword = it },
                    label = { Text("Login Password * (min 8 chars)") },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("zonal_driver_password_input")
                )
            }

            HorizontalDivider()

            // Vehicle Assignment (New or Existing)
            Text("3. Assigned Vehicle", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !useExistingVehicle,
                    onClick = { useExistingVehicle = false },
                    label = { Text("Register New Vehicle") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = useExistingVehicle,
                    onClick = { useExistingVehicle = true },
                    enabled = uiState.availableVehicles.isNotEmpty(),
                    label = { Text("Existing (${uiState.availableVehicles.size})") },
                    modifier = Modifier.weight(1f)
                )
            }

            if (useExistingVehicle) {
                if (uiState.availableVehicles.isEmpty()) {
                    Text(
                        "No unassigned vehicles available right now. Switch to Register New Vehicle.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.availableVehicles.forEach { v ->
                            val selected = selectedVehicleId == v.id
                            OutlinedCard(
                                onClick = { selectedVehicleId = v.id },
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(v.registrationNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${v.vehicleType.replace('_', ' ')} • ${v.capacityKg?.toInt() ?: 0} kg",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    RadioButton(selected = selected, onClick = { selectedVehicleId = v.id })
                                }
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = vehicleReg,
                    onValueChange = { vehicleReg = it },
                    label = { Text("Registration Number *") },
                    placeholder = { Text("KA-01-XX-0002") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("zonal_vehicle_reg_input")
                )
                Text("Vehicle Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "auto" to "Auto Tipper",
                        "mini_truck" to "Mini Truck",
                        "compactor" to "Compactor",
                        "tipper" to "Tipper"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = vehicleType == key,
                            onClick = { vehicleType = key },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = vehicleCapacity,
                    onValueChange = { vehicleCapacity = it },
                    label = { Text("Capacity (kg) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("zonal_vehicle_capacity_input")
                )
            }

            HorizontalDivider()

            // Collection Areas (optional multi-select; backend auto-assigns active areas if omitted)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("4. Authorized Sub-Areas (Optional)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Leave unselected to automatically assign all active sub-areas in your zone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (uiState.areas.isEmpty()) {
                Text(
                    "No collection areas loaded yet for this zone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    uiState.areas.forEach { area ->
                        val checked = selectedAreaIds.contains(area.id)
                        FilterChip(
                            selected = checked,
                            onClick = {
                                selectedAreaIds = if (checked) selectedAreaIds - area.id else selectedAreaIds + area.id
                            },
                            leadingIcon = if (checked) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text("${area.name} (${area.code})") }
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    val code = unitCode.trim()
                    val name = unitName.trim()
                    if (code.length < 2 || name.length < 2) {
                        localError = "Enter a valid Unit Code and Unit Name."
                        return@Button
                    }

                    val chosenDriverId: String?
                    val newDriverPayload: NewDriverPayload?
                    if (useExistingDriver) {
                        if (selectedDriverId.isBlank()) {
                            localError = "Please select an unassigned driver."
                            return@Button
                        }
                        chosenDriverId = selectedDriverId
                        newDriverPayload = null
                    } else {
                        if (driverName.trim().length < 2) {
                            localError = "Driver name must be at least 2 characters."
                            return@Button
                        }
                        if (driverPhone.trim().length < 8) {
                            localError = "Driver phone must be at least 8 digits."
                            return@Button
                        }
                        if (!Patterns.EMAIL_ADDRESS.matcher(driverEmail.trim()).matches()) {
                            localError = "Enter a valid driver email address."
                            return@Button
                        }
                        if (driverLicense.trim().length < 3) {
                            localError = "License number must be at least 3 characters."
                            return@Button
                        }
                        if (driverPassword.length < 8) {
                            localError = "Driver password must be at least 8 characters."
                            return@Button
                        }
                        chosenDriverId = null
                        newDriverPayload = NewDriverPayload(
                            name = driverName.trim(),
                            phone = driverPhone.trim(),
                            email = driverEmail.trim(),
                            licenseNumber = driverLicense.trim(),
                            password = driverPassword
                        )
                    }

                    val chosenVehicleId: String?
                    val newVehiclePayload: NewVehiclePayload?
                    if (useExistingVehicle) {
                        if (selectedVehicleId.isBlank()) {
                            localError = "Please select an unassigned vehicle."
                            return@Button
                        }
                        chosenVehicleId = selectedVehicleId
                        newVehiclePayload = null
                    } else {
                        val cap = vehicleCapacity.trim().toDoubleOrNull()
                        if (vehicleReg.trim().length < 3) {
                            localError = "Enter a valid vehicle registration number."
                            return@Button
                        }
                        if (cap == null || cap <= 0.0) {
                            localError = "Vehicle capacity (kg) must be a positive number."
                            return@Button
                        }
                        chosenVehicleId = null
                        newVehiclePayload = NewVehiclePayload(
                            registrationNumber = vehicleReg.trim(),
                            vehicleType = vehicleType,
                            capacityKg = cap
                        )
                    }

                    localError = null
                    onSubmit(
                        CreateCollectorUnitRequest(
                            unitCode = code,
                            name = name,
                            driverId = chosenDriverId,
                            newDriver = newDriverPayload,
                            vehicleId = chosenVehicleId,
                            newVehicle = newVehiclePayload,
                            areaIds = selectedAreaIds.toList()
                        )
                    ) { serverErr ->
                        localError = serverErr
                    }
                },
                enabled = !uiState.isBusy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("submit_add_collector_unit_button")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Creating Collector Unit...")
                } else {
                    Icon(Icons.Default.GroupAdd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create Collector Unit")
                }
            }
        }
    }
}
