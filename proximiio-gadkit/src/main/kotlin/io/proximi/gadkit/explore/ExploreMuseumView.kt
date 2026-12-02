package io.proximi.gadkit.explore

import io.proximi.map.live.ProximiioMapSession
import androidx.compose.animation.core.animateFloatAsState
import kotlin.time.Duration
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.withFrameNanos
import java.util.Locale
import io.proximi.gadkit.MeasurementLog
import io.proximi.gadkit.map.KindIcon
import io.proximi.gadkit.map.VenueGlyphs
import io.proximi.gadkit.map.VenueTitles
import io.proximi.gadkit.map.LevelChangerPlace
import io.proximi.gadkit.map.VenueCone
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.mutableIntStateOf
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.geometry.LatLng
import io.proximi.map.kit.MapContentInsets
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.animateContentSize
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import io.proximi.gadkit.map.MapDiagnostics
import io.proximi.gadkit.map.venueFeatures
import io.proximi.gadkit.map.catalogue
import io.proximi.gadkit.FieldLog
import io.proximi.gadkit.map.AmenityListing
import io.proximi.gadkit.map.AmenityKind
import io.proximi.map.live.AmenityIcon
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.proximi.gadkit.Coordinate
import io.proximi.gadkit.R
import io.proximi.gadkit.VenueService
import io.proximi.gadkit.designsystem.GadTextStyle
import io.proximi.gadkit.designsystem.GlassStrength
import io.proximi.gadkit.designsystem.Palette
import io.proximi.gadkit.designsystem.ProvideGlassBackdrop
import io.proximi.gadkit.designsystem.glassBackdrop
import io.proximi.gadkit.designsystem.glassShadow
import io.proximi.gadkit.designsystem.glassSurface
import io.proximi.gadkit.designsystem.rememberGlassBackdrop
import io.proximi.gadkit.map.FloorWithoutPositioningGuide
import io.proximi.gadkit.map.Gallery
import io.proximi.gadkit.map.GalleryFill
import io.proximi.gadkit.map.GlassSquareButton
import io.proximi.gadkit.map.GuidanceText
import io.proximi.gadkit.map.JourneyMapLayers
import io.proximi.gadkit.map.MapIcon
import io.proximi.gadkit.map.MapLanguage
import io.proximi.gadkit.map.MapLoadingSpinner
import io.proximi.gadkit.map.MapStyle
import io.proximi.gadkit.map.PlaceFraming
import io.proximi.gadkit.map.VenueLevel
import io.proximi.gadkit.map.VenuePlace
import io.proximi.gadkit.map.gadIcon
import io.proximi.gadkit.map.levelChangers
import io.proximi.gadkit.map.places
import io.proximi.gadkit.map.softEdges
import io.proximi.gadkit.map.venueGeofences
import io.proximi.map.compose.ProximiioMap
import io.proximi.map.compose.rememberProximiioMapSession
import io.proximi.map.core.FloorKey
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

/** The lists of the Explore Museum map. */
internal enum class ExploreTab(val title: Int) {
    SPACES(R.string.spaces),
    HIGHLIGHTS(R.string.highlights),
    AMENITIES(R.string.amenities),
}

/** What the panel over the lower part of the map shows. */
internal sealed interface ExplorePanel {
    data class TabList(val tab: ExploreTab) : ExplorePanel
    data object Legend : ExplorePanel
}

/**
 * The Explore Museum map (Figma "Explore Museum", node 12129:102006; PM screens 2026-10-23), as
 * iOS `ExploreMuseumView`. "Level N" and the floor changer are at the top. The legend button and
 * the Spaces, Highlights and Amenities tabs are at the bottom. A tab opens its list over the map
 * ([ExploreCatalog]); the legend button opens the map legend (PM, Monday "Explore Museum: Map legend
 * missing", 2026-10-23). A row, or a tap on a gallery or a POI, shows its floor and its card. The
 * galleries of the shown floor are filled with the level colour; while a gallery's card is open, the
 * other galleries are lighter.
 *
 * The visitor is not at the museum here: the map has no position dot, no route and a camera that
 * does not follow ([MapStyle.exploreOptions]). The design's About the Building and Collections tabs
 * have no content in the app (DAILY-CALL N14).
 */
