package io.proximi.gadkit.visit

import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.proximi.gadkit.FieldLog
import io.proximi.gadkit.R
import io.proximi.gadkit.map.Gallery
import io.proximi.gadkit.visit.JourneyStop
import io.proximi.gadkit.visit.StopState
import io.proximi.gadkit.visit.VisitPlan
import io.proximi.gadkit.designsystem.Emphasis
import io.proximi.gadkit.designsystem.GadTextStyle
import io.proximi.gadkit.designsystem.GlassStrength
import io.proximi.gadkit.designsystem.Palette
import io.proximi.gadkit.designsystem.StopNumberBadge
import io.proximi.gadkit.designsystem.glassSurface
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import io.proximi.gadkit.map.VenuePlace
import io.proximi.gadkit.designsystem.OutlineBadge
import androidx.compose.ui.semantics.contentDescription

/**
 * The journey as a list (Figma "Personalized Journey list"), as iOS `VisitStopList`. Stops are
 * numbered in visit order and grouped under their gallery; visited stops are dimmed; swiping
 * towards the start edge offers Skip; a skipped stop is hidden and the list renumbers. There is no
 * undo (PM, Monday "Undo skip removed", 2026-10-23). A curated tour has no gallery headers and no
 * skip.
 *
 * The gallery of a stop is the artwork's `metadata.gallery_id` named by the gallery geofence, else
 * the gallery outline it lies in. A stop with neither is under its level ("Level 4"), so it does
 * not appear to belong to the gallery above it (PM 2026-10-15).
 */
@Composable
internal fun VisitStopList(model: VisitViewModel, modifier: Modifier = Modifier) {
    val journey = model.progress.journey
    val numbers = VisitPlan.numbers(journey)
    val allowsSkip = model.kind.allowsSkip
    // The journey is paused and `GadSettings.skipsWhilePaused` is off: a swipe asks at once, the model
    // refuses the skip, and a text replaces the swipe hint (iOS 1.59.1).
    val isPaused by model.controller.isPaused.collectAsStateWithLifecycle()
    val isSkipPaused = isPaused && !model.settings.skipsWhilePaused
    // Places by id, for the artist, the badges and the gallery id of a stop.
    val places = remember(model.places) { model.places.associateBy { it.id } }
    val resources = LocalResources.current

    /** The section header of a stop: its gallery, else its level. A curated tour has none. */
    fun section(stop: JourneyStop): String? {
        if (!model.kind.listsGalleries) return null
        places[stop.poiId ?: stop.id]?.galleryId?.let { id -> model.galleryNames[id] }?.let { return it }
        Gallery.containing(stop.coordinate, stop.level, model.galleries)?.let { return it.name }
        return stop.level?.let { resources.getString(R.string.level_n, it.roundToInt()) }
    }
    // One flat list: rows keep their identity when the journey is ordered again.
    val rows = VisitPlan.listRows(VisitPlan.artworks(journey).filter { it.state != StopState.SKIPPED }, ::section)
    // The row whose skip action is revealed. One row at a time.
    var revealedStopId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier,
        // The list starts under the Map / List toggle and is cut there (VisitScreen `LIST_TOP_EDGE`).
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(rows, key = { it.id }) { row ->
            when (row) {
                is VisitPlan.ListRow.Header -> Text(
                    row.title,
                    Modifier.fillMaxWidth().padding(top = 10.dp).testTag("journeyListHeader").semantics { heading() },
                    style = GadTextStyle.LargeBodyBold.textStyle,
                    color = Palette.ink,
                )
                is VisitPlan.ListRow.Stop -> {
                    val stop = row.stop
                    SwipeToSkipRow(
                        isRevealed = revealedStopId == stop.id,
                        onRevealChange = { revealedStopId = if (it) stop.id else null },
                        isEnabled = allowsSkip && SkipSwipe.canSkip(stop),
                        skipsAtSwipe = model.settings.skipsAtSwipe || isSkipPaused,
                        skipsBothWays = model.settings.skipsAtSwipeBothWays,
                        onSkip = {
                            revealedStopId = null
                            // The stop as the journey holds it now: a row can hold an older value
                            // of its stop. A skipped or visited stop is refused (iOS 1.71.2).
                            val current = SkipSwipe.stopToSkip(VisitPlan.artworks(model.progress.journey), stop.id)
                            if (current != null) model.requestSkip(current) else FieldLog.log("list skip: ${stop.id} is not a stop to skip")
                        },
                    ) {
                        StopRow(stop, numbers[stop.id] ?: 0, isRevealed = revealedStopId == stop.id, place = places[stop.poiId ?: stop.id], showsNumbers = model.settings.showsStopNumbers, showsIcons = model.settings.showsStopIcons)
                    }
                }
            }
        }
        // No hint without a stop to skip: every artwork skipped or visited (PM, Monday "When all
        // artworks skipped, remove 'skip artwork' text"; iOS 1.37.1).
        if (allowsSkip && VisitPlan.artworks(journey).any(SkipSwipe::canSkip)) {
            item(key = "hint") {
                Text(
                    stringResource(SkipSwipe.hint(isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl, isSkipPaused = isSkipPaused)),
                    Modifier.padding(top = 10.dp).testTag(if (isSkipPaused) "skipPausedHint" else "skipHint"),
                    style = GadTextStyle.BodyExtraSmall.textStyle,
                    color = Palette.ink,
                )
            }
        }
    }
}

