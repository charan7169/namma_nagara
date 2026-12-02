package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.example.data.firebase.FirestoreDemoDataSource
import com.example.data.local.NammaNagaraDatabase
import com.example.data.local.OfflineActionEntity
import com.example.data.local.SessionState
import com.example.data.local.SessionStore
import com.example.data.model.*
import com.example.data.network.ApiClientProvider
import com.example.data.network.PhotoUrlResolver
import com.example.service.ActiveDutyLocationService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID

sealed class RepoResult<out T> {
    data class Success<T>(val data: T, val message: String? = null) : RepoResult<T>()
    data class Error(
        val message: String,
        val isNetworkError: Boolean = false,
        val httpCode: Int? = null
    ) : RepoResult<Nothing>()
}

fun sanitizeEmailForAuth(raw: String): String =
    raw.replace("\u00A0", " ")
        .replace("\u200B", "")
        .replace("\uFEFF", "")
        .trim()

fun buildGoogleAuthTokenCandidates(
    googleIdToken: String?,
    firebaseIdToken: String?
): List<String> = listOfNotNull(
    googleIdToken?.trim()?.takeIf { it.isNotBlank() },
    firebaseIdToken?.trim()?.takeIf { it.isNotBlank() }
).distinct()

class NammaRepository(private val context: Context) {

    val appContext: Context = context.applicationContext
    val sessionStore = SessionStore(context)
    val apiProvider = ApiClientProvider(context)
    private val firebaseDemo = FirestoreDemoDataSource(context)
    private val database = NammaNagaraDatabase.getInstance(context)
    private val offlineDao = database.offlineActionDao()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionFlow: Flow<SessionState> = sessionStore.sessionFlow
    val pendingOfflineCountFlow: Flow<Int> = offlineDao.observePendingCount()

    suspend fun syncClientFromStore(): SessionState {
        sessionStore.migrateLegacyServerUrlIfNeeded()
        val state = sessionStore.currentState()
        apiProvider.setServerBaseUrl(state.serverBaseUrl)
        apiProvider.setAuthToken(
            if (state.isFirebaseOnlySession || state.isFirebaseDemoSession) null else state.token
        )
        return state
    }

    suspend fun updateServerUrl(rawUrl: String): String {
        val normalized = sessionStore.updateServerBaseUrl(rawUrl)
        apiProvider.setServerBaseUrl(normalized)
        return normalized
    }

    suspend fun checkHealth(overrideUrl: String? = null): RepoResult<Pair<String, Long>> {
        if (!overrideUrl.isNullOrBlank()) {
            apiProvider.setServerBaseUrl(overrideUrl)
        } else {
            syncClientFromStore()
        }
        val startMs = System.currentTimeMillis()
        return safeCall { apiProvider.api().health() }.let { res ->
            val elapsed = System.currentTimeMillis() - startMs
            when (res) {
                is RepoResult.Success -> RepoResult.Success(
                    (res.data.message ?: "Backend reachable") to elapsed
                )
                is RepoResult.Error -> res
            }
        }
    }

    // ==================== AUTH ====================

    suspend fun staffLogin(email: String, password: String): RepoResult<AuthUser> {
        syncClientFromStore()
        apiProvider.setAuthToken(null)
        val cleanEmail = sanitizeEmailForAuth(email)
        val res = safeCall {
            apiProvider.api().staffLogin(StaffLoginRequest(email = cleanEmail, password = password))
        }
        return handleAuthResponse(
            res = res,
            allowedWorkspaces = RoleWorkspace.STAFF_WORKSPACES,
            workspaceMismatchMessage = "This account is registered as a Citizen. Please sign in using the Citizen portal."
        )
    }

    suspend fun staffFirebaseDemoLogin(email: String, password: String): RepoResult<AuthUser> {
        val res = firebaseDemo.verifyDemoCredential(email, password)
        return res.fold(
            onSuccess = { user ->
                apiProvider.setAuthToken(null)
                sessionStore.saveAuthSession(
                    token = "firebase_demo:${user.id}",
                    user = user,
                    authMode = "firebase_demo"
                )
                RepoResult.Success(
                    user,
                    "Signed in as ${user.name} (${RoleWorkspace.displayLabel(user.role)}) via Firestore Demo DB"
                )
            },
            onFailure = { err ->
                RepoResult.Error(err.localizedMessage ?: "Failed to verify Firestore demo credentials")
            }
        )
    }

    suspend fun seedDemoCredentialsInFirestore(): RepoResult<String> {
        return firebaseDemo.ensureDemoWorkspaceSeeded().fold(
            onSuccess = { RepoResult.Success("Collector & Zonal demo credentials seeded in Firestore.") },
            onFailure = { err -> RepoResult.Error(err.localizedMessage ?: "Failed to seed Firestore demo credentials") }
        )
    }