@Composable
internal fun ExploreMuseumView(venue: VenueService, modifier: Modifier = Modifier, onPlayVideo: ((galleryRemoteId: String?, poiId: String) -> Unit)? = null) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val language = MapLanguage.forAppLanguage(LocalConfiguration.current.locales[0]?.language)
    val settings = remember { venue.settings }
    val created = rememberProximiioMapSession(venue.sdk, MapStyle.exploreOptions(language, settings))
    // The amenity icons, once per session, before the map registers the venue's icons.
    val session = remember(created) { created.also { MapStyle.useAmenityIcons(it, context, galleryIcons = true, venueIcons = settings.usesVenueAmenityIcons) } }
    SideEffect { if (session.options.language != language) session.options = session.options.copy(language = language) }

    val layers = remember { JourneyMapLayers() }
    DisposableEffect(layers) { onDispose { layers.detach() } }

    var catalog by remember { mutableStateOf(ExploreCatalog()) }
    var level by remember { mutableStateOf(0.0) }
    // The open list or the legend, or `null` for the map alone.
    var panel by remember { mutableStateOf<ExplorePanel?>(null) }
    // When the visitor asked for the open list (`System.nanoTime`), until its field log line is written.
    var listRequestedAtNanos by remember { mutableStateOf<Long?>(null) }
    // Field log only: the time from the tap on the tab to the list on screen.
    (panel as? ExplorePanel.TabList)?.let { list ->
        LaunchedEffect(list.tab) {
            val start = listRequestedAtNanos ?: return@LaunchedEffect
            listRequestedAtNanos = null
            // The frame that shows the list.
            withFrameNanos { }
            FieldLog.log(MeasurementLog.listLine(list.tab.name.lowercase(Locale.ROOT), items(list.tab, catalog).size, MeasurementLog.millisecondsSince(start)))
        }
    }
    // The amenities' icons from the venue data, by amenity id.
    var amenityIcons by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    // The place whose card is open.
    var selected by remember { mutableStateOf<ExploreItem?>(null) }
    var hasFramed by remember { mutableStateOf(false) }
    // The start has set the first level and the camera.
    var isFramed by remember { mutableStateOf(false) }
    // The map is on screen (`GadSettings.exploreMapRevealMaximumSeconds`).
    var isRevealed by remember { mutableStateOf(settings.exploreMapRevealMaximumSeconds <= Duration.ZERO) }
    val openedAtNanos = remember { System.nanoTime() }

    fun reveal(reason: String) {
        if (isRevealed) return
        isRevealed = true
        FieldLog.log("explore map shown: $reason · ${MeasurementLog.millisecondsSince(openedAtNanos)} ms after the view started")
    }

    /**
     * Shows the map when the map library has nothing left to draw after the camera was set, or after
     * `GadSettings.exploreMapRevealMaximumSeconds`.
     */
    suspend fun revealWhenDrawn() {
        if (isRevealed) return
        val framedAtNanos = System.nanoTime()
        // The library reports the idle map once. A map that was idle before the camera was set draws
        // the new frame without a report.
        val wasIdle = session.venueDrawing.value == ProximiioMapSession.VenueDrawing.IDLE
        while (true) {
            val reason = ExploreReveal.reason(
                elapsedSeconds = MeasurementLog.millisecondsSince(framedAtNanos) / 1000.0,
                isIdle = session.venueDrawing.value == ProximiioMapSession.VenueDrawing.IDLE,
                wasIdleAtFrame = wasIdle,
                hasError = session.lastError.value != null,
                maximumSeconds = settings.exploreMapRevealMaximumSeconds.inWholeMilliseconds / 1000.0,
            )
            if (reason != null) return reveal(reason)
            delay(50)
        }
    }
    // The visitor picked a floor or a place: the first framing keeps it.
    var hasPicked by remember { mutableStateOf(false) }
    // The features the map does not draw: artworks, level changers (drawn by `layers`) and the
    // amenities of [AmenityKind].
    var hiddenFeatureIds by remember { mutableStateOf(emptySet<String>()) }
    // The size of the map, in px.
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    // The MapLibre map, to place the card's line and dot on the picked place.
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    // Counts the camera moves: the line and the dot follow the place when the visitor moves the map.
    var cameraMoves by remember { mutableIntStateOf(0) }
    // The top of the screen and the bottom of the floor changer, in px in the root. The open panel stays
    // under the floor changer, so every level button is usable when it is open (Nagarro, 2026-11-30; iOS 1.78.0).
    var screenTop by remember { mutableFloatStateOf(0f) }
    var floorChangerBottom by remember { mutableFloatStateOf(0f) }
    val density = resources.displayMetrics.density

    // The map area under the level title and above the tab bar.
    val insets = FloorWithoutPositioningGuide.insets(density, top = 130, left = 30, bottom = 120, right = 30)

    /**
     * The lists, at the start and after a change of the venue data or the language. The map is
     * changed on the main thread: in UI tests Compose resumes an effect on the thread of the call it
     * waited for.
     */
    suspend fun load(): Unit = withContext(Dispatchers.Main.immediate) {
        val allPlaces = venue.places(language)
        val entranceAmenityId = venue.settings.galleryEntranceAmenityId
        val places = VenuePlace.withoutGalleryEntrances(allPlaces, entranceAmenityId)
        val amenities = venue.catalogue()
        amenityIcons = withContext(Dispatchers.Default) {
            amenities.mapNotNull { amenity -> amenity.icon?.let(AmenityIcon::rasterImage)?.let { amenity.id to it.asImageBitmap() } }.toMap()
        }
        val categories = amenities.mapNotNull { amenity -> amenity.title?.let { amenity.id to it } }.toMap()
        val levelChangers = venue.levelChangers()
        // The glyphs of the amenity kinds from the venue data (iOS 1.68.0).
        val usedAmenities = (allPlaces.mapNotNull { it.amenityId } + levelChangers.mapNotNull { it.amenityId }).toSet()
        // The names of the amenity kinds from the venue data (iOS 1.70.0).
        VenueTitles.update(amenities, usedAmenities, venue.settings.usesVenueAmenityTitles, venue.settings.venueDataLanguage)
        if (VenueGlyphs.update(amenities, usedAmenities, amenityIcons.mapValues { it.value.asAndroidBitmap() }, venue.settings.usesVenueAmenityIcons)) {
            layers.kindGlyphsChanged()
        }
        val changerTypes = levelChangers.map { it.featureType }.toSet()
        val changerTitles = mapOf("elevator" to R.string.elevator, "staircase" to R.string.stairs)
            .filterKeys { it in changerTypes }
            .mapValues { (_, title) -> resources.getString(title) }
        // The features once: the galleries, the field log and the cones.
        val features = venue.venueFeatures()
        val destinations = Gallery.destinations(venue.venueGeofences(), places, features)
        if (FieldLog.isEnabled) {
            val polygons = destinations.values.count { it.polygon != null }
            val outlines = Gallery.polygonOutlines(features).size
            FieldLog.log("explore: ${destinations.size} galleries · $polygons filled on their polygon, ${destinations.size - polygons} on their geofence · $outlines gallery polygons in the venue data")
        }
        catalog = ExploreCatalog.of(places, destinations, categories, changerTitles, AmenityListing.facilities(amenities))
        layers.updateLevelChangers(levelChangers, LevelChangerPlace.amenityIcons(amenities, amenityIcons.mapValues { it.value.asAndroidBitmap() }))
        layers.updateCones(VenueCone.all(features))
        // The artworks are not drawn: the galleries and the Highlights list show them. Nor are the
        // amenities: the Amenities list and the card's dot show them (PM, Monday "Explore museum view:
        // default map view", 2026-10-26). Nor are the gallery entrances (iOS 1.43.0).
        val amenityPlaces = places.filter { place -> !place.isArtwork && AmenityKind.entries.any { it.matches(place) } }
        hiddenFeatureIds = levelChangers.map { it.id }.toSet() + places.filter { it.isArtwork }.map { it.id } + amenityPlaces.map { it.id } +
            VenuePlace.galleryEntranceIds(allPlaces, entranceAmenityId)
        selected = selected?.let { current -> catalog.all.firstOrNull { it.id == current.id } }
    }

    fun show(newLevel: Double) {
        session.select(FloorKey(newLevel))
        level = newLevel
        if (selected?.let { VenueLevel.same(it.level, newLevel) } == false) selected = null
    }

    /**
     * Closes the panel, shows [item]'s floor and opens its card. The place is framed around the card's
     * target point ([ExploreCalloutLayout]).
     */
    fun show(item: ExploreItem) {
        panel = null
        show(item.level)
        selected = item
        val bounds = PlaceFraming.bounds(ExploreCalloutLayout.framedPoints(item), settings.amenityFramingMinimumMeters) ?: return
        val framing = ExploreCalloutLayout.framingInsets(mapSize.width / density, mapSize.height / density)
        session.camera.fitBounds(
            bounds,
            MapContentInsets(topPx = framing.top * density.toDouble(), leftPx = framing.left * density.toDouble(), bottomPx = framing.bottom * density.toDouble(), rightPx = framing.right * density.toDouble()),
            animated = true,
        )
    }

    LaunchedEffect(session, language) {
        load()
        if (hasFramed) {
            // After a change of the language during the wait.
            if (isFramed) revealWhenDrawn()
            return@LaunchedEffect
        }
        hasFramed = true
        // A floor the visitor picked while the venue loaded stays.
        if (!hasPicked) withContext(Dispatchers.Main.immediate) {
            // The lowest floor with a gallery, framed on the whole museum.
            show(catalog.spaces.minOfOrNull { it.level } ?: catalog.levels.firstOrNull() ?: 0.0)
            // Without the spaces far from the building (GAD PM, on site, 2026-11-19; iOS 1.58.0).
            val outlines = catalog.spaces.map { it.framedPoints }
            val maximum = settings.exploreFramingMaximumMeters
            val framed = PlaceFraming.nearTheMedianCentre(outlines, maximum)
            val distances = PlaceFraming.distancesFromTheMedianCentre(outlines)
            val far = catalog.spaces.zip(distances).filter { maximum != null && it.second > maximum }.map { "${it.first.title} ${it.second.toInt()} m" }
            FieldLog.log(
                "explore frame: ${framed.size} of ${outlines.size} spaces · farthest ${(distances.maxOrNull() ?: 0.0).toInt()} m" +
                    if (far.isEmpty()) "" else " · left out: " + far.joinToString(", "),
            )
            PlaceFraming.bounds(framed.flatten(), minimumMeters = 60.0)?.let { bounds ->
                session.camera.fitBounds(bounds, insets, animated = false)
            }
        }
        isFramed = true
        revealWhenDrawn()
    }
    // The map shows after `mapLoadingTimeout` whatever the start does.
    LaunchedEffect(Unit) {
        delay(settings.mapLoadingTimeout)
        reveal("after the loading timeout")
    }
    LaunchedEffect(session, language) { venue.data.version.drop(1).collect { load() } }
    LaunchedEffect(session) { MapDiagnostics.follow(session, "explore", this) }

    // A floor picked on the map itself.
    LaunchedEffect(session) {
        session.selectedFloor.collect { floor ->
            if (VenueLevel.same(floor.level, level)) return@collect
            level = floor.level
        }
    }

    // The galleries of the shown floor and the marker of a selected amenity.
    LaunchedEffect(catalog, level, selected) {
        val focus = selected?.takeIf { it.kind == ExploreItem.Kind.Space }?.id
        val fills = catalog.spaces.mapNotNull { item -> item.gallery?.let { GalleryFill(it, if (focus == null || focus == item.id) GalleryFill.Style.DESTINATION else GalleryFill.Style.VISITED) } }
        layers.update(fills, level)
    }
    // The selected place's own POI is not drawn: the card's dot marks it (PM, Monday "Explore Museum
    // view: gallery POI view", 2026-10-27).
    LaunchedEffect(hiddenFeatureIds, selected) { session.hiddenFeatureIds = hiddenFeatureIds + listOfNotNull(selected?.id) }
    DisposableEffect(map) {
        val loaded = map
        val listener = MapLibreMap.OnCameraMoveListener { cameraMoves += 1 }
        loaded?.addOnCameraMoveListener(listener)
        onDispose { loaded?.removeOnCameraMoveListener(listener) }
    }

    val currentShow by rememberUpdatedState<(ExploreItem) -> Unit> { item -> show(item) }
    val currentCatalog by rememberUpdatedState(catalog)
    val currentLevel by rememberUpdatedState(level)
    DisposableEffect(session) {
        // A tap on a POI of the lists or inside a gallery opens its card; elsewhere it closes the card.
        session.onFeatureTap = { identifiers, coordinate ->
            val all = currentCatalog.all
            val item = identifiers.firstNotNullOfOrNull { id -> all.firstOrNull { it.id == id } }
                ?: currentCatalog.space(Coordinate(coordinate.latitude, coordinate.longitude), currentLevel)
            if (item != null) {
                currentShow(item)
            } else {
                panel = null
                selected = null
            }
        }
        onDispose { session.onFeatureTap = null }
    }

    /** Opens [target], or closes it when it is open. */
    fun toggle(target: ExplorePanel) {
        if (panel == target) {
            panel = null
        } else {
            selected = null
            if (target is ExplorePanel.TabList) listRequestedAtNanos = System.nanoTime()
            panel = target
        }
    }

    BackHandler(enabled = panel != null) { panel = null }

    val backdrop = rememberGlassBackdrop()
    val mapAlpha by animateFloatAsState(if (isRevealed) 1f else 0f, tween(250), label = "exploreMapReveal")
    Box(modifier.fillMaxSize().onSizeChanged { mapSize = it }.onGloballyPositioned { screenTop = it.positionInRoot().y }) {
        ProximiioMap(
            session = session,
            // Hidden until the whole venue is drawn (`GadSettings.exploreMapRevealMaximumSeconds`).
            modifier = Modifier.fillMaxSize().glassBackdrop(backdrop).softEdges(cornerRadius = 40.dp).graphicsLayer { alpha = mapAlpha },
            configure = { canvas ->
                layers.attach(canvas)
                canvas.onStyleLoaded { loaded, _ -> map = loaded }
            },
        )
        ProvideGlassBackdrop(backdrop) {
            MapLoadingSpinner(session, settings.mapLoadingTimeout, isBusy = !isRevealed)
            val card = selected
            AnimatedVisibility(visible = panel == null && card != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
                val shown = remember { mutableStateOf(card) }
                card?.let { shown.value = it }
                shown.value?.let { item ->
                    // Read on every camera move: the line and the dot follow the place.
                    val point = remember(cameraMoves, item, map, mapSize) {
                        map?.projection?.toScreenLocation(LatLng(item.coordinate.latitude, item.coordinate.longitude))?.let { Offset(it.x, it.y) }
                    }
                    ExploreCallout(item, amenityIcons, mapSize, point, onPlayVideo, onClose = { selected = null })
                }
            }
            AnimatedVisibility(
                visible = panel != null,
                enter = slideInVertically(tween(250)) { it },
                exit = slideOutVertically(tween(250)) { it },
            ) {
                // Keeps the closing panel on screen while it slides out.
                val shown = remember { mutableStateOf(panel ?: ExplorePanel.Legend) }
                panel?.let { shown.value = it }
                val fraction = if (shown.value == ExplorePanel.Legend) settings.exploreLegendPanelHeightFraction else settings.exploreListPanelHeightFraction
                Panel(
                    shown.value, catalog, amenityIcons, fraction.toFloat(),
                    floorChangerBottom = floorChangerBottom - screenTop,
                    onPick = { hasPicked = true; show(it) },
                    onClose = { panel = null },
                )
            }
            // After the panel, so the floor changer stays above the open panel and the level buttons are
            // always usable (Nagarro, 2026-11-30: the Spaces panel covered the lowest level button; iOS 1.77.0).
            Header(
                level, isLevelKnown = isFramed, catalog.levels,
                onPick = { hasPicked = true; show(it) },
                onFloorChangerBottom = { floorChangerBottom = it },
            )
            Column(
                Modifier.fillMaxSize().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
            ) {
                TabBar(panel, onToggle = ::toggle)
            }
        }
    }
}

