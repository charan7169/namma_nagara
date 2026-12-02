package com.example.ui.screens.admin

import android.util.Patterns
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
import com.example.ui.components.FeedbackBanner
import com.example.viewmodel.AdminUiState

enum class AdminRegisterAccountType(val label: String) {
    ZONAL_STAFF("Zonal Staff"),
    SUPER_ADMIN("Super Admin"),
    CITIZEN("Citizen")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RegisterAccountBottomSheet(
    uiState: AdminUiState,
    onDismiss: () -> Unit,
    onCreateOfficeStaff: (
        zonalOfficeId: String,
        name: String,
        email: String,
        password: String,
        role: String,
        onError: (String) -> Unit
    ) -> Unit,
    onCreateSuperAdmin: (
        name: String,
        email: String,
        password: String,
        onError: (String) -> Unit
    ) -> Unit,
    onCreateCitizen: (
        name: String,
        email: String,
        phone: String?,
        password: String,
        onError: (String) -> Unit
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var accountType by remember { mutableStateOf(AdminRegisterAccountType.ZONAL_STAFF) }
    var selectedZoneId by remember { mutableStateOf(uiState.zones.firstOrNull()?.id.orEmpty()) }
    var zoneMenuExpanded by remember { mutableStateOf(false) }
    var staffRole by remember { mutableStateOf("manager") }

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.zones) {
        if (selectedZoneId.isBlank() && uiState.zones.isNotEmpty()) {
            selectedZoneId = uiState.zones.first().id
        }
    }

    val selectedZoneLabel = uiState.zones.firstOrNull { it.id == selectedZoneId }
        ?.let { "${it.name} (${it.code})" }
        ?: if (uiState.zones.isEmpty()) "No zones loaded" else "Select Zonal Office"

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
                        "Add Account / Register Staff",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Provision Zonal Office Staff, Super Admins, or Citizen accounts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close registration sheet")
                }
            }

            FeedbackBanner(
                message = localError,
                isError = true,
                onDismiss = { localError = null }
            )

            Text("Account Type", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminRegisterAccountType.entries.forEach { type ->
                    FilterChip(
                        selected = accountType == type,
                        onClick = {
                            accountType = type
                            localError = null
                        },
                        label = { Text(type.label) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_register_type_${type.name.lowercase()}")
                    )
                }
            }

            if (accountType == AdminRegisterAccountType.ZONAL_STAFF) {
                ExposedDropdownMenuBox(
                    expanded = zoneMenuExpanded,
                    onExpandedChange = { zoneMenuExpanded = !zoneMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedZoneLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Zonal Office *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = zoneMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = zoneMenuExpanded,
                        onDismissRequest = { zoneMenuExpanded = false }
                    ) {
                        uiState.zones.forEach { zone ->
                            DropdownMenuItem(
                                text = { Text("${zone.name} (${zone.code})") },
                                onClick = {
                                    selectedZoneId = zone.id
                                    zoneMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Zonal Office Role *", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("manager", "supervisor", "operator", "verifier").forEach { roleOption ->
                        FilterChip(
                            selected = staffRole == roleOption,
                            onClick = { staffRole = roleOption },
                            label = { Text(roleOption.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full Name * (min 2 chars)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_register_name_input")
            )

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email Address *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_register_email_input")
            )

            if (accountType == AdminRegisterAccountType.CITIZEN) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_register_phone_input")
                )
            }

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password * (min 8 chars)") },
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
                modifier = Modifier.fillMaxWidth().testTag("admin_register_password_input")
            )

            Button(
                onClick = {
                    if (name.trim().length < 2) {
                        localError = "Name must be at least 2 characters."
                        return@Button
                    }
                    if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
                        localError = "Enter a valid email address."
                        return@Button
                    }
                    if (password.length < 8) {
                        localError = "Password must be at least 8 characters."
                        return@Button
                    }
                    localError = null
                    when (accountType) {
                        AdminRegisterAccountType.ZONAL_STAFF -> {
                            if (selectedZoneId.isBlank()) {
                                localError = "Please select a Zonal Office."
                                return@Button
                            }
                            onCreateOfficeStaff(
                                selectedZoneId,
                                name.trim(),
                                email.trim(),
                                password,
                                staffRole
                            ) { err -> localError = err }
                        }
                        AdminRegisterAccountType.SUPER_ADMIN -> {
                            onCreateSuperAdmin(
                                name.trim(),
                                email.trim(),
                                password
                            ) { err -> localError = err }
                        }
                        AdminRegisterAccountType.CITIZEN -> {
                            onCreateCitizen(
                                name.trim(),
                                email.trim(),
                                phone.trim().takeIf { it.isNotBlank() },
                                password
                            ) { err -> localError = err }
                        }
                    }
                },
                enabled = !uiState.isBusy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("submit_admin_register_button")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Creating Account...")
                } else {
                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Register ${accountType.label}")
                }
            }
        }
    }
}
