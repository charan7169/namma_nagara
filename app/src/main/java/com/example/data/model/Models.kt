package com.example.data.model

import com.squareup.moshi.JsonClass

/**
 * Strict role isolation matching NAMMA NAGARA backend authorization boundaries.
 * Never merge these roles or bypass their access scopes.
 */
enum class RoleWorkspace {
    CITIZEN,
    COLLECTOR,
    ZONAL_OFFICE,
    SUPER_ADMIN;

    companion object {
        val STAFF_WORKSPACES: Set<RoleWorkspace> = setOf(COLLECTOR, ZONAL_OFFICE, SUPER_ADMIN)

        fun fromBackendRole(role: String?): RoleWorkspace? = when (role?.trim()?.lowercase()) {
            "citizen" -> CITIZEN
            "driver" -> COLLECTOR
            "zonal_officer", "manager", "supervisor", "operator", "verifier", "office_staff" -> ZONAL_OFFICE
            "super_admin", "admin" -> SUPER_ADMIN
            else -> null
        }

        fun isStaffRole(role: String?): Boolean = fromBackendRole(role) in STAFF_WORKSPACES

        fun displayLabel(role: String?): String = when (role?.trim()?.lowercase()) {
            "citizen" -> "Citizen"
            "driver" -> "Waste Collector"
            "manager" -> "Zonal Manager"
            "supervisor" -> "Zonal Supervisor"
            "operator" -> "Zonal Operator"
            "verifier" -> "Zonal Verifier"
            "zonal_officer", "office_staff" -> "Zonal Staff"
            "super_admin", "admin" -> "Super Admin"
            else -> role?.replace('_', ' ')?.replaceFirstChar { it.uppercase() } ?: "User"
        }
    }
}

@JsonClass(generateAdapter = true)
data class ApiEnvelope<T>(
    val success: Boolean = false,
    val message: String? = null,
    val data: T? = null
)

@JsonClass(generateAdapter = true)
data class PaginationMeta(
    val total: Int = 0,
    val page: Int = 1,
    val limit: Int = 20,
    val totalPages: Int = 1,
    val hasNextPage: Boolean = false,
    val hasPrevPage: Boolean = false
)

@JsonClass(generateAdapter = true)
data class PaginatedEnvelope<T>(
    val success: Boolean = false,
    val message: String? = null,
    val data: List<T> = emptyList(),
    val pagination: PaginationMeta? = null
)

@JsonClass(generateAdapter = true)
data class HealthData(
    val status: String = "ok",
    val timestamp: String? = null
)

// ==================== AUTH MODELS ====================