/** When the hidden Explore map shows (`GadSettings.exploreMapRevealMaximumSeconds`), as iOS `revealReason` (1.76.0). */
internal object ExploreReveal {
    /** Seconds a map that was idle before the camera was set gets to draw the new frame. */
    const val SETTLE_SECONDS: Double = 0.5

    /** Why the hidden map shows now, [elapsedSeconds] after the camera was set; `null` while it waits. Pure; covered by tests. */
    fun reason(elapsedSeconds: Double, isIdle: Boolean, wasIdleAtFrame: Boolean, hasError: Boolean, maximumSeconds: Double): String? = when {
        hasError -> "map error"
        elapsedSeconds >= maximumSeconds -> "after the longest wait"
        wasIdleAtFrame -> if (elapsedSeconds >= SETTLE_SECONDS) "drawn before the camera was set" else null
        isIdle -> "venue drawn"
        else -> null
    }
}

/** The height of the Explore list or legend panel, as iOS `panelView` (1.78.0). */
internal object ExplorePanelHeight {
    /** The gap the panel keeps under the open floor changer. */
    val FLOOR_CHANGER_GAP: Dp = 12.dp

    /**
     * The panel takes [fraction] of [mapHeight], but never rises over the floor changer: its top stays
     * [gap] under [floorChangerBottom] (all in px from the top of the map). Pure; covered by tests.
     */
    fun px(mapHeight: Float, fraction: Float, floorChangerBottom: Float, gap: Float): Float =
        minOf(mapHeight * fraction, maxOf(0f, mapHeight - floorChangerBottom - gap))
}

