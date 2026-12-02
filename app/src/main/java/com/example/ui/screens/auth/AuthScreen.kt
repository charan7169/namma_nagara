package com.example.ui.screens.auth

import android.util.Log
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.local.SessionState
import com.example.ui.components.FeedbackBanner
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.AuthViewModel
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private enum class AuthPortalTab(val label: String) {
    STAFF("Staff"),
    CITIZEN("Citizen")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    session: SessionState,
    authState: AuthUiState,
    authViewModel: AuthViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(AuthPortalTab.STAFF) }
    var citizenRegisterMode by remember { mutableStateOf(false) }

    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    LaunchedEffect(authState.needsGoogleUnlockForDemo) {
        val pendingDemo = authState.needsGoogleUnlockForDemo ?: return@LaunchedEffect
        authViewModel.consumeGoogleUnlockForDemo()
        val webClientId = context.getString(R.string.default_web_client_id).trim()
        if (webClientId.isBlank()) {
            authViewModel.reportExternalAuthError("Firebase Google Sign-In configuration is missing.")
            return@LaunchedEffect
        }
        try {
            val credentialManager = CredentialManager.create(context)
            val googleOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()
            val result = credentialManager.getCredential(context, request)
            val cred = result.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                    .awaitResult()
                authViewModel.completeDemoAfterGoogleAuth(pendingDemo.first, pendingDemo.second)
            } else {
                authViewModel.reportExternalAuthError("Unexpected Google sign-in response.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("AuthScreen", "Google unlock for demo cancelled", e)
            authViewModel.cancelGoogleSignIn()
        } catch (e: NoCredentialException) {
            Log.w("AuthScreen", "No Google account on device for demo DB unlock", e)
            authViewModel.reportExternalAuthError(
                "Add a Google account on this device to unlock & seed your Firestore demo database."
            )
        } catch (e: Exception) {
            Log.e("AuthScreen", "Demo Google unlock failed", e)
            authViewModel.reportExternalAuthError(
                e.localizedMessage ?: "Failed to authenticate with Google for Firestore demo database."
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Civic Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_civic_banner_1796104087024),
                        contentDescription = "Namma Nagara Bengaluru clean city banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x66064E3B),
                                        Color(0xD9064E3B)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.app_tagline_kn),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFFFEF3C7)
                        )
                        Text(
                            text = stringResource(R.string.app_tagline_en),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }

                // 2-Option Inline Sliding Tab Switcher (Staff | Citizen)
                PrimaryTabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AuthPortalTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = {
                                if (selectedTab != tab) {
                                    selectedTab = tab
                                    authViewModel.clearMessages()
                                }
                            },
                            text = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tab_login_${tab.name.lowercase()}")
                        )
                    }
                }

                FeedbackBanner(
                    message = authState.errorMessage,
                    isError = true,
                    onDismiss = authViewModel::clearMessages
                )
                FeedbackBanner(
                    message = authState.infoMessage,
                    isError = false,
                    onDismiss = authViewModel::clearMessages
                )

                // Inline Sliding Login Card
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val movingRight = targetState.ordinal > initialState.ordinal
                        val enter = slideInHorizontally(
                            animationSpec = tween(240),
                            initialOffsetX = { fullWidth -> if (movingRight) fullWidth / 2 else -fullWidth / 2 }
                        ) + fadeIn(animationSpec = tween(220))
                        val exit = slideOutHorizontally(
                            animationSpec = tween(200),
                            targetOffsetX = { fullWidth -> if (movingRight) -fullWidth / 2 else fullWidth / 2 }
                        ) + fadeOut(animationSpec = tween(160))
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    },
                    label = "auth_sliding_form_transition"
                ) { tab ->
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (tab == AuthPortalTab.STAFF) {
                                Text(
                                    text = "Staff Sign In",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Sign in with your authorized work email and password. You'll be routed automatically to your matching dashboard.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StaffRoleChip(label = "Driver / Collector")
                                    StaffRoleChip(label = "Zonal Office")
                                    StaffRoleChip(label = "Super Admin")
                                }

                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    label = { Text("Work Email") },
                                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Next
                                    ),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_email_input")
                                )

                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = "Toggle password visibility"
                                            )
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (!authState.isSubmitting) {
                                                authViewModel.staffLogin(email.trim(), password)
                                            }
                                        }
                                    ),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_password_input")
                                )

                                Button(
                                    onClick = { authViewModel.staffLogin(email.trim(), password) },
                                    enabled = !authState.isSubmitting,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("staff_sign_in_button")
                                ) {
                                    if (authState.isSubmitting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Signing In...")
                                    } else {
                                        Text("Sign In")
                                    }
                                }
                            } else {
                                // CITIZEN DUAL AUTH: Google Sign-In + Email/Password
                                Text(
                                    text = if (citizenRegisterMode) "Create Citizen Account" else "Citizen Sign In",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Report waste hotspots with GPS photos, track cleanup progress, and verify completion.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedButton(
                                    onClick = {
                                        val webClientId = context.getString(R.string.default_web_client_id).trim()
                                        if (webClientId.isBlank()) {
                                            authViewModel.reportExternalAuthError(
                                                "Firebase Google Sign-In configuration is missing. Use Email & Password below."
                                            )
                                        } else {
                                            scope.launch {
                                                authViewModel.beginGoogleSignIn()
                                                try {
                                                    val credentialManager = CredentialManager.create(context)
                                                    val googleOption = GetSignInWithGoogleOption.Builder(
                                                        serverClientId = webClientId
                                                    ).build()
                                                    val request = GetCredentialRequest.Builder()
                                                        .addCredentialOption(googleOption)
                                                        .build()
                                                    val result = credentialManager.getCredential(context, request)
                                                    val cred = result.credential
                                                    if (cred is CustomCredential &&
                                                        cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                                    ) {
                                                        val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                                                        val firebaseResult = Firebase.auth
                                                            .signInWithCredential(
                                                                GoogleAuthProvider.getCredential(googleCred.idToken, null)
                                                            )
                                                            .awaitResult()
                                                        val firebaseUser = firebaseResult.user
                                                        if (firebaseUser != null) {
                                                            val firebaseIdToken = runCatching {
                                                                firebaseUser.getIdToken(false).awaitResult()?.token
                                                            }.getOrNull()
                                                            authViewModel.citizenFirebaseGoogleLogin(
                                                                googleIdToken = googleCred.idToken,
                                                                firebaseIdToken = firebaseIdToken
                                                            )
                                                        } else {
                                                            authViewModel.reportExternalAuthError(
                                                                "Google sign-in returned no user profile."
                                                            )
                                                        }
                                                    } else {
                                                        authViewModel.reportExternalAuthError(
                                                            "Unexpected Google sign-in credential response."
                                                        )
                                                    }
                                                } catch (e: GetCredentialCancellationException) {
                                                    Log.w("AuthScreen", "Google Sign-In cancelled by user", e)
                                                    authViewModel.cancelGoogleSignIn()
                                                } catch (e: NoCredentialException) {
                                                    Log.w("AuthScreen", "No Google credentials available", e)
                                                    authViewModel.reportExternalAuthError(
                                                        "No Google account found on this device. Add a Google account or sign in with Email & Password below."
                                                    )
                                                } catch (e: Exception) {
                                                    Log.e("AuthScreen", "Google Sign-In failed", e)
                                                    authViewModel.reportExternalAuthError(
                                                        e.localizedMessage ?: "Google Sign-In failed. Please try again."
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    enabled = !authState.isSubmitting,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("citizen_google_signin_button")
                                ) {
                                    Icon(Icons.Default.AccountCircle, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_google_sign_in))
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f))
                                    Text(
                                        "OR EMAIL & PASSWORD",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    HorizontalDivider(modifier = Modifier.weight(1f))
                                }

                                if (citizenRegisterMode) {
                                    OutlinedTextField(
                                        value = name,
                                        onValueChange = { name = it },
                                        label = { Text("Full Name") },
                                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = phone,
                                        onValueChange = { phone = it },
                                        label = { Text("Phone (Optional)") },
                                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    label = { Text("Email Address") },
                                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Next
                                    ),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("citizen_email_input")
                                )

                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = "Toggle password visibility"
                                            )
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (!authState.isSubmitting) {
                                                if (citizenRegisterMode) {
                                                    authViewModel.citizenEmailRegister(name, email, phone, password)
                                                } else {
                                                    authViewModel.citizenEmailLogin(email, password)
                                                }
                                            }
                                        }
                                    ),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("citizen_password_input")
                                )

                                Button(
                                    onClick = {
                                        if (citizenRegisterMode) {
                                            authViewModel.citizenEmailRegister(name, email, phone, password)
                                        } else {
                                            authViewModel.citizenEmailLogin(email, password)
                                        }
                                    },
                                    enabled = !authState.isSubmitting,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("citizen_email_submit_button")
                                ) {
                                    if (authState.isSubmitting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Text(if (citizenRegisterMode) "Create Citizen Account" else "Sign In as Citizen")
                                }

                                TextButton(
                                    onClick = {
                                        citizenRegisterMode = !citizenRegisterMode
                                        authViewModel.clearMessages()
                                    },
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        if (citizenRegisterMode) "Already have an account? Sign In"
                                        else "New resident? Register with Email"
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StaffRoleChip(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exc ->
        if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
