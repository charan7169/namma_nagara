package com.example

import com.example.data.local.PRODUCTION_API_BASE_URL
import com.example.data.local.PRODUCTION_SOCKET_URL
import com.example.data.local.defaultServerUrl
import com.example.data.local.isLegacyLocalServerUrl
import com.example.data.local.resolveProductionServerUrl
import com.example.data.model.AvailableDriverOption
import com.example.data.model.AvailableVehicleOption
import com.example.data.model.CitizenLeaderboardData
import com.example.data.model.ClaimPrizeRequest
import com.example.data.model.CreateCollectorUnitRequest
import com.example.data.model.DriverTaskDetailData
import com.example.data.model.DriverTaskSummary
import com.example.data.model.GoogleAuthRequest
import com.example.data.model.RoleWorkspace
import com.example.data.model.StaffLoginRequest
import com.example.data.model.TaskTimeAttack
import com.example.data.model.ZonalAvailableResourcesData
import com.example.data.network.ApiClientProvider
import com.example.data.network.PhotoUrlResolver
import com.example.data.repository.RepoResult
import com.example.data.repository.buildGoogleAuthTokenCandidates
import com.example.data.repository.sanitizeEmailForAuth
import com.example.ui.components.NOMINATIM_USER_AGENT
import com.example.ui.components.buildNominatimSearchUrl
import com.example.ui.components.parseDirectCoordinates
import com.example.ui.components.parseNominatimJson
import com.example.ui.screens.collector.computeRemainingSeconds
import com.example.ui.screens.collector.formatCountdownHms
import com.example.ui.screens.collector.parseIsoDeadlineMillis
import com.example.ui.screens.collector.resolveTimeAttackDisplaySeconds
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pure JVM unit tests (no Robolectric artifact download needed) validating
 * role isolation, countdown calculations, photo URL normalization, and payload models.
 */
class NammaNagaraPureUnitTest {