/**
 * "Level N" and the floor changer. The level shows when the first level is known ([isLevelKnown]).
 * [onFloorChangerBottom] gets the floor changer's bottom edge in px in the root, also while it opens and closes.
 */
@Composable
private fun Header(level: Double, isLevelKnown: Boolean, levels: List<Double>, onPick: (Double) -> Unit, onFloorChangerBottom: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.Top) {
        // Regular 24 as in the Figma frame 12129:102006 (PM, Monday "Font size and style", 2026-10-26).
        Text(
            stringResource(R.string.level_n, level.roundToInt()),
            Modifier.padding(top = 8.dp).graphicsLayer { alpha = if (isLevelKnown) 1f else 0f }.testTag("exploreLevel"),
            style = GadTextStyle.H1Regular.textStyle,
            color = Palette.ink,
        )
        Spacer(Modifier.weight(1f))
        // Shown once the museum's levels are known, so its menu is never empty.
        if (levels.isNotEmpty()) {
            FloorChanger(level, levels, onPick, Modifier.onGloballyPositioned { onFloorChangerBottom(it.positionInRoot().y + it.size.height) })
        }
    }
}

/**
 * The floor changer of the PM screens: the level in a tile of the level colour, a chevron under it,
 * in a frosted frame. Open, it shows a glass button for each of the museum's levels, highest first,
 * the shown level in bold, and a chevron that closes it (PM, Monday "Explore museum: Level selector
 * dropdown", 2026-10-28).
 */
