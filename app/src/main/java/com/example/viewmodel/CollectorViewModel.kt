package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.NammaRepository
import com.example.data.repository.RepoResult
import com.example.service.CollectorSocketManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectorUiState(
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val dashboard: DriverDashboardData? = null,
    val dashboardFetchedAtMs: Long = System.currentTimeMillis(),
    val selectedTask: DriverTaskDetailData? = null,
    val selectedTaskFetchedAtMs: Long = System.currentTimeMillis(),
    val activeDisposalWindow: DisposalWindowInfo? = null,
    val lastBonusAwarded: Int? = null,
    val disposalReceivedAtMs: Long = System.currentTimeMillis(),
    val history: List<DriverHistoryItem> = emptyList(),
    val historySummary: DriverHistorySummary = DriverHistorySummary(),
    val historyRange: String = "month",
    val profile: DriverProfileData? = null,
    val errorMessage: String? = null,
    val bannerMessage: String? = null,
    val photoRejectionMessage: String? = null
) {
    val isOnDuty: Boolean
        get() = dashboard?.activeSession != null ||
            (dashboard?.unit?.dutyStatus != null && dashboard.unit.dutyStatus != "off_duty")
}

class CollectorViewModel(val repository: NammaRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(CollectorUiState())
    val uiState: StateFlow<CollectorUiState> = _uiState.asStateFlow()

    val pendingOfflineCount: StateFlow<Int> = repository.pendingOfflineCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val socketManager = CollectorSocketManager(repository.appContext) { assignmentAlert ->
        viewModelScope.launch {
            _uiState.update { it.copy(bannerMessage = assignmentAlert) }
            loadDashboard()
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    fun clearPhotoRejection() {
        _uiState.update { it.copy(photoRejectionMessage = null) }
    }

    private suspend fun syncSocketConnection(onDuty: Boolean) {
        val state = repository.sessionStore.currentState()
        val token = state.token
        val isDriverExpress = state.isAuthenticated &&
            !state.isFirebaseDemoSession &&
            !state.isFirebaseOnlySession &&
            state.user?.role == "driver" &&
            !token.isNullOrBlank()

        if (isDriverExpress && onDuty && !token.isNullOrBlank()) {
            socketManager.connectIfNeeded(state.serverBaseUrl, token)
        } else {
            socketManager.disconnect()
        }
    }

    fun dismissDisposalWindow() {
        _uiState.update { it.copy(activeDisposalWindow = null, lastBonusAwarded = null) }
    }

    fun loadDashboard() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getDriverDashboard()) {
                is RepoResult.Success -> {
                    val nowMs = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            dashboard = res.data,
                            dashboardFetchedAtMs = nowMs
                        )
                    }
                    val onDuty = res.data.activeSession != null ||
                        (res.data.unit?.dutyStatus != null && res.data.unit.dutyStatus != "off_duty")
                    syncSocketConnection(onDuty)
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun startDuty(lat: Double?, lng: Double?, accuracy: Double?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.startDuty(lat, lng, accuracy)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = "Active duty started — GPS & live dispatch enabled") }
                    syncSocketConnection(onDuty = true)
                    loadDashboard()
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun endDuty() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.endDuty()) {
                is RepoResult.Success -> {
                    socketManager.disconnect()
                    _uiState.update { it.copy(isBusy = false, bannerMessage = "Duty ended — GPS tracking stopped") }
                    loadDashboard()
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun loadTaskDetail(taskId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val res = repository.getDriverTaskDetail(taskId)) {
                is RepoResult.Success -> {
                    val nowMs = System.currentTimeMillis()
                    val dash = _uiState.value.dashboard
                    val allDashTasks = listOfNotNull(dash?.currentTask) + dash?.upcomingTasks.orEmpty()
                    val matchingDashTask = allDashTasks.firstOrNull { it.id == taskId }
                    val fallbackAttack = if (res.data.timeAttack == null) {
                        matchingDashTask?.timeAttack
                    } else null
                    val mergedCollabCount = if (res.data.collaboratorCount > 1) {
                        res.data.collaboratorCount
                    } else {
                        matchingDashTask?.collaboratorCount ?: res.data.collaboratorCount
                    }
                    val mergedCollabUnits = if (res.data.collaboratorUnitCodes.isNotEmpty()) {
                        res.data.collaboratorUnitCodes
                    } else {
                        matchingDashTask?.collaboratorUnitCodes.orEmpty()
                    }
                    val enriched = res.data.copy(
                        timeAttack = fallbackAttack ?: res.data.timeAttack,
                        collaboratorCount = mergedCollabCount,
                        collaboratorUnitCodes = mergedCollabUnits
                    )
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedTask = enriched,
                            selectedTaskFetchedAtMs = if (fallbackAttack != null) it.dashboardFetchedAtMs else nowMs
                        )
                    }
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun clearSelectedTask() {
        _uiState.update { it.copy(selectedTask = null) }
    }

    override fun onCleared() {
        socketManager.disconnect()
        super.onCleared()
    }

    fun advanceTaskStatus(taskId: String, nextStatus: String, lat: Double?, lng: Double?, notes: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.transitionDriverTask(taskId, nextStatus, lat, lng, notes)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedTask = res.data ?: it.selectedTask?.copy(status = nextStatus),
                            bannerMessage = res.message ?: "Task marked ${nextStatus.replace('_', ' ')}"
                        )
                    }
                    loadDashboard()
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun submitCompletionProof(
        taskId: String,
        photoUris: List<Uri>,
        lat: Double,
        lng: Double,
        notes: String?,
        onCompleted: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    bannerMessage = null,
                    photoRejectionMessage = null
                )
            }
            when (val res = repository.completeDriverTask(taskId, photoUris, lat, lng, notes)) {
                is RepoResult.Success -> {
                    val outcome = res.data
                    val nowMs = System.currentTimeMillis()
                    val bonusNote = outcome.bonusAwarded?.takeIf { it > 0 }?.let { " (+$it Bonus Pts!)" }.orEmpty()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedTask = outcome.task ?: it.selectedTask?.copy(status = "completed"),
                            activeDisposalWindow = outcome.disposalWindow ?: it.activeDisposalWindow,
                            lastBonusAwarded = outcome.bonusAwarded ?: it.lastBonusAwarded,
                            disposalReceivedAtMs = if (outcome.disposalWindow != null) nowMs else it.disposalReceivedAtMs,
                            bannerMessage = (res.message ?: "Completion proof submitted for Citizen verification!") + bonusNote
                        )
                    }
                    loadDashboard()
                    onCompleted()
                }
                is RepoResult.Error -> _uiState.update {
                    if (res.httpCode == 400) {
                        it.copy(
                            isBusy = false,
                            photoRejectionMessage = res.message,
                            errorMessage = null
                        )
                    } else {
                        it.copy(isBusy = false, errorMessage = res.message)
                    }
                }
            }
        }
    }

    fun syncOfflineQueueNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, bannerMessage = null, errorMessage = null) }
            val (synced, remaining) = repository.flushOfflineQueue()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    bannerMessage = when {
                        synced > 0 && remaining == 0 -> "Synced $synced offline action(s) to server."
                        synced > 0 -> "Synced $synced action(s); $remaining still queued."
                        remaining > 0 -> "Still offline — $remaining action(s) waiting to sync."
                        else -> "Offline queue is already up to date."
                    }
                )
            }
            if (synced > 0) loadDashboard()
        }
    }

    fun loadHistory(range: String = _uiState.value.historyRange) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, historyRange = range, errorMessage = null) }
            when (val res = repository.getDriverHistory(range)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        history = res.data.data,
                        historySummary = res.data.summary
                    )
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getDriverProfile()) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(isLoading = false, profile = res.data)
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }
}
