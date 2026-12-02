package io.proximi.gadkit

import io.proximi.sdk.core.model.BarrierConfiguration
import io.proximi.sdk.service.ProximiioServiceOptions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration

/** Port of guggenheim-ios `AppEnvironmentTests.theSDKReportsVisitorsToTheConfiguredHostOnly`. */
class VenueServiceConfigurationTest {
    private val backend = GadConfiguration(
        apiBaseUrl = "https://api.proximi.fi",
        applicationToken = "token",
        relayApiBaseUrl = "https://relay-api-sandbox.proximi.fi",
        relayApiAppToken = "relay-token",
    )

    @Test
    fun theSDKReportsVisitorsToTheConfiguredHostOnly() {
        val configuration = VenueService.configuration(backend, ProximiioServiceOptions())
        assertTrue(configuration.visitorReportingEnabled)
        // Each geofence enter and exit is sent at once (iOS 0.5.0).
        assertFalse(configuration.eventBatching)
        assertEquals("api.proximi.fi", configuration.apiBaseURL.host)
        assertTrue(configuration.fallbackAPIBaseURLs.isEmpty())
    }

    @Test
    fun theSDKReportsAGeofenceExitAfterTheSettingsDelay() {
        assertEquals(5.0, VenueService.configuration(backend, ProximiioServiceOptions()).geofenceExitDelay)
        val noDelay = backend.copy(settings = GadSettings(geofenceExitDelay = Duration.ZERO))
        assertEquals(0.0, VenueService.configuration(noDelay, ProximiioServiceOptions()).geofenceExitDelay)
    }

    /** Metis K-59 (Annina and DCT, 2026-12-02): no geofence exit band for GAD; the exit delay stays 5 s. */
    @Test
    fun theGeofenceExitBandFollowsTheSettings() {
        val gad = VenueService.configuration(backend, ProximiioServiceOptions())
        assertEquals(0.0, gad.geofenceCircleExitTolerance)
        assertEquals(0.0, gad.geofencePolygonExitToleranceMeters)
        assertEquals(5.0, gad.geofenceExitDelay)
        val band = backend.copy(settings = GadSettings(geofenceCircleExitTolerance = 0.2, geofencePolygonExitToleranceMeters = 2.0))
        val configuration = VenueService.configuration(band, ProximiioServiceOptions())
        assertEquals(0.2, configuration.geofenceCircleExitTolerance)
        assertEquals(2.0, configuration.geofencePolygonExitToleranceMeters)
    }

    /** iOS 1.79.0: the library keeps the revalidation; a host with a verified audit feed turns it off. */
    @Test
    fun theFeatureRevalidationFollowsTheSettings() {
        assertTrue(GadSettings.STANDARD.revalidatesFeatures)
        assertTrue(VenueService.configuration(backend, ProximiioServiceOptions()).revalidatesFeatures)
        val trusted = backend.copy(settings = GadSettings(revalidatesFeatures = false))
        assertFalse(VenueService.configuration(trusted, ProximiioServiceOptions()).revalidatesFeatures)
    }

    @Test
    fun theSDKWithholdsPositionsInAPrivacyZone() {
        assertTrue(VenueService.configuration(backend, ProximiioServiceOptions()).withholdsPositionsInPrivacyZones)
    }

    @Test
    fun aPrivacyZoneExitComesAfterItsOwnDelay() {
        assertEquals(1.0, VenueService.configuration(backend, ProximiioServiceOptions()).privacyZoneExitDelay)
        val geofenceDelay = backend.copy(settings = GadSettings(privacyZoneExitDelay = null))
        assertNull(VenueService.configuration(geofenceDelay, ProximiioServiceOptions()).privacyZoneExitDelay)
    }

    /** Port of iOS `GADSettingsTests` (1.39.0): the settings' barriers reach the SDK. */
    @Test
    fun thePositionBarriersOfTheSettingsReachTheSDK() {
        val standard = VenueService.configuration(backend, ProximiioServiceOptions())
        assertEquals(BarrierConfiguration(), standard.positioning.barriers)
        assertTrue(standard.positioning.barriers.isEnabled)
        // The relay-only positioning stays: no beacon scanning on the phone.
        assertFalse(standard.positioning.iBeaconScanningEnabled)
        val barriers = BarrierConfiguration(isEnabled = false, maxWalkingSpeed = 3.0, wallMargin = 0.2)
        val changed = backend.copy(settings = GadSettings(positionBarriers = barriers))
        assertEquals(barriers, VenueService.configuration(changed, ProximiioServiceOptions()).positioning.barriers)
    }

    @Test
    fun aRelayApiURLWithoutAHostIsRejected() {
        assertFailsWith<IllegalArgumentException> { backend.copy(relayApiBaseUrl = "https://") }
    }

    @Test
    fun theTokensAreNotInTheDescription() {
        assertTrue("token" !in backend.toString())
        assertEquals(listOf("token", "relay-token"), backend.secrets)
    }
}