@Composable
private fun FloorChanger(level: Double, levels: List<Double>, onPick: (Double) -> Unit, modifier: Modifier = Modifier) {
    var isShowingLevels by remember { mutableStateOf(false) }
    val label = GuidanceText.floorLabel(level)
    val color = Palette.level(level.roundToInt())
    // From the bottom leading corner (100 %) to the top trailing corner (45 %).
    val tile = Brush.linearGradient(listOf(color, color.copy(alpha = 0.45f)), start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(Float.POSITIVE_INFINITY, 0f))
    val description = stringResource(R.string.floor_x, label)
    val close = stringResource(R.string.close)
    Column(
        modifier
            .glassSurface(RoundedCornerShape(14.dp), GlassStrength.Frosted)
            .animateContentSize(tween(200))
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 4.dp)
            .testTag("exploreFloorChanger"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (isShowingLevels) 8.dp else 4.dp),
    ) {
        if (isShowingLevels) {
            levels.asReversed().forEach { candidate ->
                val isShown = VenueLevel.same(candidate, level)
                GlassSquareButton(
                    onClick = {
                        isShowingLevels = false
                        onPick(candidate)
                    },
                    contentDescription = stringResource(R.string.level_n, candidate.roundToInt()),
                    isSelected = isShown,
                ) {
                    Text(
                        GuidanceText.floorLabel(candidate),
                        style = (if (isShown) GadTextStyle.BodyBold else GadTextStyle.BodyRegular).textStyle,
                        color = Palette.ink,
                    )
                }
            }
            Box(
                Modifier
                    .size(width = 50.dp, height = 18.dp)
                    .clickable(remember { MutableInteractionSource() }, indication = ripple(), role = Role.Button) { isShowingLevels = false }
                    .semantics { contentDescription = close },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null, Modifier.size(11.dp).rotate(180f), tint = Palette.ink)
            }
        } else {
            Column(
                Modifier
                    .clickable(remember { MutableInteractionSource() }, indication = ripple(), role = Role.Button) { isShowingLevels = true }
                    .semantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(46.dp).background(tile, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Text(label, style = GadTextStyle.BodyBold.textStyle, color = Palette.ink)
                }
                Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null, Modifier.size(11.dp), tint = Palette.ink)
            }
        }
    }
}

/** The legend button and the Spaces, Highlights and Amenities tabs. */
@Composable
private fun TabBar(panel: ExplorePanel?, onToggle: (ExplorePanel) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassSquareButton(
            onClick = { onToggle(ExplorePanel.Legend) },
            contentDescription = stringResource(R.string.map_legend),
            isSelected = panel == ExplorePanel.Legend,
        ) {
            MapIcon(R.drawable.ic_list, size = 20)
        }
        Row(
            Modifier
                .weight(1f)
                .height(50.dp)
                .glassSurface(RoundedCornerShape(12.dp), GlassStrength.Frosted)
                .padding(5.dp),
        ) {
            ExploreTab.entries.forEach { item ->
                val isSelected = panel == ExplorePanel.TabList(item)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(if (isSelected) Modifier.border(1.dp, Palette.ink, RoundedCornerShape(10.dp)) else Modifier)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(remember { MutableInteractionSource() }, indication = ripple(), role = Role.Tab) { onToggle(ExplorePanel.TabList(item)) }
                        .semantics { selected = isSelected },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(item.title), style = GadTextStyle.BodySmallRegular.textStyle, color = Palette.ink)
                }
            }
        }
    }
}

