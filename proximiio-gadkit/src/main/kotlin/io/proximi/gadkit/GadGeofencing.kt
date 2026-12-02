package io.proximi.gadkit

import io.proximi.sdk.ProximiioConfiguration
import kotlin.time.DurationUnit

/**
 * This configuration with the geofence values of [settings]: [GadSettings.geofenceExitDelay] (5 s),
 * [GadSettings.geofenceCircleExitTolerance] and [GadSettings.geofencePolygonExitToleranceMeters] (both 0
 * for GAD). Every other value stays as it is. [ProximiMap] starts its SDK with it; a host app with
 * [ProximiMapView] runs on its own SDK and passes its configuration through it:
 *
 * ```kotlin
 * val configuration = ProximiioConfiguration.relayOnly(token = token).withGadGeofencing()
 * ```
 *
 * iOS `ProximiioConfiguration.withGADGeofencing(_:)` (1.82.0).
 */
public fun ProximiioConfiguration.withGadGeofencing(settings: GadSettings = GadSettings.STANDARD): ProximiioConfiguration = copy(
    geofenceExitDelay = settings.geofenceExitDelay.toDouble(DurationUnit.SECONDS),
    geofenceCircleExitTolerance = settings.geofenceCircleExitTolerance,
    geofencePolygonExitToleranceMeters = settings.geofencePolygonExitToleranceMeters,
)
