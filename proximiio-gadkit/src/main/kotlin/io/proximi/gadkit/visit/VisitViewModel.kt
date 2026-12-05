package io.proximi.gadkit.visit

import io.proximi.gadkit.map.VenueGlyphs
import io.proximi.gadkit.map.VenueTitles
import io.proximi.gadkit.map.venueFeatures
import io.proximi.gadkit.map.VenueCone
import io.proximi.gadkit.map.galleryDestinations
import io.proximi.gadkit.UiText
import io.proximi.gadkit.ArtworkVisitCause
import io.proximi.gadkit.map.VenueLevel
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.proximi.gadkit.FieldLog
import io.proximi.gadkit.MeasurementLog
import io.proximi.gadkit.ui.AppLanguage
import io.proximi.gadkit.Coordinate
import io.proximi.gadkit.map.AmenityKind
import io.proximi.gadkit.map.Gallery
import io.proximi.gadkit.map.GuidanceText
import io.proximi.gadkit.map.JourneyMapContent
import io.proximi.gadkit.map.MapLanguage
import io.proximi.gadkit.map.VenuePlace
import io.proximi.gadkit.map.RouteToStop
import io.proximi.gadkit.wristband.TrackingHealth
import io.proximi.gadkit.visit.Journey
import io.proximi.gadkit.visit.JourneyStop
import io.proximi.gadkit.visit.LocationAmbiguity
import io.proximi.gadkit.visit.StopKind
import io.proximi.gadkit.visit.StopState
import io.proximi.gadkit.visit.VisitActivity
import io.proximi.gadkit.visit.VisitCardState
import io.proximi.gadkit.visit.VisitPlan
import io.proximi.gadkit.DebugLaunch
import io.proximi.gadkit.map.FloorWithoutPositioningGuide
import io.proximi.gadkit.map.JourneyMapLayers
import io.proximi.gadkit.map.LevelChangeMarker
import io.proximi.gadkit.map.MapStyle
import io.proximi.gadkit.map.AccessibleRoutes
import io.proximi.gadkit.map.RouteAccessibility
import io.proximi.gadkit.map.gadIcon
import io.proximi.gadkit.map.toCore
import io.proximi.gadkit.VenueService
import io.proximi.gadkit.map.artworkAreas
import io.proximi.gadkit.map.GalleryDestination
import io.proximi.gadkit.map.PlaceFraming
import io.proximi.gadkit.map.venueGeofences
import io.proximi.sdk.VenueDataKind
import io.proximi.sdk.enteredGeofenceIds
import io.proximi.sdk.lastPosition
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import io.proximi.gadkit.map.galleries
import io.proximi.gadkit.map.levelChangers
import io.proximi.gadkit.map.isArtwork
import io.proximi.gadkit.map.isGallery
import io.proximi.gadkit.map.places
import io.proximi.gadkit.wristband.TrackingMonitor
import io.proximi.gadkit.IncomingJourney
import io.proximi.gadkit.ProximiDestination
import io.proximi.gadkit.ProximiMapView
import io.proximi.gadkit.hasPrompt
import io.proximi.map.core.FloorKey
import io.proximi.map.core.MapCoordinate
import io.proximi.map.core.JourneyDeviationPolicy
import io.proximi.sdk.computeRoute
import io.proximi.sdk.wayfinding.WayfindingRoutingError
import io.proximi.sdk.core.model.ProximiioCoordinate
import io.proximi.gadkit.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.proximi.map.core.RouteGuidance
import io.proximi.sdk.wayfinding.NoRouteReason
import io.proximi.map.core.VenuePosition
import io.proximi.map.core.JourneyEvent
import io.proximi.map.core.Journey as MapJourney
import io.proximi.map.core.JourneyStop as MapJourneyStop
import io.proximi.map.live.JourneyNavigator
import io.proximi.map.live.ProximiioMapSession
import io.proximi.sdk.geofenceEvents
import io.proximi.sdk.geofencing.GeofenceEvent
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import io.proximi.gadkit.map.MapDiagnostics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import io.proximi.map.live.AmenityIcon
import io.proximi.gadkit.map.GalleryFill
import io.proximi.gadkit.map.catalogue
import io.proximi.gadkit.map.AmenityListing
import io.proximi.gadkit.map.AmenityShortcut
import io.proximi.gadkit.map.LevelChangerPlace
import io.proximi.map.kit.MapCameraFollow
import kotlinx.coroutines.flow.collectLatest
import io.proximi.gadkit.GadSettings
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.toJavaDuration

/**
 * State and actions of the journey screen, as the `@State` of iOS `VisitView`. Owned by
 * [VisitHolder] for as long as `VisitScreen` is on screen, so it survives an activity recreation
 * (a language change); [close] when the screen leaves. Main thread only.
 *
 * It owns the map session (the map view attaches to it), the [VisitController], the
 * [TrackingMonitor] (reported as [VisitEvent.TrackingChanged], no alert), the journey map layers
 * and the visit notification.
 *
 * [options] turn the bottom bar, the background, the prompts, the journey logic
 * ([VisitController] `managesProgress`) and the journey notification on. `ProximiMap` uses all of
 * them; `ProximiMapView` none by default. A journey without stops shows the map alone.
 *
 * @param onClose the host app's `onClose` of `VisitScreen` (iOS `onClose`): Back, "Leave the tour"
 *   and the close button of Journey Complete. `null`: no Back and no "Leave the tour here"; Journey
 *   Complete's close button returns to the map.
 * @param onEvent the host app's `onVisitEvent` of `VisitScreen` (iOS `onVisitEvent`).
 * @param persist stores the journey after each change (`VisitController.persist`).
 */
