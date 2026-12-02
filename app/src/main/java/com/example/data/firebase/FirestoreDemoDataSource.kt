package com.example.data.firebase

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.*
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

@Keep
@IgnoreExtraProperties
data class DemoStaffCredentialDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val accessCode: String = "",
    val displayName: String = "",
    val role: String = "",
    val zoneCode: String = "",
    val zonalOfficeName: String = "",
    val unitCode: String? = null,
    val vehicleReg: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DemoCollectorTaskDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val complaintNumber: String = "",
    val priority: String = "medium",
    val wasteCategory: String = "mixed",
    val address: String = "",
    val description: String = "",
    val status: String = "assigned",
    val latitude: Double = 12.9716,
    val longitude: Double = 77.5946,
    val citizenName: String = "",
    val collectionAreaName: String = "",
    val completionNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DemoZonalCaseDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val complaintNumber: String = "",
    val status: String = "pending",
    val priority: String = "medium",
    val wasteCategory: String = "mixed",
    val address: String = "",
    val citizenName: String = "",
    val collectionAreaId: String? = null,
    val collectionAreaName: String? = null,
    val assignedUnitName: String? = null,
    val disputeReason: String? = null,
    val officerNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DemoZonalUnitDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val unitCode: String = "",
    val unitName: String = "",
    val driverName: String = "",
    val dutyStatus: String = "off_duty",
    val vehicleReg: String = "",
    val activeTaskCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreDemoDataSource(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: error("Sign in with Google first to unlock your Firebase demo database.")

    private fun handleFirestoreError(
        exception: Throwable,
        operationType: OperationType,
        path: String?
    ): String {
        val causes = generateSequence(exception) { it.cause }
        val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
            ?: causes.firstOrNull { it !is CancellationException }
            ?: exception

        val currentUser = auth.currentUser
        val providerInfoList = currentUser?.providerData?.map { provider ->
            JSONObject().apply {
                put("providerId", provider.providerId)
                put("email", provider.email)
            }
        } ?: emptyList()

        val authInfoJson = JSONObject().apply {
            put("userId", currentUser?.uid)
            put("email", currentUser?.email)
            put("emailVerified", currentUser?.isEmailVerified)
            put("tenantId", currentUser?.tenantId)
            put("providerInfo", JSONArray(providerInfoList))
        }

        val errorInfoJson = JSONObject().apply {
            put("error", rootError.message ?: rootError.toString())
            put("operationType", operationType.value)
            put("path", path)
            put("authInfo", authInfoJson)
        }

        val jsonString = errorInfoJson.toString()
        Log.e("FirestoreError", "Firestore Error: $jsonString")
        return rootError.localizedMessage ?: "Firestore request failed"
    }

    /**
     * Seeds Collector & Zonal Office demo credential records + Bengaluru sample tasks, cases,
     * and fleet units inside the authenticated user's Firestore workspace (/users/{uid}/...)
     * if they do not already exist.
     */
    suspend fun ensureDemoWorkspaceSeeded(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)

            val existingAccounts = userDoc.collection("demo_accounts").get().awaitResult()
            val existingIds = existingAccounts.documents.map { it.id }.toSet()

            val batch = db.batch()
            var writeCount = 0

            if (COLLECTOR_DOC_ID !in existingIds) {
                val collectorPayload = mapOf(
                    "userId" to uid,
                    "email" to COLLECTOR_DEMO_EMAIL,
                    "accessCode" to COLLECTOR_DEMO_PASSWORD,
                    "displayName" to "Ramesh Kumar",
                    "role" to "driver",
                    "zoneCode" to "BLR-SOUTH",
                    "zonalOfficeName" to "Koramangala Zonal Office",
                    "unitCode" to "KA-01-G-402",
                    "vehicleReg" to "KA-01-G-4021",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc.collection("demo_accounts").document(COLLECTOR_DOC_ID), collectorPayload)
                writeCount++
            }

            if (ZONAL_DOC_ID !in existingIds) {
                val zonalPayload = mapOf(
                    "userId" to uid,
                    "email" to ZONAL_DEMO_EMAIL,
                    "accessCode" to ZONAL_DEMO_PASSWORD,
                    "displayName" to "Priya Nair",
                    "role" to "manager",
                    "zoneCode" to "BLR-SOUTH",
                    "zonalOfficeName" to "Koramangala Zonal Office",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc.collection("demo_accounts").document(ZONAL_DOC_ID), zonalPayload)
                writeCount++
            }

            val existingTasks = userDoc.collection("demo_collector_tasks").get().awaitResult()
            if (existingTasks.isEmpty) {
                val seedTasks = listOf(
                    "task_104" to mapOf(
                        "userId" to uid,
                        "complaintNumber" to "BLR-2026-104",
                        "priority" to "high",
                        "wasteCategory" to "mixed",
                        "address" to "80 Feet Road, Near Sony World Signal, Koramangala 4th Block",
                        "description" to "Overflowing roadside collection point blocking pedestrian walkway.",
                        "status" to "assigned",
                        "latitude" to 12.9352,
                        "longitude" to 77.6245,
                        "citizenName" to "Ananya Rao",
                        "collectionAreaName" to "Koramangala Ward 151",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "task_108" to mapOf(
                        "userId" to uid,
                        "complaintNumber" to "BLR-2026-108",
                        "priority" to "medium",
                        "wasteCategory" to "organic",
                        "address" to "27th Main Road, HSR Layout Sector 1, Bengaluru",
                        "description" to "Wet market leaf and vegetable waste pile requiring tipper pickup.",
                        "status" to "assigned",
                        "latitude" to 12.9121,
                        "longitude" to 77.6446,
                        "citizenName" to "Karthik Shetty",
                        "collectionAreaName" to "HSR Sector 1",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "task_101" to mapOf(
                        "userId" to uid,
                        "complaintNumber" to "BLR-2026-101",
                        "priority" to "low",
                        "wasteCategory" to "recyclable",
                        "address" to "16th Main Rd, BTM 2nd Stage, Bengaluru",
                        "description" to "Dry cardboard and packaging cleared and weighed.",
                        "status" to "completed",
                        "latitude" to 12.9166,
                        "longitude" to 77.6101,
                        "citizenName" to "Deepak Gowda",
                        "collectionAreaName" to "BTM 2nd Stage",
                        "completionNotes" to "Cleared and verified before noon shift",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                seedTasks.forEach { (id, payload) ->
                    batch.set(userDoc.collection("demo_collector_tasks").document(id), payload)
                    writeCount++
                }
            }

            val existingCases = userDoc.collection("demo_zonal_cases").get().awaitResult()
            if (existingCases.isEmpty) {
                val seedCases = listOf(
                    "case_201" to mapOf(
                        "userId" to uid,
                        "complaintNumber" to "BLR-2026-201",
                        "status" to "pending",
                        "priority" to "high",
                        "wasteCategory" to "mixed",
                        "address" to "Outer Ring Road Service Lane, HSR Sector 2",
                        "citizenName" to "Meera Krishnan",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "case_202" to mapOf(
                        "userId" to uid,
                        "complaintNumber" to "BLR-2026-202",
                        "status" to "in_progress",
                        "priority" to "medium",
                        "wasteCategory" to "organic",
                        "address" to "80 Feet Road, Koramangala 4th Block",
                        "citizenName" to "Ananya Rao",
                        "collectionAreaId" to "area_krm_151",
                        "collectionAreaName" to "Koramangala Ward 151",
                        "assignedUnitName" to "South Zone Unit 402",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "case_203" to mapOf(
                        "userId" to uid,
                        "complaintNumber" to "BLR-2026-203",
                        "status" to "disputed",
                        "priority" to "high",
                        "wasteCategory" to "construction",
                        "address" to "29th Main Rd, BTM 2nd Stage",
                        "citizenName" to "Suresh Hegde",
                        "collectionAreaId" to "area_btm_2",
                        "collectionAreaName" to "BTM 2nd Stage",
                        "assignedUnitName" to "South Zone Unit 409",
                        "disputeReason" to "Residual debris remains near storm drain corner.",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                seedCases.forEach { (id, payload) ->
                    batch.set(userDoc.collection("demo_zonal_cases").document(id), payload)
                    writeCount++
                }
            }

            val existingUnits = userDoc.collection("demo_zonal_units").get().awaitResult()
            if (existingUnits.isEmpty) {
                val seedUnits = listOf(
                    "unit_402" to mapOf(
                        "userId" to uid,
                        "unitCode" to "KA-01-G-402",
                        "unitName" to "South Zone Unit 402",
                        "driverName" to "Ramesh Kumar",
                        "dutyStatus" to "off_duty",
                        "vehicleReg" to "KA-01-G-4021",
                        "activeTaskCount" to 2L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "unit_409" to mapOf(
                        "userId" to uid,
                        "unitCode" to "KA-01-G-409",
                        "unitName" to "South Zone Unit 409",
                        "driverName" to "Manjunath B",
                        "dutyStatus" to "on_duty",
                        "vehicleReg" to "KA-01-G-4095",
                        "activeTaskCount" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                seedUnits.forEach { (id, payload) ->
                    batch.set(userDoc.collection("demo_zonal_units").document(id), payload)
                    writeCount++
                }
            }

            if (writeCount > 0) {
                batch.commit().awaitResult()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.WRITE, "users/{uid}/demo_workspace")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    /**
     * Authenticates a demo login against the seeded credential documents in Firestore.
     */
    suspend fun verifyDemoCredential(email: String, password: String): Result<AuthUser> {
        return try {
            val uid = requireUserId()
            ensureDemoWorkspaceSeeded().getOrThrow()

            val path = "users/$uid/demo_accounts"
            val snapshot = db.collection("users").document(uid)
                .collection("demo_accounts")
                .get()
                .awaitResult()

            val accounts = snapshot.toObjects(
                DemoStaffCredentialDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val matched = accounts.firstOrNull {
                it.email.trim().equals(email.trim(), ignoreCase = true)
            }
                ?: return Result.failure(
                    IllegalArgumentException("No Firestore demo account found for ${email.trim()}")
                )

            if (matched.accessCode != password) {
                return Result.failure(
                    IllegalArgumentException("Incorrect demo password for ${matched.email}. Check the demo credential card below.")
                )
            }

            Result.success(
                AuthUser(
                    id = "${uid}_${matched.id}",
                    name = matched.displayName,
                    email = matched.email,
                    role = matched.role,
                    zonalOfficeId = matched.zoneCode,
                    zonalOfficeName = matched.zonalOfficeName,
                    zonalOfficeCode = matched.zoneCode,
                    isActive = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users/{uid}/demo_accounts")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    // ==================== COLLECTOR DEMO OPERATIONS ====================

    suspend fun getDriverDashboard(): Result<DriverDashboardData> {
        return try {
            val uid = requireUserId()
            ensureDemoWorkspaceSeeded().getOrThrow()

            val userRef = db.collection("users").document(uid)
            val unitDoc = userRef.collection("demo_zonal_units").document("unit_402")
                .get().awaitResult()
                .toObject(DemoZonalUnitDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val taskDocs = userRef.collection("demo_collector_tasks")
                .get().awaitResult()
                .toObjects(DemoCollectorTaskDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val activeTasks = taskDocs.filter { it.status != "completed" }
                .sortedBy { it.complaintNumber }
                .map { it.toSummary() }
            val completedCount = taskDocs.count { it.status == "completed" }

            val unitInfo = unitDoc?.let {
                DriverUnitInfo(
                    unitId = it.id,
                    unitCode = it.unitCode,
                    unitName = it.unitName,
                    dutyStatus = it.dutyStatus,
                    isAvailable = it.dutyStatus == "on_duty",
                    vehicle = DriverVehicleInfo(
                        registrationNumber = it.vehicleReg,
                        vehicleType = "Auto Tipper (Demo)"
                    )
                )
            }

            val activeSession = if (unitDoc?.dutyStatus == "on_duty") {
                ActiveSessionInfo(
                    id = "demo_session_402",
                    startedAt = formatTs(unitDoc.updatedAt)
                )
            } else null

            Result.success(
                DriverDashboardData(
                    unit = unitInfo,
                    activeSession = activeSession,
                    currentTask = activeTasks.firstOrNull(),
                    upcomingTasks = activeTasks.drop(1),
                    stats = DriverStats(
                        completedToday = completedCount,
                        pendingCount = activeTasks.size
                    )
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.GET, "users/{uid}/demo_collector_tasks")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun setCollectorDutyStatus(onDuty: Boolean): Result<String> {
        return try {
            val uid = requireUserId()
            ensureDemoWorkspaceSeeded().getOrThrow()
            val status = if (onDuty) "on_duty" else "off_duty"
            db.collection("users").document(uid)
                .collection("demo_zonal_units").document("unit_402")
                .update(
                    mapOf(
                        "dutyStatus" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            Result.success(if (onDuty) "Demo duty started (saved in Firestore)" else "Demo duty ended (saved in Firestore)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, "users/{uid}/demo_zonal_units/unit_402")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun getDriverTaskDetail(taskId: String): Result<DriverTaskDetailData> {
        return try {
            val uid = requireUserId()
            val snap = db.collection("users").document(uid)
                .collection("demo_collector_tasks").document(taskId)
                .get().awaitResult()
            val doc = snap.toObject(DemoCollectorTaskDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Demo task not found"))

            Result.success(doc.toDetail())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.GET, "users/{uid}/demo_collector_tasks/$taskId")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun transitionDriverTask(
        taskId: String,
        nextStatus: String,
        notes: String?
    ): Result<DriverTaskDetailData> {
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to nextStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            notes?.trim()?.takeIf { it.isNotBlank() }?.let { updates["completionNotes"] = it.take(400) }

            val ref = db.collection("users").document(uid)
                .collection("demo_collector_tasks").document(taskId)
            ref.update(updates).awaitResult()

            val updated = ref.get().awaitResult()
                .toObject(DemoCollectorTaskDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Task missing after update"))
            Result.success(updated.toDetail())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, "users/{uid}/demo_collector_tasks/$taskId")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun getDriverHistory(): Result<DriverHistoryResponse> {
        return try {
            val uid = requireUserId()
            val docs = db.collection("users").document(uid)
                .collection("demo_collector_tasks")
                .get().awaitResult()
                .toObjects(DemoCollectorTaskDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.status == "completed" }

            val items = docs.map {
                DriverHistoryItem(
                    id = it.id,
                    complaintNumber = it.complaintNumber,
                    address = it.address,
                    wasteCategory = it.wasteCategory,
                    completedAt = formatTs(it.updatedAt),
                    verificationStatus = "verified"
                )
            }
            Result.success(
                DriverHistoryResponse(
                    success = true,
                    data = items,
                    summary = DriverHistorySummary(total = items.size, verifiedCount = items.size)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users/{uid}/demo_collector_tasks")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun getDriverProfile(): Result<DriverProfileData> {
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val account = userRef.collection("demo_accounts").document(COLLECTOR_DOC_ID)
                .get().awaitResult()
                .toObject(DemoStaffCredentialDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val unit = userRef.collection("demo_zonal_units").document("unit_402")
                .get().awaitResult()
                .toObject(DemoZonalUnitDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val completed = userRef.collection("demo_collector_tasks")
                .get().awaitResult()
                .toObjects(DemoCollectorTaskDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .count { it.status == "completed" }

            Result.success(
                DriverProfileData(
                    driver = DriverProfileInfo(
                        id = "${uid}_$COLLECTOR_DOC_ID",
                        name = account?.displayName ?: "Ramesh Kumar",
                        phone = "+91 98450 11402",
                        email = account?.email ?: COLLECTOR_DEMO_EMAIL,
                        licenseNumber = "KA01-2021-049821",
                        rating = 4.9,
                        totalCollections = 142 + completed,
                        thisMonthCollections = 24 + completed,
                        incentivePoints = 480
                    ),
                    unit = DriverProfileUnit(
                        unitCode = unit?.unitCode ?: "KA-01-G-402",
                        unitName = unit?.unitName ?: "South Zone Unit 402",
                        vehicle = DriverVehicleInfo(
                            registrationNumber = unit?.vehicleReg ?: "KA-01-G-4021",
                            vehicleType = "Auto Tipper (Demo)"
                        ),
                        areas = listOf(
                            DriverAreaChip("area_krm_151", "Koramangala Ward 151", "KRM-151"),
                            DriverAreaChip("area_hsr_1", "HSR Sector 1", "HSR-01")
                        )
                    ),
                    activeSession = if (unit?.dutyStatus == "on_duty") {
                        ActiveSessionInfo("demo_session_402", formatTs(unit.updatedAt))
                    } else null,
                    shift = DriverShiftInfo("Morning Shift", "06:30 AM", "02:30 PM")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.GET, "users/{uid}/demo_accounts/$COLLECTOR_DOC_ID")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    // ==================== ZONAL OFFICE DEMO OPERATIONS ====================

    suspend fun getZonalOverview(): Result<ZonalOverviewStats> {
        return try {
            val uid = requireUserId()
            ensureDemoWorkspaceSeeded().getOrThrow()
            val userRef = db.collection("users").document(uid)
            val cases = userRef.collection("demo_zonal_cases").get().awaitResult()
                .toObjects(DemoZonalCaseDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val units = userRef.collection("demo_zonal_units").get().awaitResult()
                .toObjects(DemoZonalUnitDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            Result.success(
                ZonalOverviewStats(
                    totalComplaints = cases.size,
                    pendingComplaints = cases.count { it.status == "pending" || it.status == "reopened" },
                    inProgressComplaints = cases.count { it.status == "assigned" || it.status == "in_progress" },
                    completedComplaints = cases.count { it.status == "verified" || it.status == "closed" },
                    disputedComplaints = cases.count { it.status == "disputed" },
                    unallocatedComplaints = cases.count { it.collectionAreaId.isNullOrBlank() },
                    activeCollectorUnits = units.size,
                    availableCollectorUnits = units.count { it.dutyStatus == "on_duty" },
                    onDutyCollectorUnits = units.count { it.dutyStatus == "on_duty" || it.dutyStatus == "busy" },
                    overdueTasks = 0
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users/{uid}/demo_zonal_cases")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun getZonalComplaints(unallocatedOnly: Boolean): Result<List<ZonalComplaintSummary>> {
        return try {
            val uid = requireUserId()
            val docs = db.collection("users").document(uid)
                .collection("demo_zonal_cases").get().awaitResult()
                .toObjects(DemoZonalCaseDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val filtered = if (unallocatedOnly) docs.filter { it.collectionAreaId.isNullOrBlank() } else docs
            Result.success(
                filtered.sortedBy { it.complaintNumber }.map {
                    ZonalComplaintSummary(
                        id = it.id,
                        complaintNumber = it.complaintNumber,
                        citizenName = it.citizenName,
                        citizenEmail = "citizen@nammanagara.in",
                        address = it.address,
                        collectionAreaId = it.collectionAreaId,
                        collectionAreaName = it.collectionAreaName,
                        wasteCategory = it.wasteCategory,
                        priority = it.priority,
                        status = it.status,
                        requiresGeographicAllocation = it.collectionAreaId.isNullOrBlank(),
                        assignedUnitName = it.assignedUnitName,
                        createdAt = formatTs(it.createdAt)
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users/{uid}/demo_zonal_cases")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    fun getZonalAreas(): List<ZonalCollectionArea> = DEMO_ZONAL_AREAS

    suspend fun assignZonalComplaintArea(caseId: String, areaId: String): Result<String> {
        return try {
            val uid = requireUserId()
            val area = DEMO_ZONAL_AREAS.firstOrNull { it.id == areaId }
                ?: return Result.failure(IllegalArgumentException("Unknown collection area"))
            db.collection("users").document(uid)
                .collection("demo_zonal_cases").document(caseId)
                .update(
                    mapOf(
                        "status" to "assigned",
                        "collectionAreaId" to area.id,
                        "collectionAreaName" to area.name,
                        "assignedUnitName" to "South Zone Unit 402",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            Result.success("Assigned case to ${area.name} (saved in Firestore)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, "users/{uid}/demo_zonal_cases/$caseId")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun getZonalUnits(): Result<List<ZonalCollectorUnit>> {
        return try {
            val uid = requireUserId()
            val docs = db.collection("users").document(uid)
                .collection("demo_zonal_units").get().awaitResult()
                .toObjects(DemoZonalUnitDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                docs.map {
                    ZonalCollectorUnit(
                        id = it.id,
                        unitCode = it.unitCode,
                        name = it.unitName,
                        dutyStatus = it.dutyStatus,
                        isAvailable = it.dutyStatus == "on_duty",
                        isActive = true,
                        driver = ZonalUnitDriverRef(
                            id = it.id,
                            name = it.driverName,
                            phone = "+91 98450 11402",
                            rating = 4.9,
                            totalCollections = 142
                        ),
                        vehicle = ZonalUnitVehicleRef(
                            id = it.id,
                            registrationNumber = it.vehicleReg,
                            vehicleType = "Auto Tipper"
                        ),
                        pendingTasks = it.activeTaskCount.toInt(),
                        completedTasks = 14
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users/{uid}/demo_zonal_units")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun getZonalTasks(): Result<List<ZonalTaskItem>> {
        return try {
            val uid = requireUserId()
            val docs = db.collection("users").document(uid)
                .collection("demo_collector_tasks").get().awaitResult()
                .toObjects(DemoCollectorTaskDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                docs.map {
                    ZonalTaskItem(
                        id = it.id,
                        complaintId = it.id,
                        complaintNumber = it.complaintNumber,
                        wasteCategory = it.wasteCategory,
                        priority = it.priority,
                        status = it.status,
                        address = it.address,
                        collectionAreaName = it.collectionAreaName,
                        unitCode = "KA-01-G-402",
                        unitName = "South Zone Unit 402",
                        driverName = "Ramesh Kumar",
                        vehicleReg = "KA-01-G-4021",
                        createdAt = formatTs(it.createdAt)
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users/{uid}/demo_collector_tasks")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun getZonalDisputes(): Result<List<ZonalDisputeItem>> {
        return try {
            val uid = requireUserId()
            val docs = db.collection("users").document(uid)
                .collection("demo_zonal_cases").get().awaitResult()
                .toObjects(DemoZonalCaseDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.status == "disputed" }
            Result.success(
                docs.map {
                    ZonalDisputeItem(
                        complaintId = it.id,
                        complaintNumber = it.complaintNumber,
                        status = it.status,
                        wasteCategory = it.wasteCategory,
                        address = it.address,
                        citizenName = it.citizenName,
                        disputeReason = it.disputeReason,
                        officerNotes = it.officerNotes,
                        createdAt = formatTs(it.createdAt)
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users/{uid}/demo_zonal_cases")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun adjudicateZonalDispute(
        caseId: String,
        decision: String,
        officerNotes: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val nextStatus = when (decision) {
                "accept_completion" -> "verified"
                "reopen" -> "reopened"
                else -> "in_progress"
            }
            db.collection("users").document(uid)
                .collection("demo_zonal_cases").document(caseId)
                .update(
                    mapOf(
                        "status" to nextStatus,
                        "officerNotes" to officerNotes.trim().take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            Result.success("Dispute marked $nextStatus in Firestore")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, "users/{uid}/demo_zonal_cases/$caseId")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    private fun DemoCollectorTaskDoc.toSummary() = DriverTaskSummary(
        id = id,
        complaintId = id,
        complaintNumber = complaintNumber,
        priority = priority,
        wasteCategory = wasteCategory,
        address = address,
        description = description,
        status = status,
        latitude = latitude,
        longitude = longitude,
        distanceKm = 1.4,
        estimatedMinutes = 8,
        citizenName = citizenName,
        collectionAreaName = collectionAreaName
    )

    private fun DemoCollectorTaskDoc.toDetail() = DriverTaskDetailData(
        id = id,
        complaintId = id,
        complaintNumber = complaintNumber,
        priority = priority,
        wasteCategory = wasteCategory,
        address = address,
        description = description,
        status = status,
        latitude = latitude,
        longitude = longitude,
        citizenName = citizenName,
        collectionAreaName = collectionAreaName,
        timeline = listOf(
            TaskTimelineItem(
                status = status,
                notes = completionNotes ?: "Live Firestore demo record",
                changedAt = formatTs(updatedAt ?: createdAt)
            )
        )
    )

    private fun formatTs(ts: Timestamp?): String {
        val date = ts?.toDate() ?: return "Just now"
        return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(date)
    }

    companion object {
        const val COLLECTOR_DOC_ID = "collector_demo"
        const val ZONAL_DOC_ID = "zonal_demo"

        const val COLLECTOR_DEMO_EMAIL = "collector.demo@nammanagara.gov.in"
        const val COLLECTOR_DEMO_PASSWORD = "Collector@2026"

        const val ZONAL_DEMO_EMAIL = "zonal.demo@nammanagara.gov.in"
        const val ZONAL_DEMO_PASSWORD = "Zonal@2026"

        fun isDemoEmail(email: String): Boolean {
            val normalized = email.trim().lowercase(Locale.ROOT)
            return normalized == COLLECTOR_DEMO_EMAIL || normalized == ZONAL_DEMO_EMAIL
        }

        private val DEMO_ZONAL_AREAS = listOf(
            ZonalCollectionArea("area_krm_151", "Koramangala Ward 151", "KRM-151", "151", true),
            ZonalCollectionArea("area_hsr_2", "HSR Sector 2", "HSR-02", "174", true),
            ZonalCollectionArea("area_btm_2", "BTM 2nd Stage", "BTM-02", "176", true)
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