/** A list or the legend over the lower part of the map. Dragging its top edge down closes it. */
@Composable
private fun Panel(
    panel: ExplorePanel,
    catalog: ExploreCatalog,
    icons: Map<String, ImageBitmap>,
    /** The fraction of the map height the panel takes (`GadSettings.exploreListPanelHeightFraction`, `exploreLegendPanelHeightFraction`). */
    heightFraction: Float,
    /** The floor changer's bottom edge in px from the top of the map; the panel stays under it. */
    floorChangerBottom: Float,
    onPick: (ExploreItem) -> Unit,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val closeDistance = with(density) { 60.dp.toPx() }
    val gap = with(density) { ExplorePanelHeight.FLOOR_CHANGER_GAP.toPx() }
    // The tab bar: the navigation bar, 16 dp, the bar's 50 dp and 6 dp.
    val tabBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 72.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Follows the floor changer's animated edge, since it reads its measured bottom (iOS 1.78.0).
        val panelHeight = with(density) {
            ExplorePanelHeight.px(constraints.maxHeight.toFloat(), heightFraction, floorChangerBottom, gap).toDp()
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(panelHeight)
                .glassSurface(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp), GlassStrength.Frosted)
                .testTag("explorePanel"),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var dragged = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dragged = 0f },
                            onDragEnd = { if (dragged > closeDistance) onClose() },
                        ) { _, amount -> dragged += amount }
                    }
                    .padding(start = 24.dp, end = 24.dp, top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.width(44.dp).height(5.dp).background(Palette.ink.copy(alpha = 0.25f), CircleShape))
                Row(Modifier.fillMaxWidth()) {
                    val title = when (panel) {
                        is ExplorePanel.TabList -> stringResource(panel.tab.title)
                        ExplorePanel.Legend -> stringResource(R.string.map_legend)
                    }
                    val style = if (panel == ExplorePanel.Legend) GadTextStyle.BodySmallSemiBold else GadTextStyle.CardTitle
                    Text(title, Modifier.alignByBaseline(), style = style.textStyle, color = Palette.ink)
                    Spacer(Modifier.weight(1f))
                    if (panel is ExplorePanel.TabList) {
                        Text(summary(panel.tab, catalog), Modifier.alignByBaseline(), style = GadTextStyle.BodySmallRegular.textStyle, color = Palette.ink)
                    }
                }
            }
            // Each panel scrolls on its own: a list opened after another starts at its top.
            key(panel) {
                val content = Modifier.fillMaxWidth().weight(1f).fadesOut(above = tabBarHeight)
                // The last rows scroll up clear of the fade (RPR, Monday "Explore museum: list fade", 2026-10-28).
                val bottom = tabBarHeight + LIST_FADE
                when (panel) {
                    is ExplorePanel.TabList -> TabList(items(panel.tab, catalog), icons, onPick, content, bottom)
                    ExplorePanel.Legend -> Legend(catalog, icons, content, bottom)
                }
            }
        }
    }
}

private fun items(tab: ExploreTab, catalog: ExploreCatalog): List<ExploreItem> = when (tab) {
    ExploreTab.SPACES -> catalog.spaces
    ExploreTab.HIGHLIGHTS -> catalog.highlights
    ExploreTab.AMENITIES -> catalog.amenities
}

/** "8 spaces · 4 levels", "6 works", "12 amenities · 5 levels". */
@Composable
private fun summary(tab: ExploreTab, catalog: ExploreCatalog): String {
    val items = items(tab, catalog)
    val count = items.size
    val levelCount = items.map { it.level.roundToInt() }.distinct().size
    val levels = pluralStringResource(R.plurals.n_levels, levelCount, levelCount)
    return when (tab) {
        ExploreTab.SPACES -> pluralStringResource(R.plurals.n_spaces, count, count) + " · " + levels
        ExploreTab.HIGHLIGHTS -> pluralStringResource(R.plurals.n_works, count, count)
        ExploreTab.AMENITIES -> pluralStringResource(R.plurals.n_amenities, count, count) + " · " + levels
    }
}

/**
 * Fades the content out toward [above] dp from its bottom and leaves that part clear: the rows do
 * not show through the glass of the tab bar.
 */
private fun Modifier.fadesOut(above: Dp, fade: Dp = LIST_FADE): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (size.height <= 0f) return@drawWithContent
            val end = ((size.height - above.toPx()) / size.height).coerceIn(0f, 1f)
            val start = ((size.height - above.toPx() - fade.toPx()) / size.height).coerceIn(0f, end)
            drawRect(
                Brush.verticalGradient(0f to Color.Black, start to Color.Black, end to Color.Transparent, 1f to Color.Transparent),
                blendMode = BlendMode.DstIn,
            )
        }

/** The rows of a list, by level. */
@Composable
private fun TabList(items: List<ExploreItem>, icons: Map<String, ImageBitmap>, onPick: (ExploreItem) -> Unit, modifier: Modifier, bottom: Dp) {
    val groups = ExploreCatalog.byLevel(items)
    LazyColumn(
        modifier,
        // Clear of the tab bar and the fade above it.
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = bottom),
    ) {
        if (groups.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.nothing_here_yet),
                    Modifier.padding(top = 20.dp),
                    style = GadTextStyle.BodySmallRegular.textStyle,
                    color = Palette.ink,
                )
            }
        }
        groups.forEach { group ->
            item(key = "level-${group.level}") {
                Text(
                    stringResource(R.string.level_n, group.level.roundToInt()).uppercase(),
                    Modifier.padding(top = 20.dp, bottom = 4.dp),
                    style = GadTextStyle.Caption.textStyle.copy(letterSpacing = 1.5.sp),
                    color = Palette.ink,
                )
            }
            items(group.items, key = { it.id }) { item ->
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onPick(item) }
                            .padding(vertical = 14.dp)
                            .testTag("exploreRow"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (item.kind != ExploreItem.Kind.Highlight) ExploreIcon(item, icons)
                        ExploreText(item, Modifier.weight(1f))
                        Text(GuidanceText.floorLabel(item.level), style = GadTextStyle.BodyBold.textStyle, color = Palette.ink)
                    }
                    HorizontalDivider(thickness = 1.dp, color = Palette.ink.copy(alpha = 0.12f))
                }
            }
        }
    }
}

