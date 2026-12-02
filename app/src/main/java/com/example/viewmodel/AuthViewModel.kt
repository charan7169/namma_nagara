package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FirestoreDemoDataSource
import com.example.data.local.SessionState
import com.example.data.repository.NammaRepository
import com.example.data.repository.RepoResult
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isSubmitting: Boolean = false,
    val isLoggingOut: Boolean = false,
    val isCheckingServer: Boolean = false,
    val needsGoogleUnlockForDemo: Pair<String, String>? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val serverHealthMessage: String? = null,
    val serverHealthy: Boolean? = null
)

class AuthViewModel(private val repository: NammaRepository) : ViewModel() {

    val sessionState: StateFlow<SessionState> = repository.sessionFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SessionState(isLoaded = false)
        )

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.syncClientFromStore()
            repository.validateCurrentSession()
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun staffLogin(email: String, password: String) {
        val cleanEmail = com.example.data.repository.sanitizeEmailForAuth(email)
        if (cleanEmail.isBlank() || password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please enter both email and password.") }
            return
        }
        if (!cleanEmail.contains('@') || !cleanEmail.substringAfter('@').contains('.')) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid work email address.") }
            return
        }
        if (FirestoreDemoDataSource.isDemoEmail(cleanEmail)) {
            val hasFirebaseSession = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
            if (hasFirebaseSession) {
                completeDemoAfterGoogleAuth(cleanEmail, password)
            } else {
                _uiState.update {
                    it.copy(
                        isSubmitting = true,
                        errorMessage = null,
                        infoMessage = "Sign in with Google once to unlock & seed your Firebase demo database.",
                        needsGoogleUnlockForDemo = cleanEmail to password
                    )
                }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null) }
            when (val res = repository.staffLogin(cleanEmail, password)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(isSubmitting = false, infoMessage = "Welcome, ${res.data.name}")
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.message)
                }
            }
        }
    }

    fun consumeGoogleUnlockForDemo() {
        _uiState.update { it.copy(needsGoogleUnlockForDemo = null) }
    }

    fun completeDemoAfterGoogleAuth(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    needsGoogleUnlockForDemo = null,
                    errorMessage = null,
                    infoMessage = null
                )
            }
            when (val res = repository.staffFirebaseDemoLogin(email, password)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(isSubmitting = false, infoMessage = res.message ?: "Demo workspace ready")
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.message)
                }
            }
        }
    }

    fun beginGoogleSignIn() {
        _uiState.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null) }
    }

    fun cancelGoogleSignIn() {
        _uiState.update { it.copy(isSubmitting = false) }
    }

    fun citizenFirebaseGoogleLogin(
        googleIdToken: String?,
        firebaseIdToken: String?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null) }
            when (
                val res = repository.citizenFirebaseGoogleLogin(
                    googleIdToken = googleIdToken,
                    firebaseIdToken = firebaseIdToken
                )
            ) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        infoMessage = res.message ?: "Signed in as ${res.data.name}"
                    )
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.message)
                }
            }
        }
    }

    fun citizenEmailLogin(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter your email and password.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null) }
            when (val res = repository.citizenEmailLogin(email, password)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(isSubmitting = false, infoMessage = "Welcome back, ${res.data.name}")
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.message)
                }
            }
        }
    }

    fun citizenEmailRegister(name: String, email: String, phone: String?, password: String) {
        if (name.trim().length < 2 || email.isBlank() || password.length < 8) {
            _uiState.update {
                it.copy(errorMessage = "Enter your name, valid email, and a password of at least 8 characters.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null) }
            when (val res = repository.citizenEmailRegister(name, email, phone, password)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(isSubmitting = false, infoMessage = "Citizen account created!")
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.message)
                }
            }
        }
    }

    fun reportExternalAuthError(message: String) {
        _uiState.update { it.copy(isSubmitting = false, errorMessage = message) }
    }

    fun updateServerUrl(rawUrl: String, testAfterSave: Boolean = true) {
        if (rawUrl.isBlank()) {
            _uiState.update { it.copy(serverHealthy = false, serverHealthMessage = "Enter a valid http:// or https:// URL") }
            return
        }
        viewModelScope.launch {
            val normalized = repository.updateServerUrl(rawUrl)
            if (testAfterSave) {
                testServerConnection(normalized)
            } else {
                _uiState.update { it.copy(infoMessage = "Server URL saved: $normalized") }
            }
        }
    }

    fun testServerConnection(overrideUrl: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingServer = true, serverHealthMessage = null) }
            when (val res = repository.checkHealth(overrideUrl)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(
                        isCheckingServer = false,
                        serverHealthy = true,
                        serverHealthMessage = "${res.data.first} (${res.data.second} ms)"
                    )
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(
                        isCheckingServer = false,
                        serverHealthy = false,
                        serverHealthMessage = res.message
                    )
                }
            }
        }
    }

    fun updatePreferences(language: String? = null, themeMode: String? = null, highAccuracyGps: Boolean? = null) {
        viewModelScope.launch {
            repository.sessionStore.updateSettings(language, themeMode, highAccuracyGps)
        }
    }

    /**
     * Instant, reliable Logout that never stalls on slow or unreachable networks.
     */
    fun logout(endDutyFirst: Boolean = false) {
        if (_uiState.value.isLoggingOut) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoggingOut = true, errorMessage = null) }
            repository.logoutImmediate(endDutyFirst = endDutyFirst)
            _uiState.update {
                it.copy(
                    isLoggingOut = false,
                    infoMessage = "Signed out safely."
                )
            }
        }
    }
}