@JsonClass(generateAdapter = true)
data class AuthUser(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String? = null,
    val role: String = "",
    val zonalOfficeId: String? = null,
    val zonalOfficeName: String? = null,
    val zonalOfficeCode: String? = null,
    val avatarUrl: String? = null,
    val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class AuthData(
    val token: String = "",
    val user: AuthUser = AuthUser()
)

@JsonClass(generateAdapter = true)
data class MeData(
    val user: AuthUser = AuthUser()
)

@JsonClass(generateAdapter = true)
data class StaffLoginRequest(
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class CitizenRegisterRequest(
    val name: String,
    val email: String,
    val phone: String? = null,
    val password: String
)

@JsonClass(generateAdapter = true)
data class GoogleAuthRequest(
    val idToken: String,
    val credential: String = idToken
)

// ==================== COLLECTOR / DRIVER MODELS ====================

@JsonClass(generateAdapter = true)
data class DriverVehicleInfo(
    val registrationNumber: String = "",
    val vehicleType: String = ""
)

@JsonClass(generateAdapter = true)
data class DriverUnitInfo(
    val unitId: String = "",
    val unitCode: String = "",
    val unitName: String = "",
    val dutyStatus: String = "off_duty",
    val isAvailable: Boolean = false,
    val vehicle: DriverVehicleInfo? = null
)

@JsonClass(generateAdapter = true)
data class ActiveSessionInfo(
    val id: String = "",
    val startedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class TaskTimeAttack(
    val tier: String = "medium",
    val targetMinutes: Int = 0,
    val targetSeconds: Int = 0,
    val deadlineAt: String? = null,
    val remainingSeconds: Int = 0,
    val potentialBonusPoints: Int = 0,
    val disposalWindowMinutes: Int = 0,
    val timerPaused: Boolean = false
)

@JsonClass(generateAdapter = true)
data class DisposalWindowInfo(
    val windowMinutes: Int = 0,
    val deadlineAt: String? = null,
    val targetLabel: String = "Waste Disposal Area",
    val latitude: Double = 12.9716,
    val longitude: Double = 77.5946
)

@JsonClass(generateAdapter = true)
data class DriverTaskSummary(
    val id: String = "",
    val complaintId: String = "",
    val complaintNumber: String = "",
    val priority: String = "medium",
    val wasteCategory: String = "mixed",
    val address: String? = null,
    val description: String? = null,
    val status: String = "assigned",
    val latitude: Double = 12.9716,
    val longitude: Double = 77.5946,
    val distanceKm: Double? = null,
    val estimatedMinutes: Int? = null,
    val citizenName: String = "Citizen",
    val collectionAreaName: String? = null,
    val timeAttack: TaskTimeAttack? = null,
    val collaboratorCount: Int = 1,
    val collaboratorUnitCodes: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DriverStats(
    val completedToday: Int = 0,
    val pendingCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class DriverDashboardData(
    val unit: DriverUnitInfo? = null,
    val activeSession: ActiveSessionInfo? = null,
    val currentTask: DriverTaskSummary? = null,
    val upcomingTasks: List<DriverTaskSummary> = emptyList(),
    val stats: DriverStats = DriverStats()
)

@JsonClass(generateAdapter = true)
data class TaskTimelineItem(
    val status: String = "",
    val notes: String? = null,
    val changedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class DriverTaskDetailData(
    val id: String = "",
    val complaintId: String = "",
    val complaintNumber: String = "",
    val priority: String = "medium",
    val wasteCategory: String = "mixed",
    val address: String? = null,
    val description: String? = null,
    val status: String = "assigned",
    val latitude: Double = 12.9716,
    val longitude: Double = 77.5946,
    val citizenName: String = "Citizen",
    val collectionAreaName: String? = null,
    val photos: List<String> = emptyList(),
    val completionPhotos: List<String> = emptyList(),
    val timeline: List<TaskTimelineItem> = emptyList(),
    val timeAttack: TaskTimeAttack? = null,
    val collaboratorCount: Int = 1,
    val collaboratorUnitCodes: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TaskDetailWrapper(
    val task: DriverTaskDetailData? = null,
    val bonusAwarded: Int? = null,
    val disposalWindow: DisposalWindowInfo? = null
)

data class TaskCompletionOutcome(
    val task: DriverTaskDetailData? = null,
    val bonusAwarded: Int? = null,
    val disposalWindow: DisposalWindowInfo? = null
)

@JsonClass(generateAdapter = true)
data class DriverHistoryItem(
    val id: String = "",
    val complaintNumber: String = "",
    val address: String? = null,
    val wasteCategory: String = "mixed",
    val completedAt: String = "",
    val verificationStatus: String = "pending_verification"
)

@JsonClass(generateAdapter = true)
data class DriverHistorySummary(
    val total: Int = 0,
    val verifiedCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class DriverHistoryResponse(
    val success: Boolean = false,
    val data: List<DriverHistoryItem> = emptyList(),
    val summary: DriverHistorySummary = DriverHistorySummary()
)

@JsonClass(generateAdapter = true)
data class DriverProfileInfo(
    val id: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String? = null,
    val licenseNumber: String? = null,
    val rating: Double = 0.0,
    val totalCollections: Int = 0,
    val thisMonthCollections: Int = 0,
    val incentivePoints: Int = 0
)

@JsonClass(generateAdapter = true)
data class DriverAreaChip(
    val id: String = "",
    val name: String = "",
    val code: String = ""
)

@JsonClass(generateAdapter = true)
data class DriverProfileUnit(
    val unitCode: String = "",
    val unitName: String = "",
    val vehicle: DriverVehicleInfo? = null,
    val areas: List<DriverAreaChip> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DriverShiftInfo(
    val shiftType: String = "",
    val startTime: String = "",
    val endTime: String = ""
)

@JsonClass(generateAdapter = true)
data class DriverProfileData(
    val driver: DriverProfileInfo? = null,
    val unit: DriverProfileUnit? = null,
    val activeSession: ActiveSessionInfo? = null,
    val shift: DriverShiftInfo? = null
)

@JsonClass(generateAdapter = true)
data class DutyStartRequest(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Double? = null
)

@JsonClass(generateAdapter = true)
data class LocationUpdateRequest(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Double? = null,
    val speed: Double? = null,
    val heading: Double? = null
)

@JsonClass(generateAdapter = true)
data class TaskTransitionRequest(
    val status: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val notes: String? = null
)

// ==================== CITIZEN MODELS ====================

@JsonClass(generateAdapter = true)
data class LatLngPoint(
    val latitude: Double = 12.9716,
    val longitude: Double = 77.5946
)

@JsonClass(generateAdapter = true)
data class ComplaintCollectorUnitRef(
    val unitCode: String = "",
    val unitName: String = ""
)

@JsonClass(generateAdapter = true)
data class ComplaintVerificationInfo(
    val decision: String? = null,
    val disputeReason: String? = null,
    val officerDecision: String? = null,
    val officerNotes: String? = null,
    val decidedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class CitizenComplaint(
    val id: String = "",
    val complaintNumber: String = "",
    val location: LatLngPoint = LatLngPoint(),
    val address: String? = null,
    val collectionAreaId: String? = null,
    val collectionAreaName: String? = null,
    val zonalOfficeId: String? = null,
    val wasteCategory: String = "mixed",
    val description: String? = null,
    val priority: String = "medium",
    val status: String = "submitted",
    val requiresGeographicAllocation: Boolean = false,
    val photos: List<String> = emptyList(),
    val completionPhotos: List<String> = emptyList(),
    val disputePhotos: List<String> = emptyList(),
    val completedAt: String? = null,
    val collectorUnit: ComplaintCollectorUnitRef? = null,
    val verification: ComplaintVerificationInfo? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val resolvedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class CitizenComplaintWrapper(
    val complaint: CitizenComplaint = CitizenComplaint()
)

@JsonClass(generateAdapter = true)
data class CitizenNotification(
    val id: String = "",
    val title: String = "",
    val message: String = "",
    val type: String = "system",
    val isRead: Boolean = false,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class CitizenNotificationsWrapper(
    val notifications: List<CitizenNotification> = emptyList()
)

@JsonClass(generateAdapter = true)
data class LeaderboardEntry(
    val rank: Int = 0,
    val citizenId: String = "",
    val id: String = "",
    val name: String = "",
    val avatarUrl: String? = null,
    val isCurrentUser: Boolean = false
) {
    fun resolvedId(): String = citizenId.ifBlank { id }
}

@JsonClass(generateAdapter = true)
data class ClaimableRewardInfo(
    val rewardMonth: String = "",
    val prizeAmount: Double = 0.0,
    val rank: Int = 1,
    val status: String? = null
) {
    fun formattedPrizeAmount(): String {
        val whole = prizeAmount.toLong()
        return if (prizeAmount == whole.toDouble()) {
            whole.toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", prizeAmount)
        }
    }
}

@JsonClass(generateAdapter = true)
data class CitizenLeaderboardData(
    val rankings: List<LeaderboardEntry> = emptyList(),
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    val entries: List<LeaderboardEntry> = emptyList(),
    val currentUserRank: Int? = null,
    val myRank: Int? = null,
    val month: String? = null,
    val rewardMonth: String? = null,
    val monthLabel: String? = null,
    val claimableReward: ClaimableRewardInfo? = null
) {
    fun resolvedEntries(currentUserId: String? = null): List<LeaderboardEntry> {
        val raw = when {
            rankings.isNotEmpty() -> rankings
            leaderboard.isNotEmpty() -> leaderboard
            else -> entries
        }
        return raw
            .map { entry ->
                val isSelf = entry.isCurrentUser ||
                    (!currentUserId.isNullOrBlank() && entry.resolvedId() == currentUserId)
                if (isSelf != entry.isCurrentUser) entry.copy(isCurrentUser = true) else entry
            }
            .sortedWith(compareBy<LeaderboardEntry> { if (it.rank > 0) it.rank else Int.MAX_VALUE })
    }

    fun resolvedCurrentUserRank(currentUserId: String? = null): Int? {
        return currentUserRank
            ?: myRank
            ?: resolvedEntries(currentUserId).firstOrNull { it.isCurrentUser }?.rank?.takeIf { it > 0 }
    }

    fun resolvedMonthLabel(): String {
        return monthLabel?.takeIf { it.isNotBlank() }
            ?: rewardMonth?.takeIf { it.isNotBlank() }
            ?: month?.takeIf { it.isNotBlank() }
            ?: "Monthly Standings"
    }
}

@JsonClass(generateAdapter = true)
data class ClaimPrizeRequest(
    val rewardMonth: String,
    val payoutDetails: String
)

@JsonClass(generateAdapter = true)
data class ClaimPrizeResponseData(
    val claimed: Boolean = true,
    val rewardMonth: String? = null,
    val prizeAmount: Double? = null,
    val payoutDetails: String? = null
)

// ==================== ZONAL OFFICE MODELS ====================

@JsonClass(generateAdapter = true)
data class ZonalOverviewStats(
    val totalComplaints: Int = 0,
    val pendingComplaints: Int = 0,
    val inProgressComplaints: Int = 0,
    val completedComplaints: Int = 0,
    val disputedComplaints: Int = 0,
    val unallocatedComplaints: Int = 0,
    val activeCollectorUnits: Int = 0,
    val availableCollectorUnits: Int = 0,
    val onDutyCollectorUnits: Int = 0,
    val overdueTasks: Int = 0
)

@JsonClass(generateAdapter = true)
data class ZonalOverviewWrapper(
    val overview: ZonalOverviewStats = ZonalOverviewStats()
)

@JsonClass(generateAdapter = true)
data class ZonalComplaintSummary(
    val id: String = "",
    val complaintNumber: String = "",
    val citizenName: String = "",
    val citizenEmail: String = "",
    val latitude: Double = 12.9716,
    val longitude: Double = 77.5946,
    val address: String? = null,
    val landmark: String? = null,
    val collectionAreaId: String? = null,
    val collectionAreaName: String? = null,
    val wasteCategory: String = "mixed",
    val description: String? = null,
    val priority: String = "medium",
    val status: String = "submitted",
    val requiresGeographicAllocation: Boolean = false,
    val photos: List<String> = emptyList(),
    val assignedUnitCode: String? = null,
    val assignedUnitName: String? = null,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ZonalCollectionArea(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val wardNumber: String? = null,
    val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ZonalAreasWrapper(
    val areas: List<ZonalCollectionArea> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ZonalUnitDriverRef(
    val id: String = "",
    val name: String = "",
    val phone: String = "",
    val rating: Double = 0.0,
    val totalCollections: Int = 0
)

@JsonClass(generateAdapter = true)
data class ZonalUnitVehicleRef(
    val id: String = "",
    val registrationNumber: String = "",
    val vehicleType: String = "",
    val capacityKg: Double? = null
)

@JsonClass(generateAdapter = true)
data class ZonalCollectorUnit(
    val id: String = "",
    val unitCode: String = "",
    val name: String = "",
    val dutyStatus: String = "off_duty",
    val isAvailable: Boolean = false,
    val isActive: Boolean = true,
    val driver: ZonalUnitDriverRef? = null,
    val vehicle: ZonalUnitVehicleRef? = null,
    val areas: List<DriverAreaChip> = emptyList(),
    val pendingTasks: Int = 0,
    val completedTasks: Int = 0
)

@JsonClass(generateAdapter = true)
data class ZonalUnitsWrapper(
    val units: List<ZonalCollectorUnit> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ZonalTaskItem(
    val id: String = "",
    val complaintId: String = "",
    val complaintNumber: String = "",
    val wasteCategory: String = "mixed",
    val priority: String = "medium",
    val status: String = "assigned",
    val address: String? = null,
    val collectionAreaName: String? = null,
    val unitCode: String? = null,
    val unitName: String? = null,
    val driverName: String? = null,
    val vehicleReg: String? = null,
    val isEscalated: Boolean = false,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ZonalTasksWrapper(
    val tasks: List<ZonalTaskItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DisputeCollectorUnitRef(
    val id: String = "",
    val unitCode: String = "",
    val name: String = "",
    val driverName: String? = null,
    val vehicleReg: String? = null
)

@JsonClass(generateAdapter = true)
data class ZonalDisputeItem(
    val complaintId: String = "",
    val complaintNumber: String = "",
    val taskId: String? = null,
    val status: String = "disputed",
    val wasteCategory: String = "mixed",
    val address: String? = null,
    val latitude: Double = 12.9716,
    val longitude: Double = 77.5946,
    val citizenName: String = "",
    val citizenEmail: String = "",
    val collectorUnit: DisputeCollectorUnitRef? = null,
    val originalPhotos: List<String> = emptyList(),
    val completionPhotos: List<String> = emptyList(),
    val disputePhotos: List<String> = emptyList(),
    val disputeReason: String? = null,
    val officerDecision: String? = null,
    val officerNotes: String? = null,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ZonalDisputesWrapper(
    val disputes: List<ZonalDisputeItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AssignAreaRequest(
    val collectionAreaId: String
)

@JsonClass(generateAdapter = true)
data class AdjudicateDisputeRequest(
    val decision: String,
    val officerNotes: String
)

// ==================== SUPER ADMIN MODELS ====================

@JsonClass(generateAdapter = true)
data class AdminMetrics(
    val totalCitizens: Int = 0,
    val totalZonalOffices: Int = 0,
    val totalCollectorUnits: Int = 0,
    val activeCollectorUnits: Int = 0,
    val totalVehicles: Int = 0,
    val totalComplaints: Int = 0,
    val pendingComplaints: Int = 0,
    val resolvedComplaints: Int = 0,
    val disputedComplaints: Int = 0,
    val resolutionPercentage: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class AdminZonePerf(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val isActive: Boolean = true,
    val totalComplaints: Int = 0,
    val resolvedComplaints: Int = 0,
    val disputedComplaints: Int = 0,
    val unitCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class AdminSystemHealth(
    val database: String = "connected",
    val postgisVersion: String = "",
    val uptimeSeconds: Long = 0L
)

@JsonClass(generateAdapter = true)
data class AdminAuditLogItem(
    val id: String = "",
    val actorType: String = "",
    val actorId: String? = null,
    val action: String = "",
    val entityType: String = "",
    val entityId: String? = null,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class AdminDashboardData(
    val metrics: AdminMetrics = AdminMetrics(),
    val zonePerformance: List<AdminZonePerf> = emptyList(),
    val recentActivities: List<AdminAuditLogItem> = emptyList(),
    val systemHealth: AdminSystemHealth? = null
)

@JsonClass(generateAdapter = true)
data class AdminZoneItem(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val address: String = "",
    val city: String = "Bengaluru",
    val state: String = "Karnataka",
    val phone: String? = null,
    val email: String? = null,
    val isActive: Boolean = true,
    val staffCount: Int = 0,
    val unitCount: Int = 0,
    val vehicleCount: Int = 0,
    val complaintCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class AdminZonesWrapper(
    val zones: List<AdminZoneItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AdminUserItem(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "",
    val zonalOfficeId: String? = null,
    val zonalOfficeName: String? = null,
    val isActive: Boolean = true,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class AdminComplaintItem(
    val id: String = "",
    val complaintNumber: String = "",
    val status: String = "",
    val priority: String = "medium",
    val wasteCategory: String = "mixed",
    val address: String? = null,
    val zonalOfficeName: String? = null,
    val zonalOfficeCode: String? = null,
    val collectionAreaName: String? = null,
    val citizenName: String = "",
    val unitCode: String? = null,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class UserStatusUpdateRequest(
    val isActive: Boolean,
    val reason: String? = null
)

@JsonClass(generateAdapter = true)
data class AdminInterventionRequest(
    val action: String,
    val reason: String
)

// ==================== ZONAL UNIT ONBOARDING & ADMIN REGISTRATION ====================

@JsonClass(generateAdapter = true)
data class AvailableDriverOption(
    val id: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val licenseNumber: String? = null,
    val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class AvailableVehicleOption(
    val id: String = "",
    val registrationNumber: String = "",
    val vehicleType: String = "auto",
    val capacityKg: Double? = null,
    val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ZonalAvailableResourcesData(
    val drivers: List<AvailableDriverOption> = emptyList(),
    val vehicles: List<AvailableVehicleOption> = emptyList(),
    val availableDrivers: List<AvailableDriverOption> = emptyList(),
    val availableVehicles: List<AvailableVehicleOption> = emptyList()
) {
    val resolvedDrivers: List<AvailableDriverOption>
        get() = drivers.ifEmpty { availableDrivers }

    val resolvedVehicles: List<AvailableVehicleOption>
        get() = vehicles.ifEmpty { availableVehicles }
}

@JsonClass(generateAdapter = true)
data class NewDriverPayload(
    val name: String,
    val phone: String,
    val email: String,
    val licenseNumber: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class NewVehiclePayload(
    val registrationNumber: String,
    val vehicleType: String,
    val capacityKg: Double
)

data class CreateCollectorUnitRequest(
    val unitCode: String,
    val name: String,
    val driverId: String? = null,
    val newDriver: NewDriverPayload? = null,
    val vehicleId: String? = null,
    val newVehicle: NewVehiclePayload? = null,
    val areaIds: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CreateZonalAreaRequest(
    val name: String,
    val code: String,
    val wardNumber: String? = null,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = 1500
)

@JsonClass(generateAdapter = true)
data class CreateOfficeStaffRequest(
    val zonalOfficeId: String,
    val name: String,
    val email: String,
    val password: String,
    val role: String
)

@JsonClass(generateAdapter = true)
data class CreateSuperAdminRequest(
    val name: String,
    val email: String,
    val password: String
)

data class InitialZoneManagerPayload(
    val name: String,
    val email: String,
    val password: String
)

data class CreateAdminZoneRequest(
    val name: String,
    val code: String,
    val address: String,
    val city: String = "Bengaluru",
    val state: String = "Karnataka",
    val phone: String? = null,
    val email: String? = null,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = 3000,
    val initialManager: InitialZoneManagerPayload? = null
)