    suspend fun citizenFirebaseGoogleLogin(
        googleIdToken: String?,
        firebaseIdToken: String?
    ): RepoResult<AuthUser> {
        syncClientFromStore()
        apiProvider.setAuthToken(null)

        val candidates = buildGoogleAuthTokenCandidates(
            googleIdToken = googleIdToken,
            firebaseIdToken = firebaseIdToken
        )
        if (candidates.isEmpty()) {
            runCatching { Firebase.auth.signOut() }
            return RepoResult.Error("Google sign-in did not return a valid token. Please try again.")
        }

        var lastError: RepoResult.Error? = null
        for (token in candidates) {
            val expressRes = safeCall {
                apiProvider.api().googleLogin(GoogleAuthRequest(idToken = token))
            }
            val handled = handleAuthResponse(
                res = expressRes,
                allowedWorkspaces = setOf(RoleWorkspace.CITIZEN),
                workspaceMismatchMessage = "This account is a Staff account. Please sign in using the Staff portal."
            )
            if (handled is RepoResult.Success) {
                return RepoResult.Success(handled.data, "Signed in with Google")
            }
            if (handled is RepoResult.Error) {
                lastError = handled
                if (handled.isNetworkError) {
                    break
                }
            }
        }

        // Do not persist a local firebase_only session when the Render backend rejects sign-in
        runCatching { Firebase.auth.signOut() }
        return lastError ?: RepoResult.Error("Google sign-in failed. Please try again or use Email & Password.")
    }

    suspend fun citizenEmailLogin(email: String, password: String): RepoResult<AuthUser> {
        syncClientFromStore()
        apiProvider.setAuthToken(null)
        val cleanEmail = sanitizeEmailForAuth(email)
        val res = safeCall {
            apiProvider.api().citizenEmailLogin(StaffLoginRequest(email = cleanEmail, password = password))
        }
        return when (res) {
            is RepoResult.Success -> handleAuthResponse(
                res = res,
                allowedWorkspaces = setOf(RoleWorkspace.CITIZEN),
                workspaceMismatchMessage = "This account is a Staff account. Please sign in using the Staff portal."
            )
            is RepoResult.Error -> {
                if (res.message.contains("404") || res.message.contains("not found", ignoreCase = true)) {
                    RepoResult.Error(
                        "Citizen email login endpoint (/api/v1/auth/citizen/login) is not yet enabled on your Express server. Use Google Sign-In or apply the Citizen auth patch."
                    )
                } else {
                    res
                }
            }
        }
    }

    suspend fun citizenEmailRegister(
        name: String,
        email: String,
        phone: String?,
        password: String
    ): RepoResult<AuthUser> {
        syncClientFromStore()
        val res = safeCall {
            apiProvider.api().citizenEmailRegister(
                CitizenRegisterRequest(
                    name = name.trim(),
                    email = email.trim(),
                    phone = phone?.trim()?.takeIf { it.isNotBlank() },
                    password = password
                )
            )
        }
        return when (res) {
            is RepoResult.Success -> handleAuthResponse(
                res = res,
                allowedWorkspaces = setOf(RoleWorkspace.CITIZEN),
                workspaceMismatchMessage = "This account is a Staff account. Please sign in using the Staff portal."
            )
            is RepoResult.Error -> {
                if (res.message.contains("404") || res.message.contains("not found", ignoreCase = true)) {
                    RepoResult.Error(
                        "Citizen email registration (/api/v1/auth/citizen/register) is not yet enabled on your Express server. Use Google Sign-In or apply the Citizen auth patch."
                    )
                } else {
                    res
                }
            }
        }
    }

    suspend fun validateCurrentSession(): RepoResult<AuthUser> {
        val state = syncClientFromStore()
        if (!state.isAuthenticated || state.token.isNullOrBlank()) {
            return RepoResult.Error("Not signed in")
        }
        if (state.isFirebaseOnlySession) {
            logoutImmediate()
            return RepoResult.Error("Session updated. Please sign in again.")
        }
        if (state.isFirebaseDemoSession) {
            val firebaseUser = runCatching { Firebase.auth.currentUser }.getOrNull()
            return if (firebaseUser != null || state.user != null) {
                RepoResult.Success(state.user!!)
            } else {
                logoutImmediate()
                RepoResult.Error("Firebase session expired")
            }
        }
        return when (val res = safeCall { apiProvider.api().getMe() }) {
            is RepoResult.Success -> {
                val freshUser = res.data.data?.user ?: state.user!!
                sessionStore.saveAuthSession(state.token, freshUser, authMode = "express")
                RepoResult.Success(freshUser)
            }
            is RepoResult.Error -> {
                // Keep offline session if unreachable; clear only on explicit 401/403
                if (!res.isNetworkError && res.message.contains("expired", ignoreCase = true)) {
                    logoutImmediate()
                }
                res
            }
        }
    }