/**
 * A stop as a frosted card (Figma journey list): number badge, title, and the artist or else the
 * floor; "AR" and an audio note from the artwork's `metadata`.
 */
@Composable
private fun StopRow(stop: JourneyStop, number: Int, isRevealed: Boolean, place: VenuePlace?, showsNumbers: Boolean, showsIcons: Boolean) {
    val isVisited = stop.state == StopState.DONE
    val isActive = stop.state == StopState.ACTIVE || stop.state == StopState.REACHED
    val visited = stringResource(R.string.visited)
    Row(
        Modifier
            .fillMaxWidth()
            // White 50 % with a white border over the washed list (RPR frame "4 · + List", Metis T-2033).
            .glassSurface(RoundedCornerShape(12.dp), GlassStrength.Row)
            .semantics(mergeDescendants = true) {
                selected = isActive
                if (isVisited) stateDescription = visited
            }
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StopNumberBadge(
            number = number.takeIf { showsNumbers },
            emphasis = when {
                isRevealed || isActive -> Emphasis.Filled
                isVisited -> Emphasis.Visited
                else -> Emphasis.Normal
            },
            showsIcon = showsIcons,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(stop.title, style = GadTextStyle.BodyMedium.textStyle, color = Palette.ink)
            val artist = place?.artist
            if (artist != null) {
                Text(artist, style = GadTextStyle.BodySmallRegular.textStyle, color = Palette.ink)
            } else {
                stop.level?.let {
                    Text(stringResource(R.string.level_n, it.roundToInt()), style = GadTextStyle.BodySmallRegular.textStyle, color = Palette.ink)
                }
            }
        }
        if (place != null) ArtworkBadges(place)
    }
}

/**
 * "AR" and a note when the artwork has an AR view and audio, in the journey list and on the stop
 * card (PM, Monday "Augmented Reality and Audio symbols").
 */
@Composable
internal fun ArtworkBadges(place: VenuePlace) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (place.hasAR) {
            val description = stringResource(R.string.ar_view)
            OutlineBadge("AR", Modifier.semantics { contentDescription = description })
        }
        if (place.hasAudio) OutlineBadge(R.drawable.ic_music_note, stringResource(R.string.audio))
    }
}

/**
 * Swipe towards the start edge to reveal the skip action (Figma journey list, node 11820:71364):
 * the row slides, its badge turns red, and a glass panel with the skip glyph appears at the end
 * edge. Left in left-to-right layouts, right in right-to-left ones. TalkBack offers "Skip" as an action.
 */
@Composable
private fun SwipeToSkipRow(
    isRevealed: Boolean,
    onRevealChange: (Boolean) -> Unit,
    isEnabled: Boolean,
    /** [io.proximi.gadkit.GadSettings.skipsAtSwipe]: the swipe itself asks for the skip. */
    skipsAtSwipe: Boolean,
    /** [io.proximi.gadkit.GadSettings.skipsAtSwipeBothWays]: a swipe towards the end edge asks for the skip too. */
    skipsBothWays: Boolean,
    onSkip: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val revealWidth = with(density) { REVEAL_WIDTH.toPx() }
    val scope = rememberCoroutineScope()
    // Logical offset: negative moves the row towards the start edge.
    val offset = remember { Animatable(0f) }
    // The revealed skip action closes when its stop is no longer pending or active, for example once reached.
    val showsAction = isRevealed && isEnabled
    LaunchedEffect(showsAction) {
        if (isRevealed && !isEnabled) onRevealChange(false)
        offset.animateTo(if (showsAction) -revealWidth else 0f, tween(250))
    }
    val skipLabel = stringResource(R.string.skip)

    Box(
        Modifier
            .fillMaxWidth()
            // The UI tests find the rows by these tags, as the iOS accessibility identifiers.
            .testTag(if (showsAction) "journeyStopRow.skipShown" else "journeyStopRow")
            .semantics {
                if (isEnabled) customActions = listOf(CustomAccessibilityAction(skipLabel) { onSkip(); true })
            },
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (isEnabled) {
            val visibility = (-offset.value / revealWidth).coerceIn(0f, 1f)
            Box(
                Modifier
                    .matchParentSize()
                    .alpha(visibility),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier
                        .width(REVEAL_WIDTH + 24.dp)
                        .fillMaxHeight()
                        .glassSurface(RoundedCornerShape(12.dp), GlassStrength.Frosted)
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onSkip)
                        .padding(start = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // The glyph fills half of its 24-unit viewport: 26 dp draws it about 13 dp high, as
                    // the SF Symbol forward.end.fill at 17 pt on iOS (PM item 13264978932).
                    Icon(painterResource(R.drawable.ic_skip), null, Modifier.size(26.dp), tint = Palette.ink)
                }
            }
        }
        Box(
            Modifier
                // `offset {}` follows the layout direction: a negative x is towards the start edge.
                .offset { IntOffset(SkipSwipe.rubberBand(offset.value, revealWidth, bothWays = skipsAtSwipe && skipsBothWays).roundToInt(), 0) }
                .then(
                    if (isEnabled) {
                        Modifier.draggable(
                            state = rememberDraggableState { delta -> scope.launch { offset.snapTo(offset.value + delta) } },
                            orientation = Orientation.Horizontal,
                            reverseDirection = isRtl,
                            onDragStopped = { velocity ->
                                // `draggable` reverses the velocity with `reverseDirection` too: it is
                                // already logical. Reversing it again made a quick swipe to the right
                                // close the panel in Arabic (PM, Monday "Skipping in Arabic goes the
                                // wrong way").
                                val end = SkipSwipe.end(offset.value, velocity, revealWidth, skipsAtSwipe, bothWays = skipsBothWays, isRevealed = isRevealed)
                                if (end.skips) {
                                    // The row slides back while the skip is asked for.
                                    scope.launch { offset.animateTo(0f, tween(250)) }
                                    onSkip()
                                } else {
                                    if (end.isRevealed == isRevealed) offset.animateTo(if (end.isRevealed) -revealWidth else 0f, tween(250))
                                    onRevealChange(end.isRevealed)
                                }
                            },
                        )
                    } else {
                        Modifier
                    },
                )
                .clickable(remember { MutableInteractionSource() }, indication = null, enabled = isRevealed) { onRevealChange(false) },
        ) { content() }
    }
}