    @Test
    fun roleWorkspace_isolatesAllFourRolesAndZonalAliases() {
        assertEquals(RoleWorkspace.CITIZEN, RoleWorkspace.fromBackendRole("citizen"))
        assertEquals(RoleWorkspace.COLLECTOR, RoleWorkspace.fromBackendRole("driver"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("manager"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("supervisor"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("operator"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("verifier"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("office_staff"))
        assertEquals(RoleWorkspace.SUPER_ADMIN, RoleWorkspace.fromBackendRole("super_admin"))
        assertNull(RoleWorkspace.fromBackendRole("unknown"))

        assertEquals(true, RoleWorkspace.isStaffRole("super_admin"))
        assertEquals(true, RoleWorkspace.isStaffRole("manager"))
        assertEquals(true, RoleWorkspace.isStaffRole("operator"))
        assertEquals(true, RoleWorkspace.isStaffRole("verifier"))
        assertEquals(true, RoleWorkspace.isStaffRole("driver"))
        assertFalse(RoleWorkspace.isStaffRole("citizen"))
        assertFalse(RoleWorkspace.isStaffRole("unknown"))
    }

    @Test
    fun timeAttackCountdown_formatsHmsAndComputesRemainingSeconds() {
        assertEquals("00:00:00", formatCountdownHms(-5L))
        assertEquals("00:00:00", formatCountdownHms(0L))
        assertEquals("00:01:05", formatCountdownHms(65L))
        assertEquals("01:01:01", formatCountdownHms(3661L))

        val parsedZ = parseIsoDeadlineMillis("2026-12-01T12:30:00.000Z")
        assertNotNull(parsedZ)
        assertNull(parseIsoDeadlineMillis("invalid"))

        val remaining = computeRemainingSeconds(
            deadlineAt = null,
            fallbackRemainingSeconds = 300,
            fetchedAtMs = 1_000L,
            nowMs = 61_000L
        )
        assertEquals(240L, remaining)

        val clamped = computeRemainingSeconds(
            deadlineAt = null,
            fallbackRemainingSeconds = 10,
            fetchedAtMs = 1_000L,
            nowMs = 25_000L
        )
        assertEquals(0L, clamped)

        // Queued upcoming task with timerPaused = true must keep full target duration without ticking down
        val pausedTask = TaskTimeAttack(
            tier = "medium",
            targetMinutes = 45,
            targetSeconds = 2700,
            remainingSeconds = 2700,
            potentialBonusPoints = 30,
            timerPaused = true
        )
        assertEquals(
            2700L,
            resolveTimeAttackDisplaySeconds(pausedTask, fetchedAtMs = 1_000L, nowMs = 600_000L)
        )

        // Active task with timerPaused = false ticks down normally
        val activeTask = pausedTask.copy(timerPaused = false)
        assertEquals(
            2640L,
            resolveTimeAttackDisplaySeconds(activeTask, fetchedAtMs = 1_000L, nowMs = 61_000L)
        )
    }

    @Test
    fun createCollectorUnitRequest_defaultsEmptyAreaIdsForAutoAssign() {
        val autoAssigned = CreateCollectorUnitRequest(
            unitCode = "CU-BLR-02",
            name = "Indiranagar Unit 02"
        )
        assertEquals(emptyList<String>(), autoAssigned.areaIds)

        val explicitAreas = CreateCollectorUnitRequest(
            unitCode = "CU-BLR-03",
            name = "Koramangala Unit 03",
            areaIds = listOf("area-1", "area-2")
        )
        assertEquals(2, explicitAreas.areaIds.size)
        assertEquals("area-1", explicitAreas.areaIds.first())
    }

    @Test
    fun photoUrlResolver_andZonalResources_workConsistently() {
        assertEquals(
            "http://10.10.19.150:5000/api/v1/driver/tasks/t1/photos/pic.jpg",
            PhotoUrlResolver.resolve(
                serverBaseUrl = "http://10.10.19.150:5000",
                rawPhotoPath = "/api/v1/driver/tasks/t1/photos/pic.jpg",
                fallbackEndpointPrefix = "/api/v1/driver/tasks/t1/photos"
            )
        )

        val res = ZonalAvailableResourcesData(
            availableDrivers = listOf(AvailableDriverOption(id = "d1", name = "Ravi")),
            availableVehicles = listOf(AvailableVehicleOption(id = "v1", registrationNumber = "KA-01-AA-1111"))
        )
        assertEquals("d1", res.resolvedDrivers.single().id)
        assertEquals("v1", res.resolvedVehicles.single().id)
    }

    @Test
    fun nominatimSearch_buildsUnrestrictedIndiaUrlAndParsesKolar() {
        val url = buildNominatimSearchUrl("Kolar")
        assertEquals(
            "https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&limit=8&countrycodes=in&q=Kolar",
            url
        )
        assertFalse(url.contains("Bengaluru", ignoreCase = true))
        assertFalse(url.contains("bounded=1", ignoreCase = true))
        assertFalse(url.contains("viewbox", ignoreCase = true))
        assertEquals("NammaNagaraAndroid/1.0", NOMINATIM_USER_AGENT)

        val multiWordUrl = buildNominatimSearchUrl("Kolar Gold Fields")
        assertEquals(
            "https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&limit=8&countrycodes=in&q=Kolar%20Gold%20Fields",
            multiWordUrl
        )

        val json = """
            [
              {"display_name":"Kolar, Kolar taluku, Kolar, Karnataka, India","lat":"13.1362","lon":"78.1291"}
            ]
        """.trimIndent()
        val parsed = parseNominatimJson(json)
        assertEquals(1, parsed.size)
        assertEquals("Kolar, Kolar taluku, Kolar, Karnataka, India", parsed[0].displayName)
        assertEquals(13.1362, parsed[0].latitude, 0.0001)
        assertEquals(78.1291, parsed[0].longitude, 0.0001)

        assertEquals(emptyList<Any>(), parseNominatimJson("[]"))

        val coords = parseDirectCoordinates("13.1362, 78.1291")
        assertNotNull(coords)
        assertEquals(13.1362, coords!!.first, 0.0001)
        assertEquals(78.1291, coords.second, 0.0001)
        assertNull(parseDirectCoordinates("Kolar"))
    }

    @Test
    fun staffLoginRequest_sanitizesEmailAndSerializesExactJsonBody() {
        val clean = sanitizeEmailForAuth(" \u00A0admin@nammanagara.in\u200B  ")
        assertEquals("admin@nammanagara.in", clean)

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(StaffLoginRequest::class.java)
        val json = adapter.toJson(StaffLoginRequest(email = clean, password = "AdminPassword@123"))
        assertEquals("""{"email":"admin@nammanagara.in","password":"AdminPassword@123"}""", json)
    }

    @Test
    fun productionServerUrl_defaultsToRenderAndAutoMigratesAllCloudflareTunnels() {
        assertEquals("https://namma-nagara-api.onrender.com", PRODUCTION_API_BASE_URL)
        assertEquals("https://namma-nagara-api.onrender.com", PRODUCTION_SOCKET_URL)
        assertEquals("https://namma-nagara-api.onrender.com", defaultServerUrl())
        assertEquals(PRODUCTION_API_BASE_URL, resolveProductionServerUrl(null))
        assertEquals(PRODUCTION_API_BASE_URL, resolveProductionServerUrl(""))
        assertEquals(PRODUCTION_API_BASE_URL, resolveProductionServerUrl("http://10.10.19.150:5000"))
        assertEquals(PRODUCTION_API_BASE_URL, resolveProductionServerUrl("http://10.0.2.2:5000/api/v1"))
        assertEquals(PRODUCTION_API_BASE_URL, resolveProductionServerUrl("http://localhost:5000"))
        assertEquals(PRODUCTION_API_BASE_URL, resolveProductionServerUrl("http://192.168.1.42:5000"))
        assertEquals(
            PRODUCTION_API_BASE_URL,
            resolveProductionServerUrl("https://reasoning-mark-miss-photographer.trycloudflare.com")
        )
        assertEquals(
            PRODUCTION_API_BASE_URL,
            resolveProductionServerUrl("https://cartridge-destiny-taken-tail.trycloudflare.com")
        )
        assertEquals(
            PRODUCTION_API_BASE_URL,
            resolveProductionServerUrl("https://starring-guided-albert-processes.trycloudflare.com")
        )
        assertEquals(
            PRODUCTION_API_BASE_URL,
            resolveProductionServerUrl("https://any-other-local-tunnel.trycloudflare.com/")
        )

        assertFalse(isLegacyLocalServerUrl(PRODUCTION_API_BASE_URL))
        assertEquals(
            "https://staging-namma.example.com",
            resolveProductionServerUrl("https://staging-namma.example.com/")
        )
    }

    @Test
    fun http400PhotoVerification_preservesExactServerMessageAndStatusCode() {
        val citizenRejectionJson =
            """{"success":false,"message":"AI photo verification failed: no garbage or waste detected in the uploaded photo. Please retake a clear photo showing the trash."}"""
        val driverRejectionJson =
            """{"success":false,"message":"AI photo verification failed: trash is still visible at the location. Please finish cleaning and upload a fresh photo."}"""

        assertEquals(
            "AI photo verification failed: no garbage or waste detected in the uploaded photo. Please retake a clear photo showing the trash.",
            ApiClientProvider.parseErrorMessageFromBody(citizenRejectionJson, 400)
        )
        assertEquals(
            "AI photo verification failed: trash is still visible at the location. Please finish cleaning and upload a fresh photo.",
            ApiClientProvider.parseErrorMessageFromBody(driverRejectionJson, 400)
        )
        assertEquals(
            "Request failed (HTTP 400).",
            ApiClientProvider.parseErrorMessageFromBody(null, 400)
        )

        val repoErr = RepoResult.Error(
            message = "AI photo verification failed: no garbage detected.",
            httpCode = 400
        )
        assertEquals(400, repoErr.httpCode)
        assertEquals("AI photo verification failed: no garbage detected.", repoErr.message)
    }

    @Test
    fun driverTaskModels_parseCollaboratorCountAndUnitCodes() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val summaryAdapter = moshi.adapter(DriverTaskSummary::class.java)
        val detailAdapter = moshi.adapter(DriverTaskDetailData::class.java)

        val collabJson = """
            {
              "id": "task-1",
              "complaintId": "comp-1",
              "complaintNumber": "NN-2026-0091",
              "priority": "urgent",
              "wasteCategory": "construction",
              "status": "assigned",
              "collaboratorCount": 2,
              "collaboratorUnitCodes": ["CU-BLR-01", "CU-BLR-04"]
            }
        """.trimIndent()

        val summary = summaryAdapter.fromJson(collabJson)
        assertNotNull(summary)
        assertEquals(2, summary!!.collaboratorCount)
        assertEquals(listOf("CU-BLR-01", "CU-BLR-04"), summary.collaboratorUnitCodes)

        val detail = detailAdapter.fromJson(collabJson)
        assertNotNull(detail)
        assertEquals(2, detail!!.collaboratorCount)
        assertEquals(listOf("CU-BLR-01", "CU-BLR-04"), detail.collaboratorUnitCodes)

        val singleJson = """{"id":"task-2","complaintNumber":"NN-2026-0092"}"""
        val singleSummary = summaryAdapter.fromJson(singleJson)
        assertEquals(1, singleSummary!!.collaboratorCount)
        assertEquals(emptyList<String>(), singleSummary.collaboratorUnitCodes)
    }

    @Test
    fun citizenGoogleAuth_buildsOrderedTokenCandidatesAndSerializesPayload() {
        assertEquals(
            listOf("google-jwt", "firebase-jwt"),
            buildGoogleAuthTokenCandidates("google-jwt", "firebase-jwt")
        )
        assertEquals(
            listOf("firebase-jwt"),
            buildGoogleAuthTokenCandidates("   ", "firebase-jwt")
        )
        assertEquals(
            listOf("same-jwt"),
            buildGoogleAuthTokenCandidates("same-jwt", "same-jwt")
        )
        assertEquals(
            emptyList<String>(),
            buildGoogleAuthTokenCandidates(null, "")
        )

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(GoogleAuthRequest::class.java)
        val json = adapter.toJson(GoogleAuthRequest(idToken = "tok-123"))
        assertEquals("""{"idToken":"tok-123","credential":"tok-123"}""", json)
    }

    @Test
    fun citizenLeaderboard_parsesSortedRanksCurrentUserAndPrizeClaim() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(CitizenLeaderboardData::class.java)
        val json = """
            {
              "month": "2026-11",
              "currentUserRank": 2,
              "rankings": [
                {"rank": 3, "citizenId": "c3", "name": "Kiran"},
                {"rank": 1, "citizenId": "c1", "name": "Ananya"},
                {"rank": 2, "citizenId": "c2", "name": "Rohan"}
              ],
              "claimableReward": {
                "rewardMonth": "2026-11",
                "prizeAmount": 1000,
                "rank": 1
              }
            }
        """.trimIndent()

        val parsed = adapter.fromJson(json)
        assertNotNull(parsed)
        val sorted = parsed!!.resolvedEntries(currentUserId = "c2")
        assertEquals(listOf(1, 2, 3), sorted.map { it.rank })
        assertEquals(listOf("Ananya", "Rohan", "Kiran"), sorted.map { it.name })
        assertEquals(true, sorted[1].isCurrentUser)
        assertEquals(2, parsed.resolvedCurrentUserRank(currentUserId = "c2"))
        assertEquals("2026-11", parsed.claimableReward?.rewardMonth)
        assertEquals("1000", parsed.claimableReward?.formattedPrizeAmount())

        val claimAdapter = moshi.adapter(ClaimPrizeRequest::class.java)
        val claimJson = claimAdapter.toJson(
            ClaimPrizeRequest(rewardMonth = "2026-11", payoutDetails = "ananya@okicici")
        )
        assertEquals("""{"rewardMonth":"2026-11","payoutDetails":"ananya@okicici"}""", claimJson)
    }
}
