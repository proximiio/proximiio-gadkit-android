package io.proximi.gadkit

import io.proximi.sdk.ProximiioConfiguration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Metis K-59 and T-2011: a host with `ProximiMapView` sets GAD's geofence values on its own SDK. */
class GadGeofencingTest {
    private val host = ProximiioConfiguration.relayOnly(token = "token").copy(withholdsPositionsInPrivacyZones = true)

    @Test
    fun withoutTheHelperTheHostKeepsTheSdkBand() {
        assertEquals(0.2, host.geofenceCircleExitTolerance)
        assertEquals(2.0, host.geofencePolygonExitToleranceMeters)
    }

    @Test
    fun theHelperSetsGadsGeofenceValues() {
        val configuration = host.withGadGeofencing()
        assertEquals(0.0, configuration.geofenceCircleExitTolerance)
        assertEquals(0.0, configuration.geofencePolygonExitToleranceMeters)
        assertEquals(5.0, configuration.geofenceExitDelay)
    }

    @Test
    fun theHelperKeepsEveryOtherValue() {
        val configuration = host.withGadGeofencing()
        assertTrue(configuration.withholdsPositionsInPrivacyZones)
        assertEquals(host.copy(geofenceExitDelay = 5.0, geofenceCircleExitTolerance = 0.0, geofencePolygonExitToleranceMeters = 0.0), configuration)
    }

    @Test
    fun theHelperTakesTheValuesOfTheSettings() {
        val settings = GadSettings(geofenceExitDelay = 3.seconds, geofenceCircleExitTolerance = 0.1, geofencePolygonExitToleranceMeters = 1.0)
        val configuration = host.withGadGeofencing(settings)
        assertEquals(3.0, configuration.geofenceExitDelay)
        assertEquals(0.1, configuration.geofenceCircleExitTolerance)
        assertEquals(1.0, configuration.geofencePolygonExitToleranceMeters)
    }
}