    /**
     * Instant, non-blocking Logout:
     * 1. Stops active-duty GPS tracking safely.
     * 2. Clears DataStore token/user, Room queue, Firebase Auth & CredentialManager state in NonCancellable.
     * 3. Fires POST /api/v1/auth/logout best-effort in background with a 3.5-second timeout.
     */
    suspend fun logoutImmediate(endDutyFirst: Boolean = false) {
        val currentState = sessionStore.currentState()
        val previousToken = currentState.token
        val previousUrl = currentState.serverBaseUrl
        val wasExpress = !currentState.isFirebaseOnlySession && !currentState.isFirebaseDemoSession

        // Stop foreground GPS service safely
        ActiveDutyLocationService.stop(context)

        withContext(NonCancellable) {
            sessionStore.clearAuthSession()
            apiProvider.setAuthToken(null)
            runCatching { offlineDao.clearAll() }
            runCatching { Firebase.auth.signOut() }
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
        }

        // Fire best-effort server cleanup in background without blocking UI
        if (wasExpress && !previousToken.isNullOrBlank()) {
            backgroundScope.launch {
                withTimeoutOrNull(3500L) {
                    runCatching {
                        val tempProvider = ApiClientProvider(context).apply {
                            setServerBaseUrl(previousUrl)
                            setAuthToken(previousToken)
                        }
                        if (endDutyFirst) {
                            runCatching { tempProvider.api().endDuty() }
                        }
                        tempProvider.api().logout()
                    }
                }
            }
        }
    }

    private suspend fun handleAuthResponse(
        res: RepoResult<ApiEnvelope<AuthData>>,
        allowedWorkspaces: Set<RoleWorkspace>? = null,
        workspaceMismatchMessage: String? = null
    ): RepoResult<AuthUser> {
        return when (res) {
            is RepoResult.Success -> {
                val authData = res.data.data
                val workspace = RoleWorkspace.fromBackendRole(authData?.user?.role)
                if (authData == null || authData.token.isBlank()) {
                    RepoResult.Error("Server returned an empty authentication token.")
                } else if (workspace == null) {
                    RepoResult.Error("Unsupported account role: ${authData.user.role}")
                } else if (allowedWorkspaces != null && workspace !in allowedWorkspaces) {
                    RepoResult.Error(
                        workspaceMismatchMessage ?: "This account cannot sign in from this portal."
                    )
                } else {
                    apiProvider.setAuthToken(authData.token)
                    sessionStore.saveAuthSession(authData.token, authData.user)
                    RepoResult.Success(authData.user, res.data.message)
                }
            }
            is RepoResult.Error -> res
        }
    }

    // ==================== COLLECTOR / DRIVER ====================

