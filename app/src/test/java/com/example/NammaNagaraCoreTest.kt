package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.NammaNagaraDatabase
import com.example.data.local.OfflineActionEntity
import com.example.data.model.AvailableDriverOption
import com.example.data.model.AvailableVehicleOption
import com.example.data.model.RoleWorkspace
import com.example.data.model.ZonalAvailableResourcesData
import com.example.data.network.PhotoUrlResolver
import com.example.ui.screens.collector.computeRemainingSeconds
import com.example.ui.screens.collector.formatCountdownHms
import com.example.ui.screens.collector.parseIsoDeadlineMillis
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NammaNagaraCoreTest {

    @Test
    fun photoUrlResolver_preservesFullApiPathWithoutDoubleNesting() {
        val resolved = PhotoUrlResolver.resolve(
            serverBaseUrl = "http://10.10.19.150:5000/",
            rawPhotoPath = "/api/v1/driver/tasks/task-123/photos/proof.jpg",
            fallbackEndpointPrefix = "/api/v1/driver/tasks/task-123/photos"
        )
        assertEquals(
            "http://10.10.19.150:5000/api/v1/driver/tasks/task-123/photos/proof.jpg",
            resolved
        )
    }

    @Test
    fun photoUrlResolver_handlesBareFilenameWithPrefix() {
        val resolved = PhotoUrlResolver.resolve(
            serverBaseUrl = "https://api.nammanagara.in/api/v1",
            rawPhotoPath = "garbage photo.jpg",
            fallbackEndpointPrefix = "/api/v1/citizen/complaints/c-99/photos"
        )
        assertEquals(
            "https://api.nammanagara.in/api/v1/citizen/complaints/c-99/photos/garbage%20photo.jpg",
            resolved
        )
    }

    @Test
    fun roleWorkspace_strictlyIsolatesFourRoles() {
        assertEquals(RoleWorkspace.CITIZEN, RoleWorkspace.fromBackendRole("citizen"))
        assertEquals(RoleWorkspace.COLLECTOR, RoleWorkspace.fromBackendRole("driver"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("manager"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("supervisor"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("operator"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("verifier"))
        assertEquals(RoleWorkspace.ZONAL_OFFICE, RoleWorkspace.fromBackendRole("office_staff"))
        assertEquals(RoleWorkspace.SUPER_ADMIN, RoleWorkspace.fromBackendRole("super_admin"))
        assertNull(RoleWorkspace.fromBackendRole("guest"))
    }

    @Test
    fun timeAttackCountdown_formatsAndComputesRemainingSafely() {
        assertEquals("00:00:00", formatCountdownHms(-10L))
        assertEquals("00:01:05", formatCountdownHms(65L))
        assertEquals("01:01:01", formatCountdownHms(3661L))

        val parsed = parseIsoDeadlineMillis("2026-12-01T12:30:00.000Z")
        assertNotNull(parsed)
        assertNull(parseIsoDeadlineMillis("not-a-timestamp"))

        val remaining = computeRemainingSeconds(
            deadlineAt = null,
            fallbackRemainingSeconds = 120,
            fetchedAtMs = 10_000L,
            nowMs = 35_000L
        )
        assertEquals(95L, remaining)

        val clamped = computeRemainingSeconds(
            deadlineAt = null,
            fallbackRemainingSeconds = 10,
            fetchedAtMs = 10_000L,
            nowMs = 50_000L
        )
        assertEquals(0L, clamped)
    }

    @Test
    fun zonalAvailableResources_supportsBothDriversAndAvailableDriversKeys() {
        val primary = ZonalAvailableResourcesData(
            drivers = listOf(AvailableDriverOption(id = "d1", name = "Ravi")),
            vehicles = listOf(AvailableVehicleOption(id = "v1", registrationNumber = "KA-01-AA-1111"))
        )
        assertEquals("d1", primary.resolvedDrivers.single().id)
        assertEquals("v1", primary.resolvedVehicles.single().id)

        val fallback = ZonalAvailableResourcesData(
            availableDrivers = listOf(AvailableDriverOption(id = "d2", name = "Manju")),
            availableVehicles = listOf(AvailableVehicleOption(id = "v2", registrationNumber = "KA-01-BB-2222"))
        )
        assertEquals("d2", fallback.resolvedDrivers.single().id)
        assertEquals("v2", fallback.resolvedVehicles.single().id)
    }

    @Test
    fun offlineQueueDao_deduplicatesAndPreservesFifoOrder() = runTest {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NammaNagaraDatabase::class.java
        ).allowMainThreadQueries().build()

        val dao = db.offlineActionDao()
        dao.upsertAction(
            OfflineActionEntity(
                type = "location",
                dedupeKey = "loc_100",
                latitude = 12.9716,
                longitude = 77.5946,
                createdAtMs = 1000L
            )
        )
        // Same dedupeKey replaces instead of duplicating
        dao.upsertAction(
            OfflineActionEntity(
                type = "location",
                dedupeKey = "loc_100",
                latitude = 12.9720,
                longitude = 77.5950,
                createdAtMs = 1500L
            )
        )
        dao.upsertAction(
            OfflineActionEntity(
                type = "task_status",
                dedupeKey = "task_1_en_route",
                targetId = "1",
                status = "en_route",
                createdAtMs = 2000L
            )
        )

        val queued = dao.getPendingActions()
        assertEquals(2, queued.size)
        assertEquals("loc_100", queued[0].dedupeKey)
        assertEquals(12.9720, queued[0].latitude ?: 0.0, 0.0001)
        assertEquals("task_1_en_route", queued[1].dedupeKey)

        db.close()
    }
}