/**
 * The swipe that reveals the skip action of a row, as iOS `SkipSwipe`. Offsets and velocities are
 * logical: negative is towards the start edge, which is left in a left-to-right layout and right in a
 * right-to-left one. Pure; covered by tests.
 */
internal object SkipSwipe {
    /** Only a stop still ahead can be skipped. */
    fun canSkip(stop: JourneyStop): Boolean = stop.state == StopState.PENDING || stop.state == StopState.ACTIVE

    /** The stop with [stopId] among [stops] when it can be skipped now; `null` for a skipped, visited or unknown stop. */
    fun stopToSkip(stops: List<JourneyStop>, stopId: String): JourneyStop? = stops.firstOrNull { it.id == stopId }?.takeIf(::canSkip)

    /** The hint under the list: the row slides towards the start edge, right in a right-to-left layout. */
    @StringRes
    fun hint(isRtl: Boolean, isSkipPaused: Boolean = false): Int = when {
        isSkipPaused -> R.string.resume_your_journey_to_skip_the_artwork
        isRtl -> R.string.swipe_right_to_skip_an_artwork
        else -> R.string.swipe_left_to_skip_an_artwork
    }

    /** True when a drag that stops at [offset] with [velocity] (px/s) leaves the skip panel revealed. */
    fun reveals(offset: Float, velocity: Float, revealWidth: Float): Boolean = offset + velocity * 0.1f < -revealWidth / 2

    /** How a drag ends: the skip panel stays revealed, or the swipe asks for the skip. */
    data class End(val isRevealed: Boolean, val skips: Boolean)

    /**
     * The end of a drag that stops at [offset] with [velocity] (px/s). With [skipsAtSwipe] a drag that
     * would reveal the panel asks for the skip and the row slides back; a shorter drag does nothing.
     * With [bothWays] as well, a drag of the same length towards the end edge asks for the skip too,
     * when the panel is not revealed (GAD PM's video, 2026-11-22: 7 of 10 swipes went that way and did
     * nothing; iOS 1.71.0).
     */
    fun end(
        offset: Float,
        velocity: Float,
        revealWidth: Float,
        skipsAtSwipe: Boolean,
        bothWays: Boolean = false,
        isRevealed: Boolean = false,
    ): End {
        if (skipsAtSwipe && bothWays && !isRevealed && offset + velocity * 0.1f > revealWidth / 2) return End(isRevealed = false, skips = true)
        val revealed = reveals(offset, velocity, revealWidth)
        return if (skipsAtSwipe && revealed) End(isRevealed = false, skips = true) else End(revealed, skips = false)
    }

    /**
     * Damped drag past the open position and past the closed position. With [bothWays] the row
     * follows a drag towards the end edge as far as [revealWidth] and is damped after it.
     */
    fun rubberBand(raw: Float, revealWidth: Float, bothWays: Boolean = false): Float = when {
        raw > 0 && bothWays -> if (raw > revealWidth) revealWidth + (raw - revealWidth) * 0.3f else raw
        raw > 0 -> raw * 0.2f
        raw < -revealWidth -> -revealWidth + (raw + revealWidth) * 0.3f
        else -> raw
    }
}

private val REVEAL_WIDTH = 72.dp