    suspend fun getDriverDashboard(): RepoResult<DriverDashboardData> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getDriverDashboard().toRepoResult()
        }
        return safeCall { apiProvider.api().getDriverDashboard() }.mapEnvelope()
    }

    suspend fun startDuty(lat: Double?, lng: Double?, accuracy: Double?): RepoResult<String> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.setCollectorDutyStatus(onDuty = true).toRepoResult {
                ActiveDutyLocationService.start(context)
            }
        }
        return when (val res = safeCall {
            apiProvider.api().startDuty(DutyStartRequest(lat, lng, accuracy))
        }) {
            is RepoResult.Success -> {
                ActiveDutyLocationService.start(context)
                RepoResult.Success(res.data.message ?: "Duty started")
            }
            is RepoResult.Error -> res
        }
    }

    suspend fun endDuty(): RepoResult<String> {
        val state = syncClientFromStore()
        ActiveDutyLocationService.stop(context)
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.setCollectorDutyStatus(onDuty = false).toRepoResult()
        }
        return when (val res = safeCall { apiProvider.api().endDuty() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Duty ended")
            is RepoResult.Error -> res
        }
    }

    suspend fun sendOrQueueLocation(lat: Double, lng: Double, accuracy: Double?): RepoResult<Boolean> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return RepoResult.Success(true)
        }
        val res = safeCall {
            apiProvider.api().sendDriverLocation(LocationUpdateRequest(lat, lng, accuracy))
        }
        return when (res) {
            is RepoResult.Success -> RepoResult.Success(true)
            is RepoResult.Error -> {
                if (res.isNetworkError) {
                    val bucket = System.currentTimeMillis() / 20_000L
                    offlineDao.upsertAction(
                        OfflineActionEntity(
                            type = "location",
                            dedupeKey = "loc_$bucket",
                            latitude = lat,
                            longitude = lng,
                            accuracy = accuracy
                        )
                    )
                    RepoResult.Success(false, "Saved to offline queue")
                } else {
                    res
                }
            }
        }
    }

    suspend fun getDriverTaskDetail(taskId: String): RepoResult<DriverTaskDetailData> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getDriverTaskDetail(taskId).toRepoResult()
        }
        return when (val res = safeCall { apiProvider.api().getDriverTaskDetail(taskId) }) {
            is RepoResult.Success -> {
                val task = res.data.data?.task
                if (task != null) RepoResult.Success(task)
                else RepoResult.Error("Task details missing")
            }
            is RepoResult.Error -> res
        }
    }

    suspend fun transitionDriverTask(
        taskId: String,
        nextStatus: String,
        lat: Double?,
        lng: Double?,
        notes: String? = null
    ): RepoResult<DriverTaskDetailData?> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.transitionDriverTask(taskId, nextStatus, notes).fold(
                onSuccess = { RepoResult.Success(it, "Task updated to ${nextStatus.replace('_', ' ')} in Firestore") },
                onFailure = { RepoResult.Error(it.localizedMessage ?: "Failed to update Firestore task") }
            )
        }
        val res = safeCall {
            apiProvider.api().transitionDriverTask(
                taskId,
                TaskTransitionRequest(status = nextStatus, latitude = lat, longitude = lng, notes = notes)
            )
        }
        return when (res) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.task, res.data.message)
            is RepoResult.Error -> {
                if (res.isNetworkError) {
                    offlineDao.upsertAction(
                        OfflineActionEntity(
                            type = "task_status",
                            dedupeKey = "task_${taskId}_$nextStatus",
                            targetId = taskId,
                            status = nextStatus,
                            latitude = lat,
                            longitude = lng,
                            notes = notes
                        )
                    )
                    RepoResult.Success(null, "Offline — status update queued for automatic sync")
                } else {
                    res
                }
            }
        }
    }

    suspend fun completeDriverTask(
        taskId: String,
        photoUris: List<Uri>,
        lat: Double,
        lng: Double,
        notes: String?
    ): RepoResult<TaskCompletionOutcome> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.transitionDriverTask(
                taskId = taskId,
                nextStatus = "completed",
                notes = notes?.trim()?.takeIf { it.isNotBlank() } ?: "Completed in Collector Demo Mode"
            ).fold(
                onSuccess = {
                    RepoResult.Success(
                        TaskCompletionOutcome(task = it, bonusAwarded = null, disposalWindow = null),
                        "Task completed & saved in Firestore"
                    )
                },
                onFailure = { RepoResult.Error(it.localizedMessage ?: "Failed to complete Firestore task") }
            )
        }
        val parts = buildPhotoParts(photoUris)
        if (parts.isEmpty()) {
            return RepoResult.Error("Please attach at least one clear completion photo.")
        }
        val textType = "text/plain".toMediaType()
        val res = safeCall {
            apiProvider.api().completeDriverTask(
                taskId = taskId,
                photos = parts,
                latitude = lat.toString().toRequestBody(textType),
                longitude = lng.toString().toRequestBody(textType),
                notes = notes?.trim()?.takeIf { it.isNotBlank() }?.toRequestBody(textType)
            )
        }
        return when (res) {
            is RepoResult.Success -> {
                val payload = res.data.data
                RepoResult.Success(
                    TaskCompletionOutcome(
                        task = payload?.task,
                        bonusAwarded = payload?.bonusAwarded,
                        disposalWindow = payload?.disposalWindow
                    ),
                    res.data.message
                )
            }
            is RepoResult.Error -> res
        }
    }

    suspend fun flushOfflineQueue(): Pair<Int, Int> {
        syncClientFromStore()
        val items = offlineDao.getPendingActions()
        var synced = 0
        var remaining = 0
        for (item in items) {
            val ok = when (item.type) {
                "location" -> {
                    val lat = item.latitude
                    val lng = item.longitude
                    if (lat != null && lng != null) {
                        safeCall {
                            apiProvider.api().sendDriverLocation(
                                LocationUpdateRequest(lat, lng, item.accuracy)
                            )
                        } is RepoResult.Success
                    } else true
                }
                "task_status" -> {
                    val target = item.targetId
                    val status = item.status
                    if (!target.isNullOrBlank() && !status.isNullOrBlank()) {
                        safeCall {
                            apiProvider.api().transitionDriverTask(
                                target,
                                TaskTransitionRequest(status, item.latitude, item.longitude, item.notes)
                            )
                        } is RepoResult.Success
                    } else true
                }
                else -> true
            }
            if (ok) {
                offlineDao.deleteById(item.id)
                synced++
            } else {
                offlineDao.incrementAttempts(item.id)
                remaining++
            }
        }
        return synced to remaining
    }

    suspend fun getDriverHistory(range: String = "month"): RepoResult<DriverHistoryResponse> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getDriverHistory().toRepoResult()
        }
        return safeCall { apiProvider.api().getDriverHistory(range = range) }
    }

    suspend fun getDriverProfile(): RepoResult<DriverProfileData> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getDriverProfile().toRepoResult()
        }
        return safeCall { apiProvider.api().getDriverProfile() }.mapEnvelope()
    }

    // ==================== CITIZEN ====================

    suspend fun getCitizenComplaints(): RepoResult<List<CitizenComplaint>> {
        syncClientFromStore()
        return when (val res = safeCall { apiProvider.api().getCitizenComplaints() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data)
            is RepoResult.Error -> res
        }
    }

    suspend fun getCitizenComplaintDetail(complaintId: String): RepoResult<CitizenComplaint> {
        syncClientFromStore()
        return when (val res = safeCall { apiProvider.api().getCitizenComplaintDetail(complaintId) }) {
            is RepoResult.Success -> {
                val c = res.data.data?.complaint
                if (c != null) RepoResult.Success(c) else RepoResult.Error("Complaint not found")
            }
            is RepoResult.Error -> res
        }
    }

    suspend fun createCitizenComplaint(
        photoUris: List<Uri>,
        lat: Double,
        lng: Double,
        wasteCategory: String,
        priority: String,
        address: String?,
        description: String?
    ): RepoResult<CitizenComplaint> {
        syncClientFromStore()
        val parts = buildPhotoParts(photoUris)
        if (parts.isEmpty()) return RepoResult.Error("At least one garbage photo is required.")
        val textType = "text/plain".toMediaType()
        return when (val res = safeCall {
            apiProvider.api().createCitizenComplaint(
                photos = parts,
                latitude = lat.toString().toRequestBody(textType),
                longitude = lng.toString().toRequestBody(textType),
                wasteCategory = wasteCategory.toRequestBody(textType),
                priority = priority.toRequestBody(textType),
                address = address?.trim()?.takeIf { it.isNotBlank() }?.toRequestBody(textType),
                description = description?.trim()?.takeIf { it.isNotBlank() }?.toRequestBody(textType)
            )
        }) {
            is RepoResult.Success -> {
                val c = res.data.data?.complaint
                if (c != null) RepoResult.Success(c, res.data.message)
                else RepoResult.Error("Complaint created, but response payload was empty.")
            }
            is RepoResult.Error -> res
        }
    }

    suspend fun verifyCitizenComplaint(complaintId: String): RepoResult<CitizenComplaint?> {
        syncClientFromStore()
        return when (val res = safeCall { apiProvider.api().verifyCitizenComplaint(complaintId) }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.complaint, res.data.message)
            is RepoResult.Error -> res
        }
    }

    suspend fun disputeCitizenComplaint(
        complaintId: String,
        reason: String,
        photoUris: List<Uri>
    ): RepoResult<CitizenComplaint?> {
        syncClientFromStore()
        val parts = buildPhotoParts(photoUris)
        val textType = "text/plain".toMediaType()
        return when (val res = safeCall {
            apiProvider.api().disputeCitizenComplaint(
                complaintId = complaintId,
                photos = parts,
                reason = reason.trim().toRequestBody(textType)
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.complaint, res.data.message)
            is RepoResult.Error -> res
        }
    }

    suspend fun getCitizenNotifications(): RepoResult<List<CitizenNotification>> {
        syncClientFromStore()
        return when (val res = safeCall { apiProvider.api().getCitizenNotifications() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.notifications.orEmpty())
            is RepoResult.Error -> res
        }
    }

    suspend fun getCitizenLeaderboard(): RepoResult<CitizenLeaderboardData> {
        syncClientFromStore()
        return safeCall { apiProvider.api().getCitizenLeaderboard() }.mapEnvelope()
    }

    suspend fun claimCitizenLeaderboardPrize(
        rewardMonth: String,
        payoutDetails: String
    ): RepoResult<ClaimPrizeResponseData?> {
        syncClientFromStore()
        return when (
            val res = safeCall {
                apiProvider.api().claimCitizenLeaderboardPrize(
                    ClaimPrizeRequest(
                        rewardMonth = rewardMonth.trim(),
                        payoutDetails = payoutDetails.trim()
                    )
                )
            }
        ) {
            is RepoResult.Success -> RepoResult.Success(res.data.data, res.data.message)
            is RepoResult.Error -> res
        }
    }

    // ==================== ZONAL OFFICE ====================

    suspend fun getZonalOverview(): RepoResult<ZonalOverviewStats> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getZonalOverview().toRepoResult()
        }
        return when (val res = safeCall { apiProvider.api().getZonalOverview() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.overview ?: ZonalOverviewStats())
            is RepoResult.Error -> res
        }
    }

    suspend fun getZonalComplaints(unallocatedOnly: Boolean = false): RepoResult<List<ZonalComplaintSummary>> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getZonalComplaints(unallocatedOnly).toRepoResult()
        }
        return when (val res = safeCall {
            apiProvider.api().getZonalComplaints(
                unallocatedOnly = if (unallocatedOnly) "true" else null
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data)
            is RepoResult.Error -> res
        }
    }

    suspend fun getZonalAreas(): RepoResult<List<ZonalCollectionArea>> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return RepoResult.Success(firebaseDemo.getZonalAreas())
        }
        return when (val res = safeCall { apiProvider.api().getZonalAreas() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.areas.orEmpty())
            is RepoResult.Error -> res
        }
    }

    suspend fun assignZonalComplaintArea(complaintId: String, areaId: String): RepoResult<String> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.assignZonalComplaintArea(complaintId, areaId).toRepoResult()
        }
        return when (val res = safeCall {
            apiProvider.api().assignZonalComplaintArea(complaintId, AssignAreaRequest(areaId))
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Complaint assigned to area")
            is RepoResult.Error -> res
        }
    }

    suspend fun getZonalUnits(): RepoResult<List<ZonalCollectorUnit>> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getZonalUnits().toRepoResult()
        }
        return when (val res = safeCall { apiProvider.api().getZonalUnits() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.units.orEmpty())
            is RepoResult.Error -> res
        }
    }

    suspend fun getZonalAvailableResources(): RepoResult<ZonalAvailableResourcesData> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return RepoResult.Success(ZonalAvailableResourcesData())
        }
        return safeCall { apiProvider.api().getZonalAvailableResources() }.mapEnvelope()
    }

    suspend fun createZonalCollectorUnit(request: CreateCollectorUnitRequest): RepoResult<String> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return RepoResult.Error("Creating Collector Units requires connecting to the live Express server.")
        }
        val json = JSONObject().apply {
            put("unitCode", request.unitCode.trim().uppercase())
            put("name", request.name.trim())
            if (!request.driverId.isNullOrBlank()) {
                put("driverId", request.driverId.trim())
            } else if (request.newDriver != null) {
                put(
                    "newDriver",
                    JSONObject().apply {
                        put("name", request.newDriver.name.trim())
                        put("phone", request.newDriver.phone.trim())
                        put("email", request.newDriver.email.trim())
                        put("licenseNumber", request.newDriver.licenseNumber.trim())
                        put("password", request.newDriver.password)
                    }
                )
            }
            if (!request.vehicleId.isNullOrBlank()) {
                put("vehicleId", request.vehicleId.trim())
            } else if (request.newVehicle != null) {
                put(
                    "newVehicle",
                    JSONObject().apply {
                        put("registrationNumber", request.newVehicle.registrationNumber.trim().uppercase())
                        put("vehicleType", request.newVehicle.vehicleType)
                        put("capacityKg", request.newVehicle.capacityKg)
                    }
                )
            }
            // Send areaIds when selected, or omit so backend auto-assigns the zone's active areas
            if (request.areaIds.isNotEmpty()) {
                put("areaIds", JSONArray(request.areaIds))
                put("primaryAreaId", request.areaIds.first())
            }
        }
        val body = json.toString().toRequestBody("application/json".toMediaType())
        return when (val res = safeCall { apiProvider.api().createZonalCollectorUnit(body) }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Collector unit created successfully")
            is RepoResult.Error -> res
        }
    }

    suspend fun createZonalArea(request: CreateZonalAreaRequest): RepoResult<String> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return RepoResult.Error("Adding sub-areas requires connecting to the live Express server.")
        }
        return when (val res = safeCall {
            apiProvider.api().createZonalArea(
                request.copy(
                    name = request.name.trim(),
                    code = request.code.trim().uppercase(),
                    wardNumber = request.wardNumber?.trim()?.takeIf { it.isNotBlank() }
                )
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Sub-area added to zone")
            is RepoResult.Error -> res
        }
    }

    suspend fun deleteZonalUnit(unitId: String): RepoResult<String> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return RepoResult.Error("Removing collector units requires connecting to the live Express server.")
        }
        return when (val res = safeCall { apiProvider.api().deleteZonalUnit(unitId) }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Collector unit removed")
            is RepoResult.Error -> res
        }
    }

    suspend fun deleteZonalDriver(driverId: String): RepoResult<String> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return RepoResult.Error("Removing drivers requires connecting to the live Express server.")
        }
        return when (val res = safeCall { apiProvider.api().deleteZonalDriver(driverId) }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Driver removed from zone")
            is RepoResult.Error -> res
        }
    }

    suspend fun getZonalTasks(): RepoResult<List<ZonalTaskItem>> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getZonalTasks().toRepoResult()
        }
        return when (val res = safeCall { apiProvider.api().getZonalTasks() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.tasks.orEmpty())
            is RepoResult.Error -> res
        }
    }

    suspend fun getZonalDisputes(): RepoResult<List<ZonalDisputeItem>> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.getZonalDisputes().toRepoResult()
        }
        return when (val res = safeCall { apiProvider.api().getZonalDisputes() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.disputes.orEmpty())
            is RepoResult.Error -> res
        }
    }

    suspend fun adjudicateZonalDispute(
        complaintId: String,
        decision: String,
        officerNotes: String
    ): RepoResult<String> {
        val state = syncClientFromStore()
        if (state.isFirebaseDemoSession) {
            return firebaseDemo.adjudicateZonalDispute(complaintId, decision, officerNotes).toRepoResult()
        }
        return when (val res = safeCall {
            apiProvider.api().adjudicateZonalDispute(
                complaintId,
                AdjudicateDisputeRequest(decision, officerNotes.trim())
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Dispute decision recorded")
            is RepoResult.Error -> res
        }
    }

    // ==================== SUPER ADMIN ====================

    suspend fun getAdminDashboard(): RepoResult<AdminDashboardData> {
        syncClientFromStore()
        return safeCall { apiProvider.api().getAdminDashboard() }.mapEnvelope()
    }

    suspend fun getAdminZones(): RepoResult<List<AdminZoneItem>> {
        syncClientFromStore()
        return when (val res = safeCall { apiProvider.api().getAdminZones() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data?.zones.orEmpty())
            is RepoResult.Error -> res
        }
    }

    suspend fun createAdminZone(request: CreateAdminZoneRequest): RepoResult<String> {
        syncClientFromStore()
        val json = JSONObject().apply {
            put("name", request.name.trim())
            put("code", request.code.trim().uppercase())
            put("address", request.address.trim())
            put("city", request.city.trim().ifBlank { "Bengaluru" })
            put("state", request.state.trim().ifBlank { "Karnataka" })
            request.phone?.trim()?.takeIf { it.isNotBlank() }?.let { put("phone", it) }
            request.email?.trim()?.takeIf { it.isNotBlank() }?.let { put("email", it) }
            put("latitude", request.latitude)
            put("longitude", request.longitude)
            put("radiusMeters", request.radiusMeters)
            request.initialManager?.let { mgr ->
                put(
                    "initialManager",
                    JSONObject().apply {
                        put("name", mgr.name.trim())
                        put("email", mgr.email.trim())
                        put("password", mgr.password)
                    }
                )
            }
        }
        val body = json.toString().toRequestBody("application/json".toMediaType())
        return when (val res = safeCall { apiProvider.api().createAdminZone(body) }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Zonal Office created with geo-polygon")
            is RepoResult.Error -> res
        }
    }

    suspend fun getAdminUsers(role: String? = null, search: String? = null): RepoResult<List<AdminUserItem>> {
        syncClientFromStore()
        val cleanSearch = search?.takeIf { it.isNotBlank() }
        val normalizedRole = role?.trim()?.lowercase()
        if (normalizedRole == "office_staff" || normalizedRole == "zonal_staff") {
            val directRes = safeCall {
                apiProvider.api().getAdminUsers(role = "office_staff", search = cleanSearch, limit = 100)
            }
            if (directRes is RepoResult.Success) {
                return RepoResult.Success(directRes.data.data)
            }
            // Fallback for backends that only accept individual zonal roles (manager/supervisor/operator/verifier)
            return when (val allRes = safeCall {
                apiProvider.api().getAdminUsers(role = null, search = cleanSearch, limit = 100)
            }) {
                is RepoResult.Success -> {
                    val staffRoles = setOf("manager", "supervisor", "operator", "verifier", "zonal_officer", "office_staff")
                    RepoResult.Success(allRes.data.data.filter { it.role.trim().lowercase() in staffRoles })
                }
                is RepoResult.Error -> allRes
            }
        }
        return when (val res = safeCall {
            apiProvider.api().getAdminUsers(
                role = normalizedRole?.takeIf { it.isNotBlank() && it != "all" },
                search = cleanSearch,
                limit = 50
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data)
            is RepoResult.Error -> res
        }
    }

    suspend fun deleteAdminUser(role: String, userId: String): RepoResult<String> {
        syncClientFromStore()
        return when (val res = safeCall {
            apiProvider.api().deleteAdminUser(role.trim().lowercase(), userId)
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "User account removed")
            is RepoResult.Error -> res
        }
    }

    suspend fun createAdminOfficeStaff(request: CreateOfficeStaffRequest): RepoResult<String> {
        syncClientFromStore()
        return when (val res = safeCall {
            apiProvider.api().createAdminOfficeStaff(
                request.copy(
                    name = request.name.trim(),
                    email = request.email.trim(),
                    role = request.role.trim().lowercase()
                )
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Zonal office staff registered")
            is RepoResult.Error -> res
        }
    }

    suspend fun createAdminSuperAdmin(request: CreateSuperAdminRequest): RepoResult<String> {
        syncClientFromStore()
        return when (val res = safeCall {
            apiProvider.api().createAdminSuperAdmin(
                request.copy(
                    name = request.name.trim(),
                    email = request.email.trim()
                )
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Super Admin account created")
            is RepoResult.Error -> res
        }
    }

    /**
     * Registers a Citizen account via /api/v1/auth/citizen/register on behalf of Super Admin
     * WITHOUT replacing the currently signed-in Super Admin JWT/session.
     */
    suspend fun registerCitizenAccountByAdmin(
        name: String,
        email: String,
        phone: String?,
        password: String
    ): RepoResult<String> {
        syncClientFromStore()
        return when (val res = safeCall {
            apiProvider.api().citizenEmailRegister(
                CitizenRegisterRequest(
                    name = name.trim(),
                    email = email.trim(),
                    phone = phone?.trim()?.takeIf { it.isNotBlank() },
                    password = password
                )
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Citizen account registered")
            is RepoResult.Error -> res
        }
    }

    suspend fun setAdminUserStatus(
        role: String,
        userId: String,
        isActive: Boolean,
        reason: String
    ): RepoResult<String> {
        syncClientFromStore()
        return when (val res = safeCall {
            apiProvider.api().updateAdminUserStatus(
                role,
                userId,
                UserStatusUpdateRequest(isActive = isActive, reason = reason.trim())
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Account status updated")
            is RepoResult.Error -> res
        }
    }

    suspend fun getAdminComplaints(status: String? = null): RepoResult<List<AdminComplaintItem>> {
        syncClientFromStore()
        return when (val res = safeCall {
            apiProvider.api().getAdminComplaints(status = status?.takeIf { it.isNotBlank() && it != "all" })
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data)
            is RepoResult.Error -> res
        }
    }

    suspend fun interveneAdminComplaint(
        complaintId: String,
        action: String,
        reason: String
    ): RepoResult<String> {
        syncClientFromStore()
        return when (val res = safeCall {
            apiProvider.api().interveneAdminComplaint(
                complaintId,
                AdminInterventionRequest(action = action, reason = reason.trim())
            )
        }) {
            is RepoResult.Success -> RepoResult.Success(res.data.message ?: "Intervention recorded")
            is RepoResult.Error -> res
        }
    }

    suspend fun getAdminAuditLogs(): RepoResult<List<AdminAuditLogItem>> {
        syncClientFromStore()
        return when (val res = safeCall { apiProvider.api().getAdminAuditLogs() }) {
            is RepoResult.Success -> RepoResult.Success(res.data.data)
            is RepoResult.Error -> res
        }
    }

    // ==================== HELPERS ====================

    fun resolvePhotoUrl(rawPath: String, fallbackPrefix: String? = null): String {
        return PhotoUrlResolver.resolve(
            serverBaseUrl = apiProvider.getServerBaseUrl(),
            rawPhotoPath = rawPath,
            fallbackEndpointPrefix = fallbackPrefix
        )
    }

    private suspend fun buildPhotoParts(uris: List<Uri>): List<MultipartBody.Part> =
        withContext(Dispatchers.IO) {
            uris.take(3).mapNotNull { uri ->
                runCatching {
                    val bytes = readAndCompressImage(uri) ?: return@mapNotNull null
                    val body = bytes.toRequestBody("image/jpeg".toMediaType())
                    MultipartBody.Part.createFormData(
                        "photos",
                        "photo_${UUID.randomUUID().toString().take(8)}.jpg",
                        body
                    )
                }.getOrNull()
            }
        }

    private fun readAndCompressImage(uri: Uri): ByteArray? {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return raw
        val maxDim = 1600
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        return ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            out.toByteArray()
        }
    }

    private suspend fun <T> safeCall(block: suspend () -> Response<T>): RepoResult<T> {
        return try {
            val response = block()
            val body = response.body()
            if (response.isSuccessful && body != null) {
                RepoResult.Success(body)
            } else {
                RepoResult.Error(
                    message = ApiClientProvider.extractErrorMessage(response),
                    isNetworkError = false,
                    httpCode = response.code()
                )
            }
        } catch (e: IOException) {
            RepoResult.Error(
                "Cannot reach backend at ${apiProvider.getServerBaseUrl()}. Check Wi-Fi / Server URL.",
                isNetworkError = true
            )
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "Unexpected error occurred", isNetworkError = false)
        }
    }

    private fun <T> RepoResult<ApiEnvelope<T>>.mapEnvelope(): RepoResult<T> = when (this) {
        is RepoResult.Success -> {
            val payload = data.data
            if (payload != null) RepoResult.Success(payload, data.message)
            else RepoResult.Error(data.message ?: "Empty response from server")
        }
        is RepoResult.Error -> this
    }

    private inline fun <T> Result<T>.toRepoResult(onSuccessSideEffect: () -> Unit = {}): RepoResult<T> = fold(
        onSuccess = {
            onSuccessSideEffect()
            RepoResult.Success(it)
        },
        onFailure = { RepoResult.Error(it.localizedMessage ?: "Firestore operation failed") }
    )
}
