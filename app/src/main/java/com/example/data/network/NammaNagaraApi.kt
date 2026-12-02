package com.example.data.network

import com.example.data.model.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.*

interface NammaNagaraApi {

    // ==================== HEALTH & AUTH ====================

    @GET("health")
    suspend fun health(): Response<ApiEnvelope<HealthData>>

    @POST("auth/login")
    suspend fun staffLogin(@Body body: StaffLoginRequest): Response<ApiEnvelope<AuthData>>

    @POST("auth/google")
    suspend fun googleLogin(@Body body: GoogleAuthRequest): Response<ApiEnvelope<AuthData>>

    @POST("auth/citizen/login")
    suspend fun citizenEmailLogin(@Body body: StaffLoginRequest): Response<ApiEnvelope<AuthData>>

    @POST("auth/citizen/register")
    suspend fun citizenEmailRegister(@Body body: CitizenRegisterRequest): Response<ApiEnvelope<AuthData>>

    @GET("auth/me")
    suspend fun getMe(): Response<ApiEnvelope<MeData>>

    @POST("auth/logout")
    suspend fun logout(): Response<ApiEnvelope<Any>>

    // ==================== COLLECTOR / DRIVER ====================

    @GET("driver/dashboard")
    suspend fun getDriverDashboard(): Response<ApiEnvelope<DriverDashboardData>>

    @POST("driver/duty/start")
    suspend fun startDuty(@Body body: DutyStartRequest): Response<ApiEnvelope<Any>>

    @POST("driver/duty/end")
    suspend fun endDuty(): Response<ApiEnvelope<Any>>

    @POST("driver/location")
    suspend fun sendDriverLocation(@Body body: LocationUpdateRequest): Response<ApiEnvelope<Any>>

    @GET("driver/tasks/{taskId}")
    suspend fun getDriverTaskDetail(@Path("taskId") taskId: String): Response<ApiEnvelope<TaskDetailWrapper>>

    @PATCH("driver/tasks/{taskId}/status")
    suspend fun transitionDriverTask(
        @Path("taskId") taskId: String,
        @Body body: TaskTransitionRequest
    ): Response<ApiEnvelope<TaskDetailWrapper>>

    @Multipart
    @POST("driver/tasks/{taskId}/complete")
    suspend fun completeDriverTask(
        @Path("taskId") taskId: String,
        @Part photos: List<MultipartBody.Part>,
        @Part("latitude") latitude: RequestBody,
        @Part("longitude") longitude: RequestBody,
        @Part("notes") notes: RequestBody?
    ): Response<ApiEnvelope<TaskDetailWrapper>>

    @GET("driver/history")
    suspend fun getDriverHistory(
        @Query("range") range: String = "month",
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 30
    ): Response<DriverHistoryResponse>

    @GET("driver/profile")
    suspend fun getDriverProfile(): Response<ApiEnvelope<DriverProfileData>>

    // ==================== CITIZEN ====================

    @GET("citizen/complaints")
    suspend fun getCitizenComplaints(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 30
    ): Response<PaginatedEnvelope<CitizenComplaint>>

    @GET("citizen/complaints/{complaintId}")
    suspend fun getCitizenComplaintDetail(
        @Path("complaintId") complaintId: String
    ): Response<ApiEnvelope<CitizenComplaintWrapper>>

    @Multipart
    @POST("citizen/complaints")
    suspend fun createCitizenComplaint(
        @Part photos: List<MultipartBody.Part>,
        @Part("latitude") latitude: RequestBody,
        @Part("longitude") longitude: RequestBody,
        @Part("wasteCategory") wasteCategory: RequestBody,
        @Part("priority") priority: RequestBody,
        @Part("address") address: RequestBody?,
        @Part("description") description: RequestBody?
    ): Response<ApiEnvelope<CitizenComplaintWrapper>>

    @POST("citizen/complaints/{complaintId}/verify")
    suspend fun verifyCitizenComplaint(
        @Path("complaintId") complaintId: String
    ): Response<ApiEnvelope<CitizenComplaintWrapper>>

    @Multipart
    @POST("citizen/complaints/{complaintId}/dispute")
    suspend fun disputeCitizenComplaint(
        @Path("complaintId") complaintId: String,
        @Part photos: List<MultipartBody.Part>,
        @Part("reason") reason: RequestBody
    ): Response<ApiEnvelope<CitizenComplaintWrapper>>

    @GET("citizen/complaints/notifications")
    suspend fun getCitizenNotifications(): Response<ApiEnvelope<CitizenNotificationsWrapper>>

    @PATCH("citizen/complaints/notifications/{notificationId}/read")
    suspend fun markCitizenNotificationRead(
        @Path("notificationId") notificationId: String
    ): Response<ApiEnvelope<Any>>