internal class VisitViewModel(
    private val application: Application,
    val venue: VenueService,
    journey: Journey,
    parentScope: CoroutineScope,
    private val debug: DebugLaunch.Options?,
    /** The accessibility needs when the screen opens; [setAccessibility] changes them. */
    accessibility: RouteAccessibility,
    /** Personalised or curated: the stop card, the list and skip follow it. */
    val kind: JourneyKind = JourneyKind.PERSONALISED,
    /** What the screen does beyond drawing the journey. */
    val options: Set<ProximiMapView.Option> = ProximiMapView.Option.ALL,
    /** Map or List when the screen opens. */
    initialMode: VisitMode = VisitMode.MAP,
    private val persist: (Journey?) -> Unit,
    private val onClose: (() -> Unit)?,
    /** The host app's `onVisitEvent` of `VisitScreen`. Called on the main thread. */
    private val onEvent: (VisitEvent) -> Unit = {},
    /** Gets the navigator before the journey starts (`ProximiMapView`'s `onNavigator`). */
    private val onNavigator: ((JourneyNavigator) -> Unit)? = null,
    /** The host app's destination when the screen opens (`ProximiMapView`'s `destination`). */
    destination: ProximiDestination? = null,
    /** Sets the host app's destination back to `null` when the route to it ends. */
    private val onDestinationChange: (ProximiDestination?) -> Unit = {},
    /** The host app's pause when the screen opens (`ProximiMapView`'s `isPaused`). */
    private val isPausedAtStart: Boolean = false,
    /**
     * Sets the host app's pause: `true` on "Add a stop", `false` on "Resume your Journey" and when the
     * detour ends.
     */
    private val onPausedChange: (Boolean) -> Unit = {},
) {
    /** The host app's `isPaused` as last seen or written. */
    private var hostPaused: Boolean = isPausedAtStart

    /** `isPaused` is `true` because of "Add a stop": the host app's `false` resumes the journey as "Resume your Journey" does. */
    private var detourPausesJourney = false

    /** The value the view wrote to `isPaused` last. The [pausedChanged] that follows is not the host app's. */
    private var pausedWrite: Boolean? = null

    /** What the navigator reports, read on each change of its journey. */
    data class Progress(
        val journey: Journey,
        val activeStop: JourneyStop?,
        val hasArrived: Boolean,
        val isFinished: Boolean,
        val isDetour: Boolean,
    )

    private val scope = CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
    private var language = MapLanguage.forAppLanguage(AppLanguage.tag(application.resources.configuration.locales[0]?.language))

    /** The host app's times and distances, read once when the screen opens. */
    val settings = venue.settings

    val session = ProximiioMapSession(venue.sdk, application, MapStyle.options(language, routeMarkers = false, settings = settings))
        .also { MapStyle.useAmenityIcons(it, application, venueIcons = settings.usesVenueAmenityIcons) }
    val controller = VisitController(
        session,
        journey,
        persist,
        scope,
        accessibility,
        amenityIconName = { place ->
            AmenityKind.entries.firstOrNull { it.matches(place) }?.let { application.resources.getResourceEntryName(it.gadIcon.glyph) }
        },
        autoAdvance = debug?.visitAutoAdvance == true,
        keepsOrder = kind.keepsOrder,
        countsOutOfOrder = kind.countsOutOfOrder,
        managesProgress = ProximiMapView.Option.PROGRESS in options,
        deviationPolicy = if (options.hasPrompt(ProximiMapView.Option.OFF_ROUTE_PROMPT)) JourneyDeviationPolicy.ASK_APP else JourneyDeviationPolicy.AUTOMATIC,
        settings = settings,
    )
    val monitor = TrackingMonitor(venue.sdk, scope, settings)
    val layers = JourneyMapLayers()

    /** The lift or stairs view and the map of a floor without positioning. */
    val floorGuide = FloorWithoutPositioningGuide(settings, scope)
    /** The journey notification (iOS Live Activity), with [ProximiMapView.Option.JOURNEY_NOTIFICATION] and stops only. */
    private val notification = if (ProximiMapView.Option.JOURNEY_NOTIFICATION in options && journey.stops.isNotEmpty()) {
        VisitNotification(application, settings.journeyNotificationMinimumInterval.inWholeMilliseconds / 1000.0)
    } else {
        null
    }

    /** The active stop less than [GadSettings.stopNearbyMeters] away, once per stop in this visit. */
    private val stopNearby = StopNearbyDetector(settings.stopNearbyMeters)

    /** The gallery of the active stop within [GadSettings.galleryNearbyMeters] or around the visitor. */
    private val galleryNearby = GalleryNearbyDetector(
        settings.galleryNearbyMeters,
        settings.galleryEntranceAmenityId,
        (settings.otherGalleryNearbySeconds ?: settings.galleryEntryOrderSeconds).inWholeMilliseconds,
    )

    /** Whether the journey has a stop. Without one the screen shows the map alone. */
    val hasStops: Boolean = journey.stops.isNotEmpty()

    var progress by mutableStateOf(readProgress())
        private set
    var guidance by mutableStateOf<RouteGuidance?>(null)
        private set

    /** Why the navigator has no route to a stop, by stop id. */
    private var noRouteReasons by mutableStateOf<Map<String, NoRouteReason>>(emptyMap())

    /**
     * `true` when no route with the visitor's accessibility needs reaches the active stop. The
     * stop keeps its place without a route line; in a personalised journey the visitor can skip it.
     */
    val hasNoAccessibleRoute: Boolean
        get() = progress.activeStop?.let { noRouteReasons[it.id] is NoRouteReason.NoAccessibleRoute } ?: false

    /** Floor level of the visitor's last position. */
    var visitorLevel by mutableStateOf<Double?>(null)
        private set
    private var modeState by mutableStateOf(if (debug?.visitList == true) VisitMode.LIST else initialMode)

    /** Map or List. A change reports [VisitEvent.ModeChanged]. */
    var mode: VisitMode
        get() = modeState
        set(value) {
            if (value == modeState) return
            modeState = value
            onEvent(VisitEvent.ModeChanged(value))
        }

    /** List mode with a journey. Without stops the map shows, whatever [mode] is. */
    val showsList: Boolean get() = mode == VisitMode.LIST && hasStops
    var places by mutableStateOf(emptyList<VenuePlace>())
        private set

    /** [places] and the gallery entrance POIs, for `GalleryNearby` (iOS 1.43.0). */
    private var allPlaces = emptyList<VenuePlace>()
    var galleries by mutableStateOf(emptyList<Gallery>())
        private set

    /** Gallery names by gallery id, for the list's headers ([Gallery.names]). */
    var galleryNames by mutableStateOf(emptyMap<String, String>())
        private set

    /** Name of the geofence (gallery) the visitor is in, from `geofenceEvents()`. */
    var currentGallery by mutableStateOf<String?>(null)
        private set

    /** The gallery the visitor is in, from the gallery polygons. */
    var visitorGallery by mutableStateOf<Gallery?>(null)
        private set

    /** The search shortcuts, from the amenities' `in_search` and `search_order` ([AmenityListing]). */
    var searchShortcuts by mutableStateOf(emptyList<AmenityShortcut>())
        private set

    /**
     * The lift or stairs view at a ride to a floor with positioning, for
     * [GadSettings.levelChangeViewDuration] (PM, Monday "Elevator/Staircase animation", 2026-10-28). A
     * ride to a floor without positioning is the floor guide's.
     */
    var ride by mutableStateOf<FloorWithoutPositioningGuide.Change?>(null)
        private set

    /** The rides whose view showed, so each lift or stairs and floors shows it once. */
    private val shownRides = mutableSetOf<String>()

    /** The ride whose end floor the map shows after the lift or stairs view ([holdFloor]). */
    private var rideFloor: FloorWithoutPositioningGuide.Change? = null

    /** "Rerouting you…": the journey has been routed again for longer than 0.5 s. */
    var showsRerouting by mutableStateOf(false)
        private set

    /**
     * The gallery the leg to the active artwork ends at ([VisitController.galleryAhead]), or `null`
     * when it ends at the artwork.
     */
    var galleryAheadDestination by mutableStateOf<GalleryDestination?>(null)
        private set

    /** The artworks and level changers, which the map draws itself. The gallery a leg leads to first is hidden too. */
    private var hiddenFeatureIds = emptySet<String>()

    /** The galleries of gallery first (`Gallery.destinations`). */
    private var galleryDestinations: List<GalleryDestination> = emptyList()

    /** The shape of each gallery's name label, by the id of the gallery's POI ([GadSettings.shapesGalleryLabelsByType]). */
    private var galleryShapes: Map<String, JourneyMapLayers.GalleryMarker.Shape> = emptyMap()

    /** The lifts and stairs, for the way back from a floor without positioning. */
    private var levelChangerPlaces: List<LevelChangerPlace> = emptyList()

    /** The destination on the floor without positioning, where the way back starts. */
    private var returnOrigin: Coordinate? = null

    /**
     * The POI of the gallery the visitor is in, which the map does not draw (PM, Monday "Navigation
     * to a gallery", 2026-10-26).
     */
    private var visitorGalleryPlaceId: String? = null

    /**
     * The gallery of [galleries] the visitor is in. Its artworks and furniture show; every other
     * gallery has a fill (PM, Monday "Artwork + furniture polygons", 2026-10-29).
     */
    private var visitorGalleryId: String? = null

    /** The last field-log line of the gallery fills. */
    private var galleryFillLine: String? = null

    /** The follow that starts after [GadSettings.startZoomDuration] at [GadSettings.startZoom]. */
    private var startZoomFollow: Job? = null

    /** The camera shows the next stop because the position is not live ([showStopWithoutPosition]). */
    private var showsStopWithoutPosition = false

    /** Galleries the visitor has been in during this visit. */
    /** The amenity icons of the venue data, by amenity id: the gallery icon of the stop card. */
    var amenityIcons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap())
        private set

    /** The stop of "Skip it?". */
    var stopToSkip by mutableStateOf<JourneyStop?>(null)
        private set

    /** The notice after a swipe on an artwork while the journey is paused ([GadSettings.skipsWhilePaused]). */
    var isShowingSkipPaused by mutableStateOf(false)
        private set
    var isConfirmingExit by mutableStateOf(false)
        private set
    /** Journey Complete, once every stop is done or skipped. */
    var isShowingWrapUp by mutableStateOf(false)
    var isShowingAmenities by mutableStateOf(false)

    /** The amenity picked from search, shown on a card before it becomes a detour. */
    var selectedAmenity by mutableStateOf<VenuePlace?>(null)

    /** The host app's latest destination. */
    private var requestedDestination: ProximiDestination? = destination

    /** A destination the screen routes to: the id the host app gave and the place's feature id. */
    private data class RoutedDestination(val requested: String, val placeId: String)

    /** The destination the screen routes to. */
    private var routedDestination: RoutedDestination? = null

    /** The places are loaded and the journey started: a destination can be routed to. */
    private var isReady = false

    /** The amenity routed to from search on a map without a journey (no navigator). */
    var routedAmenity by mutableStateOf<VenuePlace?>(null)
        private set

    /** Why there is no route to [routedAmenity] (a string resource), or `null`. */
    var amenityRouteError by mutableStateOf<Int?>(null)
        private set

    /** EC04d: the soft prompt for an uncertain position near the active stop. */
    var lowConfidenceStop by mutableStateOf<JourneyStop?>(null)
        private set

    /**
     * The time of the visitor's last answer per prompt kind. A kind is not shown again for
     * [GadSettings.locationQuestionQuietPeriod].
     */
    private val answeredAmbiguity = mutableMapOf<String, Instant>()
    private var isClosed = false

    /** The visit card state (iOS `VisitCard.state`). */
    val cardState: VisitCardState
        get() = VisitCardState.make(progress.activeStop, progress.hasArrived, progress.isFinished, visitorLevel)

    /**
     * The gallery the card names instead of the artwork (DAILY-CALL R2; PM, Monday "Navigation to a
     * gallery"): while the leg ends at the gallery of the active artwork. A curated tour has none.
     */
    val galleryAhead: Gallery?
        get() = galleryAheadDestination?.gallery

    /** The place of the active stop while the card's title names it: the card shows its AR and audio badges. */
    val namedArtwork: VenuePlace?
        get() {
            val stop = progress.activeStop ?: return null
            val namesStop = when (cardState) {
                is VisitCardState.Walking -> floorGuide.isActive || galleryAhead == null
                is VisitCardState.AtStop -> true
                else -> floorGuide.isActive
            }
            return if (namesStop) places.firstOrNull { it.id == (stop.poiId ?: stop.id) } else null
        }

    /** The visitor's gallery for the card's caption ("GALLERY · …"), in either kind of journey (iOS 1.5.0). */
    val cardVisitorGallery: Gallery?
        get() = visitorGallery

    /** Display number of the active stop. */
    val activeStopNumber: Int?
        get() = progress.activeStop?.let { VisitPlan.numbers(progress.journey)[it.id] }

    init {
        // Before `controller.start` below: the host app's collectors get the journey's first events.
        onNavigator?.invoke(controller.navigator)
        applyStopMarkers()
        controller.onArtworkArrived = { stop -> onEvent(VisitEvent.ArtworkArrived(stop.toCore())) }
        controller.onArtworkVisited = { stop, cause ->
            onEvent(VisitEvent.ArtworkVisited(stop.toCore(), cause))
            // The events of host apps written before 1.41.0.
            when (cause) {
                ArtworkVisitCause.OUT_OF_ORDER -> onEvent(VisitEvent.ArtworkVisitedOutOfOrder(stop.toCore()))
                ArtworkVisitCause.APP -> Unit
                else -> onEvent(VisitEvent.ArtworkReached(stop.toCore()))
            }
        }
        floorGuide.onEnter = { change ->
            // Under the Map / List toggle, beside the map buttons, above the stop card.
            val density = application.resources.displayMetrics.density
            FloorWithoutPositioningGuide.show(change, session, FloorWithoutPositioningGuide.insets(density, top = 100, left = 40, bottom = 220, right = 90))
            onEvent(VisitEvent.FloorWithoutPositioningEntered(change.level))
        }
        floorGuide.onLeave = { change ->
            session.followMyFloor()
            recentre(withHeading = true, reason = "floor without positioning left")
            onEvent(VisitEvent.FloorWithoutPositioningLeft(change.level))
        }
        // `ArtworkVisited` reaches the host app before `NextStop` and `JourneyFinished`, and a step
        // that orders the stops again gives one `NextStop` ([LegEventGate], iOS 1.61.0).
        val gate = LegEventGate()
        controller.onLegEventsReleased = {
            for (event in gate.release()) {
                FieldLog.log("journey event handed on after the visit: $event")
                onEvent(VisitEvent.Journey(event))
            }
        }
        scope.launch {
            controller.navigator.events.collect { received ->
                // The navigator walks to an artwork visited out of order for a moment.
                if (received is JourneyEvent.LegChanged && received.to.id == controller.passingStopId.value) return@collect
                if (controller.isPaused.value && isRouteDeviation(received)) return@collect
                val event = gate.receive(received, isHolding = controller.holdsLegEvents).firstOrNull() ?: return@collect
                onEvent(VisitEvent.Journey(event))
                if (event is JourneyEvent.DetourEnded && routedDestination?.placeId == (event.stop.poiId ?: event.stop.id)) clearDestination()
                // A second "Add a stop" ends the first detour and starts another.
                if (event is JourneyEvent.DetourEnded && detourPausesJourney && controller.navigator.detourStop == null) {
                    detourPausesJourney = false
                    setPaused(controller.isPaused.value)
                }
            }
        }
        scope.launch {
            controller.navigator.noRouteReasons.collect {
                noRouteReasons = it
                updateNotification()
            }
        }
        monitor.start()
        // No tracking or wristband alerts: the host app handles the wristband states (PM 2026-10-15).
        scope.launch { monitor.health.drop(1).collect { onEvent(VisitEvent.TrackingChanged(it)) } }
        // A grey dot while a privacy zone holds it (`MapStyle.heldPosition`).
        scope.launch { monitor.health.collect(::applyPositionStyle) }
        // The position is live again after an old one or a silent wristband (iOS 1.35.0). A first
        // position is the "first position" of `VisitContent`.
        scope.launch {
            // Live at the previous value; `null` without a position.
            var previous: Boolean? = null
            combine(monitor.health, session.position) { health, position -> position?.let { isLive(health, ageOf(it), settings) } }
                .collect { live ->
                    if (live == true && previous == false) positionBecameLive()
                    previous = live
                }
        }
        scope.launch { MapDiagnostics.follow(session, "journey", scope) }
        scope.launch { followAgainAfterIdle() }
        scope.launch { floorGuide.phase.drop(1).collect(::floorGuidePhaseChanged) }
        scope.launch { snapshotFlow { visitorGallery?.id }.distinctUntilChanged().collect { applyFollowZoom() } }
        scope.launch {
            // "Rerouting you…" after 0.5 s of routing; hidden when the routing ends (PM, Monday
            // "Rerouting calculation view", 2026-10-26).
            controller.isRerouting.collectLatest { isRerouting ->
                if (!isRerouting) {
                    showsRerouting = false
                    return@collectLatest
                }
                delay(REROUTING_DELAY_MILLIS)
                showsRerouting = true
            }
        }
        scope.launch {
            placeCameraAtLastPosition()
            loadVenue()
            refreshMapLayers()
            // A journey without stops shows the map alone; the navigator would report it finished.
            if (hasStops) {
                if (isPausedAtStart) controller.pause()
                controller.start()
                // A journey stored or matched in another language (iOS 1.31.3).
                controller.retitle(places, language)
                // A visitor who opens the journey inside the first artwork's geofence.
                checkArrival()
            }
            isReady = true
            destinationChanged(requestedDestination)
            if (!hasStops) return@launch
            // Starts the heading-up follow at `MapOptions.recentreZoom` once the journey is drawn and
            // the camera takes commands (PM review 2026-10-12: the map did not turn until "Centre on
            // me"; PM item 13273799998: the map stayed at world scale). A recentre before the camera
            // is ready is lost. Without a live position the camera shows the next stop (iOS 1.35.0);
            // the first live position shows the visitor.
            session.isCameraReady.first { it }
            if (hasLivePosition) {
                showVisitorThenFollow(withHeading = true, reason = "journey started")
            } else {
                showStopWithoutPosition(reason = "journey started")
            }
        }
        scope.launch {
            val navigator = controller.navigator
            combine(navigator.journey, navigator.guidance) { _, guidance -> guidance }.collect { guidance ->
                val wasFinished = progress.isFinished
                val activeBefore = progress.activeStop?.id
                progress = readProgress()
                this@VisitViewModel.guidance = guidance
                val position = session.position.value
                floorGuide.update(
                    position?.let { Coordinate(it.coordinate.latitude, it.coordinate.longitude) },
                    position?.floor?.level,
                    levelChangeMarkers,
                    destinationId = navigator.detourStop?.id ?: navigator.activeStop?.id,
                )
                if (progress.activeStop?.id != activeBefore) checkArrival()
                if (progress.isFinished && !wasFinished && ProximiMapView.Option.JOURNEY_COMPLETE in options) isShowingWrapUp = true
                controller.save()
                refreshMapLayers()
                applyStopMarkers()
                refreshConnector()
                refreshLevelChanger()
                updateNotification()
                reportStopNearby(session.position.value, navigator.activeStop, guidance)
                controller.checkLegDeviation(guidance, floorGuide.isActive)
                controller.checkGalleryRoute(guidance, floorGuide.isActive)
                controller.checkNearestArtworkInGallery(guidance, floorGuide.isActive)
                controller.checkOpenAreaOrder(guidance, floorGuide.isActive)
            }
        }
        // A resumed journey reports the gallery ahead again (PM, Monday "Sending entered geofences &
        // approaching gallery at start", 2026-11-10).
        scope.launch {
            controller.isPaused.drop(1).collect { paused ->
                if (paused) return@collect
                galleryNearby.reset()
                reportGalleryNearby(session.position.value)
            }
        }
        scope.launch {
            session.position.collect { position ->
                if (position == null) return@collect
                controller.positionArrived(Coordinate(position.coordinate.latitude, position.coordinate.longitude))
                reportStopNearby(position, controller.navigator.activeStop, controller.navigator.guidance.value)
                if (visitorLevel != position.floor?.level) {
                    visitorLevel = position.floor?.level
                    updateNotification()
                }
                visitorGallery = visitorGallery(position, visitorGallery?.id)
                // The map publishes guidance only on a leg with a route, so the arrival is checked on
                // the position (field test 2026-10-19).
                updateVisitorGallery(position)
                releaseRideFloor(position)
                floorGuide.positionReceived(position.timestampMillis)
                checkArrival()
                checkRide(position)
                controller.checkCloserArtwork()
                controller.checkGalleryEntry()
                controller.checkWrongFloor(floorGuide.isActive)
            }
        }
        scope.launch {
            controller.galleryAhead.collect { gallery ->
                galleryAheadDestination = gallery
                galleryAheadChanged(gallery)
            }
        }
        scope.launch {
            // The amenity picked in the menu while its card or route is on screen.
            snapshotFlow { selectedAmenity ?: routedAmenity }.distinctUntilChanged().drop(1).collect(::showAmenity)
        }
        scope.launch {
            // The venue data changed on the backend: places, galleries and level changers again; the
            // open journey takes changed POIs, a stop whose POI was deleted is skipped, and changed
            // features route the legs again.
            venue.data.version.drop(1).collect {
                val routeNetworkChanged = VenueDataKind.features in venue.data.changedKinds
                loadVenue()
                refreshMapLayers()
                for (stop in controller.venueChanged(places, galleries, routeNetworkChanged)) onEvent(VisitEvent.StopPlaceDeleted(stop))
            }
        }
        scope.launch {
            session.selectedFloor.collect {
                refreshMapLayers()
                refreshConnector()
                refreshLevelChanger()
            }
        }
        scope.launch {
            val events = venue.sdk.geofenceEvents()
            // The stream does not repeat the geofences entered before it started.
            controller.enteredGeofenceIds = venue.sdk.enteredGeofenceIds()
            // Field log: the SDK's own set, at the start and after each event that changed it (iOS
            // 1.86.0, Metis T-2034).
            val geofenceNames: Map<String, String?> =
                if (FieldLog.isEnabled) venue.data.geofences().reversed().associate { it.id to it.name } else emptyMap()
            val insideLog = GeofenceInsideLog()
            insideLog.lineIfChanged(controller.enteredGeofenceIds, geofenceNames)?.let { FieldLog.log(it) }
            checkArrival()
            events.collect { event ->
                when (event) {
                    is GeofenceEvent.Entered -> controller.enteredGeofenceIds += event.geofence.id
                    is GeofenceEvent.Exited -> controller.enteredGeofenceIds -= event.geofence.id
                    else -> Unit
                }
                if (FieldLog.isEnabled) insideLog.lineIfChanged(venue.sdk.enteredGeofenceIds(), geofenceNames)?.let { FieldLog.log(it) }
                // Only gallery geofences set the current gallery; the artwork geofences inside them do not.
                when {
                    event is GeofenceEvent.Entered && event.geofence.isGallery -> {
                        val geofence = event.geofence
                        currentGallery = geofence.name
                    }
                    event is GeofenceEvent.Exited && event.geofence.isGallery ->
                        if (currentGallery == event.geofence.name) currentGallery = null
                    // The exit event does not move the journey (iOS 1.41.0): the distance does
                    // ([VisitController.checkArtworkGeofences]).
                    event is GeofenceEvent.Entered && event.geofence.isArtwork ->
                        controller.artworkGeofenceEntered(event.geofence.remoteId)
                }
            }
        }
        if (FieldLog.isEnabled) logGuidance()
        // Ambiguity is checked every AMBIGUITY_INTERVAL_MILLIS (4 s), not on every position.
        scope.launch {
            while (true) {
                delay(AMBIGUITY_INTERVAL_MILLIS)
                evaluateAmbiguity()
            }
        }
    }

    /**
     * Arrival at an artwork, out of order and gallery first. On a floor without positioning the fixes
     * come from the floor the visitor left, so nothing is checked.
     */
    private fun checkArrival() {
        if (floorGuide.isActive) return
        controller.checkArtworkGeofences()
        controller.checkGalleryFirst()
    }

    /**
     * Reports `StopNearby` once per stop. At a reached artwork the guidance is the leg to the next stop,
     * so the distance is the straight line.
     */
    private fun reportStopNearby(position: VenuePosition?, stop: MapJourneyStop?, guidance: RouteGuidance?) {
        val legGuidance = guidance.takeUnless { controller.navigator.hasArrived }
        stopNearby.update(position, stop, legGuidance)?.let { onEvent(VisitEvent.StopNearby(it.toCore())) }
        reportGalleryNearby(position)
    }

    /**
     * Reports `GalleryNearby` for the gallery of the active stop. A paused journey and a detour report
     * none; the resume reports the gallery again ([GalleryNearbyDetector.reset]).
     */
    private fun reportGalleryNearby(position: VenuePosition?) {
        if (controller.isPaused.value || controller.navigator.detourStop != null) return
        val openStops = controller.navigator.journey.value.stops.filter { it.kind != MapJourneyStop.Kind.DETOUR && it.state == MapJourneyStop.State.PENDING }
        galleryNearby.update(position, controller.navigator.activeStop, allPlaces, galleryDestinations, openStops)
            ?.let { onEvent(VisitEvent.GalleryNearby(it.toCore())) }
    }

    /** The host app's journey after a change, applied to the open screen ([VisitController.apply]). */
    fun apply(incoming: IncomingJourney) {
        scope.launch { controller.apply(incoming.journey) }
    }

    /** The accessible routes button. `VisitScreen` routes the leg again with the new needs. */
    fun setAccessibleRoutes(isOn: Boolean) {
        AccessibleRoutes.set(application, isOn)
        onEvent(VisitEvent.AccessibleRoutesChanged(isOn))
    }

    /** The host app changed the accessibility needs: the leg on screen is routed again. */
    fun setAccessibility(accessibility: RouteAccessibility) {
        this.accessibility = accessibility
        scope.launch { controller.setAccessibility(accessibility) }
    }

    private var accessibility = accessibility

    /** The app language changed: map labels and place titles follow it. */
    /**
     * Shows the lift or stairs view for [GadSettings.levelChangeViewDuration] when the visitor reaches
     * the lift or stairs of the route's next level change, once per lift or stairs and floors. A ride
     * to a floor without positioning is the floor guide's ([FloorWithoutPositioningGuide]).
     */
    private fun checkRide(position: VenuePosition) {
        if (ride != null || floorGuide.isActive) return
        val change = FloorWithoutPositioningGuide.reachedRide(
            Coordinate(position.coordinate.latitude, position.coordinate.longitude), position.floor?.level, levelChangeMarkers, settings,
        ) ?: return
        if (change.level in settings.levelsWithoutPositioning) return
        if (!shownRides.add("${change.coordinate.latitude},${change.coordinate.longitude},${change.from},${change.level}")) return
        FieldLog.log("ride: at the ${change.featureType} to L${change.level}")
        ride = change
        scope.launch {
            delay(settings.levelChangeViewDuration)
            if (ride == change) dismissRide()
        }
    }

    /** A tap on the lift or stairs view, or its time is over. */
    fun dismissRide() {
        val shown = ride ?: return
        ride = null
        holdFloor(shown)
    }

    /**
     * After the lift or stairs view the map shows the floor the ride ends on, and keeps it while the
     * visitor's fixes are still on the ride's floor near the lift or stairs (PM, Monday
     * "Elevator/Staircase animation", 2026-10-28). The lifts and stairs are privacy zones: during the
     * ride the dot is hidden.
     */
    private fun holdFloor(change: FloorWithoutPositioningGuide.Change) {
        rideFloor = change
        session.select(FloorKey(change.level.toDouble()))
        FieldLog.log("ride: map shows L${change.level} until a fix off L${change.from} or ${settings.rideFloorHoldMeters.roundToInt()} m from the ${change.featureType}")
    }

    /** Follows the visitor's floor again after [holdFloor] on a fix that ends it. */
    private fun releaseRideFloor(position: VenuePosition) {
        val change = rideFloor ?: return
        val here = Coordinate(position.coordinate.latitude, position.coordinate.longitude)
        if (!FloorWithoutPositioningGuide.releasesRideFloor(change, here, position.floor?.level, settings.rideFloorHoldMeters)) return
        rideFloor = null
        FieldLog.log("ride: map follows the visitor again, fix on L${position.floor?.level?.roundToInt() ?: "?"}")
        session.followMyFloor()
    }

    /** A grey dot while a privacy zone holds it (`MapStyle.heldPosition`). */
    private fun applyPositionStyle(health: TrackingHealth) {
        val position = MapStyle.options(language, routeMarkers = false, settings = settings).position
        val style = if (health == TrackingHealth.PRIVACY_ZONE) MapStyle.heldPosition(position) else position
        if (session.options.position != style) session.options = session.options.copy(position = style)
    }

    /**
     * The zoom of "Centre on me" and of the follow: [GadSettings.galleryFollowZoom] inside a gallery,
     * else [GadSettings.followZoom] (operator, K-39, 2026-11-19; iOS 1.56.0). A camera that follows the
     * visitor, with or without the heading, zooms to it; one the visitor moved stays.
     */
    private fun applyFollowZoom() {
        val zoom = followZoom(inGallery = visitorGallery != null, kind = kind, settings = settings)
        if (session.options.recentreZoom == zoom) return
        session.options = session.options.copy(recentreZoom = zoom)
        if (session.cameraMode.value != MapCameraFollow.Mode.FREE && !floorGuide.isActive) {
            FieldLog.log("follow zoom $zoom · in a gallery ${visitorGallery?.name ?: "-"}")
            session.recentre(zoom = zoom)
        }
    }

    fun setLanguage(appLanguage: String?) {
        val language = MapLanguage.forAppLanguage(appLanguage)
        if (language == this.language) return
        this.language = language
        notification?.language = language
        session.options = session.options.copy(language = language)
        scope.launch {
            loadVenue()
            refreshMapLayers()
            // The open journey's stops take the titles in the new language (iOS 1.31.3).
            if (isReady && hasStops) controller.retitle(places, language)
        }
    }

    private suspend fun loadVenue() {
        allPlaces = venue.places(language)
        places = VenuePlace.withoutGalleryEntrances(allPlaces, settings.galleryEntranceAmenityId)
        val amenities = venue.catalogue()
        val icons = withContext(Dispatchers.Default) {
            amenities.mapNotNull { amenity -> amenity.icon?.let(AmenityIcon::rasterImage)?.let { amenity.id to it } }.toMap()
        }
        amenityIcons = icons.mapValues { it.value.asImageBitmap() }
        val levelChangers = venue.levelChangers()
        // The glyphs of the amenity kinds from the venue data (iOS 1.68.0).
        val usedAmenities = (allPlaces.mapNotNull { it.amenityId } + levelChangers.mapNotNull { it.amenityId }).toSet()
        // The names of the amenity kinds from the venue data (iOS 1.70.0).
        VenueTitles.update(amenities, usedAmenities, settings.usesVenueAmenityTitles, settings.venueDataLanguage)
        if (VenueGlyphs.update(amenities, usedAmenities, icons, settings.usesVenueAmenityIcons)) layers.kindGlyphsChanged()
        searchShortcuts = AmenityListing.search(amenities).searchShortcuts(places, amenities, amenityIcons, language)
        controller.artworkRemoteIds = buildMap { places.forEach { place -> place.remoteId?.let { putIfAbsent(place.id, it) } } }
        controller.artworkAreas = venue.artworkAreas()
        // The journey map shows artworks only as the numbered stop markers. Amenities, galleries
        // and level changers stay (PM review 2026-10-12). [layers] draws the level changers on
        // every floor they serve.
        layers.updateLevelChangers(levelChangers, LevelChangerPlace.amenityIcons(amenities, icons))
        layers.updateCones(VenueCone.all(venue.venueFeatures()))
        levelChangerPlaces = levelChangers
        hiddenFeatureIds = (places.filter { it.isArtwork }.map { it.id } + levelChangers.map { it.id }).toSet() +
            VenuePlace.galleryEntranceIds(allPlaces, settings.galleryEntranceAmenityId)
        val destinations = venue.galleryDestinations(places)
        galleryDestinations = destinations.values.toList()
        val amenityTitles = amenities.mapNotNull { amenity -> amenity.title?.let { amenity.id to it } }.toMap()
        galleryShapes = galleryLabelShapes(galleryDestinations, allPlaces, amenityTitles)
        val untyped = galleryDestinations.filter { it.placeId !in galleryShapes }.map { it.gallery.name }.sorted()
        if (untyped.isNotEmpty()) FieldLog.log("gallery labels: no type, drawn as a pill · ${untyped.joinToString()}")
        val rectangles = galleryDestinations.filter { galleryShapes[it.placeId] == JourneyMapLayers.GalleryMarker.Shape.RECTANGLE }
            .map { it.gallery.name }.sorted()
        FieldLog.log("gallery labels: rectangle (thematic) · ${rectangles.joinToString()}")
        applyHiddenFeatures()
        controller.setGalleryFirst(kind.guidesToGalleryFirst, places, destinations)
        galleries = venue.galleries(language)
        galleryNames = Gallery.names(places)
        if (FieldLog.isEnabled) {
            FieldLog.log(
                "galleries: " + galleries.joinToString { "${it.name} L${it.level.toInt()}" } +
                    " · ${galleryNames.size} named by id · ${destinations.size} for gallery first",
            )
        }
    }

    /**
     * `recentre` with a field-log line naming the caller, as iOS `VisitView.recentre(withHeading:reason:)`.
     * Ends a pending [showVisitorThenFollow].
     */
    fun recentre(withHeading: Boolean? = null, reason: String) {
        startZoomFollow?.cancel()
        startZoomFollow = null
        FieldLog.log("recentre ($reason) · heading ${withHeading ?: "default"} · mode before ${session.cameraMode.value}")
        session.recentre(withHeading = withHeading)
    }

    /**
     * Before the venue's features are on the map: the camera at the SDK's last position, at the start
     * zoom, without animation, and the floor of that position, as iOS 1.26.1. On the Pixel the first
     * fix moved the camera from the world view to the visitor, animated, while the map still loaded
     * the venue (UI tests, 2026-10-30). A position older than [GadSettings.trackingLostAfter] is not
     * used.
     */
    private suspend fun placeCameraAtLastPosition() {
        val last = venue.sdk.lastPosition() ?: return
        val age = (System.currentTimeMillis() - last.timestamp).milliseconds
        if (age >= settings.trackingLostAfter) return
        val zoom = settings.startZoom ?: settings.followZoom
        session.camera.setCenter(MapCoordinate(last.coordinate.latitude, last.coordinate.longitude), zoom, animated = false)
        last.floor?.level?.let { session.select(FloorKey(it)) }
        FieldLog.log(
            "camera at the last position before the venue · L${last.floor?.level?.toInt() ?: "?"} · " +
                "%.1f s old".format(Locale.ROOT, age.inWholeMilliseconds / 1000.0),
        )
    }

    /**
     * Shows the visitor at [GadSettings.startZoom] for [GadSettings.startZoomDuration], then follows
     * them at the follow zoom: when the journey starts, on the first fix and when the position comes
     * back (PM, Monday "Zoom level at start + navigation", 2026-10-29). Without `startZoom` it follows
     * at once.
     */
    fun showVisitorThenFollow(withHeading: Boolean? = null, reason: String) {
        val zoom = settings.startZoom
        val position = session.position.value
        if (zoom == null || position == null) return recentre(withHeading, reason)
        startZoomFollow?.cancel()
        FieldLog.log("start zoom ($reason) · zoom $zoom for ${settings.startZoomDuration.inWholeMilliseconds / 1000.0} s")
        // The camera command lets go of the follow; `recentre` takes it again. Without animation: an
        // animated move delayed the first fully drawn frame.
        session.camera.setCenter(position.coordinate, zoom, animated = false)
        startZoomFollow = scope.launch {
            delay(settings.startZoomDuration)
            startZoomFollow = null
            recentre(withHeading, "$reason, after the start zoom")
        }
    }

    private fun ageOf(position: VenuePosition): Duration = (System.currentTimeMillis() - position.timestampMillis).milliseconds

    /** The session's position shows where the visitor is now ([isLive]). */
    private val hasLivePosition: Boolean
        get() = isLive(monitor.health.value, session.position.value?.let(::ageOf), settings)

    /**
     * The first position, once the map shows: the camera shows the visitor, then follows. An old
     * position does not count ([isLive]).
     */
    fun firstPosition() {
        if (!hasLivePosition) return
        endStopWithoutPosition()
        showVisitorThenFollow(reason = "first position")
    }

    /**
     * Without a live position the camera shows the stop of [stopWithoutPosition] on its floor at the
     * start zoom, without animation. It does not show an old position, and it does not keep the
     * style's camera (level 0, zoom 15), which looks like a map outside the museum (field tests at the
     * Guggenheim, 2026-11-06, iOS 1.35.0). A live position moves the camera back to the visitor
     * ([positionBecameLive]).
     */
    private fun showStopWithoutPosition(reason: String) {
        startZoomFollow?.cancel()
        startZoomFollow = null
        val navigator = controller.navigator
        val stop = stopWithoutPosition(navigator.detourStop, navigator.activeStop, navigator.journey.value) ?: return
        // The camera command lets go of the follow.
        session.camera.setCenter(stop.coordinate, settings.startZoom ?: settings.followZoom, animated = false)
        stop.floor?.let(session::select)
        showsStopWithoutPosition = true
        val age = session.position.value?.let { "%.0f s old".format(Locale.ROOT, ageOf(it).inWholeMilliseconds / 1000.0) } ?: "none"
        FieldLog.log(
            "camera at the stop without a live position ($reason) · ${stop.title} L${stop.floor?.level?.roundToInt() ?: "-"} · " +
                "health ${monitor.health.value} · position $age",
        )
    }

    /**
     * The position is live again after none, an old one or a silent wristband: the camera shows the
     * visitor at the start zoom, then follows. After [showStopWithoutPosition] the map follows the
     * visitor's floor again.
     */
    private fun positionBecameLive() {
        if (!isReady || !hasStops || !session.isCameraReady.value) return
        endStopWithoutPosition()
        showVisitorThenFollow(withHeading = true, reason = "position live again")
    }

    /** After [showStopWithoutPosition] the map follows the visitor's floor again. */
    private fun endStopWithoutPosition() {
        if (showsStopWithoutPosition && !floorGuide.isActive) session.followMyFloor()
        showsStopWithoutPosition = false
    }

    /** Field log: the route guidance once per second and the navigator's events, as iOS `VisitView`. */
    private fun logGuidance() {
        // Camera diagnostics for the map library: why the heading-up follow does not start on a
        // device (PM review 2026-10-12).
        // Which style the map shows, and why it fell back (PM item 13273799998: a world map).
        scope.launch { session.styleSource.collect { FieldLog.log("map style: $it") } }
        scope.launch { session.lastError.collect { if (it != null) FieldLog.log("map error: $it") } }
        scope.launch {
            session.cameraMode.collect { mode ->
                FieldLog.log("camera mode $mode · ready ${session.isCameraReady.value}")
            }
        }
        scope.launch {
            while (true) {
                delay(1_000)
                val navigator = controller.navigator
                val position = session.position.value
                val guidance = navigator.guidance.value
                val stop = navigator.activeStop
                FieldLog.log(
                    String.format(
                        Locale.ROOT,
                        "guidance stop %s L%s · visitor L%s acc %.1f · remaining %.1f arrived %s dwell %.2f offRoute %s (%.1f m) · gallery %s",
                        stop?.title ?: "-", stop?.floor?.level?.roundToInt()?.toString() ?: "-",
                        position?.floor?.level?.roundToInt()?.toString() ?: "-", position?.horizontalAccuracy ?: -1.0,
                        guidance?.remainingMeters ?: -1.0, navigator.hasArrived, guidance?.arrivalProgress ?: 0.0,
                        guidance?.isOffRoute ?: false, guidance?.offRouteMeters ?: -1.0, currentGallery ?: "-",
                    ),
                )
            }
        }
        scope.launch {
            val navigator = controller.navigator
            navigator.events.collect { event ->
                val unreachable = navigator.overview.value.unreachableStopIds.size
                FieldLog.log("journey event: $event · active ${navigator.activeStop?.title ?: "none"} · unreachable $unreachable")
            }
        }
    }

    private fun readProgress(): Progress {
        val navigator = controller.navigator
        return Progress(
            journey = navigator.journey.value.toCore(),
            activeStop = navigator.activeStop?.toCore(),
            hasArrived = navigator.hasArrived,
            isFinished = navigator.isFinished,
            isDetour = navigator.detourStop != null,
        )
    }

    // Map layers

    /** Highlights [place] and shows it with the visitor ([PlaceFraming]); `null` removes the highlight. */
    private fun showAmenity(place: VenuePlace?) {
        layers.updateHighlight(JourneyMapLayers.highlight(place))
        place ?: return
        // Under the Map / List toggle, beside the map buttons, above the place card.
        val density = application.resources.displayMetrics.density
        PlaceFraming.show(place, session, FloorWithoutPositioningGuide.insets(density, top = 100, left = 40, bottom = 220, right = 90), settings.amenityFramingMinimumMeters)
    }

    /** The leg now ends at [gallery], or at the artwork for `null` (gallery first). */
    private fun galleryAheadChanged(gallery: GalleryDestination?) {
        refreshMapLayers()
        applyHiddenFeatures()
        applyStopMarkers()
        FieldLog.log("gallery first: ${gallery?.let { "route ends at ${it.gallery.name}" } ?: "route ends at the artwork"}")
    }

    /** Gallery fills and the gallery marker for the current journey and floor. The map library draws the stop markers. */
    private fun refreshMapLayers() {
        if (isClosed) return
        val visited = visitedGalleryIds
        // Gallery first: the outline of the gallery the leg ends at, in place of the outline that
        // holds the artwork. The gallery the visitor is in has no fill: the venue's own gallery
        // colour, under the artworks and furniture, with the artwork numbers (PM, Monday "Navigation
        // to a gallery", 2026-10-28); every other gallery has one (PM, Monday "Artwork + furniture
        // polygons", 2026-10-29).
        val galleryAhead = galleryAheadDestination
        val destination = galleryAhead?.shown?.id ?: activeStopGallery?.id
        var fills = galleries.mapNotNull { gallery ->
            fillStyle(gallery.id, destination, visited, visitorGalleryId)?.let { GalleryFill(gallery, it) }
        }
        if (galleryAhead != null && galleries.none { it.id == galleryAhead.shown.id }) {
            fills = fills + GalleryFill(galleryAhead.shown, GalleryFill.Style.DESTINATION)
        }
        val line = "gallery fills: visitor in ${galleries.firstOrNull { it.id == visitorGalleryId }?.name ?: "none"} · destination " +
            "${fills.firstOrNull { it.style == GalleryFill.Style.DESTINATION }?.gallery?.name ?: "none"} · " +
            "${fills.count { it.style == GalleryFill.Style.VISITED }} visited · ${fills.count { it.style == GalleryFill.Style.STANDARD }} standard"
        if (line != galleryFillLine) {
            galleryFillLine = line
            FieldLog.log(line)
        }
        layers.update(fills, session.selectedFloor.value.level)
        layers.updateGalleryMarkers(galleryMarkers(visited))
        applyHiddenFeatures()
    }

    /**
     * The galleries whose artworks of the journey are all visited or skipped, at least one visited
     * (the customer, Monday "Visited gallery visualization", 2026-10-28), once the visitor is out of
     * them (PM, 2026-10-29).
     */
    private val visitedGalleryIds: Set<String>
        get() {
            val stops = controller.navigator.journey.value.stops.filter { it.kind != MapJourneyStop.Kind.DETOUR }.mapNotNull { stop ->
                Gallery.containing(Coordinate(stop.coordinate.latitude, stop.coordinate.longitude), stop.floor?.level, galleries)?.id?.let { it to stop.state }
            }
            return visitedGalleries(stops, visitorGalleryId)
        }

    /** The gallery of the active stop, unless the visitor is in it. */
    private val activeStopGallery: Gallery?
        get() {
            val active = controller.navigator.activeStop ?: return null
            val gallery = Gallery.containing(Coordinate(active.coordinate.latitude, active.coordinate.longitude), active.floor?.level, galleries)
            return gallery?.takeIf { it.id != visitorGalleryId }
        }

    /**
     * Each gallery's title at its POI, but not the gallery the visitor is in (PM, Monday "Navigation
     * to a gallery", 2026-10-26): the gallery the leg ends at, else the active artwork's gallery, is
     * the destination, a [visited] gallery is visited. A curated tour shows them as a personalised
     * journey does (PM, Monday "Gallery numbers in gallery navigation", 2026-10-29).
     */
    private fun galleryMarkers(visited: Set<String>): List<JourneyMapLayers.GalleryMarker> {
        val visitedGalleries = galleries.filter { it.id in visited }
        val ahead = galleryAheadDestination?.placeId
        val destinationGallery = if (ahead == null) activeStopGallery else null
        return galleryDestinations.filter { it.placeId != visitorGalleryPlaceId }.map { destination ->
            val isGallery = { gallery: Gallery -> gallery.id == destination.shown.id || gallery.contains(destination.entry, destination.gallery.level) }
            val isDestination = destination.placeId == ahead || destinationGallery?.let(isGallery) == true
            val style = when {
                isDestination -> JourneyMapLayers.GalleryMarker.Style.DESTINATION
                visitedGalleries.any(isGallery) -> JourneyMapLayers.GalleryMarker.Style.VISITED
                else -> JourneyMapLayers.GalleryMarker.Style.STANDARD
            }
            val shape = galleryShapes[destination.placeId]?.takeIf { settings.shapesGalleryLabelsByType } ?: JourneyMapLayers.GalleryMarker.Shape.PILL
            JourneyMapLayers.GalleryMarker(destination.entry, destination.gallery.level, destination.gallery.name, style, shape)
        }
    }

    /**
     * The line from the visitor to the start of the route ahead, on the visitor's floor only. The
     * navigator updates the guidance on every fix, after the position.
     */
    private fun refreshConnector() {
        if (isClosed) return
        val guidance = guidance
        val start = guidance?.progress?.point
        val position = session.position.value
        val onFloor = position?.floor?.let { VenueLevel.same(it.level, session.selectedFloor.value.level) } ?: true
        // Within CONNECTOR_END_METERS of the route's end there is no line: it would lead straight
        // to the stop, through walls (PM review 2026-10-12). Off without
        // [GadSettings.connectsRouteToPosition].
        if (!settings.connectsRouteToPosition || guidance == null || guidance.hasArrived ||
            guidance.remainingMeters < CONNECTOR_END_METERS || start == null || position == null || !onFloor
        ) {
            layers.updateConnector(null, null)
            return
        }
        val from = Coordinate(position.coordinate.latitude, position.coordinate.longitude)
        val to = Coordinate(start.latitude, start.longitude)
        if (!connectsRoute(from.distanceTo(to), settings)) {
            layers.updateConnector(null, null)
            return
        }
        layers.updateConnector(from, to)
    }

    /**
     * The features the map does not draw: the artworks and level changers ([hiddenFeatureIds]) and
     * the galleries' POIs, whose titles [galleryMarkers] draws.
     */
    private fun applyHiddenFeatures() {
        val hidden = hiddenFeatureIds + galleryDestinations.map { it.placeId } + listOfNotNull(galleryAheadDestination?.placeId)
        if (session.hiddenFeatureIds != hidden) session.hiddenFeatureIds = hidden
    }

    /**
     * The numbered stop markers. With gallery first they are hidden while the leg ends at a gallery,
     * and while the visitor is outside every gallery and the active artwork is in one (PM, Monday
     * "Navigation to a gallery", 2026-10-26 and 2026-10-27). The detour keeps its marker. The marker of
     * an artwork in a gallery shows only while the visitor is in that gallery, in every state (PM,
     * Monday "Gallery numbers in gallery navigation", 2026-10-29 and 2026-10-30; iOS 1.33.0). In the
     * visitor's gallery the marker of a visited artwork also shows while the leg ends at a gallery
     * (Figma "In-Gallery Map": "Gallery 2 finished"; operator, 2026-11-17, after the PM's "visited
     * artworks disappear"; iOS 1.50.4 and 1.50.5). It runs on each change of the journey and of the
     * visitor's gallery.
     *
     * An artwork without a numbered marker shows as a dot ([stopDots], [GadSettings.showsStopDots]).
     */
    private fun applyStopMarkers() {
        val shows = showsArtworkMarkers(
            guidesToGalleryFirst = kind.guidesToGalleryFirst && galleryDestinations.isNotEmpty(),
            hasGalleryAhead = galleryAheadDestination != null,
            isInGallery = visitorGalleryPlaceId != null,
            isActiveStopInGallery = controller.navigator.activeStop?.group != null,
        )
        val style = (if (shows) MapStyle.journeyStops else MapStyle.journeyStopsHidden)
            .let { if (settings.groupsStopMarkers) it else it.copy(groupsOverlapping = false) }
            .let { if (settings.showsStopNumbers) it else MapStyle.withoutNumbers(it) }
            .let { it.copy(hiddenStopIds = stopsOutsideTheVisitorsGallery(controller.navigator.journey.value.stops, visitorGalleryId)) }
        if (session.journeyStopMarkerStyle != style) session.journeyStopMarkerStyle = style
        layers.updateStopDots(if (settings.showsStopDots) stopDots(controller.navigator.journey.value.stops, style.hiddenStopIds, shows) else emptyList())
        layers.updateStopIcons(
            if (settings.showsStopIcons && !settings.showsStopNumbers) stopIcons(controller.navigator.journey.value.stops, style.hiddenStopIds, shows) else emptyList(),
        )
    }

    /**
     * The gallery that holds [position], by the gallery geofences ([Gallery.ofVisitor]; iOS 1.59.0).
     * The gallery fills, the artwork markers of the visitor's gallery and the follow zoom use it.
     */
    private fun visitorGallery(position: VenuePosition, current: String?): Gallery? =
        Gallery.ofVisitor(Coordinate(position.coordinate.latitude, position.coordinate.longitude), position.floor?.level, galleries, galleryDestinations, current)

    /** Finds the gallery the visitor is in, on every fix. */
    private fun updateVisitorGallery(position: VenuePosition?) {
        val placeId = position?.let { fix ->
            galleryDestinations.firstOrNull { it.gallery.contains(Coordinate(fix.coordinate.latitude, fix.coordinate.longitude), fix.floor?.level) }?.placeId
        }
        val galleryId = position?.let { visitorGallery(it, visitorGalleryId)?.id }
        if (placeId == visitorGalleryPlaceId && galleryId == visitorGalleryId) return
        val galleryChanged = galleryId != visitorGalleryId
        visitorGalleryPlaceId = placeId
        visitorGalleryId = galleryId
        applyHiddenFeatures()
        refreshMapLayers()
        applyStopMarkers()
        if (galleryChanged) followAgainAtGalleryChange()
    }

    /**
     * The visitor entered or left a gallery: a camera a gesture left free follows them again, on
     * their floor ([GadSettings.followsAgainAtGalleryChange]; GAD PM, Monday "map doesn't follow
     * user", 2026-11-20: testers touched the map by accident and it stood still from then on). Not
     * while the journey is paused, on a floor without positioning or during the start zoom. iOS
     * `followAgainAtGalleryChange` (1.63.0).
     */
    private fun followAgainAtGalleryChange() {
        val follows = followsAgain(
            settings,
            isFollowing = session.cameraMode.value != MapCameraFollow.Mode.FREE,
            isPaused = controller.isPaused.value,
            isFloorGuideActive = floorGuide.isActive,
            hasPosition = session.position.value != null,
        )
        if (!follows || startZoomFollow != null) return
        session.followMyFloor()
        recentre(reason = if (visitorGalleryId == null) "gallery left" else "gallery entered")
    }

    /**
     * Reads the camera every [FollowAfterIdle.INTERVAL_MILLIS] and follows the visitor again when a
     * gesture left the camera free and it has been still for [GadSettings.followsAgainAfterSeconds].
     * iOS `followAgainAfterIdle` (1.75.0).
     */
    private suspend fun followAgainAfterIdle() {
        val seconds = settings.followsAgainAfterSeconds.inWholeMilliseconds / 1000.0
        if (seconds <= 0) return
        val idle = FollowAfterIdle()
        while (true) {
            delay(FollowAfterIdle.INTERVAL_MILLIS)
            val centre = session.camera.center
            val zoom = session.camera.zoomLevel
            val camera = if (centre != null && zoom != null) {
                FollowAfterIdle.Camera.of(centre.latitude, centre.longitude, zoom, session.camera.direction ?: 0.0)
            } else {
                null
            }
            val isAllowed = followsAgainAfterIdle(
                isPaused = controller.isPaused.value,
                isFloorGuideActive = floorGuide.isActive,
                isStartZoomPending = startZoomFollow != null,
                showsPlace = selectedAmenity != null || isShowingAmenities || showsStopWithoutPosition || showsList,
                visitorLevel = session.position.value?.floor?.level,
                shownLevel = session.selectedFloor.value.level,
            )
            val isFree = session.cameraMode.value == MapCameraFollow.Mode.FREE
            if (!idle.reading(camera, isFree, isAllowed, seconds, System.nanoTime() / 1e9)) continue
            session.followMyFloor()
            recentre(reason = "camera still for ${String.format(Locale.ROOT, "%.1f", seconds)} s")
        }
    }

    // Floor without positioning

    /** The leg's destination: the detour's place, else the active stop's. */
    private val floorDestination: VenuePlace?
        get() {
            val navigator = controller.navigator
            val stop = navigator.detourStop ?: navigator.activeStop ?: return null
            return places.firstOrNull { it.id == (stop.poiId ?: stop.id) }
        }

    /** The next stop's floor on the way back from a floor without positioning. */
    val returningToLevel: Int?
        get() {
            if (floorGuide.phase.value !is FloorWithoutPositioningGuide.Phase.Returning) return null
            return controller.navigator.activeStop?.floor?.level?.roundToInt()
        }

    /** The lift or stairs to the next stop's floor, nearest the destination the visitor went to. */
    private fun exitChanger(change: FloorWithoutPositioningGuide.Change): LevelChangerPlace? {
        val origin = returnOrigin ?: return null
        val target = returningToLevel ?: return null
        return FloorWithoutPositioningGuide.exitChanger(origin, change.level, target, levelChangerPlaces)
    }

    /**
     * On a floor without positioning the route is not drawn (PM, Monday "POIs on floors with no
     * positioning", 2026-10-26). On the way there the destination is highlighted; on the way back the
     * lift or stairs to take.
     */
    private fun floorGuidePhaseChanged(phase: FloorWithoutPositioningGuide.Phase) {
        val hidesRoute = when (phase) {
            is FloorWithoutPositioningGuide.Phase.OnFloor -> {
                layers.updateHighlight(JourneyMapLayers.highlight(floorDestination))
                true
            }
            is FloorWithoutPositioningGuide.Phase.Returning -> {
                layers.updateHighlight(null)
                true
            }
            else -> {
                layers.updateHighlight(JourneyMapLayers.highlight(selectedAmenity ?: routedAmenity))
                false
            }
        }
        val style = if (hidesRoute) MapStyle.hiddenRoute else MapStyle.route
        if (session.options.routeLineStyle != style) session.options = session.options.copy(routeLineStyle = style)
        refreshLevelChanger()
    }

    /** "Resume your Journey" on the detour's card: on the floor without positioning the way back starts first. */
    fun resumeFromCard() {
        detourPausesJourney = false
        setPaused(false)
        onEvent(VisitEvent.JourneyResumed)
        returnFromDetour()
    }

    /** Ends the detour. On the floor without positioning the map goes back to the visitor's floor first. Reports no event. */
    private fun returnFromDetour() {
        if (floorGuide.phase.value is FloorWithoutPositioningGuide.Phase.OnFloor) {
            returnOrigin = floorDestination?.coordinate
            floorGuide.returnFromFloor()
        } else {
            followVisitorAfterResume()
        }
        scope.launch { controller.resumeJourney() }
    }

    /**
     * A resumed journey shows the visitor's floor and follows them again. A gesture or a floor picked
     * during the pause left the camera free, and the map stood still after the resume (GAD PM, Monday
     * "after pause & resume not picking user's location", 2026-11-15; iOS 1.46.0). Without a position
     * the camera stays.
     */
    private fun followVisitorAfterResume() {
        if (session.position.value == null) return
        session.followMyFloor()
        recentre(reason = "journey resumed")
    }

    /** Marks the lift or stairs of the route's next level change on the shown floor in red. */
    private fun refreshLevelChanger() {
        if (isClosed) return
        (floorGuide.phase.value as? FloorWithoutPositioningGuide.Phase.Returning)?.let { returning ->
            val change = returning.change
            layers.updateLevelChanger(exitChanger(change)?.let { JourneyMapLayers.LevelChanger(it.coordinate, change.level.toDouble(), it.featureType) })
            return
        }
        val level = session.selectedFloor.value.level
        val next = session.routeRenderer?.geometry?.markers?.firstOrNull { !it.isCompleted && VenueLevel.same(it.from.level, level) }
        layers.updateLevelChanger(
            next?.let { JourneyMapLayers.LevelChanger(Coordinate(it.coordinate.latitude, it.coordinate.longitude), level, it.featureType) },
        )
    }

    // Notification (iOS Live Activity)

    /** The route's level changes, from the drawn route. */
    val levelChangeMarkers: List<LevelChangeMarker>
        get() = session.routeRenderer?.geometry?.markers.orEmpty().map { it.toCore() }

    private fun updateNotification() {
        if (isClosed) return
        val instruction = if (hasNoAccessibleRoute) {
            UiText.Resource("visit_no_accessible_route")
        } else if (controller.navigator.hasArrived) {
            // At a reached artwork the guidance is the leg to the next stop.
            null
        } else {
            guidance?.let { GuidanceText.instruction(it.toCore(), levelChangeMarkers) }
        }
        notification?.update(VisitActivity.contentState(cardState, progress.journey, progress.activeStop?.id, instruction))
    }

    // Card and list actions

    /**
     * "Centre on me": the map follows the visitor's floor again, also after a floor without
     * positioning. Without a live position the camera shows the next stop again (iOS 1.35.0).
     */
    fun centreOnMe() {
        floorGuide.leave()
        rideFloor = null
        onEvent(VisitEvent.Recentred)
        if (hasLivePosition || !hasStops) {
            showsStopWithoutPosition = false
            session.followMyFloor()
            recentre(reason = "Centre on me")
        } else {
            showStopWithoutPosition(reason = "Centre on me")
        }
    }

    /** The floor button: the map follows the visitor's floor again, also after a floor without positioning. */
    fun followMyFloor() {
        floorGuide.leave()
        rideFloor = null
        session.followMyFloor()
    }

    fun dismissOffRoute() = controller.dismissOffRoute()

    /**
     * A swipe on [stop] in the list, or its "Skip" accessibility action: "Skip it?" with
     * [ProximiMapView.Option.SKIP_PROMPT], else only the event.
     */
    fun requestSkip(stop: JourneyStop) {
        // While the journey is paused the swipe shows "Resume your journey to skip the artwork" and
        // sends no event (GAD PM, Monday "Swipe to skip disabled when navigation is paused",
        // 2026-11-20; iOS 1.59.1).
        if (controller.isPaused.value && !settings.skipsWhilePaused) {
            FieldLog.log("skip refused: the journey is paused · ${stop.id}")
            isShowingSkipPaused = true
            return
        }
        FieldLog.log("skip requested: ${stop.id} ${stop.state.name.lowercase()}")
        if (options.hasPrompt(ProximiMapView.Option.SKIP_PROMPT)) stopToSkip = stop
        onEvent(VisitEvent.SkipRequested(stop))
    }

    /** "Dismiss" on the notice of a paused journey. */
    fun dismissSkipPaused() {
        isShowingSkipPaused = false
    }

    fun confirmSkip() {
        val stop = stopToSkip ?: return
        stopToSkip = null
        // Without PROGRESS the host app skips the stop.
        if (ProximiMapView.Option.PROGRESS in options) scope.launch { controller.skip(stop.id) }
        onEvent(VisitEvent.StopSkipped(stop))
    }

    /** "Keep it". */
    fun keepStop() {
        val stop = stopToSkip ?: return
        stopToSkip = null
        onEvent(VisitEvent.SkipCancelled(stop))
    }

    /**
     * Shows the nearest place of [shortcut] on a card. "Add a stop" adds it as a journey detour (PM
     * review 2026-10-12).
     */
    fun detour(shortcut: AmenityShortcut) {
        isShowingAmenities = false
        val here = session.position.value
        val from = here?.let { Coordinate(it.coordinate.latitude, it.coordinate.longitude) }
        selectedAmenity = MeasurementLog.nearest(shortcut, places, from, here?.floor?.level, screen = "journey")
        selectedAmenity?.let { onEvent(VisitEvent.AmenitySelected(it)) }
    }

    /**
     * "Add a stop" on the amenity card during a journey: the detour starts at once (PM, Monday "Add
     * stop confirmation", 2026-10-26: no second confirmation), and the map goes back to the visitor
     * (Monday "Adding amenity -> focus back on my location", 2026-10-27). "Go here" on a map without a
     * journey draws the route to the amenity.
     */
    fun confirmAmenity() {
        val place = selectedAmenity ?: return
        selectedAmenity = null
        if (!hasStops) {
            scope.launch { route(place) }
            return
        }
        scope.launch { controller.detour(place) }
        onEvent(VisitEvent.DetourStarted(place))
        // The host app's pause control shows the journey paused, and its resume is "Resume your
        // Journey" (Nagarro, 2026-10-30).
        detourPausesJourney = true
        setPaused(true)
        onEvent(VisitEvent.JourneyPaused)
        session.followMyFloor()
        recentre(reason = "stop added")
    }

    /**
     * "Go here" on a map without a journey: the route from the visitor to [place], as on the museum
     * map. There is no navigator to add a detour to.
     */
    private suspend fun route(place: VenuePlace) {
        routedDestination?.let { if (it.placeId != place.id) clearDestination() }
        routedAmenity = place
        val here = session.position.value
        if (here == null) {
            amenityRouteError = R.string.waiting_for_your_position
            session.clearRoute()
            return
        }
        try {
            val route = withContext(Dispatchers.Default) {
                venue.sdk.computeRoute(
                    from = ProximiioCoordinate(here.coordinate.latitude, here.coordinate.longitude),
                    fromLevel = here.floor?.level ?: 0.0,
                    to = ProximiioCoordinate(place.coordinate.latitude, place.coordinate.longitude),
                    toLevel = place.level,
                    options = accessibility.routeOptions,
                )
            }
            if (routedAmenity?.id != place.id) return
            val toStop = RouteToStop.extended(route, ProximiioCoordinate(place.coordinate.latitude, place.coordinate.longitude), settings.routeToStopMaximumMeters)
            // The line starts at the visitor (iOS 1.44.0).
            session.setRoute(RouteToStop.extendedFrom(toStop, ProximiioCoordinate(here.coordinate.latitude, here.coordinate.longitude), settings.routeFromOriginMaximumMeters))
            amenityRouteError = null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            FieldLog.log("route to ${place.title} failed: $error")
            session.clearRoute()
            amenityRouteError = if ((error as? WayfindingRoutingError)?.reason is NoRouteReason.NoAccessibleRoute) {
                R.string.no_route_from_here_with_your_accessibility
            } else {
                R.string.no_route_from_here
            }
        }
    }

    /** "Close" on the card of [routedAmenity]. */
    fun endAmenityRoute() {
        routedAmenity = null
        amenityRouteError = null
        session.clearRoute()
        if (routedDestination != null) clearDestination()
    }

    /** "Your next stop is Gallery 103.": the gallery the leg ends at, else the next stop. */
    val nextStopName: String?
        get() = galleryAheadDestination?.gallery?.name ?: controller.navigator.activeStop?.title

    // Destination

    /**
     * The host app set `destination`, or set it back to `null`. A new destination replaces the route
     * of the previous one; `null` ends it.
     */
    fun destinationChanged(destination: ProximiDestination?) {
        requestedDestination = destination
        if (!isReady || destination?.poiId == routedDestination?.requested) return
        if (routedDestination != null && destination == null) {
            routedDestination = null
            scope.launch { endDestinationRoute() }
            return
        }
        destination ?: return
        val start = System.nanoTime()
        scope.launch { route(destination, start) }
    }

    /**
     * Routes to the host app's destination at once, as "Add a stop" does: the visitor agreed with the
     * host app (the audio guide). A stop of the journey still to visit becomes the next stop instead.
     * [requestedAtNanos] is the time the host app's change of `destination` arrived, for the field log.
     */
    private suspend fun route(destination: ProximiDestination, requestedAtNanos: Long) {
        val place = VenuePlace.place(destination.poiId, places) ?: return destinationFailed(destination.poiId, ProximiDestination.Failure.UNKNOWN_PLACE)
        // Field log only: the time from the host app's change to the outcome.
        fun log(outcome: String) = FieldLog.log(MeasurementLog.destinationLine(place.title, outcome, MeasurementLog.millisecondsSince(requestedAtNanos)))
        // The feature id; the host app can give `properties.id`.
        val id = place.id
        val routed = RoutedDestination(destination.poiId, id)
        FieldLog.log("destination: ${place.title}")
        selectedAmenity = null
        isShowingAmenities = false
        routedDestination = routed
        if (!hasStops) {
            route(place)
            if (routedDestination != routed || routedAmenity?.id != id) return
            if (session.position.value == null) {
                log("no position")
                endAmenityRoute()
                destinationFailed(routed.requested, ProximiDestination.Failure.NO_POSITION)
            } else if (amenityRouteError != null) {
                log("no route")
                endAmenityRoute()
                destinationFailed(routed.requested, ProximiDestination.Failure.NO_ROUTE)
            } else {
                log("routed")
            }
            return
        }
        val stop = controller.navigator.journey.value.stops.firstOrNull { (it.poiId ?: it.id) == id && it.kind != MapJourneyStop.Kind.DETOUR }
        if (stop != null && stop.state in OPEN_STATES) {
            if (stop.state == MapJourneyStop.State.PENDING) controller.activate(stop.id)
            log("journey stop made the next stop")
            clearDestination()
            return
        }
        val stopId = controller.detour(place)
        onEvent(VisitEvent.DetourStarted(place))
        if (routedDestination != routed) return
        if (controller.navigator.noRouteReasons.value[stopId] != null) {
            log("no route")
            controller.cancelDetour()
            destinationFailed(routed.requested, ProximiDestination.Failure.NO_ROUTE)
            return
        }
        log("routed")
        // As "Add a stop": the host app's pause control shows the journey paused, and its resume is
        // "Resume your Journey" (Nagarro, 2026-11-15: a destination paused the journey on the map
        // only; iOS 1.42.0).
        detourPausesJourney = true
        setPaused(true)
        onEvent(VisitEvent.JourneyPaused)
    }

    /** Ends the route the destination started, after the host app set it to `null`. */
    private suspend fun endDestinationRoute() {
        if (hasStops) {
            if (controller.navigator.detourStop != null) controller.cancelDetour()
        } else {
            endAmenityRoute()
        }
    }

    private fun destinationFailed(id: String, reason: ProximiDestination.Failure) {
        FieldLog.log("destination $id unavailable: $reason")
        clearDestination()
        onEvent(VisitEvent.DestinationUnavailable(id, reason))
    }

    /** The route to the destination ended: the host app's destination goes back to `null`. */
    private fun clearDestination() {
        routedDestination = null
        if (requestedDestination != null) {
            requestedDestination = null
            onDestinationChange(null)
        }
    }

    // Pause

    /**
     * The host app paused (`true`) or resumed (`false`) the journey. Reports no event. The value the
     * view wrote itself ([setPaused]) is not the host app's change.
     */
    fun pausedChanged(isPaused: Boolean) {
        if (pausedWrite == isPaused) {
            pausedWrite = null
            return
        }
        pausedWrite = null
        hostPaused = isPaused
        // Before the start too: the controller starts paused, and a resume before it changes nothing.
        if (!hasStops) return
        if (isPaused) controller.pause() else scope.launch { resumeAfterHostPause() }
    }

    /** Writes `isPaused` for the host app (`onPausedChange`). The view does not act on it as the host app's change. */
    private fun setPaused(paused: Boolean) {
        if (hostPaused == paused) return
        pausedWrite = paused
        hostPaused = paused
        onPausedChange(paused)
    }

    /**
     * The host app set `isPaused` to `false`. After "Add a stop" this is "Resume your Journey": the
     * detour ends and the journey goes on (Nagarro, 2026-10-30: after their play button the card still
     * offered "Resume your Journey"). The host app's change reports no event.
     */
    private suspend fun resumeAfterHostPause() {
        FieldLog.log("host app resumed the journey · detour ${controller.navigator.detourStop?.id ?: "-"}")
        val wasPaused = controller.isPaused.value
        controller.resumeFromPause()
        followVisitorAfterResume()
        if (!detourPausesJourney) return
        if (wasPaused) {
            // "Add a stop" during the host app's pause: the detour's card shows now, and the journey
            // waits for it.
            setPaused(true)
            return
        }
        detourPausesJourney = false
        if (controller.navigator.detourStop != null) returnFromDetour()
    }

    /** "Resume your Journey" on the card of a paused journey. */
    fun resumeFromPause() {
        // A detour added during the pause keeps the journey paused.
        setPaused(detourPausesJourney)
        scope.launch { controller.resumeFromPause() }
        followVisitorAfterResume()
        onEvent(VisitEvent.JourneyResumed)
    }

    // Leaving

    /** Back: a visit in progress asks first (03.10) with [ProximiMapView.Option.LEAVE_TOUR_PROMPT]; otherwise Back closes. */
    fun requestClose() {
        if (options.hasPrompt(ProximiMapView.Option.LEAVE_TOUR_PROMPT) && VisitPlan.asksBeforeLeaving(progress.journey, progress.isFinished)) {
            isConfirmingExit = true
            onEvent(VisitEvent.ExitRequested)
        } else {
            onClose?.invoke()
        }
    }

    /** "Leave", once the exit sheet has gone. */
    fun leave() {
        isConfirmingExit = false
        onEvent(VisitEvent.ExitConfirmed)
        onClose?.invoke()
    }

    /** "Carry on". */
    fun carryOn() {
        isConfirmingExit = false
        onEvent(VisitEvent.ExitCancelled)
    }

    /** Journey Complete closed: the visit is over. Without `onClose` the map shows again. */
    fun finishVisit() {
        isShowingWrapUp = false
        controller.end()
        onClose?.invoke()
    }

    // Ambiguous location (EC04)

    private val isPresentingSomething: Boolean
        // Without prompts the off-route state shows nothing and does not hold the report back.
        get() = lowConfidenceStop != null || stopToSkip != null || isShowingSkipPaused || isConfirmingExit ||
            (options.hasPrompt(ProximiMapView.Option.OFF_ROUTE_PROMPT) && controller.isOffRoute.value) ||
            isShowingWrapUp || floorGuide.isActive || controller.isPaused.value

    private fun evaluateAmbiguity() {
        if (isPresentingSomething || monitor.health.value != TrackingHealth.TRACKING) return
        val fix = monitor.lastFix.value ?: return
        val navigator = controller.navigator
        val input = LocationAmbiguity.Input(
            coordinate = fix.coordinate,
            level = fix.level,
            horizontalAccuracy = maxOf(0.0, fix.accuracy),
            activeStop = if (navigator.hasArrived) null else progress.activeStop,
        )
        val ambiguity = LocationAmbiguity.evaluate(input, settings.uncertainAccuracyMeters) ?: return
        if (LocationAmbiguity.isQuiet(ambiguity.kind, answeredAmbiguity, Instant.now(), settings.locationQuestionQuietPeriod.toJavaDuration())) return
        FieldLog.log("ambiguous location: ${ambiguity.kind}")
        when (ambiguity) {
            is LocationAmbiguity.LowConfidence -> if (options.hasPrompt(ProximiMapView.Option.UNCERTAIN_POSITION_PROMPT)) {
                lowConfidenceStop = ambiguity.stop
            } else {
                // Reported once per quiet period, as an answered prompt.
                answeredAmbiguity[ambiguity.kind] = Instant.now()
                onEvent(VisitEvent.PositionUncertain(ambiguity.stop))
            }
        }
    }

    /** EC04d "That's right". */
    fun confirmLowConfidence() {
        answeredAmbiguity["low"] = Instant.now()
        lowConfidenceStop = null
    }

    /** EC04d "Not here": the answer is recorded and the prompt closes. */
    fun rejectLowConfidence() {
        answeredAmbiguity["low"] = Instant.now()
        lowConfidenceStop = null
    }

    /** Ends the screen's work: the notification, the monitor, the navigator and the map session. The journey stays stored. */
    fun close() {
        if (isClosed) return
        isClosed = true
        notification?.end()
        monitor.stop()
        controller.close()
        layers.detach()
        session.close()
        scope.cancel()
    }

    companion object {
        private const val AMBIGUITY_INTERVAL_MILLIS = 4_000L

        /**
         * The galleries of [stops] whose stops are all done or skipped, at least one done, except
         * [visitorGallery]. Pure; covered by tests.
         */
        internal fun visitedGalleries(stops: List<Pair<String, MapJourneyStop.State>>, visitorGallery: String?): Set<String> =
            stops.groupBy({ it.first }, { it.second }).filter { (gallery, states) ->
                gallery != visitorGallery &&
                    states.all { it == MapJourneyStop.State.DONE || it == MapJourneyStop.State.SKIPPED } && MapJourneyStop.State.DONE in states
            }.keys

        /**
         * The fill of a gallery on the journey map: none for the gallery the visitor is in, so its
         * artworks and furniture show, else destination, visited or the standard gallery colour. Pure;
         * covered by tests.
         */
        internal fun fillStyle(gallery: String, destination: String?, visited: Set<String>, visitorGallery: String?): GalleryFill.Style? = when (gallery) {
            visitorGallery -> null
            destination -> GalleryFill.Style.DESTINATION
            in visited -> GalleryFill.Style.VISITED
            else -> GalleryFill.Style.STANDARD
        }

        /**
         * The artwork stops in a gallery ([MapJourneyStop.group]) other than [visitorGallery], in every
         * state: the map draws no marker for them, and they keep their numbers. Artworks outside every
         * gallery and detours stay. Pure; covered by tests.
         */
        internal fun stopsOutsideTheVisitorsGallery(stops: List<MapJourneyStop>, visitorGallery: String?): Set<String> =
            stops.mapNotNullTo(LinkedHashSet()) { stop ->
                val gallery = stop.group
                if (stop.kind == MapJourneyStop.Kind.DETOUR || gallery == null || gallery == visitorGallery) null else stop.id
            }

        /**
         * The dots of the artworks that have no numbered marker: every artwork while the numbers are
         * hidden ([showsNumbers] false), else the artworks in [hiddenStopIds] and the skipped ones. A
         * visited artwork has none (iOS 1.50.4). A detour and a stop without
         * a floor have none. Nagarro reported the artworks as disappearing
         * from the map (PM, Monday "Artwork icons disappearing from the map" and "Numbers diappearing",
         * 2026-11-15; iOS 1.43.0). Pure; covered by tests.
         */
        internal fun stopDots(stops: List<MapJourneyStop>, hiddenStopIds: Set<String>, showsNumbers: Boolean): List<JourneyMapLayers.StopDot> =
            stops.mapNotNull { stop ->
                val level = stop.floor?.level ?: return@mapNotNull null
                if (stop.kind == MapJourneyStop.Kind.DETOUR || stop.state == MapJourneyStop.State.DONE) return@mapNotNull null
                if (showsNumbers && stop.id !in hiddenStopIds && stop.state != MapJourneyStop.State.SKIPPED) return@mapNotNull null
                val style = when (stop.state) {
                    MapJourneyStop.State.PENDING -> JourneyMapLayers.StopDot.Style.PENDING
                    MapJourneyStop.State.ACTIVE, MapJourneyStop.State.REACHED -> JourneyMapLayers.StopDot.Style.ACTIVE
                    MapJourneyStop.State.DONE -> JourneyMapLayers.StopDot.Style.VISITED
                    MapJourneyStop.State.SKIPPED -> JourneyMapLayers.StopDot.Style.SKIPPED
                }
                JourneyMapLayers.StopDot(Coordinate(stop.coordinate.latitude, stop.coordinate.longitude), level, style)
            }

        /**
         * The pins in the artworks' markers ([GadSettings.showsStopIcons]): one for each marker the
         * map draws. With [showsMarkers] false (`MapStyle.journeyStopsHidden`) only the visited
         * artworks have a marker. A skipped artwork, an artwork in [hiddenStopIds], a detour and a
         * stop without a floor have none (iOS 1.59.0). Pure; covered by tests.
         */
        internal fun stopIcons(stops: List<MapJourneyStop>, hiddenStopIds: Set<String>, showsMarkers: Boolean): List<JourneyMapLayers.StopIcon> =
            stops.mapNotNull { stop ->
                val level = stop.floor?.level ?: return@mapNotNull null
                if (stop.kind == MapJourneyStop.Kind.DETOUR || stop.state == MapJourneyStop.State.SKIPPED || stop.id in hiddenStopIds) return@mapNotNull null
                if (!showsMarkers && stop.state != MapJourneyStop.State.DONE) return@mapNotNull null
                val isCurrent = stop.state == MapJourneyStop.State.ACTIVE || stop.state == MapJourneyStop.State.REACHED
                JourneyMapLayers.StopIcon(Coordinate(stop.coordinate.latitude, stop.coordinate.longitude), level, isCurrent)
            }

        /** Whether the artworks' markers show. Pure; covered by tests. */
        internal fun showsArtworkMarkers(guidesToGalleryFirst: Boolean, hasGalleryAhead: Boolean, isInGallery: Boolean, isActiveStopInGallery: Boolean): Boolean {
            if (!guidesToGalleryFirst) return true
            return !hasGalleryAhead && (isInGallery || !isActiveStopInGallery)
        }

        /** "Rerouting you…" shows after this much routing. */
        private const val REROUTING_DELAY_MILLIS = 500L

        /** The follow zoom: [GadSettings.galleryFollowZoom] in a gallery, in every kind of journey since 1.56.0. Pure; covered by tests. */
        internal fun followZoom(inGallery: Boolean, kind: JourneyKind, settings: GadSettings): Double {
            val zoom = settings.galleryFollowZoom
            return if (inGallery && zoom != null) zoom else settings.followZoom
        }

        /** The states of a stop still to visit: a destination at such a stop makes it the next stop. */
        private val OPEN_STATES = setOf(MapJourneyStop.State.PENDING, MapJourneyStop.State.ACTIVE, MapJourneyStop.State.REACHED)

        /**
         * `true` for a position that shows where the visitor is: positioning is available, or was
         * within [GadSettings.trackingLostAfter], or a privacy zone holds the dot. Before positioning is
         * available in the visit ([TrackingHealth.WAITING]), only a position younger than
         * `trackingLostAfter` counts: a new map gets the SDK's last position at any age. In the field
         * test of 2026-11-06 it was 44 min old, from a wristband that another phone had taken over
         * (iOS 1.35.0). Pure; covered by tests.
         */
        internal fun isLive(health: TrackingHealth, positionAge: Duration?, settings: GadSettings): Boolean {
            if (positionAge == null) return false
            return when (health) {
                TrackingHealth.TRACKING, TrackingHealth.PRIVACY_ZONE -> true
                TrackingHealth.LOST_PLACE, TrackingHealth.STOPPED_RESPONDING -> false
                TrackingHealth.WAITING -> positionAge < settings.trackingLostAfter
            }
        }

        /**
         * The stop the camera shows without a live position: the detour, else the active stop, else
         * the first stop that is not done or skipped. Pure; covered by tests.
         */
        internal fun stopWithoutPosition(detour: MapJourneyStop?, active: MapJourneyStop?, journey: MapJourney): MapJourneyStop? =
            detour ?: active ?: journey.stops.firstOrNull { it.state in OPEN_STATES }

        /** The navigator's off-route events, not reported while the journey is paused. Pure; covered by tests. */
        /**
         * The label shape of each gallery with a known type, by the id of the gallery's POI: the
         * type is the title of the POI's amenity. Pure; covered by tests.
         */
        internal fun galleryLabelShapes(
            destinations: List<GalleryDestination>,
            places: List<VenuePlace>,
            amenityTitles: Map<String, String>,
        ): Map<String, JourneyMapLayers.GalleryMarker.Shape> {
            val amenityIds = buildMap { places.forEach { place -> place.amenityId?.let { putIfAbsent(place.id, it) } } }
            return buildMap {
                destinations.forEach { destination ->
                    val shape = JourneyMapLayers.GalleryMarker.Shape.of(amenityIds[destination.placeId]?.let { amenityTitles[it] })
                    if (shape != null) putIfAbsent(destination.placeId, shape)
                }
            }
        }

        /**
         * Whether a gallery change takes the follow again: the setting is on, the camera does not
         * follow, the journey is not paused, the floor guide is not shown and a position exists.
         * Pure; covered by tests. iOS `followsAgain` (1.63.0).
         */
        internal fun followsAgain(
            settings: GadSettings,
            isFollowing: Boolean,
            isPaused: Boolean,
            isFloorGuideActive: Boolean,
            hasPosition: Boolean,
        ): Boolean = settings.followsAgainAtGalleryChange && !isFollowing && !isPaused && !isFloorGuideActive && hasPosition

        /**
         * Whether a still, free camera may take the follow again: the journey is not paused, the lift
         * or stairs view and the start zoom are not running, the map shows no place the visitor
         * picked and no list, and the map shows the visitor's floor. Without a position it may not.
         * Pure; covered by tests. iOS `followsAgainAfterIdle` (1.75.0).
         */
        internal fun followsAgainAfterIdle(
            isPaused: Boolean,
            isFloorGuideActive: Boolean,
            isStartZoomPending: Boolean,
            showsPlace: Boolean,
            visitorLevel: Double?,
            shownLevel: Double,
        ): Boolean {
            if (isPaused || isFloorGuideActive || isStartZoomPending || showsPlace || visitorLevel == null) return false
            return VenueLevel.same(visitorLevel, shownLevel)
        }

        internal fun isRouteDeviation(event: JourneyEvent): Boolean =
            event is JourneyEvent.LeftRoute || event is JourneyEvent.FarFromRoute ||
                event is JourneyEvent.OffRouteTooLong || event == JourneyEvent.ReturnedToRoute

        /** No connector this close to the route's end (metres). */
        private const val CONNECTOR_END_METERS = 2.0

        /**
         * Whether the line from the visitor to the route is drawn at [meters] between them: up to
         * [GadSettings.routeConnectorMaximumMeters]. A longer line crosses walls. Pure; covered by
         * tests. iOS `connectsRoute` (1.65.0).
         */
        internal fun connectsRoute(meters: Double, settings: GadSettings): Boolean =
            settings.connectsRouteToPosition && meters <= settings.routeConnectorMaximumMeters
    }
}
