package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.NammaRepository
import com.example.data.repository.RepoResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ==================== CITIZEN VIEWMODEL ====================

data class CitizenUiState(
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val complaints: List<CitizenComplaint> = emptyList(),
    val selectedComplaint: CitizenComplaint? = null,
    val notifications: List<CitizenNotification> = emptyList(),
    val leaderboard: CitizenLeaderboardData? = null,
    val isLoadingLeaderboard: Boolean = false,
    val leaderboardError: String? = null,
    val showPrizeClaimDialog: Boolean = false,
    val autoPromptedRewardMonth: String? = null,
    val isClaimingPrize: Boolean = false,
    val claimPrizeError: String? = null,
    val errorMessage: String? = null,
    val bannerMessage: String? = null,
    val photoRejectionMessage: String? = null
)

class CitizenViewModel(val repository: NammaRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(CitizenUiState())
    val uiState: StateFlow<CitizenUiState> = _uiState.asStateFlow()

    fun clearBanner() = _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }

    fun clearPhotoRejection() = _uiState.update { it.copy(photoRejectionMessage = null) }

    fun loadComplaints() {
        viewModelScope.launch {
            if (repository.sessionStore.currentState().isFirebaseOnlySession) {
                _uiState.update { it.copy(isLoading = false, errorMessage = null) }
                return@launch
            }
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getCitizenComplaints()) {
                is RepoResult.Success -> _uiState.update { it.copy(isLoading = false, complaints = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun loadNotifications() {
        viewModelScope.launch {
            if (repository.sessionStore.currentState().isFirebaseOnlySession) return@launch
            when (val res = repository.getCitizenNotifications()) {
                is RepoResult.Success -> _uiState.update { it.copy(notifications = res.data) }
                is RepoResult.Error -> Unit
            }
        }
    }

    fun selectComplaint(complaintId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val res = repository.getCitizenComplaintDetail(complaintId)) {
                is RepoResult.Success -> _uiState.update { it.copy(isBusy = false, selectedComplaint = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun clearSelectedComplaint() = _uiState.update { it.copy(selectedComplaint = null) }

    fun submitComplaint(
        photoUris: List<Uri>,
        lat: Double,
        lng: Double,
        wasteCategory: String,
        priority: String,
        address: String?,
        description: String?,
        onSubmitted: () -> Unit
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
            when (val res = repository.createCitizenComplaint(
                photoUris, lat, lng, wasteCategory, priority, address, description
            )) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            bannerMessage = "Complaint #${res.data.complaintNumber} submitted!"
                        )
                    }
                    loadComplaints()
                    onSubmitted()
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

    fun confirmResolution(complaintId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.verifyCitizenComplaint(complaintId)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedComplaint = res.data ?: it.selectedComplaint,
                            bannerMessage = res.message ?: "Resolution confirmed. Thank you!"
                        )
                    }
                    loadComplaints()
                    loadLeaderboard()
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun submitDispute(complaintId: String, reason: String, photoUris: List<Uri>, onDone: () -> Unit) {
        if (reason.trim().length < 5) {
            _uiState.update { it.copy(errorMessage = "Please explain why the cleanup is incomplete.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.disputeCitizenComplaint(complaintId, reason, photoUris)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedComplaint = res.data ?: it.selectedComplaint,
                            bannerMessage = "Dispute escalated to Zonal Office for review."
                        )
                    }
                    loadComplaints()
                    onDone()
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun loadLeaderboard() {
        viewModelScope.launch {
            if (repository.sessionStore.currentState().isFirebaseOnlySession) {
                _uiState.update { it.copy(isLoadingLeaderboard = false) }
                return@launch
            }
            _uiState.update { it.copy(isLoadingLeaderboard = true, leaderboardError = null) }
            when (val res = repository.getCitizenLeaderboard()) {
                is RepoResult.Success -> _uiState.update { state ->
                    val reward = res.data.claimableReward
                    val rewardMonthKey = reward?.rewardMonth?.trim().orEmpty()
                    val shouldAutoShow = reward != null &&
                        rewardMonthKey.isNotEmpty() &&
                        state.autoPromptedRewardMonth != rewardMonthKey
                    state.copy(
                        isLoadingLeaderboard = false,
                        leaderboard = res.data,
                        leaderboardError = null,
                        showPrizeClaimDialog = if (reward == null) false else (state.showPrizeClaimDialog || shouldAutoShow),
                        autoPromptedRewardMonth = if (shouldAutoShow) rewardMonthKey else state.autoPromptedRewardMonth
                    )
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isLoadingLeaderboard = false, leaderboardError = res.message)
                }
            }
        }
    }

    fun openPrizeClaimDialog() {
        _uiState.update { it.copy(showPrizeClaimDialog = true, claimPrizeError = null) }
    }

    fun dismissPrizeClaimDialog() {
        _uiState.update { it.copy(showPrizeClaimDialog = false, claimPrizeError = null) }
    }

    fun claimCashPrize(payoutDetails: String) {
        val cleanPayout = payoutDetails.trim()
        if (cleanPayout.length < 4) {
            _uiState.update {
                it.copy(claimPrizeError = "Enter a valid UPI ID or payout details (at least 4 characters).")
            }
            return
        }
        val reward = _uiState.value.leaderboard?.claimableReward
        if (reward == null || reward.rewardMonth.isBlank()) {
            _uiState.update { it.copy(showPrizeClaimDialog = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isClaimingPrize = true, claimPrizeError = null) }
            when (val res = repository.claimCitizenLeaderboardPrize(reward.rewardMonth, cleanPayout)) {
                is RepoResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isClaimingPrize = false,
                            showPrizeClaimDialog = false,
                            claimPrizeError = null,
                            leaderboard = state.leaderboard?.copy(claimableReward = null),
                            bannerMessage = res.message
                                ?: "Cash prize of ₹${reward.formattedPrizeAmount()} claimed for ${reward.rewardMonth}!"
                        )
                    }
                    loadLeaderboard()
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(isClaimingPrize = false, claimPrizeError = res.message)
                }
            }
        }
    }
}

// ==================== ZONAL OFFICE VIEWMODEL ====================

data class ZonalUiState(
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val isLoadingResources: Boolean = false,
    val overview: ZonalOverviewStats? = null,
    val complaints: List<ZonalComplaintSummary> = emptyList(),
    val unallocatedOnly: Boolean = false,
    val areas: List<ZonalCollectionArea> = emptyList(),
    val units: List<ZonalCollectorUnit> = emptyList(),
    val availableDrivers: List<AvailableDriverOption> = emptyList(),
    val availableVehicles: List<AvailableVehicleOption> = emptyList(),
    val tasks: List<ZonalTaskItem> = emptyList(),
    val disputes: List<ZonalDisputeItem> = emptyList(),
    val errorMessage: String? = null,
    val bannerMessage: String? = null
)

class ZonalViewModel(val repository: NammaRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ZonalUiState())
    val uiState: StateFlow<ZonalUiState> = _uiState.asStateFlow()

    fun clearBanner() = _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }

    fun loadAll() {
        loadOverview()
        loadComplaints(_uiState.value.unallocatedOnly)
        loadAreas()
        loadUnits()
        loadTasks()
        loadDisputes()
    }

    fun loadOverview() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getZonalOverview()) {
                is RepoResult.Success -> _uiState.update { it.copy(isLoading = false, overview = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun loadComplaints(unallocatedOnly: Boolean = _uiState.value.unallocatedOnly) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, unallocatedOnly = unallocatedOnly, errorMessage = null) }
            when (val res = repository.getZonalComplaints(unallocatedOnly)) {
                is RepoResult.Success -> _uiState.update { it.copy(isLoading = false, complaints = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun loadAreas() {
        viewModelScope.launch {
            when (val res = repository.getZonalAreas()) {
                is RepoResult.Success -> _uiState.update { it.copy(areas = res.data) }
                is RepoResult.Error -> Unit
            }
        }
    }

    fun loadUnits() {
        viewModelScope.launch {
            when (val res = repository.getZonalUnits()) {
                is RepoResult.Success -> _uiState.update { it.copy(units = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun loadTasks() {
        viewModelScope.launch {
            when (val res = repository.getZonalTasks()) {
                is RepoResult.Success -> _uiState.update { it.copy(tasks = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun loadDisputes() {
        viewModelScope.launch {
            when (val res = repository.getZonalDisputes()) {
                is RepoResult.Success -> _uiState.update { it.copy(disputes = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun assignArea(complaintId: String, areaId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val res = repository.assignZonalComplaintArea(complaintId, areaId)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadComplaints()
                    loadOverview()
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun adjudicateDispute(complaintId: String, decision: String, notes: String, onDone: () -> Unit) {
        if (notes.trim().length < 3) {
            _uiState.update { it.copy(errorMessage = "Please enter review notes (at least 3 characters).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val res = repository.adjudicateZonalDispute(complaintId, decision, notes)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadDisputes()
                    loadOverview()
                    onDone()
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun loadUnitOnboardingResources() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingResources = true) }
            if (_uiState.value.areas.isEmpty()) {
                when (val areaRes = repository.getZonalAreas()) {
                    is RepoResult.Success -> _uiState.update { it.copy(areas = areaRes.data) }
                    is RepoResult.Error -> Unit
                }
            }
            when (val res = repository.getZonalAvailableResources()) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(
                        isLoadingResources = false,
                        availableDrivers = res.data.resolvedDrivers,
                        availableVehicles = res.data.resolvedVehicles
                    )
                }
                is RepoResult.Error -> _uiState.update { it.copy(isLoadingResources = false) }
            }
        }
    }

    fun createCollectorUnit(
        request: CreateCollectorUnitRequest,
        onError: (String) -> Unit,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.createZonalCollectorUnit(request)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUnits()
                    loadOverview()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    onError(res.message)
                }
            }
        }
    }

    fun createSubArea(
        request: CreateZonalAreaRequest,
        onError: (String) -> Unit,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.createZonalArea(request)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadAreas()
                    loadOverview()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    onError(res.message)
                }
            }
        }
    }

    fun removeUnit(unitId: String, onSuccess: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.deleteZonalUnit(unitId)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUnits()
                    loadOverview()
                    loadUnitOnboardingResources()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun removeDriver(driverId: String, onSuccess: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.deleteZonalDriver(driverId)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUnits()
                    loadOverview()
                    loadUnitOnboardingResources()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }
}

// ==================== SUPER ADMIN VIEWMODEL ====================

data class AdminUiState(
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val dashboard: AdminDashboardData? = null,
    val zones: List<AdminZoneItem> = emptyList(),
    val users: List<AdminUserItem> = emptyList(),
    val selectedRoleFilter: String = "all",
    val complaints: List<AdminComplaintItem> = emptyList(),
    val auditLogs: List<AdminAuditLogItem> = emptyList(),
    val errorMessage: String? = null,
    val bannerMessage: String? = null
)

class AdminViewModel(val repository: NammaRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    fun clearBanner() = _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }

    fun loadDashboard() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getAdminDashboard()) {
                is RepoResult.Success -> _uiState.update { it.copy(isLoading = false, dashboard = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun loadZones() {
        viewModelScope.launch {
            when (val res = repository.getAdminZones()) {
                is RepoResult.Success -> _uiState.update { it.copy(zones = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun createZone(
        request: CreateAdminZoneRequest,
        onError: (String) -> Unit,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.createAdminZone(request)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadZones()
                    loadDashboard()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    onError(res.message)
                }
            }
        }
    }

    fun loadUsers(role: String = _uiState.value.selectedRoleFilter, search: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, selectedRoleFilter = role, errorMessage = null) }
            when (val res = repository.getAdminUsers(role, search)) {
                is RepoResult.Success -> _uiState.update { it.copy(isLoading = false, users = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun toggleUserStatus(user: AdminUserItem, reason: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val res = repository.setAdminUserStatus(user.role, user.id, !user.isActive, reason)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUsers()
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun removeUser(user: AdminUserItem, currentAdminId: String?, onSuccess: (String) -> Unit) {
        if (!currentAdminId.isNullOrBlank() && user.id == currentAdminId) {
            _uiState.update { it.copy(errorMessage = "You cannot remove your own currently signed-in Super Admin account.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.deleteAdminUser(user.role, user.id)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUsers()
                    loadDashboard()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun createOfficeStaff(
        zonalOfficeId: String,
        name: String,
        email: String,
        password: String,
        role: String,
        onError: (String) -> Unit,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.createAdminOfficeStaff(
                CreateOfficeStaffRequest(zonalOfficeId, name, email, password, role)
            )) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUsers()
                    loadDashboard()
                    loadZones()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    onError(res.message)
                }
            }
        }
    }

    fun createSuperAdmin(
        name: String,
        email: String,
        password: String,
        onError: (String) -> Unit,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.createAdminSuperAdmin(CreateSuperAdminRequest(name, email, password))) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUsers()
                    loadDashboard()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    onError(res.message)
                }
            }
        }
    }

    fun createCitizenAccount(
        name: String,
        email: String,
        phone: String?,
        password: String,
        onError: (String) -> Unit,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, bannerMessage = null) }
            when (val res = repository.registerCitizenAccountByAdmin(name, email, phone, password)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadUsers()
                    loadDashboard()
                    onSuccess(res.data)
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(isBusy = false) }
                    onError(res.message)
                }
            }
        }
    }

    fun loadComplaints(status: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.getAdminComplaints(status)) {
                is RepoResult.Success -> _uiState.update { it.copy(isLoading = false, complaints = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun interveneComplaint(complaintId: String, action: String, reason: String, onDone: () -> Unit) {
        if (reason.trim().length < 5) {
            _uiState.update { it.copy(errorMessage = "Please enter an audit justification (at least 5 characters).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val res = repository.interveneAdminComplaint(complaintId, action, reason)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.data) }
                    loadComplaints()
                    loadAuditLogs()
                    onDone()
                }
                is RepoResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
            }
        }
    }

    fun loadAuditLogs() {
        viewModelScope.launch {
            when (val res = repository.getAdminAuditLogs()) {
                is RepoResult.Success -> _uiState.update { it.copy(auditLogs = res.data) }
                is RepoResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }
}