    @GET("citizen/leaderboard")
    suspend fun getCitizenLeaderboard(): Response<ApiEnvelope<CitizenLeaderboardData>>

    @POST("citizen/leaderboard/claim")
    suspend fun claimCitizenLeaderboardPrize(
        @Body body: ClaimPrizeRequest
    ): Response<ApiEnvelope<ClaimPrizeResponseData>>

    // ==================== ZONAL OFFICE ====================

    @GET("zonal/overview")
    suspend fun getZonalOverview(): Response<ApiEnvelope<ZonalOverviewWrapper>>

    @GET("zonal/complaints")
    suspend fun getZonalComplaints(
        @Query("status") status: String? = null,
        @Query("unallocatedOnly") unallocatedOnly: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 30
    ): Response<PaginatedEnvelope<ZonalComplaintSummary>>

    @POST("zonal/complaints/{complaintId}/assign-area")
    suspend fun assignZonalComplaintArea(
        @Path("complaintId") complaintId: String,
        @Body body: AssignAreaRequest
    ): Response<ApiEnvelope<Any>>

    @GET("zonal/areas")
    suspend fun getZonalAreas(): Response<ApiEnvelope<ZonalAreasWrapper>>

    @POST("zonal/areas")
    suspend fun createZonalArea(@Body body: CreateZonalAreaRequest): Response<ApiEnvelope<Any>>

    @GET("zonal/units")
    suspend fun getZonalUnits(): Response<ApiEnvelope<ZonalUnitsWrapper>>

    @GET("zonal/units/resources/available")
    suspend fun getZonalAvailableResources(): Response<ApiEnvelope<ZonalAvailableResourcesData>>

    @POST("zonal/units")
    suspend fun createZonalCollectorUnit(@Body body: RequestBody): Response<ApiEnvelope<Any>>

    @DELETE("zonal/units/{unitId}")
    suspend fun deleteZonalUnit(@Path("unitId") unitId: String): Response<ApiEnvelope<Any>>

    @DELETE("zonal/drivers/{driverId}")
    suspend fun deleteZonalDriver(@Path("driverId") driverId: String): Response<ApiEnvelope<Any>>

    @GET("zonal/tasks")
    suspend fun getZonalTasks(): Response<ApiEnvelope<ZonalTasksWrapper>>

    @GET("zonal/disputes")
    suspend fun getZonalDisputes(): Response<ApiEnvelope<ZonalDisputesWrapper>>

    @POST("zonal/disputes/{complaintId}/adjudicate")
    suspend fun adjudicateZonalDispute(
        @Path("complaintId") complaintId: String,
        @Body body: AdjudicateDisputeRequest
    ): Response<ApiEnvelope<Any>>

    // ==================== SUPER ADMIN ====================

    @GET("admin/dashboard")
    suspend fun getAdminDashboard(): Response<ApiEnvelope<AdminDashboardData>>

    @GET("admin/zones")
    suspend fun getAdminZones(): Response<ApiEnvelope<AdminZonesWrapper>>

    @POST("admin/zones")
    suspend fun createAdminZone(@Body body: RequestBody): Response<ApiEnvelope<Any>>

    @GET("admin/users")
    suspend fun getAdminUsers(
        @Query("role") role: String? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): Response<PaginatedEnvelope<AdminUserItem>>

    @POST("admin/users/office-staff")
    suspend fun createAdminOfficeStaff(@Body body: CreateOfficeStaffRequest): Response<ApiEnvelope<Any>>

    @POST("admin/users/super-admins")
    suspend fun createAdminSuperAdmin(@Body body: CreateSuperAdminRequest): Response<ApiEnvelope<Any>>

    @PATCH("admin/users/{role}/{userId}/status")
    suspend fun updateAdminUserStatus(
        @Path("role") role: String,
        @Path("userId") userId: String,
        @Body body: UserStatusUpdateRequest
    ): Response<ApiEnvelope<Any>>

    @DELETE("admin/users/{role}/{userId}")
    suspend fun deleteAdminUser(
        @Path("role") role: String,
        @Path("userId") userId: String
    ): Response<ApiEnvelope<Any>>

    @GET("admin/complaints")
    suspend fun getAdminComplaints(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 30
    ): Response<PaginatedEnvelope<AdminComplaintItem>>

    @POST("admin/complaints/{complaintId}/intervene")
    suspend fun interveneAdminComplaint(
        @Path("complaintId") complaintId: String,
        @Body body: AdminInterventionRequest
    ): Response<ApiEnvelope<Any>>

    @GET("admin/audit-logs")
    suspend fun getAdminAuditLogs(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 30
    ): Response<PaginatedEnvelope<AdminAuditLogItem>>
}