/**
 * The map legend of the PM's screen: the facilities and the galleries the museum's POIs use, with
 * their map icons.
 */
@Composable
private fun Legend(catalog: ExploreCatalog, icons: Map<String, ImageBitmap>, modifier: Modifier, bottom: Dp) {
    Row(
        modifier
            .verticalScroll(rememberScrollState())
            // Clear of the tab bar and the fade above it.
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = bottom)
            .testTag("exploreLegend"),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.Top,
    ) {
        LegendColumn(stringResource(R.string.facilities), catalog.legendFacilities, icons, Modifier.weight(1f))
        LegendColumn(stringResource(R.string.galleries), catalog.legendGalleries, icons, Modifier.weight(1f))
    }
}

@Composable
private fun LegendColumn(title: String, entries: List<ExploreLegendEntry>, icons: Map<String, ImageBitmap>, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, style = GadTextStyle.BodySmallRegular.textStyle, color = Palette.ink)
        entries.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LegendGlyph(entry, icons)
                Text(entry.title, style = GadTextStyle.BodySmallBold.textStyle, color = Palette.ink)
            }
        }
    }
}

/**
 * The legend's glyph of an amenity, 30 dp: the design's glyph of its kind, else its icon in the
 * venue data, else a symbol for a gallery category.
 */
@Composable
private fun LegendGlyph(entry: ExploreLegendEntry, icons: Map<String, ImageBitmap>) {
    val kind = AmenityKind.kind(entry.amenityId, entry.title)
    val icon = icons[entry.amenityId]
    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
        when {
            kind != null -> KindIcon(kind.gadIcon, size = 22)
            icon != null -> Image(icon, contentDescription = null, Modifier.fillMaxSize(), filterQuality = FilterQuality.High)
            else -> MapIcon(symbolIcon(ExploreItem.symbol(entry.title)), size = 24)
        }
    }
}

/**
 * The card of a place picked on the map (PM, Monday "Explore Museum view: gallery POI view",
 * 2026-10-26): over the map above the place, a line down to the place, and the place as a black dot
 * in a translucent ring with its title under it. The map frames the place at
 * [ExploreCalloutLayout.target]; the line and the dot follow the place ([point], in px) when the
 * visitor moves the map.
 */
@Composable
private fun ExploreCallout(
    item: ExploreItem,
    icons: Map<String, ImageBitmap>,
    mapSize: IntSize,
    point: Offset?,
    /** Shows a "Play video" button on a gallery's card when set (from [io.proximi.gadkit.ProximiExploreView]). */
    onPlayVideo: ((galleryRemoteId: String?, poiId: String) -> Unit)?,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val (targetX, targetY) = ExploreCalloutLayout.target(mapSize.width.toFloat(), mapSize.height.toFloat())
    val place = point ?: Offset(targetX, targetY)
    val cardBottom = targetY - with(density) { 55.dp.toPx() }
    val ink = Palette.ink
    Box(Modifier.fillMaxSize()) {
        // The place's point is a map screen point, measured from the left, and the map does not mirror
        // in Arabic. So the dot, the line and the title are placed left to right; in Arabic an `offset`
        // in the app's direction put the title on the mirrored side of the dot (iOS 1.82.1, Metis T-2023).
        // The card below keeps the app's direction.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                    if (place.y > cardBottom) {
                        drawLine(ink, Offset(place.x, cardBottom), place, strokeWidth = 1.dp.toPx())
                    }
                    // The black dot in a ring at 30 % with a white border.
                    drawCircle(ink.copy(alpha = 0.3f), radius = 10.5.dp.toPx(), center = place)
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = 11.dp.toPx(), center = place, style = Stroke(width = 1.dp.toPx()))
                    drawCircle(ink, radius = 4.135.dp.toPx(), center = place)
                }
                Text(
                    item.title,
                    Modifier
                        .offset { IntOffset((place.x - 70.dp.toPx()).roundToInt(), (place.y + 18.dp.toPx()).roundToInt()) }
                        .width(140.dp)
                        .clearAndSetSemantics {},
                    style = GadTextStyle.BodySmallBold.textStyle,
                    color = ink,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().height(with(density) { cardBottom.coerceAtLeast(0f).toDp() }).padding(horizontal = 32.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            ExploreCard(item, icons, onPlayVideo, onClose)
        }
    }
}

/**
 * The card of a place on the map: the icon, the title and its lines, the level and a close button. A
 * gallery's card has a "Play video" button when [onPlayVideo] is set (Nagarro, 2026-11-30; iOS 1.77.0).
 */
@Composable
private fun ExploreCard(item: ExploreItem, icons: Map<String, ImageBitmap>, onPlayVideo: ((galleryRemoteId: String?, poiId: String) -> Unit)?, onClose: () -> Unit) {
    val close = stringResource(R.string.close)
    // The gallery's `remote_id` (its GUID for the host app) and its POI id (operator, 2026-12-02, Metis T-2006).
    val video = ExploreVideo.video(item, hasAction = onPlayVideo != null)
    Box(
        Modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(16.dp), GlassStrength.Frosted)
            // Taps on the card do not reach the map under it.
            .pointerInput(Unit) { detectTapGestures {} }
            .testTag("exploreCard"),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (item.kind != ExploreItem.Kind.Highlight) ExploreIcon(item, icons)
                ExploreText(item, Modifier.weight(1f), isCard = true)
                Text(GuidanceText.floorLabel(item.level), style = GadTextStyle.BodyBold.textStyle, color = Palette.ink)
            }
            if (video != null) PlayVideoButton(onClick = {
                FieldLog.log(ExploreVideo.logLine(video))
                onPlayVideo?.invoke(video.galleryRemoteId, video.poiId)
            })
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(36.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClose)
                .semantics { contentDescription = close },
            contentAlignment = Alignment.Center,
        ) {
            MapIcon(R.drawable.ic_map_close, size = 12)
        }
    }
}

/**
 * The "Play video" button of a gallery's card (`ProximiExploreView`'s `onPlayVideo`), as iOS 1.77.0.
 * Since 1.80.0 the button passes the gallery's `remote_id` first and its POI id second; before, only
 * the POI id (operator, 2026-12-02, Metis T-2006). Pure parts covered by tests.
 */
internal object ExploreVideo {
    /** The two values a tap passes to the host app. */
    data class Video(
        /** The gallery POI's `remote_id` as stored, `null` when it has none or an empty one. Never the POI id. */
        val galleryRemoteId: String?,
        /** The gallery's POI id, `<organisation id>:<feature id>`. */
        val poiId: String,
    )

    /** The button of [item]: a gallery's while an action is set, else `null` (no button). */
    fun video(item: ExploreItem, hasAction: Boolean): Video? =
        if (hasAction && item.kind == ExploreItem.Kind.Space) Video(item.remoteId?.takeIf { it.isNotEmpty() }, item.id) else null

    /** The field log line of a tap, the text of iOS 1.80.0: `none` when the gallery has no `remote_id`. */
    fun logLine(video: Video): String = "explore: play video · remote_id ${video.galleryRemoteId ?: "none"} · poi ${video.poiId}"
}

/** A full-width dark button with a play glyph and "Play video", 44 dp high. */
@Composable
private fun PlayVideoButton(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(Palette.ink, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("explorePlayVideo"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Canvas(Modifier.size(11.dp).clearAndSetSemantics {}) {
            val glyph = Path().apply {
                moveTo(size.width * 0.12f, 0f)
                lineTo(size.width, size.height / 2)
                lineTo(size.width * 0.12f, size.height)
                close()
            }
            drawPath(glyph, Palette.white)
        }
        Text(stringResource(R.string.play_video), style = GadTextStyle.BodyBold.textStyle, color = Palette.white)
    }
}

/**
 * The title (italic for an artwork) and the lines under it. The card's text is larger than the list's:
 * Bold 18 and Regular 16 (Figma frame 12129:102006).
 */
@Composable
private fun ExploreText(item: ExploreItem, modifier: Modifier = Modifier, isCard: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            item.title,
            style = (if (isCard) GadTextStyle.LargeBodyBold else GadTextStyle.BodyBold).textStyle,
            fontStyle = if (item.kind == ExploreItem.Kind.Highlight) FontStyle.Italic else FontStyle.Normal,
            color = Palette.ink,
        )
        val lineStyle = if (isCard) GadTextStyle.BodyRegular else GadTextStyle.BodySmallRegular
        item.lines.forEach { line -> Text(line, style = lineStyle.textStyle, color = Palette.ink) }
    }
}

/**
 * The icon in a white circle: the design's glyph of an amenity kind, else the icon of the POI's
 * amenity in the venue data (the icon the map draws), else a symbol for the gallery's category.
 */
@Composable
private fun ExploreIcon(item: ExploreItem, icons: Map<String, ImageBitmap>) {
    val icon = item.amenityId?.let { icons[it] }
    Box(
        Modifier
            .size(44.dp)
            .glassShadow(CircleShape, Color.Black.copy(alpha = 0.08f), offsetY = 2.dp, blur = 6.dp)
            .background(Palette.white, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val kind = item.kind
        when {
            kind is ExploreItem.Kind.Amenity -> KindIcon(kind.kind.gadIcon, size = 22)
            // The data's icon is a 30 px marker, a white circle with the glyph: it fills the circle.
            icon != null -> Image(icon, contentDescription = null, Modifier.fillMaxSize(), filterQuality = FilterQuality.High)
            else -> MapIcon(symbolIcon(ExploreItem.symbol(item.category)), size = 18)
        }
    }
}

private fun symbolIcon(symbol: ExploreItem.Symbol): Int = when (symbol) {
    ExploreItem.Symbol.PALETTE -> R.drawable.ic_explore_palette
    ExploreItem.Symbol.GRID -> R.drawable.ic_explore_grid
    ExploreItem.Symbol.STAR -> R.drawable.ic_explore_star
    ExploreItem.Symbol.COLUMNS -> R.drawable.ic_explore_columns
}

/** The height over which the lists fade out above the tab bar (RPR, Monday "Explore museum: list fade", 2026-10-28; was 30). */
private val LIST_FADE = 90.dp
