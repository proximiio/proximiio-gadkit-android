# ProximiioGADKit for Android

ProximiioGADKit is an Android library with the Explore Museum map, the journey (map and list), the stop
picker and Manage journey of the Proximi GAD app (Guggenheim Abu Dhabi), and the wristband binding.
It is built on the Proximi.io Android SDK and Map. It is the Android counterpart of
`proximiio/proximiio-gadkit-ios`: an Android tag `X.Y.0` has the behaviour of the iOS tag `X.Y.0`.
One exception: Android 1.15.0 has the behaviour of iOS 1.14.0 and `ProximiExploreView` of iOS 1.15.0.

The host app uses one entry point, `ProximiMap`:

- it creates one `ProximiMap` per process and starts it;
- it composes `ProximiMapHost(map)` at the root of its UI;
- it opens screens with `open(screen)`;
- it receives every change as a `ProximiMapEvent`.

`ProximiMap` owns the SDK, the wristband session, the stored journey, the notifications and every
screen and sheet of the library. The host app scans the wristband's QR code itself and passes the
code to `connectWristband(code)`. The Proximi GAD Android app uses the library the same way.

| Artifact | Content |
|---|---|
| `io.proximi.gadkit:proximiio-gadkit` | `ProximiMap`, `ProximiMapHost`, `ProximiMapView`, `ProximiExploreView` and their types, `GadConfiguration`, `GadSettings`, `FieldLog`. |

## Requirements

- Android 8.0 or later (`minSdk` 26), `compileSdk` 37. Kotlin 2.2 and Jetpack Compose.
- Built and tested with Android Gradle Plugin 8.13, Gradle 8.14 and JDK 17.
- The library, the Proximi.io SDK and the Map are on `https://maven.eu.proximi.fi/releases/` (no
  credentials).

## Adding the library

In the host app's `settings.gradle.kts`, add the Proximi.io repository with the groups of the
library, the SDK and the Map:

```kotlin
dependencyResolutionManagement {
    repositories {
        maven("https://maven.eu.proximi.fi/releases/") {
            content {
                includeGroup("io.proximi.gadkit")
                includeGroup("io.proximi.sdk")
                includeGroup("io.proximi.map")
            }
        }
        google()
        mavenCentral()
    }
}
```

Then depend on the library at a version:

```kotlin
dependencies {
    implementation("io.proximi.gadkit:proximiio-gadkit:1.88.1")
}
```

The host app can also build the library from its source. Add this repository as a git submodule at
a tag, for example at `gadkit`:

```
git submodule add https://github.com/proximiio/proximiio-gadkit-android.git gadkit
git -C gadkit checkout 1.83.0
```

Add `includeBuild("gadkit")` to `settings.gradle.kts` and depend on the library without a version.
Gradle resolves it to the included build.

- The versions are the git tags of this repository. From 1.0.0 a minor or patch version does not
  break the public API. New `ProximiMapEvent` cases come in minor versions; a `when` with `else`
  keeps compiling. The section "Changelog" lists every change and marks the breaking ones.
- Declarations marked `@ProximiGadAppApi` are for the Proximi GAD app only. They need an opt-in, are
  not covered by the rule above and can change in any version.
- The library depends on SDK `6.0.0-beta.43` and Map `6.0.0-beta.40` and exposes them, with Compose,
  as `api` dependencies. The host app needs no dependency on them. A host app that also declares
  these artifacts must use the same versions.
- The library uses `com.airbnb.android:lottie-compose` for the lift and stairs animations
  (`implementation`). Gradle takes the highest Lottie version the host app and the library request.
- A host app that draws its journey with the map library's `ProximiioMap` and its own
  `JourneyNavigator` moves to `ProximiMapView` with [MIGRATION.md](MIGRATION.md). It lists the SDK
  and Map changes since SDK 6.0.0-beta.23 and Map 6.0.0-beta.21.
- The library ships its own R8 consumer rules. The host app needs no rule for it.
- With the library as an included build and the Gradle configuration cache on, set
  `kotlin.internal.collectFUSMetrics=false` in the host app's `gradle.properties`. Otherwise the
  Kotlin Gradle plugin registers its build statistics service in both builds, and the configuration
  fails ("Cannot set the value of a property of type BuildFusService"). The library from Maven does
  not need it.

## Host app setup

### Manifest

The library's manifest adds these permissions to the host app:

| Permission | Why |
|---|---|
| `INTERNET` | The venue data, the relay-api and visitor reporting. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `WAKE_LOCK` | The SDK keeps positioning alive with a foreground service of type `location` and its own notification. |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | The arrival at the museum and a wristband take-over need a fix. The foreground service needs the location type. |
| `POST_NOTIFICATIONS` | The journey notification, the geofence and next-stop notifications. |
| `CAMERA` (`android.hardware.camera` not required) | The QR scanner of the Proximi GAD app's pairing screen. |

The manifest also removes `ACCESS_BACKGROUND_LOCATION`: the foreground service keeps the process
alive, so background location is never requested. The phone scans nothing (relay-only), so no
Bluetooth permission is requested. Keep the same `tools:node="remove"` entry in the host app's
manifest, so that no other library adds the permission back.

The field log has a `FileProvider` with the authority `<applicationId>.gadkit.fieldlog`.

### Permissions at run time

`ProximiMapHost` asks for the permissions; the host app asks for none for the library:

- Location (`ACCESS_FINE_LOCATION` with `ACCESS_COARSE_LOCATION`): once per process, when
  `ProximiMapHost` is first composed, unless it is allowed. `start()` does not wait for the answer;
  the SDK starts its positioning service once location is allowed. A change in Settings applies when
  the host activity resumes.
- Location for a wristband take-over: before `connectWristband(code)` sends the bind, when the
  relay-api needs a fix.
- Notifications (Android 13 and later): once a wristband is connected, with
  `GadSettings.postsGeofenceNotifications` on. The journey screen also asks when it opens.

### Languages

The library ships English and Arabic strings. Declare both languages in the host app's
`localeConfig`, so that the per-app language applies to the library screens too. The screens
support right-to-left layouts. `ProximiMapException.message` and `WristbandStatus.NotConnected.notice`
are in the app's language at the time they are created.

The library's views show Arabic when the language is Arabic, else English. The language is:

- `GadSettings.language`, when the host app has set it (`"ar"` or `"en"`);
- else the first locale of the composition's `LocalConfiguration`: the one the host app gives
  `ProximiMapView`, `ProximiExploreView` or `ProximiMapHost`;
- else the activity's, which is the app language (`LocaleManager`).

A change applies at once, also to an open map: the library's texts, the texts of the venue data
(`title_i18n`, `description_i18n`, `metadata.artist_name`: POI titles, gallery names, journey stops,
search results), the layout direction of its views (right to left in Arabic) and the map labels. The
host app needs no restart, and the open map keeps its journey.

A host app that switches its language another way, such as its own string tables, changes neither the
composition's `LocalConfiguration` nor the app language, and the library's views keep their language. The
field log shows each language the views take: `app language <ar|en> (GadSettings.language <value>)`
or `(host locale <tag>)`.

```kotlin
// A host app that sets the language of every view of the library itself. One value for the
// process: set it at the start of the app and at each change of the app's language. `null`
// follows the app.
GadSettings.language = "ar"   // or "en"

// A host app that switches its language in its composition:
val language by viewModel.language.collectAsState()   // "ar" or "en"
val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.forLanguageTag(language)) }
CompositionLocalProvider(LocalConfiguration provides configuration) {
    ProximiMapView(sdk = sdk, journey = journey, onJourneyChange = { journey = it })
}
```

### Fonts

Guggenheim Sans Display and Guggenheim Arabic (BETA v2) are font resources of the library. Nothing
needs registering. While the library's language is Arabic, the library's screens and the gallery
names on the map use Guggenheim Arabic in the weight of the design. Guggenheim Sans Display has no
Arabic glyphs. The name table of Guggenheim Arabic states the SIL Open Font License 1.1.

## Quick start

```kotlin
class MuseumApplication : Application() {
    // One ProximiMap for the life of the process, for example from the DI container.
    val map: ProximiMap by lazy {
        ProximiMap(
            context = this,
            configuration = GadConfiguration(
                apiBaseUrl = "https://api.example.com",
                applicationToken = applicationToken,
                relayApiBaseUrl = "https://relay-api.example.com",
                relayApiAppToken = relayApiAppToken,
            ),
            scope = MainScope(),
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val map = (application as MuseumApplication).map
        setContent {
            // The library's screens open over HomeScreen.
            ProximiMapHost(map) { HomeScreen(map) }
            LaunchedEffect(map) {
                try {
                    map.start()
                } catch (error: ProximiMapException) {
                    // map.status is Failed: show a retry screen.
                }
            }
            LaunchedEffect(map) {
                map.events.collect { event ->
                    when (event) {
                        is ProximiMapEvent.ArtworkArrived -> Log.i("Museum", "At ${event.stop.artworkId ?: event.stop.title}")
                        ProximiMapEvent.CraftNewJourneyRequested -> Log.i("Museum", "Show the audio guide")
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(map: ProximiMap) {
    Column {
        Button(onClick = { map.open(ProximiMap.Screen.MUSEUM_MAP) }) { Text("Museum map") }
        Button(onClick = {
            try {
                map.setJourney(JourneyPlan(title = "Light & Perception", artworks = listOf("GAD.2010.00033", "GAD.2018.00034")))
                map.open(ProximiMap.Screen.JOURNEY_READY)
            } catch (error: ProximiMapException) {
                Log.w("Museum", error.message.orEmpty())
            }
        }) { Text("Start the guide's journey") }
    }
}
```

## ProximiMap

`ProximiMap`, `ProximiMapHost` and their types are in the package `io.proximi.gadkit`; `JourneyKind`
and `VisitMode` are in `io.proximi.gadkit.visit`, `RouteAccessibility` in `io.proximi.gadkit.map`,
`TrackingHealth` in `io.proximi.gadkit.wristband`. Call the functions of `ProximiMap` on the main
thread. Its state is in `StateFlow`s, updated on the main thread; in Compose, read them with
`collectAsState()`.

| Member | |
|---|---|
| `ProximiMap(context, configuration, scope)` | Creates the wristband session. Starts nothing. `scope` runs the work for the life of the object: the wristband session, the geofence events and notifications. Create one per process, with a process-wide scope. |
| `suspend fun start()` | Starts the SDK, the wristband session and the notifications, and loads the venue. A second call while starting waits for the first; after a failure it starts again. Throws `ProximiMapException.StartFailed`. |
| `status` | `Status.Idle`, `Starting`, `Ready` or `Failed(error)`. For a splash or a retry screen. |
| `suspend fun connectWristband(code)` | See "Wristband". |
| `suspend fun endVisit()` | Ends the wristband session on the relay-api, for example when the visitor returns the wristband. Throws `ProximiMapException.Wristband` when the relay-api cannot be reached; the session is kept. |
| `wristband` | `WristbandStatus`: `NotConnected(notice)`, `Connecting`, `Connected`. |
| `setJourney(plan): JourneySummary` | Stores a journey. See "Journeys". |
| `deleteJourney()` | Deletes the stored journey. |
| `journey` | `JourneySummary?` of the stored journey: `title`, `summary`, `kind`, `stopCount`, `remainingStopCount`, `isStarted`. It survives app launches. |
| `open(screen)` | Shows a screen. See "Screens". |
| `close()` | Closes the screen or sheet on screen. |
| `screen` | The screen or sheet on screen, or `null`. |
| `events` | `Flow<ProximiMapEvent>`. Each collector receives the events sent while it collects; one that falls more than 100 events behind loses the oldest. |
| `isAtMuseum` | `true` after a wristband or playback position, or a phone fix within 400 m of a place of the venue. |
| `isLocationDenied` | `true` when the visitor answered the location dialog without allowing location, or turned location off in Settings. The host app can show its own screen for it. |
| `routeAccessibility` | `MutableStateFlow<RouteAccessibility>`: the visitor's accessibility needs for routes. See "Accessibility". |
| `configuration` | The `GadConfiguration` it was created with. |

`start()` creates the SDK (`ProximiioConfiguration.relayOnly`, no fallback host), authenticates,
starts positioning, loads the route network and attaches the wristband's position provider. Visitor
reporting is on. Call it at launch: the map style and the venue data are then loaded before the first
map screen. On the first map screen after an install, MapLibre downloads the basemap tiles while the
map is on screen; until they arrive, the map shows the style's white background. The library
contacts only `apiBaseUrl` and the relay-api host.

`GadConfiguration` throws `IllegalArgumentException` when `relayApiBaseUrl` has no host.
`toString()` leaves the tokens out; `secrets` lists them for `FieldLog.start`.

## ProximiMapView

`ProximiMapView` is the journey map as a UI component on an SDK the host app has started: the Map /
List toggle, search with the amenity shortcuts, the map with the floor button, "Centre on me", the
accessible routes button and the stop card, and the list. The host app owns the SDK, the wristband
session and the journey, and decides when a stop is visited or skipped. The view draws the journey
it gets, routes to the first stop still to visit and reports what the visitor does. A host app that
uses it needs no `ProximiMap`.

```kotlin
@Composable
fun JourneyMapScreen(sdk: Proximiio, viewModel: JourneyViewModel) {
    // `sdk` is started by the host app, with the wristband's position provider attached.
    // `journey` is owned, stored and moved on by the host app.
    val journey by viewModel.journey.collectAsState()
    ProximiMapView(
        sdk = sdk,
        journey = journey,
        onJourneyChange = viewModel::setJourney,   // only with Option.PROGRESS
        onEvent = { event ->
            when (event) {
                // A swipe on a stop in the list. stop.id is the POI id, stop.artworkId the
                // collection id. The host app asks, then sets the stop to SKIPPED.
                is ProximiMapEvent.SkipRequested -> viewModel.skip(event.stop)
                else -> Unit
            }
        },
    )
}

// A new journey from the audio guide: every stop pending.
val journey = ProximiJourney.ofArtworks(listOf("GAD.2010.00033", "GAD.2018.00034"), JourneyKind.PERSONALISED)
// The visitor heard the artwork: the host app marks it visited, the route leads to the next stop.
val heard = journey.copy(stops = journey.stops.mapIndexed { i, stop -> if (i == 0) stop.copy(state = ProximiJourney.State.VISITED) else stop })
```

| Parameter | |
|---|---|
| `sdk` | The host app's `Proximiio`, started, with the position provider of its wristband session attached. |
| `journey` | The `ProximiJourney` to show. The view applies every change to the open screen. |
| `onJourneyChange` | The journey with the view's changes, only with `Option.PROGRESS`. Pass it back as `journey`. |
| `modifier` | The view fills it. |
| `options` | `Set<ProximiMapView.Option>`, default none. See below. The view reads them when it opens; a change applies to the next view. |
| `settings` | `GadSettings`, default `STANDARD`. The view reads them when it opens. `postsGeofenceNotifications` and `notifiesGeofenceEvents` do not apply. |
| `routeAccessibility` | The visitor's accessibility needs for routes, default `NONE`. See "Accessibility". |
| `mode` | `VisitMode.MAP` (default) or `LIST` when the view opens. |
| `onEvent` | `ProximiMapEvent`s of the journey screen, on the main thread. |
| `onClose` | Back on the bottom bar, "Leave the tour" and the close button of Journey Complete. Default `null`: the bottom bar has no Back, "Leave the tour here" never shows, the close button of Journey Complete returns to the map, and the system Back stays with the host app. |
| `onNavigator` | The map library's `JourneyNavigator` that draws the journey, on the main thread, before the journey starts and again each time the screen starts again. See "The navigator". |

The host app:

- creates and starts the SDK and attaches the wristband's position provider. The view does not
  start, stop or configure the SDK and does not change the wristband session;
- uses the SDK and Map versions this library depends on (see "Adding the library");
- turns on the SDK's privacy-zone option, sets its privacy zone exit delay and passes the wristband's
  privacy signal to the SDK (see "Privacy zones");
- lays the view out and closes it; draws the background and the bottom bar (for example the audio
  guide's controls);
- stores the journey and moves it on. The view stores nothing but the accessible routes button.

The view installs the route network from the SDK's feature cache when it opens, or downloads it when
the cache has no path. While it is on screen it follows the SDK's `venueDataChanges()` and downloads
nothing (see "Venue data changes"). It requests no permission and posts no notification. Its state
survives a recreated activity, for example after a language change.

### Options

Each option turns on something the view does beyond drawing the journey. `ProximiMap` uses
`ProximiMapView.Option.ALL`.

| `ProximiMapView.Option` | With it | Without it (default) |
|---|---|---|
| `BOTTOM_BAR` | A bar with Back (with `onClose`) and a Map / List button. | No bar. The host app draws its own. |
| `BACKGROUND` | The library's background image around the map card; in List mode the Home pastel. | Transparent. In List mode a white wash over the screen lets the host app's colour show at the edges. |
| `PROMPTS` | All four prompts below (iOS `.prompts`). | Only the prompts named one by one. |
| `SKIP_PROMPT` | "Leave this artwork out?" after a swipe. "Skip it" reports `StopSkipped`; the stop is skipped with `PROGRESS`, else the host app skips it. | A swipe reports `SkipRequested` only. |
| `OFF_ROUTE_PROMPT` | "Looks like you've left your route" with "Dismiss", in place of the stop card, `GadSettings.offRouteMeters` (12 m) off the leg to the current destination, also where a later leg passes, and before any routing. It stays `GadSettings.offRouteWarningDuration` (10 s). With `PROGRESS` a personalised journey keeps the leg until another open artwork is nearer, then the stops ahead are ordered again; other journeys are routed again from the visitor. A floor the route does not take counts as off the route after `GadSettings.wrongFloorAfter` (10 s). See "Journeys". | The route follows a visitor who left it; `OffRoute` reports it. |
| `UNCERTAIN_POSITION_PROMPT` | "Probably at …" when the position is uncertain near the active stop. | `PositionUncertain` reports it. |
| `LEAVE_TOUR_PROMPT` | "Leave the tour here" after Back on the bottom bar during a journey in progress (with `onClose`). | Back calls `onClose` at once. |
| `PROGRESS` | The view moves the journey on and reports it through `onJourneyChange`: an artwork is visited when the visitor leaves it after the arrival in its geofence (`GadSettings.advancesOnArtworkExit`) or, in a personalised journey, stays at it out of order (`ArtworkArrived`, `ArtworkVisited`); a personalised journey is ordered floor by floor and gallery by gallery; a stop whose POI is deleted is skipped. | Only the host app's journey changes the stops. The view keeps the host app's order and reports no journey. |
| `JOURNEY_NOTIFICATION` | The ongoing journey notification (iOS `.liveActivity`). It needs the notification permission; the view asks for it. | No journey notification. |
| `JOURNEY_COMPLETE` | Journey Complete when the last stop is done. | No screen; `JourneyFinished` reports the end. |

### ProximiJourney

| Member | |
|---|---|
| `kind` | `PERSONALISED` or `CURATED`. See "Journeys". |
| `stops` | `List<ProximiJourney.Stop>` in visit order. A stop has the `id` the host app gave (a collection id `remote_id` or a Proximi.io POI id) and a `state`: `PENDING`, `VISITED` or `SKIPPED`. |
| `ProximiJourney.ofArtworks(artworks, kind)` | A journey whose stops are all pending. |
| `ProximiJourney(kind, stops)` | A journey with its progress. |
| `ProximiJourney.ofJourney(journey, kind)` | The stops of a map library `Journey`, with their ids. `DONE` is `VISITED`, `SKIPPED` is `SKIPPED`, `PENDING`, `ACTIVE` and `REACHED` are `PENDING`. Detour stops are left out. |
| `toJson()`, `ProximiJourney.fromJson(text)` | The journey as JSON, the format of the iOS `Codable`: `{"kind": "curated", "stops": [{"id": "GAD.1", "state": "visited"}]}`. `fromJson` returns `null` for unreadable JSON. |

- The route leads to the first pending stop in the journey's order. In a `PERSONALISED` journey it
  leads to the stop's gallery first (see "Gallery first").
- The open screen applies a change of `journey` in place, with the navigator's `update(to)`: a stop
  visited, skipped, pending again, added, removed or moved. The map, the camera, the navigator and
  the route of an unchanged leg stay. Changes apply one after another; while one applies, only the
  latest waits.
- These changes start the screen again (new map session, navigator, camera and mode): a new `kind`, a
  journey without a stop on the map, and the first journey on a map without one, because that map
  has no navigator.
- A journey without stops, or without a stop on the map, shows the map alone: search, floors and
  "Centre on me", no Map / List toggle and no stop card, in either `mode`. "Go here" on an amenity
  draws the route to it.
- A stop whose POI is deleted on the backend while the view is open is reported as
  `StopPlaceDeleted`. Without `PROGRESS` it stays on the screen until the next change of `journey`,
  which leaves it out.
- A stop whose POI changes on the backend while the view is open takes the new title, position,
  floor and gallery (see "Venue data changes").
- A stop whose id matches no POI, and a second stop of the same POI, are not on the map.
- Detours to amenities are not stops of `ProximiJourney`.

With `PROGRESS` the view also reports through `onJourneyChange`:

- the journey after every change of the order or of a stop state. A personalised journey is ordered
  from the visitor at the start, so the first report can be the new order;
- `VISITED` when the visitor leaves the artwork (`advancesOnArtworkExit`: more than
  `artworkVisitedMeters` from its geofence for `artworkVisitedSeconds`, or in another artwork's
  geofence), or `artworkAdvanceDelay` after the arrival without it. The stop the route leads to is `PENDING`;
- the stops that match no POI unchanged, after the other stops;
- nothing at Journey Complete: the journey already holds the last states.

### Events of ProximiMapView

`onEvent` receives the journey screen's events of the [Events](#events) table: `TrackingChanged`,
`NextStop`, `StopNearby`, `GalleryNearby`, `PositionUncertain`, `StopPlaceDeleted`, `SkipRequested`, the amenity and
detour events, `JourneyResumed`, `OffRoute`, `BackOnRoute`, `JourneyFinished`, the floor without
positioning events, `ModeChanged`, `Recentred`, `AccessibleRoutesChanged`, `JourneyPaused` and
`DestinationUnavailable` and `ArtworkVisited` (without `PROGRESS` only with the cause `APP`); with
`SKIP_PROMPT` also `StopSkipped` and `SkipCancelled`; with `PROGRESS` also `ArtworkArrived`,
`ArtworkReached`, `ArtworkVisitedOutOfOrder` and `StopOrderChanged`; with `BOTTOM_BAR`,
`LEAVE_TOUR_PROMPT` and `onClose` also the exit events.

`StopOrderChanged(journey)` comes after `onJourneyChange` got a new order of the stops: from the
visitor's first position, after an artwork visited out of order and after a detour. A change of the states
alone sends none. Without `PROGRESS` the view keeps the host app's order and never sends it. Screen, wristband, arrival, geofence and `JourneyChanged` events come only from
`ProximiMap`; geofence enter and exit events are on the host app's SDK (`geofenceEvents()`).

`sdk.geofenceEvents()` reports changes only: a visitor who is inside a geofence when the flow opens
gets no enter event for it. `sdk.geofenceEvents(replayingEntered = true)` (SDK 6.0.0-beta.37) first
sends an enter event for every geofence and privacy zone the visitor is in, then the changes. A host
app whose flow starts on an enter event opens this flow when the journey starts and opens a new one
when a paused journey resumes. `sdk::geofenceEvents` as a function reference without an expected
function type is ambiguous since SDK 6.0.0-beta.37; call the function.

A host app that keeps its own list of the geofences the visitor is in replaces the list with the
replayed enters each time it opens `geofenceEvents(replayingEntered = true)`. The replay holds an
enter for each geofence the SDK counts as entered at that moment, and nothing for a geofence the
visitor left while no flow was collected, for example during a pause. A list that only adds on an
enter and removes on an exit keeps such a geofence until the app starts again. The other way is to
keep no list: `sdk.enteredGeofenceIds()` is the SDK's own set at any time (1.86.0, Metis T-2034).

### The navigator

`onNavigator` gives the host app the map library's `JourneyNavigator` that draws the journey. The
host app collects its `events` and sets its `onCue` as on a navigator of its own.

```kotlin
var navigatorJob: Job? = null   // for example in the host app's ViewModel

ProximiMapView(sdk = sdk, journey = journey, onJourneyChange = { journey = it }, onNavigator = { navigator ->
    navigatorJob?.cancel()      // a new navigator replaces the previous one
    // UNDISPATCHED: the collection starts inside the call and gets every later event.
    navigatorJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
        navigator.events.collect { event ->
            when (event) {
                is JourneyEvent.StopSkipped -> println("skipped ${event.stop.id}")
                is JourneyEvent.OffRouteTooLong -> println("off route for ${event.duration} s")
                JourneyEvent.JourneyFinished -> println("finished")
                else -> Unit
            }
        }
    }
    navigator.onCue = { cue ->
        if (cue.kind == RouteGuidanceCue.Kind.APPROACHING_DESTINATION) println("approaching: ${cue.text}")
    }
})
```

- The view calls `onNavigator` before the journey starts. Each time the screen starts again (see
  "ProximiJourney") it calls it with a new navigator. The `events` flow of the previous navigator
  never completes: cancel its collection. A change of `journey` that the open screen takes goes to
  `update(to)` of the same navigator. A recreated activity keeps the navigator and does not call
  `onNavigator` again.
- `events` is a shared flow: every collector gets every event after it started collecting. The
  view's own collection takes no events from the host app's.
- The view sets neither `onCue` nor `cueRules`. `cueRules` is the map library's default
  (`RouteGuidanceCueRules.VENUE_WALK`: a cue 15 m before each manoeuvre).
- The host app changes the journey through `journey` only. The view does not see calls that change
  the navigator (`markDone(stopId)`, `skip(stopId)`, `reopen(stopId)`, `add`, `move`, `apply`,
  `detour`, `resumeJourney()`, `setRouteOptions`), and its next change of the journey can undo
  them.

The view's navigator differs from a navigator with the map library's default rules:

| | The view's navigator |
|---|---|
| `StopSkipped`, `LegChanged`, `JourneyFinished` | Sent when the view applies a change of `journey` (`update(to)`). |
| `LeftRoute`, `OffRouteTooLong` | After `GadSettings.offRouteMeters` (12 m, 3 fixes; `leftRouteMeters`) and `GadSettings.offRouteAfter` (300 s). |
| Off the route | Without `OFF_ROUTE_PROMPT` the navigator routes again off every leg still to walk (`JourneyDeviationPolicy.AUTOMATIC`), and since 1.50.2 the view draws the leg again from a visitor who is off the leg to the current destination; with it the navigator routes nothing by itself (`ASK_APP`) and the view shows its warning first. While the journey is paused the view passes on no `LeftRoute`, `FarFromRoute`, `OffRouteTooLong` or `ReturnedToRoute`. |
| `StopReached` and the cue `ARRIVED` | Only for a detour to an amenity. A leg to an artwork never reports an arrival (`arrivalDwellSeconds` is infinite): the visitor reaches an artwork by entering its geofence, which the host app's `geofenceEvents()` reports. |
| The cue `APPROACHING_DESTINATION` | 15 m before the end of the leg. In a personalised journey a leg to an artwork in another gallery ends at that gallery (see "Gallery first"); other legs end at the artwork. |

#### Any change of the journey

With `PROGRESS`, `ProximiMapEvent.StopOrderChanged(journey)` reports each new order the view gives the
stops: from the visitor's first position, after an artwork visited out of order and after a detour. It carries
the journey in your ids, as `onJourneyChange` gets it. A change of the states alone sends no
`StopOrderChanged`.

The navigator's `journey` (a `StateFlow<Journey>`) reports every change of the stops, with or without
`PROGRESS`:

- The map library sets it when the stops change: a stop is added, removed, replaced, moved or changes
  state, or a detour starts or ends. A position fix does not change it.
- A collector gets the current journey first. A collector that falls behind gets the latest journey.
- Collect it in each `onNavigator` call: a new navigator replaces the previous one.

```kotlin
var journeyJob: Job? = null

ProximiMapView(sdk = sdk, journey = journey, onJourneyChange = { journey = it }, onNavigator = { navigator ->
    journeyJob?.cancel()
    journeyJob = viewModelScope.launch {
        navigator.journey.collect { journey -> println("stops ${journey.stops.map { it.id }}") }
    }
})
```

With `PROGRESS` the view also calls `onJourneyChange`: the order of the stops and the visited and
skipped stops, also the new order of a personalised journey. That journey has no detour stops, and an
active or reached stop is pending in it. Without `PROGRESS` the view does not reorder the journey and
does not call `onJourneyChange`.

### Routing to a place

`destination` routes the visitor to a POI at once, for example to the place of the audio guide's
proximiio-mcp answer (`route_to_place`, `route_to_nearest_amenity`). The visitor agreed with the host
app, so the view shows no card and no prompt.

```kotlin
var destination by remember { mutableStateOf<ProximiDestination?>(null) }

ProximiMapView(
    sdk = sdk, journey = journey, onJourneyChange = { journey = it },
    destination = destination, onDestinationChange = { destination = it },
    onEvent = { event ->
        if (event is ProximiMapEvent.DestinationUnavailable) println("${event.poiId}: ${event.reason}")
    },
)
// The audio guide's answer:
destination = ProximiDestination(poiId = "c1f9…")   // feature id or properties.id
```

- During a journey the place is a detour: `DetourStarted` and `JourneyPaused`, as "Add a stop" does
  (`isPaused` becomes `true` through `onPausedChange`), then `DetourEnded` when the visitor reached it
  or left it, and "Resume your Journey" on the stop card, which sets `isPaused` back to `false` and
  reports `JourneyResumed`. Not when the route fails (`DestinationUnavailable`). A stop of the journey still to
  visit becomes the next stop instead. A place that is already a stop gets the stop id
  `detour:<poi id>`.
- Without stops the map shows the route from the visitor, as "Go here".
- The view sets the destination back to `null` through `onDestinationChange` when the route ends:
  "Resume your Journey", "Close", another place picked on the map, or `DestinationUnavailable`.
  `null` from the host app ends the route.
- `DestinationUnavailable(poiId, reason)`: `UNKNOWN_PLACE` (no place of the venue has the id),
  `NO_ROUTE` (no route from the visitor with the accessibility needs) or `NO_POSITION` (a map without
  a journey has no position yet).
- The id is the feature id (`<organisation id>:<properties.id>` on GAD data) or its `properties.id`,
  which proximiio-mcp returns.

### Pausing the journey

`isPaused = true` pauses the journey, for example from the audio guide's pause button
(`onPausedChange` hands back `false`):

- The dot moves and the route stays. No artwork is visited, gallery first does not draw the leg
  again, and no off-route warning, closer artwork or wrong floor shows. The navigator leaves the leg
  where it is (`ASK_APP`).
- The view reports no `OffRoute`, `BackOnRoute` or `PositionUncertain`.
- The stop card shows "Journey paused", "Your next stop is …." and "Resume your Journey". A detour
  keeps its leg and its arrival.
- `isPaused = false`: the leg is drawn again from the visitor; with `PROGRESS` a personalised journey
  is ordered again from the visitor first.
- "Resume your Journey" on the card sets it back to `false` through `onPausedChange` and reports
  `JourneyResumed`. A change of the host app reports no event.
- "Add a stop" on an amenity, and the host app's `destination` that becomes a detour, report
  `DetourStarted` and `JourneyPaused`; the journey waits for "Resume your Journey" (`JourneyResumed`).
  The view sets `isPaused` to `true` for it through `onPausedChange`, and back to `false` at the resume.

### Preparing the view

The first `ProximiMapView` or `ProximiExploreView` on an SDK installs the route network and reads the
venue's features, geofences and amenities into memory. The later views on the same SDK reuse them, and
the data follows `venueDataChanges()` also while no view is open. After the SDK stopped, the next view
starts again. Optional, after the SDK started, for example when the visitor finishes onboarding:

```kotlin
scope.launch { ProximiMapView.prepare(context, sdk) }
```

The first view then opens without that work; the map library's own read of the features waits behind
it otherwise.

### Geofence exits on the host app's SDK

`ProximiMapView` and `ProximiExploreView` run on the host app's SDK, so the geofence values that
`ProximiMap` sets do not reach it. For GAD the host sets them in its own `ProximiioConfiguration`
(SDK 6.0.0-beta.43; Annina and DCT, 2026-12-02):

- `geofenceCircleExitTolerance = 0.0` and `geofencePolygonExitToleranceMeters = 0.0`: no distance
  band. An entered geofence exits when the position leaves it, not 20 % of the radius or 2 m later.
  The SDK's defaults are 0.2 and 2.0.
- `geofenceExitDelay = 5.0`: the exit comes 5 s after the position left the geofence, as in
  `ProximiMap`. The SDK's default is 3 s.

With the helper, which takes the values from `GadSettings`:

```kotlin
val configuration = ProximiioConfiguration.relayOnly(token = token).withGadGeofencing()
```

By hand:

```kotlin
val configuration = ProximiioConfiguration.relayOnly(token = token).copy(
    geofenceExitDelay = 5.0,
    geofenceCircleExitTolerance = 0.0,
    geofencePolygonExitToleranceMeters = 0.0,
)
```

Privacy zones keep the SDK's band whatever these are. The values reach the SDK when it starts.

## Screens

`ProximiMapHost(map, modifier, content)` shows the screen `open(screen)` asks for over `content`, the
host app's UI. Compose it once, at the root. Nothing opens before `start()` has finished.

| `ProximiMap.Screen` | Shows | Inside the flow |
|---|---|---|
| `MUSEUM_MAP` | The Explore Museum map, without the visitor's position: "Level N" and the floor changer, the galleries in the level colour, the Spaces, Highlights and Amenities lists, and a card for a picked place (see "Explore Museum"). | Back closes it. |
| `JOURNEY_READY` | Journey ready (02.10A): the journey's title and summary. Needs a stored journey. | "Start the Journey" (at the museum) opens the journey. "Go to Museum" (away from it) and "Back to Hub" close it. |
| `JOURNEY` | The journey: map and list, the stop card, guidance from stop to stop, detours to amenities, the journey notification, Journey Complete. Needs a stored journey. | Back on a journey in progress (a stop visited or skipped, not finished) asks "Leave the tour here" first; otherwise it closes. |
| `PLAN_JOURNEY` | The stop picker ("Plan your visit"). | "Start" stores a personalised journey and opens Journey ready. |
| `MANAGE_JOURNEY` | Manage journey (02.11). Needs a stored journey. | "Edit stops" opens the stop picker, or sends `CuratedTourChangeRequested` for a curated tour. "Craft a new journey" sends `CraftNewJourneyRequested`. "Delete journey", then "Delete this journey", deletes it. |

- The museum map, Journey ready, the journey and the stop picker fill `ProximiMapHost`. Manage
  journey is a bottom sheet.
- One screen at a time. A screen on screen closes first; the next one shows once it has gone, or
  after 0.7 s.
- `ProximiMapEvent.Closed` follows when a screen has gone.
- Under a full-screen screen, `content` gets no touches and is not in the accessibility tree.
- The screen on screen and the journey's state stay when the activity is recreated, for example
  after a language change. After the process ends, the stored journey stays; no screen is open.
- The journey screen saves its progress on every change. Journey ready and the journey read the
  stored journey when they open.
- In an app with Fragments, compose `ProximiMapHost(map)` in a `ComposeView` that fills the
  activity's window above the fragment container, without `content`. It draws nothing and passes
  touches through while no screen of the library is shown.

## Journeys

```kotlin
val summary = map.setJourney(
    JourneyPlan(
        title = "Light & Perception",
        summary = "6 artworks · 45 min",          // null shows "6 stops"
        kind = JourneyKind.PERSONALISED,
        artworks = listOf("GAD.2010.00033", "GAD.2018.00034"),
    ),
)
map.open(ProximiMap.Screen.JOURNEY_READY)
```

- `artworks` are in visit order. Each one is an artwork's collection id (`remote_id`) or a Proximi.io
  POI id. Ids that match no POI are left out; `summary.stopCount` is the number kept.
- `setJourney` throws `ProximiMapException.NotStarted` before `start()` has finished, and
  `ProximiMapException.NoKnownArtworks` when no id matches.
- A new journey replaces the stored one. `ProximiMapEvent.JourneyChanged` follows every change.

A journey the visitor built with the guide is `JourneyKind.PERSONALISED`; a tour by the museum's
curators is `JourneyKind.CURATED` (Figma "Personalised" and "Guided"):

| | `PERSONALISED` | `CURATED` |
|---|---|---|
| Route and stop card | Lead to the gallery of the next artwork until the visitor is in it, then to the artwork (see "Gallery first"). | Lead to the artwork. |
| List | Stops under gallery headers. | Stops without headers. |
| Skip | The visitor can skip an artwork, also one no accessible route reaches. | No skip. |
| Order | Ordered floor by floor and gallery by gallery from the visitor, at the start and after a detour or an artwork visited out of order. | The curators' order. |
| Another artwork | An artwork further on that the visitor stays at counts as visited (`ArtworkVisited` with the cause `OUT_OF_ORDER`). | Ignored: only the next artwork counts. An artwork the visitor passes stays open. |

The map and the background are the same for both.

### Gallery first

In a personalised journey, a leg to an artwork in a gallery the visitor is not in ends at that
gallery. The artwork's `metadata.gallery_id` names the gallery: the gallery geofence
(`metadata.geofence_type` `gallery`) and the gallery's POI both have it in `remote_id`. A gallery
without a geofence uses its polygon feature (`type` `gallery`) with that id in `metadata.gallery_id`
as the outline. The route ends at the POI. The map fills the outline with the floor's colour and marks
the POI with a red label, the first word of its title ("G303"); the POI's own icon is hidden. The stop card names the
POI ("G303 Language") with a gallery icon and no stop number.

The first fix inside the gallery geofence routes the leg again from the visitor, to the artwork. A
leg that starts in the artwork's gallery ends at the artwork. An artwork without `gallery_id`, or
whose gallery has no outline or no POI, is routed to directly.

An artwork on another floor than its gallery, or more than `GadSettings.galleryFirstMarginMeters`
(50 m) outside the gallery's geofence, is routed to directly. In the GAD data of 2026-10-19, 34
artworks lie 5–29 m outside their gallery's geofence. When the gallery has no route from the
visitor, the leg ends at the artwork, and so do the later legs to that artwork. The field log names
both cases ("gallery first:").

The numbered marker of an artwork in a gallery shows only while the visitor is in that gallery, in
every state: pending, active and done. This applies to personalised journeys and curated tours (PM,
Monday "Gallery numbers in gallery navigation", 2026-10-29 and 2026-10-30). The markers of artworks
outside every gallery and of detours stay. A hidden marker keeps its number: with stop 1 hidden, the
next stop shows 2. The library sets the map's `JourneyStopMarkerStyle.hiddenStopIds` (Map
6.0.0-beta.38) on each change of the journey and of the visitor's gallery.

### Venue data changes

The backend changes POIs, paths, lifts and geofences while the app runs. The SDK's audit sync applies
the changes every `ProximiioConfiguration.syncInterval` (300 s by default). The screens follow
`Proximiio.venueDataChanges()` (SDK 6.0.0-beta.27) and download nothing themselves. The SDK names
changed features only while its store holds the whole feature collection, that is after a
`loadRouteNetwork()` on this install. After a change:

- The open map draws the new POIs, amenity icons, floors, places and geofences: the map library
  follows `venueDataChanges()` (map 6.0.0-beta.23). Camera, floor, route and journey stay.
- The SDK has rebuilt the route network from the changed features. The open journey routes its legs
  again (`JourneyNavigator.routeNetworkChanged()`); a leg on the line already drawn stays as it is.
- The stop picker, the Explore Museum lists, the journey list, the galleries, the artwork geofences
  and the lift outlines use the new data.
- On the open journey screen a stop whose POI changed takes the new title, position, floor and
  gallery (`JourneyNavigator.replace`), and the leg to it is routed again when it moved. A reached
  or done stop keeps its values.
- On the open journey screen of `ProximiMap` (and of `ProximiMapView` with `PROGRESS`), a stop whose
  POI was deleted is skipped and reported as `StopPlaceDeleted`. The stored journey of `ProximiMap`
  removes it when the screen closes.
- The stored journey of `ProximiMap` follows its POIs. A done stop keeps its title and position.
  Another stop whose POI was deleted is removed; another stop whose POI changed takes the new title,
  position, floor and gallery. A journey with no stop left is deleted.
  `ProximiMapEvent.JourneyChanged` follows.

## Wristband

The host app scans the wristband's QR code, or the visitor types the code printed on it:

```kotlin
scope.launch {
    try {
        map.connectWristband(scannedCode)
    } catch (error: ProximiMapException) {
        errorText = error.message   // the text for the visitor, English or Arabic
    }
}
```

- `connectWristband(code)` trims the code and sends it to the relay-api, which resolves every label
  format. When the relay-api needs the phone's location for a take-over, the system location dialog
  comes first (`ProximiMapHost` shows it). It returns when the session is active. It throws
  `ProximiMapException.Wristband` with the text for the visitor, for example "This wristband is
  already in use. Please ask the staff."
- A wristband that another phone follows is taken over when the relay-api allows it. The other
  phone's session ends; its `wristband` becomes `NotConnected(notice)` with "Your wristband was
  scanned by another phone. Connect it again to follow it on this phone."
- Positions arrive only while `wristband` is `Connected`. A session stored by the SDK is confirmed
  with the relay-api after `start()`.
- The library shows no wristband alerts. `ProximiMapEvent.WristbandChanged` and `TrackingChanged`
  let the host app show its own. The `overlay` of `ProximiMapHost` draws the host app's UI over the
  museum map, Journey ready and the journey, above the screen and below Manage journey:

  ```kotlin
  ProximiMapHost(map, overlay = {
      // The host app's UI, for example a notice while `map.wristband` is `NotConnected(notice)`
      // on `map.screen == ProximiMap.Screen.JOURNEY`.
      WristbandNotice(map)
  }) {
      HostScreens()
  }
  ```

- Without a live position the journey map shows the active stop on its floor at `startZoom`, also
  after "Centre on me". It does not show the SDK's last position when that position is older than
  `trackingLostAfter` and positioning has not been available in the journey, or when the wristband
  has been silent for `trackingLostAfter`. A live position moves the camera back to the visitor.

## Privacy zones

Privacy zones are drawn in the Proximi portal (Privacy zones), for example over the restrooms and the
prayer room. These rooms have no positioning anchors, so the wristband falls silent at the zone.

- relay-api (0.17.0 and later) syncs the organization's privacy zones every hour. A band that falls
  silent with its last position inside a privacy zone, or within the site's `privacy_margin_m` (3 m by
  default), gets the signal `private` instead of `lost`. While private, relay-api does not close the
  binding for silence (`TIMEOUT`) or for leaving the venue (`LEFT_VENUE`). The other end reasons stay.
- The SDK (6.0.0-beta.31) is private (`privacyZoneState()`, `privacyZoneStateChanges()`) while its
  last fix is inside a privacy zone or the relay says `private`. With
  `ProximiioConfiguration.withholdsPositionsInPrivacyZones`, `positions()` emits no fix while private,
  and positioning stays available.
- The map (6.0.0-beta.27) holds the dot at the last fix before the zone, grey
  (`PositionStyle.privacy`), with the accuracy ring of that fix. While private the journey reports no
  off-route, re-route or arrival.
- The journey screen reports `TrackingChanged(PRIVACY_ZONE)` and no `LOST_PLACE` or
  `STOPPED_RESPONDING` while private.
- The SDK reports the exit of a privacy zone `ProximiioConfiguration.privacyZoneExitDelay` after the
  visitor left it (SDK 6.0.0-beta.38), and the first position after the zone comes then. Without it
  the zone waits for `geofenceExitDelay`, 5 s in `ProximiMap`. `ProximiMap` sets it from
  `GadSettings.privacyZoneExitDelay`, 1 s.

`ProximiMap` turns the option on, sets the exit delay and passes the binding's signal to its SDK. A
host app with `ProximiMapView` does the same on its own SDK:

```kotlin
val configuration = ProximiioConfiguration.relayOnly(token = token).copy(
    withholdsPositionsInPrivacyZones = true,
    privacyZoneExitDelay = 1.0,
)

// In a coroutine that follows the wristband binding's states:
binding.stateChanges().collect { state ->
    val signal = (state as? BlueiotBindingState.Active)?.signal
    sdk.setPositioningSourcePrivate(since = (signal as? BlueiotBindingSignal.PrivacyZone)?.since)
}
```

## Explore Museum

`open(Screen.MUSEUM_MAP)` shows the Explore Museum map (Figma "Explore Museum", node 12129:102006)
with the library's title "Explore Museum" and Back. `ProximiExploreView` is the same map as a UI
component on the host app's started SDK, without title, Back and background: the host app draws
them. A host app that uses it needs no `ProximiMap`.

```kotlin
ProximiExploreView(sdk, Modifier.fillMaxSize())       // settings: GadSettings, default STANDARD
```

`ProximiExploreView` reads the venue data the SDK holds and follows its `venueDataChanges()`. It does
not start, stop or configure the SDK and reports no event. It reads `settings` (the zoom range and
the map's loading timeout) when it opens.

To show a "Play video" button on the card of each open gallery, pass `onPlayVideo`. A gallery is open
when its POI has `metadata.status` "open". The host app plays the video:

```kotlin
ProximiExploreView(sdk, Modifier.fillMaxSize(), onPlayVideo = { galleryRemoteId, poiId ->
    // galleryRemoteId: the gallery's id (its POI's remote_id), or null when the gallery has none.
    // poiId: the gallery's POI id, "<organisation id>:<feature id>". It is not the gallery's id.
})
```

`galleryRemoteId` is the gallery POI's `properties.remote_id` as the venue data stores it: a GUID, or
a temporary value such as `cone1` or `placeholder3` until the data has the GUID. It is `null` when the
POI has no `remote_id` or an empty one; the library never puts the POI id there. Without
`onPlayVideo` (`null`, the default) the cards have no button.

The visitor is not at the museum there: the map has no position dot, no route, and its camera does
not follow.

- At the top: "Level N" and the floor changer (the level in a tile of the level colour). The changer
  lists the museum's levels. The map opens on the lowest level with a gallery, framed on the museum.
- The galleries of the shown level are filled with the level colour (`Palette.level`). Artworks
  have no marker.
- At the bottom: the legend button and the tabs Spaces, Highlights and Amenities. A tab opens its
  list over the map, grouped by level; the legend button opens the map legend. A second tap, a drag
  down on the panel's top, or the system Back closes it. The rows fade out above the tab bar.
  - Spaces: the galleries. The gallery geofence (`geofence_type` gallery) gives the outline, else the
    gallery's polygon feature with the id in `metadata.gallery_id`. The POI with the same `remote_id`
    gives the name, the level, the category (its amenity, such as "Thematic
    Gallery") and the description.
  - Highlights: the artworks that list the "Highlight" amenity in `included_amenities`, with
    `metadata.artist_name` and the gallery.
  - Amenities: toilets, café, restaurant, help desk, prayer room, shop and theatre, by level, then by the amenity's
    `metadata.facilities_order`. Stairs and lifts are not listed. See "Amenity lists".
  - Only the museum's POIs are listed: the `place_id` of the gallery POIs. The GAD organisation also
    holds the DCT office.
- The map legend has two columns. Facilities: the amenities the museum's POIs use, other than
  artworks, with "Elevator" and "Stairs" when the venue has lifts or staircases. Galleries: the
  amenities of the spaces and the amenities named "… Gallery", "… Exhibition" or "Learning …".
- A row, a card and the legend show the icon of a toilet, café, restaurant, help desk,
  prayer room, shop, theatre, lift or stairs (the kind's icon from the venue data, tinted; else the
  library's glyph; `GadSettings.usesVenueAmenityIcons`), else the icon of the POI's amenity in the venue data (the icon the map draws),
  else a symbol for the gallery's category.
- A row, or a tap on a gallery or a listed POI on the map, shows its level and a card with its icon,
  title, lines and level. With a gallery's card open, the other galleries are lighter. An amenity gets
  the red marker with its icon.
- The design's About the Building and Collections tabs are not in the library: their content is not in
  the venue data.

The map of Journey Complete (the map button of its bottom bar) is the museum map with the visitor's
position, search and routes.

### Amenity lists

A place is of an amenity kind (toilet, café, restaurant, help desk, prayer room, shop, theatre,
stairs, lift) by its
amenity: the amenity's title names the kind. The POI's own title is never matched, so the artwork
"Endless Prayers XIII" is no prayer room. The amenity's optional `metadata` chooses and orders the
lists:

| Keys | List |
|---|---|
| `in_search`, `search_order` | The amenity shortcuts of the journey map's and the museum map's search. |
| `in_facilities`, `facilities_order` | The Explore Museum Amenities list (within a level) and the legend's facilities. A lift or stairs entry ranks as the amenity titled "elevator" or "staircase". |

- When an amenity has the flag `true` (or "true"), the list shows only the amenities with the flag
  true. Without one, the list shows its own choice (for the search: toilet, café,
  help desk, prayer room, museum shop) without the amenities whose flag is `false`.
- The order is a number or a numeric string, lowest first. An amenity without an order comes after
  the ordered ones, in the list's own order. The legend's galleries keep the data's order.

## Events

`ProximiMap` performs every action itself; the events report them. They are sent on the main thread.

| Event | When |
|---|---|
| `Opened(screen)`, `Closed(screen)` | A screen opened or closed, by `open(screen)` or inside a flow. |
| `CraftNewJourneyRequested` | "Craft a new journey" on Manage journey, after it closed. The host app shows its journey crafting. |
| `CuratedTourChangeRequested` | "Edit stops" on Manage journey for a curated tour, after it closed. The host app shows its tour choice. |
| `ArrivedAtMuseum` | `isAtMuseum` became `true`. Once per `ProximiMap`. |
| `WristbandChanged(status)` | The wristband session changed. |
| `TrackingChanged(health)` | During a journey: the wristband's positions stopped (`LOST_PLACE` after `trackingLostAfter`, `STOPPED_RESPONDING` after `trackingStoppedAfter`), came back (`TRACKING`), or the visitor is in a privacy zone (`PRIVACY_ZONE`, never lost there). |
| `GeofenceEntered(geofence)`, `GeofenceExited(geofence)` | Every geofence enter and exit, with or without a journey. An artwork geofence has `type` `artwork` and the collection id in `artworkId`. The exit comes `geofenceExitDelay` (5 s) after the visitor leaves. When the journey opens and when a paused journey resumes, `GeofenceEntered` comes again for every geofence the visitor is in, with its notification (iOS 1.38.0). |
| `JourneyChanged(journey)` | A new, planned, edited or deleted (`null`) journey, and the progress after the journey screen closed. |
| `NextStop(stop)` | The route leads to this stop now. |
| `StopNearby(stop)` | The active stop is less than `stopNearbyMeters` away on the visitor's level. Once per stop. The library posts no notification for it. |
| `GalleryNearby(gallery, stop)` | The gallery of the active stop is nearby: one of its entrances is less than `galleryNearbyMeters` away in a straight line on the visitor's level, or the visitor is inside the gallery's outline. An entrance is a POI with the amenity `galleryEntranceAmenityId` and the gallery's id in `metadata.gallery_id`; a gallery without an entrance POI uses its own POI. It is also sent when the visitor enters another gallery that has an artwork of the journey still to visit, once per entry, with the first such artwork as `stop`, after the visitor has been inside for `otherGalleryNearbySeconds` (by default `galleryEntryOrderSeconds`). Sent once while the gallery stays the gallery of the active stop, also for a journey opened there. Two stops in a row in one gallery send it once; a journey that comes back to a gallery sends it again. Not sent during a pause or a detour; sent again when the journey resumes. |
| `PositionUncertain(stop)` | `ProximiMapView` without `PROMPTS`: the position is uncertain near the active stop, where the prompt would ask "Probably at …". At most once per `locationQuestionQuietPeriod`. |
| `StopPlaceDeleted(stop)` | The stop's POI was deleted on the backend while the journey screen is open. Once per stop. See "Venue data changes". |
| `ArtworkArrived(stop)` | The visitor is at an artwork of the journey. Once per visit of the artwork. The active stop: the visitor is in its artwork geofence (they entered it, a fix lies in it, or the SDK counts them inside it and the fix is within `artworkVisitedMeters` of its border: `enteredGeofenceIds`, also for a journey opened inside it). With `advancesOnArtworkExit` `false` it comes at the same moment, before `artworkAdvanceDelay`. An artwork further down a personalised journey: after `outOfOrderDwell` inside its geofence it becomes the active stop (`NextStop`), then this event comes, and `ArtworkVisited` follows when the visitor leaves it; with `visitsOutOfOrderAtEntry` it comes just before its `ArtworkVisited`. Not sent during a detour, while the journey is paused, for the other artworks of a curated tour, or for an artwork the host app marked visited. Every fix is checked, also on a leg without a route. `GeofenceEntered` arrives at the enter. |
| `ArtworkVisited(stop, cause)` | An artwork of the journey is visited: its stop is done. Sent for every `ArtworkVisitCause`: `LEFT` (the visitor was more than `artworkVisitedMeters` from the border of the geofence for `artworkVisitedSeconds`), `ENTERED_ANOTHER_ARTWORK` (a fix outside the artwork's geofence and in the geofence of another open artwork of a personalised journey, or of the next artwork of a curated tour), `ADVANCE_DELAY` (`artworkAdvanceDelay` after the arrival, with `advancesOnArtworkExit` `false`), `OUT_OF_ORDER` (personalised journeys: the visitor was at an artwork further down the journey; the stops ahead are ordered again), `JOURNEY_MOVED_ON` (a detour ended or the visitor chose another stop while at the artwork) and `APP` (the host app set the stop to `VISITED` in the journey of `ProximiMapView`). The host app does not set the stop to `VISITED` again for this event. For one artwork the order is `ArtworkArrived`, `ArtworkVisited`, then `NextStop`, `StopOrderChanged` or `JourneyFinished`. Since 1.61.0 the library holds `NextStop` and `JourneyFinished` until it has sent `ArtworkVisited` and ordered the stops ahead, and sends one `NextStop` for the stop the visitor walks to then; no `NextStop` follows when that stop did not change (an artwork visited out of order). The cause `JOURNEY_MOVED_ON` is the exception: it follows the `NextStop` that moved the journey on. The SDK's `GeofenceExited` of the artwork does not move the journey. |
| `ArtworkReached(stop)` | Deprecated (`@Deprecated` since 1.61.0): use `ArtworkVisited`. Sent after `ArtworkVisited` for every cause but `OUT_OF_ORDER` and `APP`. Removed in a later release. |
| `ArtworkVisitedOutOfOrder(stop)` | Deprecated (`@Deprecated` since 1.61.0): use `ArtworkVisited` with the cause `OUT_OF_ORDER`. Sent after it. Removed in a later release. |
| `SkipRequested`, `StopSkipped`, `SkipCancelled` (`stop`) | A swipe on a stop in the list (or its "Skip" TalkBack action), "Skip it", "Keep it". `SkipUndone` is deprecated and not sent: the list has no "Undo skip". |
| `AmenitySelected(stop)` | An amenity picked on the map. A card shows it with "Go here"; the amenity gets the red marker with its white icon, and the map shows the visitor and the amenity (on another floor: the amenity's floor around it). |
| `DetourStarted(stop)`, `DetourEnded(stop, completed)` | "Change your route?" confirmed; the detour reached (`completed`) or left. |
| `JourneyResumed` | "Resume your Journey" or "Show the route from here". |
| `OffRoute(duration)`, `BackOnRoute` | The visitor has been off the route for `offRouteAfter`; the visitor is on the route again. |
| `JourneyFinished` | Every stop is visited or skipped. Journey Complete shows (`ProximiMap`, and `ProximiMapView` with `JOURNEY_COMPLETE`). |
| `FloorWithoutPositioningEntered(level)`, `FloorWithoutPositioningLeft(level)` | See "Floors without positioning". |
| `ModeChanged(mode)`, `Recentred`, `AccessibleRoutesChanged(isOn)` | The Map / List toggle (`VisitMode`), "Centre on me", the accessible routes button. |
| `ExitRequested`, `ExitConfirmed`, `ExitCancelled` | Back during a journey in progress (a stop visited or skipped, not finished), "Leave the tour", "Carry on". |

The museum map sends only `Opened` and `Closed`; the other screen events come from the journey
screen.

`ProximiStop` has the POI `id`, the `title`, the artwork's collection id `artworkId` (`null` for an
amenity), the `level` and the artwork's `gallery`. `ProximiGeofence` has the geofence `id`, `name`,
`type` and `artworkId`.

`ProximiGallery` is the gallery of an artwork: the POI whose `remote_id` is the artwork's
`metadata.gallery_id`. It has the POI `id`, the `galleryId` (that `remote_id`), the `title`, the
`level` and the POI's `latitude` and `longitude`. `ProximiStop.gallery` is `null` for an amenity, for
an artwork without a `gallery_id` and for a gallery without a POI.

The map library's `JourneyNavigator.activeStop` is a `JourneyStop` with the POI id (`poiId`) and no
`remote_id`. Take the collection id and the gallery from the `ProximiStop` of `NextStop`,
`StopNearby` and `GalleryNearby`.

## Settings

Every time and distance of the screens is in `GadSettings`. Set them in the configuration. Pass the
arguments by name:

```kotlin
val configuration = GadConfiguration(
    apiBaseUrl = apiBaseUrl,
    applicationToken = applicationToken,
    relayApiBaseUrl = relayApiBaseUrl,
    relayApiAppToken = relayApiAppToken,
    settings = GadSettings(offRouteMeters = 50.0, postsGeofenceNotifications = false),
)
```

| Setting | Default | Effect |
|---|---|---|
| `trackingLostAfter` | 110 s | Time without positioning before `ProximiMapEvent.TrackingChanged(LOST_PLACE)`. The SDK reports positioning unavailable about 10 s after the last fix: about 2 min. |
| `trackingStoppedAfter` | 170 s | Time without positioning before `TrackingChanged(STOPPED_RESPONDING)` (about 3 min). |
| `advancesOnArtworkExit` | `true` | The journey moves to the next stop when the visitor leaves the active artwork: `artworkVisitedMeters` and `artworkVisitedSeconds`, or a fix in another artwork's geofence (Nagarro, 2026-10-30; GAD PM, 2026-11-15). Inside it the card and the destination marker keep the artwork, with no instruction or distance, and the route shows the leg to the next stop. `false`: `artworkAdvanceDelay` after entering it. |
| `artworkAdvanceDelay` | 2 s | With `advancesOnArtworkExit` `false`: from the arrival at an artwork (its geofence) to the route to the next stop. |
| `artworkVisitedMeters` | 5 m | With `advancesOnArtworkExit`: the artwork the visitor arrived at is visited when they are more than this far from the border of its geofence for `artworkVisitedSeconds` (GAD PM, 2026-11-15). A visitor on another level counts as beyond it. |
| `artworkVisitedSeconds` | 2 s | The time beyond `artworkVisitedMeters`. One position beyond the distance does not end the visit. |
| `positionGapSeconds` | 5 s | A gap in the positions: longer than this without one. The first position after a gap runs no artwork rule of the journey (arrival, out-of-order visit, the time beyond `artworkVisitedMeters`) until the next position confirms it; that time starts again at the confirming position. `Duration.ZERO` turns the rule off. |
| `positionGapAgreeMeters` | 5 m | The next position confirms the first position after a gap when it comes within `positionGapSeconds` and lies within this distance of it. A position that does not confirm waits for the next one in the same way. |
| `progressCorridorMeters` | 3 m | The walked part of the route moves only while the position is within this distance of the leg. `null`: at any distance. The remaining distance and the instructions follow every position. |
| `outOfOrderDwell` | 0 s | Time inside another artwork's geofence before the artwork counts as entered out of order (personalised journeys only). |
| `visitsOutOfOrderAtEntry` | `false` | `false`: an artwork entered out of order becomes the current stop and is visited when the visitor leaves it, enters another artwork, or the host app marks it. `true`: it is visited at the entry, as before 1.49.0. With `advancesOnArtworkExit` `false` it is always visited at the entry. |
| `amenityArrivalMinimumMeters`, `amenityArrivalMaximumMeters`, `amenityArrivalDwell` | 5 m, 10 m, 5 s | An amenity is reached within 2.5 × the position accuracy, within these bounds, for this time. |
| `geofenceExitDelay` | 5 s | Time the position stays outside an entered geofence before the SDK reports the exit; a privacy zone uses `privacyZoneExitDelay` when it is set. A position back inside within it reports nothing. `ProximiMap` sets it in the SDK it starts; `ProximiMapView` runs on the host app's SDK and its `ProximiioConfiguration.geofenceExitDelay` (SDK default 3 s). |
| `privacyZoneExitDelay` | 1 s | Time the position stays outside an entered privacy zone before the SDK reports its exit. The first position after the zone comes then. `null`: `geofenceExitDelay`. `ProximiMap` sets it; `ProximiMapView` runs on the host app's SDK and its `ProximiioConfiguration.privacyZoneExitDelay` (SDK default `null`). |
| `geofenceCircleExitTolerance` | 0 | How far beyond an entered circle geofence, as a fraction of its radius, the position must be before the exit counts (SDK default 0.2). 0: no band. Privacy zones keep the SDK's band. Under `ProximiMapView` the host sets it on its own SDK, see "Geofence exits on the host app's SDK". |
| `geofencePolygonExitToleranceMeters` | 0 m | How far beyond an entered polygon geofence, in metres, the position must be before the exit counts (SDK default 2 m). 0: no band. Privacy zones keep the SDK's band. |
| `positionBarriers` | the SDK's `BarrierConfiguration()` | How walls drawn as barrier features stop a position that jumps through them: on, 10 positions on a floor before any is stopped, 2 m/s walking speed, 0.4 m from the wall, the newest position accepted again after 10 stopped positions over 5 s. No effect in a venue without barriers. `ProximiMap` sets it; `ProximiMapView` runs on the host app's SDK and its `ProximiioConfiguration.positioning.barriers` (the same defaults). |
| `stopNearbyMeters` | 5 m | The distance of `ProximiMapEvent.StopNearby`. |
| `galleryNearbyMeters` | 5 m | The distance of `ProximiMapEvent.GalleryNearby`, from an entrance of the gallery, or from the gallery's POI when it has no entrance POI. |
| `galleryEntranceAmenityId` | the GAD entrance amenity | The amenity of the gallery entrance POIs. An entrance names its gallery in `metadata.gallery_id`; a gallery can have several (GAD PM, 2026-11-15). |
| `mapTopFadeHeight`, `mapBottomFadeHeight` | 110 dp, 170 dp | The heights over which the journey map fades out at the top and the bottom of its card. The faded part, and the whole card in List mode, show what the host app draws behind `ProximiMapView`. 0: no fade. |
| `offRouteMeters`, `offRouteAfter` | 12 m, 300 s | "Looks like you've left your route": this far from the leg to the current destination, also where a later leg passes, or off the route this long. |
| `routeSnapMeters` | 0.5 m | The dot is drawn on the route within this distance. Display only. |
| `routeToStopMaximumMeters` | 15 m | A route ends where its stop projects onto the path network. The line goes on in a straight line to the stop when the stop is at most this far from that point; the remaining distance and the walking time include that segment. A leg to a gallery's POI (gallery first) ends on the path. 0: every route ends on the path. The SDK routes to a stop at most 15 m from a path, so 15 m extends every route. |
| `routeFromOriginMaximumMeters` | 15 m | A route starts where its origin projects onto the path network. The line starts at the origin, in a straight line to that point, when the origin is at most this far from it. The origin is the visitor's position when the route is computed; the segment does not move with later positions. 0: every route starts on the path. |
| `followZoom`, `galleryFollowZoom` | 19, 20 | Zoom of "Centre on me" and of the follow, in personalised and curated journeys: `followZoom` outside a gallery, `galleryFollowZoom` in a gallery (`null` for `followZoom`). 19.5 and `null` before 1.56.0; 22 in a gallery in 1.56.0 and 1.58.0. |
| `startZoom`, `startZoomDuration` | 17, 2 s | When the journey starts, on the first fix and when the position comes back, the journey map shows the visitor at `startZoom` for `startZoomDuration`, then follows them. `null` follows at once. |
| `minimumZoom`, `maximumZoom` | `null` | The farthest every map of the library zooms out and in (MapLibre zoom levels). `null` keeps the map library's limit. |
| `cameraBounds` | `GadCameraBounds.GUGGENHEIM_ABU_DHABI` | The box the screen stays inside on every map of the library, for gestures and for every camera move; `null` for no limit (`MapOptions.cameraBounds`, map 6.0.0-beta.39). The default is south-west 24.53557985, 54.39348543 and north-east 24.54644005, 54.40758853 (latitude, longitude). The map stops zooming out where the box covers the view; a `minimumZoom` below that zoom is not reached. During a pinch the edge is one frame behind and the camera is put right when it comes to rest. With the heading-up map a corner of the view can show past the box. |
| `ordersGalleriesByWalkingTime` | `true` | `true` picks the first gallery on a floor and the gallery after a finished one by routed walking time (`JourneyOrderStrategy.FLOOR_THEN_GALLERY_ROUTED`, map 6.0.0-beta.39). `false` picks them by straight-line distance. Which floor comes next and the order inside a gallery use straight-line distance in both. A stop without a route uses the straight line. The first proposal asks the SDK for the walking time between every pair of stops; the time on the GAD venue is not measured. |
| `groupsStopMarkers` | `true` | Journey stop markers that would overlap show as one marker with a badge holding the number of the others (PM, Monday "Clustering", 2026-10-29). |
| `positionWithoutFixesOpacity` | 0.45 | The opacity of the position dot without new positions and in a privacy zone. The dot turns grey and stays; its accuracy ring does not grow. 0 hides the dot. |
| `showsStopDots` | `false` | `true` shows a journey artwork without a numbered marker as a dot without a number: an artwork in a gallery the visitor is not in, a skipped artwork, and every artwork while the route leads to a gallery. |
| `showsStopNumbers` | `false` | `true` shows the number of a journey artwork in its marker on the map, on the stop card and in the list. `false` shows the same circles without the number. The badge of grouped markers keeps its count. |
| `showsStopIcons` | `true` | Draws a pin in the marker of a journey artwork on the map and in the badge of its row in the journey list (since 1.60.0) while `showsStopNumbers` is `false`: white on the red circle of the current artwork, dark in the others. `false` shows the circles alone. |
| `shapesGalleryLabelsByType` | `false` (`true` in 1.61.0 to 1.63.0) | Draws a gallery's name label on the journey map in the shape of the gallery's type: a pill for a single-artist gallery, a rectangle with square corners for a thematic one. The type is the title of the amenity of the gallery's POI. A gallery of no known type has the pill. `false` draws every label as a pill, as before 1.61.0. |
| `usesVenueAmenityIcons` | `true` | Draws the amenity kinds (toilet, café, restaurant, help desk, prayer room, stairs, lift, museum shop, theatre) with the icon of their amenity in the venue data, tinted, and on the maps in the white circle marker. The bundled glyph is drawn when the amenity has no icon, and in lists and chips when two amenities of one kind have a place. `false` draws the bundled glyphs, as up to 1.67.0. Ticketing and bag check are no kind: the maps draw the icon of their amenity in the white circle with either value. |
| `usesVenueAmenityTitles` | `true` | Names the amenity kinds (toilet, café, restaurant, help desk, prayer room, stairs, lift, museum shop, theatre) with the title of their amenity in the venue data, in the app language (`title_i18n`). The library's text is shown when the data has no title in the app language, and when two amenities of one kind have a place. `false` shows the library's texts, as up to 1.69.0. |
| `venueDataLanguage` | `"en"` | The language of the untagged `title` of an amenity. The untagged title names a kind only in this language. An empty string never uses it. |
| `wristbandTransport` | `AUTOMATIC` | The transport of the wristband positions for the binding the library creates: `AUTOMATIC` (WebSocket first, Server-Sent Events when a WebSocket cannot be opened), `WEB_SOCKET` or `SERVER_SENT_EVENTS` (as up to 1.68.0). A host app with its own `BlueiotWristbandBinding` sets `BlueiotBindingConfiguration.transport` itself. |
| `fieldLogUploadInterval` | 900 s | Time between two uploads of the field log to the relay-api ("Field log"). Zero sends nothing. |
| `ordersFromVisitorGallery` | `true` | `true` orders the stops ahead of a personalised journey again from the visitor when an artwork is marked visited while the visitor stands in another gallery than the next stop's, and that gallery has an artwork still to visit. |
| `refreshesRouteInGallery`, `galleryRouteRefreshMeters`, `galleryRouteRefreshSeconds` | `true`, 3 m, 3 s | `true` draws the leg of a personalised journey again from the visitor while they walk in the gallery of the current artwork, more than `galleryRouteRefreshMeters` off the leg, at most every `galleryRouteRefreshSeconds`. With `Option.PROGRESS` the stops ahead are ordered from the visitor first. No off-route warning shows. |
| `ordersAtGalleryEntry` | `true` | `true` orders the stops ahead of a personalised journey again from the visitor when they enter the gallery of an artwork still to visit that is not the gallery of the current artwork, once per entry. Needs `Option.PROGRESS`. |
| `galleryEntryOrderSeconds` | 3 s | How long the position lies in a gallery before `ordersAtGalleryEntry` and `ordersVisitorGalleryFirst` count the visitor in it. Zero counts the first fix. |
| `otherGalleryNearbySeconds` | `null` | How long the position lies in a gallery that is not the gallery of the current artwork before `GalleryNearby` reports it. `null` takes `galleryEntryOrderSeconds`, the position that orders the journey again. Zero reports on the first position inside, as before 1.71.0. |
| `ordersVisitorGalleryFirst` | `true` | Personalised journeys: every order from the visitor puts the open artworks of the visitor's gallery first, also when an artwork of another gallery is nearer by the route. |
| `ordersDoneStopsFirst` | `true` | `ProximiMapView` with `Option.PROGRESS`, personalised journeys: the visited and skipped stops of the journey the host app passes go before the pending ones, each group in the host app's order, and the view writes that order back. `false` keeps the host app's order. |
| `orderSwitchMinimumMeters` | 3 m | While the visitor walks, another artwork becomes the current stop only when it is this many metres nearer in a straight line, or when it is in the visitor's gallery and the current stop is not. 0: every other order is taken. |
| `ordersNearestArtworkInGalleryFirst` | `true` | Personalised journeys: in the gallery of the current artwork, the nearest open artwork of that gallery becomes the current stop when it is `orderSwitchMinimumMeters` nearer, also on the route line. Needs `Option.PROGRESS`. |
| `connectsRouteToPosition` | `false` | `true` draws a line from the visitor to the nearest point of the route ahead, on the visitor's floor. No line within 2 m of the route's end, after the arrival, or further than `routeConnectorMaximumMeters` from the route. |
| `routeConnectorMaximumMeters` | 6 m | The longest line `connectsRouteToPosition` draws. |
| `followsAgainAtGalleryChange` | `true` | The journey map follows the visitor again each time they enter or leave a gallery, when a gesture left the camera free. The next gesture frees the camera again. Not while the journey is paused. `false`: only "Centre on me" takes the follow again, as before 1.63.0. |
| `followsAgainAfterSeconds` | 5 s | The journey map follows the visitor again this long after the last pan, zoom or rotation that left the camera free. Zero: off. Not while the journey is paused, while the map shows a picked place, the stop without a position, the lift or stairs view or another floor than the visitor's. |
| `ordersInOpenArea` | `true` | Personalised journeys: while the visitor is in no gallery of the journey (the open area between the galleries), the stops ahead are ordered again from the visitor when that order starts with another artwork and saves `openAreaOrderMinimumMeters` of walking by the route. Needs `Option.PROGRESS`. `false`: outside the galleries the order changes only after a visit and after a detour, as before 1.62.0. |
| `openAreaOrderMinimumMeters` | 15 m | How many metres of walking the order from the visitor saves before `ordersInOpenArea` takes it. |
| `openAreaOrderSeconds` | 20 s | The shortest time between two checks of `ordersInOpenArea`. |
| `visitsArtworkAtAnotherArtwork` | `true` | An artwork the visitor arrived at is marked visited when the visitor enters the geofence of another artwork of the journey and is outside its own. `false`: only `artworkVisitedMeters` and `artworkVisitedSeconds`. |
| `artworkArrivalMarginMeters`, `artworkArrivalMarginSeconds` | 0, 3 s | Above 0: the visitor has arrived at the current artwork after the time within this distance of its geofence, outside it and in no other open artwork's geofence. Keep the distance below `artworkVisitedMeters`. |
| `galleryLeftMeters` | 5 m | Gallery first: an artwork of a gallery the visitor entered leads to the gallery again when the visitor is this far outside its outline, or on another floor. |
| `skipsAtSwipe` | `true` (`false` before 1.65.1) | Journey list: `true` makes a swipe on an artwork ask for the skip at once (`SkipRequested`, and the dialog with `Option.SKIP_PROMPT`); the row slides back. `false`: the swipe reveals the skip button, and a tap on it asks for the skip. The TalkBack action "Skip" is the same in both. |
| `skipsAtSwipeBothWays` | `true` | With `skipsAtSwipe`: a swipe towards either edge asks for the skip. `false`: only a swipe towards the start edge, as before 1.71.0. |
| `skipsWhilePaused` | `false` | Journey list while the journey is paused: `false`: a swipe on an artwork skips nothing, sends no event and shows "Resume your journey to skip the artwork" with "Dismiss"; the same text replaces the swipe hint. `true` keeps the swipe. |
| `bearingSettlingTime`, `bearingDeadband` | 1.5 s, 5° | The heading-up map takes `bearingSettlingTime` to turn to a new heading and does not turn for a change smaller than `bearingDeadband` (Nagarro: the rotation was too fast, 2026-10-29). The map library's defaults are 0.9 s and 0°. |
| `smoothsPosition` | `false` | `false` draws the position dot on each fix. `true` slides it toward each fix, which shows a fix a moment later. |
| `mapLoadingTimeout` | 20 s | The longest time the maps show their spinner while the map library draws the venue. |
| `exploreMapRevealMaximumSeconds` | 4 s | The Explore map stays hidden under its spinner until the map library has drawn the whole venue at the first frame of the camera, then fades in at once. This is the longest wait after the camera is set. Zero: the map shows from the start. |
| `amenityFramingMinimumMeters` | 40 m | The smallest area the map shows for an amenity picked in the menu. |
| `exploreFramingMaximumMeters` | 150 m | The Explore Museum map opens on the spaces whose centre is at most this far from the median centre of all spaces. `null` frames every space. |
| `galleryFirstMarginMeters` | 50 m | Gallery first: an artwork farther than this outside its gallery's geofence, or on another floor, is routed to directly. |
| `liftRideDwell`, `liftExitFixes` | 3 s, 2 | Time of fixes inside a lift outline before the visitor counts as riding it, and the fixes outside that end the ride. The field log records the rides. |
| `levelsWithoutPositioning` | [0] | Floors without positioning. See "Floors without positioning". |
| `levelChangerReachedMeters` | 5 m | Distance from the lift or stairs to a floor without positioning at which the lift or stairs view shows. |
| `levelChangeViewDuration` | 5 s | How long the lift or stairs view shows before the map shows the floor without positioning. |
| `rideFloorHoldMeters` | 20 m | After the lift or stairs view of a ride, the map shows the floor the ride ends on until a fix on another floor than the ride's start, or a fix on that floor this far from the lift or stairs. |
| `floorWithoutPositioningMaximum` | 1800 s | After this time on a floor without positioning with the same destination, the map follows the visitor again. |
| `uncertainAccuracyMeters`, `locationQuestionQuietPeriod` | 8 m, 120 s | "Probably at …": an uncertain position near the next stop, and how long an answered prompt stays quiet. |
| `firstFixWait`, `lateOrderWindow` | 5 s, 60 s | A new personalised journey waits this long for a fix before it is ordered without one, and the first fix within the window orders it again. |
| `journeyNotificationMinimumInterval` | 5 s | The shortest gap between two updates of the instruction in the journey notification. |
| `postsGeofenceNotifications` | `true` | A notification for every enter and exit of a geofence with a name ("You entered this area.", "You left this area."), and the notification permission request once a wristband is connected. The library posts no "next stop" notification; a host app can post one for `ProximiMapEvent.StopNearby`. |
| `notifiesGeofenceEvents` | `true` | With `postsGeofenceNotifications`: `false` posts no geofence notification; the permission request stays. |
| `venueDataRefreshInterval` | 300 s | Deprecated, no effect since 1.9.0. The SDK's `ProximiioConfiguration.syncInterval` sets how often changes arrive. See "Venue data changes". |

Times are `kotlin.time.Duration`, distances metres.

The geofence notifications use the channel `alerts` (high importance, no sound). A notification
replaces the earlier one of the same geofence and direction; privacy zones post
nothing. The journey notification uses the channel `visit`; the SDK's positioning service has its
own channel. Without the notification permission nothing is shown.

## The journey list

A row shows the artist and "AR" and audio badges from the artwork's POI `properties.metadata`.
Without `artist_name` the row shows the level. The stop card shows the same badges while it names
the artwork.

| Key | Value | Shows |
|---|---|---|
| `artist_name` | String, or an i18n object like `title_i18n` | The artist under the title. |
| `has_ar_experience` | `true`, `"true"`, `"enabled"` or a non-zero number | "AR". Since 1.81.0 the only AR key: `augmented_reality` and `has_ar` are not read. |
| `audio` or `has_audio` | `"enabled"`, `true`, `"true"` or a non-zero number | A note. |
| `gallery_id` | The `remote_id` of a gallery POI | The stop's gallery header, and gallery first. |

In the GAD venue data on 2026-10-15 one artwork has `augmented_reality` and `audio` (Tongari-kun).

The header of a stop is its gallery by `gallery_id`, named by the title of the POI whose
`remote_id` is that id ("G403 Weaving"); else the gallery outline it lies in; else its level
("Level 4"). The GAD venue data on 2026-10-15 has `gallery_id` on artworks in 18 galleries; 14 of
the 18 have a gallery POI.

## Floors without positioning

A floor in `GadSettings.levelsWithoutPositioning` has no positioning. In stage 1 that is the GAD
level 0, with the café and the prayer room. A route there, on the journey map and the museum map of
Journey Complete:

1. leads to the lift or stairs as usual;
2. within `levelChangerReachedMeters` of the lift or stairs, shows the lift or stairs view ("Take the
   stairs to level 0", "Hey, it looks like you’re on a level where I can’t locate you.") for `levelChangeViewDuration`; a
   tap ends it;
3. shows that floor with the rest of the route. The map does not follow the visitor there, no
   off-route warning and no "Probably at …" shows, and the card says that the position is not shown.

The map follows the visitor again when the destination changes ("Resume your Journey", another stop
or route), on "Centre on me" or "Follow my floor", or after `floorWithoutPositioningMaximum`. The
journey screen sends `FloorWithoutPositioningEntered(level)` and `FloorWithoutPositioningLeft(level)`.
The view plays RPR's animation of a lift or stairs and has the test tag `floorChangeView`.

The journey map shows the lift or stairs view at every ride of the route, also to a floor with
positioning. After it the map shows the floor the ride ends on and keeps it until a fix on another
floor than the ride's start, or a fix on that floor more than `rideFloorHoldMeters` from the lift or
stairs: the positioning still reports the old floor for a while. "Centre on me" and "Follow my floor"
end it at once. The GAD lifts and stairs are privacy zones, so the dot is hidden during the ride.

## Accessibility

The host app sets the visitor's accessibility needs. Every route then avoids what they name, and a
change re-routes the route on screen:

```kotlin
map.routeAccessibility.value = RouteAccessibility(avoidsStairs = true, avoidsRevolvingDoors = true)
```

| Need | Avoids, where the venue data marks it |
|---|---|
| `avoidsStairs` | Level changers with `type` `staircase`. |
| `avoidsEscalators` | Level changers with `type` `escalator`. |
| `avoidsRevolvingDoors` | Path pieces within `radius` of a `door` point feature. |
| `avoidsInaccessiblePaths` | Routing paths with `narrowPath: true`. |

- The GAD venue data on 2026-10-14 has staircases and elevators. It has no escalators, no `door`
  features and no `narrowPath` paths, so only `avoidsStairs` changes routes until the data has them.
- The journey map and the museum map of Journey Complete have an accessible routes button (the ISA
  wheelchair of the design, with a black outline while on).
  While it is on, routes avoid all four (`RouteAccessibility.ACCESSIBLE`), whatever the host app set.
  Its state is kept on the device for both maps and later launches.
- When no route meets the needs, the museum map shows "No route from here with your accessibility
  settings." In a journey, the stop card shows "No route to this stop with your accessibility
  settings." and the stop keeps its place; in a personalised journey the visitor can skip it in the
  list.

## Journey notification

The iOS Live Activity is an ongoing notification on Android: the current step, "Stop N of M", the
next instruction and the level. The journey screen posts, updates and removes it (channel `visit`).
It needs the notification permission.

## Field log

`FieldLog` writes relay positions, positions during a visit, tracking health, artwork arrivals,
journey, binding and `ProximiMap` events to `files/fieldlog/gad-debug.log` in app-private storage
(`FieldLog.file`), and to Logcat with the tag `GAD`. It does not write the SDK's geofence events. It
is on by default since 1.49.0, in every build: `ProximiMap` opens the file when it is created, with the
tokens of its configuration replaced by `<redacted>`. To turn it off, set `FieldLog.isEnabled = false`
at launch, before the host app creates its `ProximiMap`. A host app that wants the lines from its launch
on, or the SDK's log entries, calls at launch:

```kotlin
FieldLog.start(context, configuration.secrets)   // the tokens are replaced by <redacted>
Proximiio.logSink = { entry -> FieldLog.log("sdk ${entry.category} ${entry.level.label.lowercase()}: ${entry.message}") }
```

### Upload to the relay-api

Since 1.49.0 the library sends the log to the relay-api of the build: `POST <relayApiBaseUrl>/v1/app-logs`
with the relay app token. The log goes only to that relay: a production build sends it to the client's
relay, which stores it only when app logs are switched on there.

- `ProximiMap` starts the uploads in `start()`. `GadSettings.fieldLogUploadInterval` (900 s) is the time
  between two uploads; zero sends nothing.
- A host app on `ProximiMapView` without `ProximiMap` calls
  `FieldLog.startUploading(context, binding)` once, after it created its `BlueiotWristbandBinding`. The
  library takes the relay URL and the app token from the binding's configuration.
  `FieldLog.startUploading(context, relayUrl, appToken)` takes them as arguments.
  `FieldLog.stopUploading()` stops the uploads; the file stays.
- Since 1.50.1 `FieldLog.startUploading(context, binding)` also writes the lines of that binding to the
  log: `wristband:`, `wristband session:`, `binding diagnostics:`, `relay stream: open` / `closed` and one
  `relay position:` line every 5 s. The relay-api links the log to the wristband through them.
- Since 1.88.0 an ended session of the binding of `FieldLog.startUploading(context, binding)` or
  `FieldLog.bind(tagID, binding)` becomes `Unbound`: when the state becomes `Ended(reason)`, the library
  calls `forgetLocalSession()`. `stateChanges()` gives `Ended(reason)` first, then `Unbound`. This also
  works with `FieldLog.isEnabled` `false`. `FieldLog.forgetsEndedSession = false` turns it off.
- Since 1.85.0 the log also has the phone's network, for infra's Wi-Fi coverage map: a
  `network: <type> · expensive <bool> · constrained <bool>` line when the log starts and at every
  change, and ` · net <type>` at the end of each `relay position:` line. On Wi-Fi that line also has
  ` · wifi rssi <dBm> · bssid <access point>`, with `-` for a value Android hides. For this the
  library's manifest declares `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE`.
- Since 1.88.1 (Android only) the `network:` line ends with ` · validated <bool>`: Android checked that
  the network reaches the internet. On Wi-Fi a move to another access point is
  `network: wifi roam · by bssid|by channel · <MHz> MHz · rssi <dBm>`. While the library follows a
  binding with a session it writes `network: positions …` every 30 s and `network connection: relay … ·
  api …` every minute, with the text of the iOS app; `FieldLog.measuresNetwork = false` turns these
  two off. An end of the relay stream that the SDK reports is
  `relay stream: end · server|network|phone · <detail>`.
- Since 1.86.0 the journey map writes `geofences inside: <n> · <name> (<id>), <name> (<id>), …` when
  it opens and after each geofence event that changed the set; `geofences inside: 0` for none. The
  set is `Proximiio.enteredGeofenceIds()`, the SDK's own set, ordered by name and then by id. A
  geofence whose exit waits for `geofenceExitDelay` is still in it. `?` is the name of an id that is
  not in the venue data, `-` a geofence without a name.
- An upload runs 10 s after the start, then at each interval, and when the app goes to the background.
  It sends the lines written since the last accepted upload, whole lines only, up to 512 000 bytes per
  request and 8 requests per run.
- Each request names the install (a random UUID the library creates once), a sequence number, the
  platform `android`, the application id, the version code and the library version
  (`FieldLog.PACKAGE_VERSION`).
- A request that fails is sent again with the same bytes and the same sequence number at the next
  upload. On `413` the library halves the request size, down to 16 000 bytes. On `401` or `403` it sends
  nothing more until the next start.
- Lines that the 8 MB limit cut from the file before they were sent are lost.

`FieldLog.share(context)` opens the share sheet with the file; `FieldLog.share(context, file)` with
another text file in the same folder, for example an excerpt. A line is `[GAD] <time stamp> <message>`;
the time stamp is ISO 8601 in UTC with the date and milliseconds (`FieldLog.TIME_STAMP`,
`2026-10-19T12:52:10.123Z`). The file is cut to its last 4 MB when it passes 8 MB.

## Debug builds

In a debuggable host build, `start()` reads these intent extras of the activity that composes
`ProximiMapHost`:

```
adb shell am start -n <applicationId>/<activity> --es gad.journey <journey id> --es gad.journeySpeed 2 --ez gad.journeyLoops true
```

| Extra | Effect |
|---|---|
| `gad.journey <journey id>` (alias `gad.journeyPlayback`) | Plays a journey stored on Proximi.io instead of the wristband. |
| `gad.journeySpeed <x>` | Playback speed. Default 1. |
| `gad.journeyLoops true` | Restarts playback after the last waypoint. |
| `gad.listJourneys true` | Logs the organisation's places and journeys with their ids. |
| `gad.pairWristband <code>` | Binds the wristband after the start. Ignored with `gad.journey`. |
| `gad.visit "<title>,<title>,…"` | Stores a journey through the first place matching each title and opens it. |
| `gad.visitKind personalised\|curated` | With `gad.visit`: the kind of journey. Default personalised. |
| `gad.visitList true` | The journey opens in List mode. |
| `gad.visitAutoAdvance true` | A reached detour ends 5 m after the visitor leaves it, without "Resume your Journey". |
| `gad.openMap true` | Opens the Explore Museum map. |
| `gad.routeTo <title>` | The museum map of Journey Complete routes to the first place whose title matches, after the first position. |
| `gad.mapGalleryFills true` | The museum map of Journey Complete fills every gallery. |
| `gad.routeAvoid stairs,escalators,revolvingDoors,inaccessiblePaths` | Sets `routeAccessibility`. |
| `gad.hostedMap true` | With `gad.visit`: opens the journey in `ProximiMapView` on the app's SDK with the default options, as Nagarro's app uses it. The debug screen is the host app: it skips a swiped stop, "Visited" marks the first pending stop visited, and a line at the top (test tag `hostedJourneyStates`) counts the states. Without `gad.visit` the view shows the map alone. With `gad.openMap`: the museum map in `ProximiExploreView`, with "Close map". The debug host also has "Host pause" / "Host resume" (`isPaused`), "Go to café" (`destination` by `properties.id`) and a line of the view's events (test tag `hostedMapEvents`). |
| `gad.hostedPrepare` | With `gad.hostedMap`: `ProximiMapView.prepare` before the view opens. |
| `gad.hostedDestination <title>` | With `gad.hostedMap`: the debug host routes to the place with that title, else the first place whose title contains it (`destination`). |

`gad.hubPage` is read by the Proximi GAD app; the library does not act on it.

Sandbox data (GAD Sandbox organisation):

| Kind | Value |
|---|---|
| Hosts | `https://api.proximi.fi`, `https://relay-api-sandbox.proximi.fi` |
| Test wristbands | `1000054522`, `1000045550`, `1000045662` |

Journeys of the GAD Sandbox organisation on 2026-10-14, for `gad.journey <journey id>`. Each one
passes the SDK's journey validation. `gad.listJourneys` logs the current list.

| Journey | Id | Waypoints | Path length |
|---|---|---|---|
| Guggenheim walk 1 | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:c77dfca6-07fd-4c19-bf76-fb92bfdf361c` | 21 | 131 m |
| Guggenheim walk 2 | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:8c42ce38-c787-4adf-b424-ae7a33a75cce` | 8 | 153 m |
| Guggenheim walk 3 | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:5bea514e-ad20-416a-bccc-dda10ea7e880` | 18 | 235 m |
| Guggenheim walk 4 | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:57fbece2-7e6f-4c60-a00d-68f9e8e8c0e3` | 12 | 242 m |
| Guggenheim walk 5 | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:09ecc5b7-ec2b-4362-849b-d9cc8f670919` | 17 | 200 m, two floors |
| Guggenheim walk 6 | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:0bc12bdf-c0e5-491e-b7af-ec743831b85a` | 3 | 98 m |
| Guggenheim walk 7 | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:5bebd389-4f28-4e53-814f-b1ef829fcc3c` | 26 | 131 m |
| Guggenheim walk Test | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:06ffcc22-d033-4186-af80-c65499902cd4` | 4 | 107 m |
| Guggenheim Highlighted Tour | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:6718c69c-37e6-4a28-bd44-00aa35c46b2f` | 25 | 495 m |
| DCT Office walk | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:99a3beee-65cc-43c4-9b35-9e6dbee06e09` | 8 | 34 m, at the DCT office, not the museum |
| Test DCT Walk_Pranav | `7405e6e6-d9f6-4146-adda-de6adbf4a8a1:b9aab2da-09fc-4371-bb46-7071fc010c2f` | 3 | 14 m, at the DCT office, not the museum |

## Privacy

- The SDK reports the visitor to `apiBaseUrl`: a visitor id, positions at most every 10 s (or after
  5 m), and geofence enter and exit events. Positions are uploaded every 60 s and when the app goes
  to the background. Each geofence enter or exit is sent at once. Without network they wait on the
  device and go out once the network is back. Beacon and privacy-zone events are not uploaded. The
  client requires no consent prompt for it.
- Every request to `apiBaseUrl` carries the headers `X-Visitor-Id` (the visitor id) and
  `X-Proximiio-SDK` (the SDK version). The API limits the request rate per device by `X-Visitor-Id`.
  A proxy in front of an on-premises API must pass both headers through.
- The Play Console Data safety form of the host app declares precise location and a device
  identifier, sent to Proximi.io, not shared and not used for tracking. The device identifier is the
  anonymous visitor id (Analytics, and the rate limit: App functionality) and the wristband binding
  id, which only the relay-api receives (App functionality).
- `ProximiMapHost` asks for location while the app is in use and for notifications. The library
  never asks for background location.

## Differences from the iOS package

| iOS | Android | Note |
|---|---|---|
| `ProximiMap(configuration:)` | `ProximiMap(context, configuration, scope)` | Android needs a context. `scope` runs the session, the event streams and the notifications. Create one per process, for example in the `Application`. |
| `@Observable` properties | `StateFlow`s; `routeAccessibility` is a `MutableStateFlow` | Read them in Compose with `collectAsState()`. |
| `events`: a new `AsyncStream` per access, the newest 100 buffered | `events`: one `Flow` for all collectors, 100 buffered per collector, the oldest dropped | |
| `.proximiMap(_:)` on a view | `ProximiMapHost(map) { content }` at the root | Compose takes the content as a parameter. With Fragments, a `ComposeView` above the fragment container. |
| Full-screen covers and sheets | Screens in `ProximiMapHost`, in the activity's window; Manage journey is a bottom sheet | The stop picker is full screen (iOS: a sheet). `open` can be called while a screen of the host app is closing. |
| `start()` asks for location and waits for the answer | `ProximiMapHost` asks once per process when it is first composed; `start()` does not wait | A permission dialog needs an activity. The SDK starts its positioning service once location is allowed; a change in Settings applies on resume. |
| `isLocationDenied` from the authorization status | `true` only after the dialog of `ProximiMapHost` was answered | Android does not tell a refusal from a permission never asked for. |
| Notification authorization asked once a wristband is connected | `ProximiMapHost` asks for `POST_NOTIFICATIONS` (Android 13 and later) | The geofence notifications use the channel `alerts`. |
| The location dialog of a take-over | `ProximiMapHost` shows it | |
| `ProximiMapError`, `localizedDescription` | `ProximiMapException` subclasses, `message` | `startFailed(String)` is `StartFailed` with `reason`. |
| `ProximiMap.Screen.museumMap` … | `ProximiMap.Screen.MUSEUM_MAP` … | |
| `ProximiMapEvent` enum cases (`.artworkReached(stop)`) | `ProximiMapEvent` sealed interface (`ProximiMapEvent.ArtworkReached(stop)`) | `offRoute(duration: TimeInterval)` is `OffRoute(duration: Duration)`. `artworkID` is `artworkId`. |
| `TrackingHealth` cases (`.lostPlace`), `JourneyKind` (`.curated`), `VisitMode` | Enums (`LOST_PLACE`, `CURATED`, `MAP`) | |
| `GADConfiguration(apiBaseURL: URL, …, relayAPIBaseURL: URL, …)`, `nil` for an invalid relay-api URL | `GadConfiguration(apiBaseUrl: String, …, relayApiBaseUrl: String, …)` | An invalid relay-api URL throws `IllegalArgumentException`. |
| `GADSettings` (`var`s, seconds as `TimeInterval`) | `GadSettings` (data class, `Duration`) | `offRouteSeconds` is `offRouteAfter`; `levelChangeViewSeconds` is `levelChangeViewDuration`; `floorWithoutPositioningMaximumSeconds` is `floorWithoutPositioningMaximum`; `liveActivityMinimumInterval` is `journeyNotificationMinimumInterval`. |
| `@_spi(GADApp)` | `@ProximiGadAppApi` (`RequiresOptIn`, level `ERROR`) | The Android pairing screen is `WristbandPairingScreen(map.makeWristbandPairing(), onFinish)`. Android has no `DemoPairing`. |
| Launch arguments in the Debug configuration (`-journeyPlayback`) | Intent extras in a debuggable build (`gad.journey`) | Read from the activity that composes `ProximiMapHost`. |
| A view keeps its state while SwiftUI redraws it | A recreated activity keeps the screen on screen and the journey's state | For example after a language change. After the process ends only the stored journey stays. |
| Live Activity (`ProximiioGADLiveActivity`) | Ongoing journey notification | No widget extension. |
| `FieldLog.isEnabled` (`true` by default), `logLaunch()`, `FieldLogShareButton` | `FieldLog.isEnabled` (`true` by default), `FieldLog.start(context, secrets)`, `FieldLog.share(context)` | `ProximiMap` opens the file. |
| `FieldLog.startUploading(binding:interval:)`, `stopUploading()` | `FieldLog.startUploading(context, binding, interval)`, `stopUploading()` | |
| `FieldLog.forgetsEndedSession` | `FieldLog.forgetsEndedSession` | |
| — | `FieldLog.measuresNetwork` | Android only (1.88.1). iOS measures the network in the iOS app, not in the library. |
| `ProximiMapView(sdk:journey:…)` with `Binding<ProximiJourney>` | `ProximiMapView(sdk, journey, onJourneyChange, …)` | Compose state hoisting: the host app passes the journey and takes the view's changes in `onJourneyChange`. |
| `ProximiMapView.Options` (`OptionSet`, `.all`) | `Set<ProximiMapView.Option>` (`Option.ALL`) | `.liveActivity` is `JOURNEY_NOTIFICATION`. |
| `ProximiExploreView(sdk:settings:onPlayVideo:)` | `ProximiExploreView(sdk, modifier, settings, onPlayVideo)` | `onPlayVideo` gets the gallery's `remote_id` (`nil` / `null` when it has none) and its POI id; `nil` / `null` for the function hides the button. |
| `ProximiJourney(kind:artworks:)`, `Codable` | `ProximiJourney.ofArtworks(artworks, kind)`, `toJson()`, `fromJson(text)` | Same JSON. |
| `@_spi(GADApp) ProximiMap.sdk`, `wristbandBindingStates()` | `@ProximiGadAppApi` `sdk`, `wristbandBindingStates()`, `postNotification(…)`, `endJourneyNotification()` | The Proximi GAD app posts its notifications on the library's channel `alerts`. `endJourneyNotification()` has no iOS counterpart: the iOS app ends the visit Live Activity with ActivityKit. |
| `onNavigator`: the previous navigator's `events` streams finish | The previous navigator's `events` flow never completes | The host app cancels its collection. A recreated activity keeps the navigator and does not call `onNavigator` again. |
| `ProximiJourney(kind:journey:)` | `ProximiJourney.ofJourney(journey, kind)` | |
| `ProximiioConfiguration.withGADGeofencing(_:)` | `ProximiioConfiguration.withGadGeofencing(settings)` | |
| SDK 6.0.0-beta.77 and Map 6.0.0-beta.70 | SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 | The same SDK and Map changes on both platforms (iOS Map 6.0.0-beta.70 only re-pins its SDK), also the geofence exit tolerances of iOS SDK 6.0.0-beta.77 (Android SDK 6.0.0-beta.43), the feature revalidation of iOS SDK 6.0.0-beta.76 (Android SDK 6.0.0-beta.42), also the network changes of iOS SDK 6.0.0-beta.73 (Android SDK 6.0.0-beta.40) and the WebSocket transport of iOS SDK 6.0.0-beta.75 (Android SDK 6.0.0-beta.41). The SDK's database cannot go back to an older SDK. |

## Tests

```
./gradlew :proximiio-gadkit:testDebugUnitTest
```

The JVM tests cover the rules without a map or an SDK: `ProximiMap` (artwork ids, the journey
summary, the wristband status, the events, the screen order), the card and instruction text, the
ride merge, the floor without positioning, galleries, level changers, artwork geofences, journey
order and the settings. The UI tests run in the Proximi GAD Android app (`app/src/androidTest`),
against the sandbox.

On GitHub the workflow `Check` (`.github/workflows/check.yml`) runs `./gradlew check assembleDebug`
(lint, the JVM tests and the debug build) for each push to `main` and each pull request, on the
repository's own runner. It has no secrets. A pull request from a fork runs after a maintainer
approves it.

## Changelog

The format follows [Keep a Changelog 1.1](https://keepachangelog.com/en/1.1.0/). Every change of
the library adds an entry under `[Unreleased]` in the same commit. A release moves the entries
under a heading with the version and the date; `[Unreleased]` then says that nothing changed since. A tag `X.Y.0` has the behaviour of the iOS tag
`X.Y.0`, except 1.15.0 (see its entry). Entries before 1.0.0 name the types of the API before
`ProximiMap`.

- **BREAKING:** the host app has to change its code: a public API is renamed or removed, a
  parameter is new and required, a type changes, or a default changes. The entry says what to change.
- **Visible:** the screens or the behaviour change and the API stays the same. The entry says
  whether the host app has to do something.

### [Unreleased]

No changes since 1.88.1.

### [1.88.1] — 2026-12-10

Android only (Metis K-83): network lines in the field log, so that a tester's "the system disconnected
me" can be told apart: a Wi-Fi roam, a weak signal, a network without internet, or a relay that
closed the stream. The ProximiMap part of iOS 1.88.1 (ProximiMap keeps its ended session) has been in
Android since 1.88.0. SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged. No new permission.

- **Visible:** while the library follows a binding that has a session (the binding of `ProximiMap`
  or of `FieldLog.startUploading(context, binding)`), it measures the network, as the iOS app does in
  its test builds. Every 10 s it sends `GET <relay-api>/v1/meta` with the app token and a `GET` to
  the Proximi.io API (`apiBaseURL` of the SDK's configuration); once a minute one more request of
  each opens a new connection. Every 30 s it writes:

      network: positions <n>/s · latency <last> avg <mean> p95 <p95> max <max> s · since last <s> · longest gap <s> · gaps <n> · bursts <n> · clock offset <±s> · relay <ms> · HTTP <code> (avg <ms>, max <ms>, failed <n>/<m>) · api … · stream connections <n> reconnects <n> keep-alive <s> · <path>

  and every minute `network connection: relay dns … · tcp … · tls … · first byte … ms · http/1.1 · api …`.
  The requests stop when the session ends. Added `FieldLog.measuresNetwork`, `true` by default:
  `false` sends no request and writes neither line. Nothing runs while `FieldLog.isEnabled` is
  `false`. A host app on `ProximiMapView` gets the `api` parts once the view has been shown.
- The `network:` line ends with ` · validated <bool>`, and is written also when only that value
  changes. `validated false` is a network without internet, for example a Wi-Fi that needs a login.
- On Wi-Fi a move to another access point of the same network writes
  `network: wifi roam · by bssid|by channel · <MHz> MHz · rssi <dBm>`. `by bssid` when Android shows
  the BSSID (the host app has the location permission and location is on), else `by channel` when the
  Wi-Fi frequency changed. A roam to an access point on the same channel is then not seen. The line
  has neither BSSID nor SSID.
- The end of the relay stream, after the SDK reports it:
  `relay stream: end · server · close code <n>` (the relay sent a Close frame), `· server · closed <reason>`
  (the relay's `closed` event), `· network · no close frame` (the connection broke) and
  `· phone · watchdog <s> s` (no frame and no pong). The library reads these from the SDK's log
  handler (`Proximiio.logSink`) and passes every entry on to the handler the host app set before. A
  handler the host app sets later replaces it until the library follows the next binding. The SDK
  does not keep the reason text of a Close frame.
- For the Proximi GAD app only, behind `@ProximiGadAppApi`: `NetworkMeasurements` and its types, which
  were the app's network panel. The app shows their values.

### [1.88.0] — 2026-12-10

The port of iOS 1.88.0 (Metis K-84, K-86). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** an ended wristband session of the host app becomes `Unbound` (K-84). When the state of
  the binding the host app hands to `FieldLog.startUploading(context, binding)` or
  `FieldLog.bind(tagID, binding)` becomes `Ended(reason)`, the library calls `forgetLocalSession()` on
  it. `stateChanges()` then gives `Unbound` right after `Ended(reason)`, and `binding.state` reads
  `Unbound`. Every reason gets it: RETURNED, TIMEOUT, LEFT_VENUE, USER_ENDED, STAFF_REVOKED, EXPIRED,
  SUPERSEDED, REPLACED, SESSION_LOST and an unknown one. It works also while `FieldLog.isEnabled` is
  `false`. The host app needs no change: it treats `Unbound` as "no wristband", as after
  `forgetLocalSession()`.
- Cause: in the UAT test of 2026-12-09 a host app did not react to a session it had restored at launch
  and that then ended (RETURNED at the reception desk, and TIMEOUT). It kept the map and the guidance on
  the ended session for 1 h 38 min.
- A journey screen gets `TrackingChanged(STOPPED_RESPONDING)` at once, as for an ended session. After
  `forgetLocalSession()` the provider's connection is `UNKNOWN`; the library counts the session as ended
  until the binding binds again.
- Field log: `wristband: session forgotten after ended, <REASON>`, followed by `wristband: unbound`.
- Added `FieldLog.forgetsEndedSession`, `true` by default. `false` keeps the behaviour of 1.87.2: the
  state stays `Ended(reason)`. Set it before `FieldLog.startUploading`. `ProximiMap` is not affected:
  it owns its binding and keeps showing the end reason.
- `X-Log-GADKit` names the library version, as before (iOS fixed a stuck version in 1.88.0; Android
  was not affected).

### [1.87.2] — 2026-12-08

Android only (Metis T-2045). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- For the Proximi GAD app only, behind `@ProximiGadAppApi`: `ProximiMap.endJourneyNotification()`
  removes the journey notification now, also while the app is in the background, where the journey
  closes only when the app comes back. The journey opened so far posts no more updates; the next
  journey opened posts again. The journey stays stored. The app calls it when the relay-api closes the
  wristband for a reason that ends the visit, such as a returned wristband (Metis T-2045). The iOS
  app ends the visit Live Activity itself, so iOS needs no change in the package.
- No change for host apps.

### [1.87.1] — 2026-12-06

Android first; iOS 1.87.1 gets the same behaviour (Metis K-67, K-68, T-2037). SDK 6.0.0-beta.43 and
Map 6.0.0-beta.40 unchanged.

- **Visible:** on the maps the services "Ticketing", "Theatre Ticketing" and "Bag Check" get the
  design's marker, the white circle with the `#EEEDED` border, around the icon of their amenity, as
  the other services have (Metis K-67). They match by the amenity's title (`ticket`, `bag check`).
  They are no amenity kind: no shortcut, no legend entry, no change in the lists.
- **Visible:** "Theatre Ticketing" no longer counts as the kind theatre; it is drawn and listed as
  "Ticketing" is, also on the Explore Museum map. The Theatre shortcut and legend lead to the theatre
  only, and the theatre's lists take its data icon again.
- **Visible:** a data icon that has its own circle in the image (more than 30 % of its pixels opaque
  and light) is drawn on the maps as it is, not in a second circle, and the lists keep the bundled
  glyph for its kind. The GAD data's icons are dark glyphs on a transparent background, so nothing
  changes for them.
- No change in the host app's source.

### [1.87.0] — 2026-12-05

The port of iOS 1.87.0 (Metis T-2034). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** the first position after a gap in the positions counts for no artwork until the next
  position confirms it. A gap is longer than `GadSettings.positionGapSeconds` (5 s) without a
  position. The next position confirms when it comes within that time and lies within
  `positionGapAgreeMeters` (5 m). A position that does not confirm waits for the next one in the same
  way, without a time limit. While the rules wait, no arrival and no out-of-order visit is taken, and
  the time beyond `artworkVisitedMeters` does not run; it starts again at the confirming position, so
  a time that ran before the gap does not end the visit there. Cause: on 5 December a phone got no
  position for 11 s, then one 14.3 m from the visitor, then positions back at the artwork; one such
  position starts the 2 s that mark the artwork visited.
- The time of a position is the time the app got it, as on iOS. The dot, the route, the off-route
  check and the SDK's geofence events do not change. The usual cost is one position (about 1 s)
  after a gap.
- **Field log:** `position gap <s> s: artwork rules wait for a confirming position` and
  `position gap: confirmed · artwork rules run`.
- Added `GadSettings.positionGapSeconds` and `positionGapAgreeMeters`. No change in the host app's
  source; `positionGapSeconds = Duration.ZERO` gives the behaviour of 1.86.0. As with every new
  setting, rebuild every module that uses `GadSettings` against 1.87.0.

### [1.86.0] — 2026-12-05

The port of iOS 1.86.0 (Metis T-2034). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Field log:** a `geofences inside:` line lists the geofences the SDK counts the visitor inside:
  `geofences inside: <n> · <name> (<id>), <name> (<id>), …`, or `geofences inside: 0`. The journey map
  (`ProximiMapView` and the journey screen of `ProximiMap`) writes it when it opens and after each
  geofence event that changed the set. It reads `Proximiio.enteredGeofenceIds()`, not a list kept from
  events, ordered by name and then by id. A geofence whose exit waits for `geofenceExitDelay` is still
  in it. `?` is the name of an id that is not in the venue data, `-` a geofence without a name.
- README, "Events": a host app that keeps its own list of entered geofences replaces it with the
  replayed enters when it opens `geofenceEvents(replayingEntered = true)`, or reads
  `sdk.enteredGeofenceIds()`. A list that only adds and removes on events keeps a geofence the visitor
  left while no flow was collected, for example during a pause (field log of 5 December, Metis T-2034).
  **Host apps on `ProximiMapView` with such a list: check it.**
- No API, setting or manifest change.

### [1.85.0] — 2026-12-05

The port of iOS 1.85.0 (Metis T-1936, T-2033). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** in List mode the rows of the journey list are white 50 % with a white 1.5 dp border and
  no shadow (before: white 85 % with a light shadow), so the colour behind the list pulls through more
  (RPR frame "4 · + List", the designer's note of 5 December, Metis T-2033). The frame's blur is not
  drawn, on Android as on iOS. The Map | List toggle and the bottom bar stay white 30 %. The wash, the
  sheet, the skip panel of a row, the geometry of 1.84.1 and Map mode do not change. No change in the
  host app. For `@ProximiGadAppApi`: `GlassStrength.Row`.
- **Field log:** the network of the phone, for a Wi-Fi coverage map of the museum (Metis T-1936). A
  new line `network: wifi|cellular|wired|other|none · expensive <bool> · constrained <bool>` when the
  log starts, when it starts to follow a binding (`ProximiMap.start`, `FieldLog.startUploading`) and at
  every change, so the same line can come twice in a row. Each `relay position:` line ends with ` · net <type>`; on Wi-Fi also
  ` · wifi rssi <dBm> · bssid <access point>` (`-` when Android hides the value: the BSSID needs the
  location permission and location on). The type is the first of Wi-Fi, cellular and Ethernet the
  default network has, else `other`. `expensive` is a metered network and `constrained` is Data Saver.
  No SSID and nothing about the visitor. Only while the field log is on. No change in the host app.
- The library's manifest declares `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE`, normal
  permissions that Android grants without a prompt. They are merged into the host app's manifest.
  No new runtime permission.

### [1.84.1] — 2026-12-05

SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** the Map | List toggle is in the middle of the map card's top, in both modes (before, at
  the leading edge). In List mode the journey list is cut 4 dp under the toggle: rows that scroll up no
  longer pass under it. The first row is where it was. From RPR's "List · scrolling" frame, sent by
  Annina on 5 December. No change in the host app. Android leads here: iOS 1.84.0 still has the toggle
  at the leading edge.

### [1.84.0] — 2026-12-04

The port of iOS 1.84.0 (Metis T-2028). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** in List mode the journey list no longer has a near-white middle (RPR review, 4 December,
  Metis T-2028). A white wash lies over the whole screen: white 80 %, 34 dp in from the sides and 56 dp
  from the top and bottom, with a 22 dp feather. The glass sheet behind the rows is white 26 % (was
  60 %). The Map | List toggle and the bottom bar are white 30 % in List mode. The rows keep their
  frosted glass. Map mode does not change.
- The wash is drawn whether or not the library draws its background. A host app with `BACKGROUND` off
  that draws the tour's colour behind the view shows that colour at the washed edges. No change in the
  host app. With `BACKGROUND` on, the library draws the Home pastel behind the list in place of the
  coloured frame.
- On Android the glass sheet and the rows do not blur what lies behind them: the sheet is a
  translucent white, and the rows stay white 85 % as before. iOS blurs whatever lies behind.
- For the Proximi GAD app (`@ProximiGadAppApi`): `GlassStrength.Subtle`, a plain white 30 % without
  blur.

### [1.83.0] — 2026-12-03

The port of iOS 1.83.0 (Metis T-2026, T-2027). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** the map key of the Explore Museum map shows every name from the amenity data in the app language. The
  order is `title_i18n[language]`, then `metadata.title_i18n[language]`, then the untagged `title` for
  `GadSettings.venueDataLanguage`. Until the data has a translation, an amenity shows its English title. This
  applies to both columns of the map key and to the category line of a gallery. Before, the map key showed the
  English title in Arabic too (the operator, 3 December, Metis T-2026).
- **Visible:** "Elevator" and "Stairs" in the map key take the venue's name of the Elevator or Staircase amenity in
  the app language, the same name as the map's shortcuts (`GadSettings.usesVenueAmenityTitles`). Without one, they
  show the library's text as before.
- The columns (galleries or facilities), the glyphs and the gallery symbols still follow the English title, so an
  Arabic name does not move an amenity to the other column. No change in the host app. The names come from the
  amenities' `metadata.title_i18n` in the portal.
- **Visible:** "Play video" shows only on the card of an open gallery: its POI has `metadata.status` "open"
  (trimmed, in any case). "closed", a missing status or any other value hides the button. A status changed in
  the venue data shows or hides the button without a restart. Galleries stay in the lists and on the map
  whatever their status (the operator, 3 December, Metis T-2027). No change in your code: `onPlayVideo` stays
  as it is. On 3 December 5 of the 41 gallery POIs are "open" (101, 102, 103, 105, 107); until the others have a
  status, their cards show no button.
- **Visible:** the Arabic text of the skip prompt buttons follows the client's Arabic review: "Skip it" is التخطّي
  and "Keep it" is الإبقاء عليه (Nagarro "Dec1 Arabic changes", 1 December). No change in the host app.

### [1.82.2] — 2026-12-02

The port of iOS 1.82.2 (Metis T-2025). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** a place picked on the Explore Museum map shows its dot and the line to the card, without its title under
  the dot. The card above shows the title (the operator, 2 December, after Annina's test of 1.82.1). No change in the
  host app.

### [1.82.1] — 2026-12-02

The port of iOS 1.82.1 (Metis T-2023). SDK 6.0.0-beta.43 and Map 6.0.0-beta.40 unchanged.

- **Visible:** in Arabic, the title under the dot of a place picked on the Explore Museum map sits under the dot again.
  The map does not mirror in Arabic, but the title was placed in the app's direction, so it showed on the mirrored side
  of the dot, about the dot's distance from the screen's centre. The dot and the line were in the right place. The
  card above keeps the app's direction. No change in the host app.

### [1.82.0] — 2026-12-02

The port of iOS 1.82.0 (Metis K-59). SDK 6.0.0-beta.43; the Map stays at 6.0.0-beta.40.

- **Breaking:** the library depends on SDK `6.0.0-beta.43` (was `6.0.0-beta.42`). A host app that declares the SDK
  itself moves to the same version. No source or binary change: the SDK adds
  `ProximiioConfiguration.geofenceCircleExitTolerance` and `geofencePolygonExitToleranceMeters`, declared last, with
  the beta.42 constructor and `copy` kept.
- **Visible:** geofence exits have no distance band (Annina and DCT, 2026-12-02). An entered geofence exits 5 s after
  the position leaves it; before, the position had to be 20 % of a circle's radius or 2 m beyond a polygon. 74 of the
  83 artwork polygons lie within 2 m of another one, so the exit of an artwork came late or never. New
  `GadSettings.geofenceCircleExitTolerance` and `geofencePolygonExitToleranceMeters`, both 0; `geofenceExitDelay`
  stays 5 s. Privacy zones keep the SDK's band.
- **New:** `ProximiioConfiguration.withGadGeofencing(settings)` returns the configuration with the exit delay and both
  tolerances of the settings. `ProximiMap` starts its SDK with it.
- **Host app with `ProximiMapView` or `ProximiExploreView`:** the views run on the host's SDK, so set the values there, with
  `withGadGeofencing()` or by hand. "Geofence exits on the host app's SDK" has both forms. Without it the host keeps the
  SDK's band (20 %, 2 m) and its own exit delay (SDK default 3 s).

### [1.81.1] — 2026-12-02

The port of iOS 1.81.1: the r8 fix of the field test (Metis K-61; operator, 2026-12-02). SDK 6.0.0-beta.42 and Map
6.0.0-beta.40 unchanged.

- **Visible:** after the host app's journey is applied on the open screen (`ProximiMapView`), the stops ahead are
  ordered from the visitor's gallery, as after a visit. Before, a host journey that marked the current artwork visited,
  or echoed an older order right after the view's write, sent the visitor to an artwork in another gallery while their
  gallery still had artworks to visit. Field test 27 November: in 101 with Al Watan still to visit, the next stop
  became Siknure Series 2 in 103. In 8 days of production logs, 18 of 135 host journeys did this. The order changes only
  when `ordersFromVisitorGallery` is on, there is no detour or arrival, and the visitor stands in the gallery of a later
  artwork while the next stop is in another gallery. The host app gets one `nextStop`, the gallery one. No change in
  the host app.

### [1.81.0] — 2026-12-02

The port of iOS 1.81.0 (Metis K-55). The SDK and the Map stay at 6.0.0-beta.42 and 6.0.0-beta.40. A host app on
1.79.0 that moves straight to 1.81.0 also takes the `onPlayVideo` change of 1.80.0.

- **Visible:** the "AR" badge of the journey list and the stop card follows `metadata.has_ar_experience`
  only, the field Nagarro's system sends on every artwork (DCT and the operator, 2026-12-02). The library
  no longer reads `augmented_reality` (set in the map editor) or `has_ar` (derived by the server). An
  artwork with `augmented_reality: "enabled"` and `has_ar_experience` false or missing shows no AR; before,
  it showed AR. The values are the same as before: `true`, `"true"`, `"enabled"` or a non-zero number.
  No change in the host app.

### [1.80.0] — 2026-12-02

The port of iOS 1.80.0 (Metis T-2006). The SDK and the Map stay at 6.0.0-beta.42 and 6.0.0-beta.40.

- **BREAKING:** `ProximiExploreView`'s `onPlayVideo` takes two values: `(galleryRemoteId: String?,
  poiId: String)`. Before, it took one value, the gallery's POI id, which is not the gallery's id.
  - `galleryRemoteId` is the gallery POI's `properties.remote_id` as stored: its GUID, or a temporary
    value such as `cone1` or `placeholder3` until the venue data has the GUID. It is `null` when the
    POI has no `remote_id` or an empty one. It is never the POI id.
  - `poiId` is the POI id the function got before, `<organisation id>:<feature id>`.
  - To change: replace `onPlayVideo = { poiId -> play(poiId) }` with
    `onPlayVideo = { galleryRemoteId, poiId -> play(galleryRemoteId) }`, and decide what the app does
    for a gallery with `null`. A host app built against 1.79.0 does not compile until then.
- Field log: the tap line is `explore: play video · remote_id <value, or none> · poi <id>` (was
  `explore: play video · poi <id>`).

### [1.79.0] — 2026-12-01

The Android port of iOS 1.77.0 (Metis T-1980), 1.78.0 and 1.79.0 (Metis T-1985, T-1986). There is no
Android 1.77.0 or 1.78.0: their changes are in this release. The SDK moves to 6.0.0-beta.42. The Map
stays at 6.0.0-beta.40: it does not use the SDK types that changed (proximiio-android-map, T-1986).

- **BREAKING:** the library depends on SDK `6.0.0-beta.42` (was `6.0.0-beta.41`). A host app that
  declares it itself moves to the same version. No source or binary change: the SDK only adds API
  (`ProximiioConfiguration.revalidatesFeatures` as a last constructor parameter, the old constructor
  and `copy` kept; `refreshRouteNetwork()`). Map `6.0.0-beta.40` stays.
- New: `GadSettings.revalidatesFeatures` (default `true`), passed to
  `ProximiioConfiguration.revalidatesFeatures` (SDK 6.0.0-beta.42). `true`: when a map opens, the SDK
  sends one conditional request for the whole feature collection instead of one request per page
  (about 16 down to 1). `false`: the SDK sends no such request and trusts the audit feed; the features
  come from the store and the feed. Set `false` only where the feed delivers every feature edit. A
  host app that keeps the default is unchanged except for the request count.
- **Visible**, from SDK 6.0.0-beta.42, with the default too: when the stored features become
  incomplete (a `410` from the feed, a reset, a feature without usable geometry, or a recreated
  store), the SDK starts one full feature download by itself in the background, if the app loaded the
  route network in this run and its token is not rejected. Up to now the features stayed partial
  until the host loaded the route network again.
- **Visible**, from SDK 6.0.0-beta.42 (the ports of iOS SDK 6.0.0-beta.74, Metis T-1888):
  - a wristband session whose end time has passed ends at once (`Ended(Expired)`), also when the
    binding is created, when the app returns to the foreground and at the end time while the app runs.
    Before, it could show "connecting" for up to about half a minute until the relay answered (T-1865);
  - level changers that share `properties.group` route as one changer, for example the GAD ramp drawn
    as one point at each end. GADKit keeps drawing each changer by its own `levels`.

- **Visible:** on the Explore Museum map the open list or legend panel stays under the floor changer,
  so every level button is usable while the changer is open. Before, the panel's top could sit behind
  the lowest level buttons and the close chevron, and only the floor changer's layer order kept them
  tappable (Nagarro, 2026-11-30; iOS 1.78.0).
- The panel keeps its height (`exploreListPanelHeightFraction` / `exploreLegendPanelHeightFraction`)
  while the floor changer is closed, and shrinks to clear it while it is open, following the changer's
  bottom edge. The panel measures the changer, so this holds on every screen size and level count.

- New: `ProximiExploreView(sdk, modifier, settings, onPlayVideo)`. The `onPlayVideo` function, when
  set, adds a "Play video" button to a gallery's card on the Explore map. The button passes the
  gallery's POI id; the host app plays the video (Nagarro, 2026-11-30). `null` (the default) hides
  the button, so a host app that does not set it is unchanged. The button shows only on a gallery's
  card, not on a highlight's or an amenity's.
- New: `GadSettings.exploreListPanelHeightFraction` (default `0.62`) and
  `exploreLegendPanelHeightFraction` (default `0.62`): the fraction of the map height that the
  Explore Museum list panels and the legend take. The list panels took `0.72` up to 1.76.0.
- **Visible:** the Spaces, Highlights and Amenities panel of the Explore map is shorter, and the
  floor changer stays above the open panel, so the level buttons are always usable (Nagarro,
  2026-11-30: the Spaces panel covered the lowest level button).
- Field log: `explore: play video · poi <id>` when the visitor taps the button.
- Not changed: the journey map.

### [1.76.0] — 2026-11-27

The Android port of iOS 1.76.0 (Metis T-1954). The SDK and Map versions do not change. No change is
needed in the code of a host app.

- **Visible:** Explore map (`ProximiExploreView`): the map stays hidden under its spinner until the
  map library has drawn the whole venue at the first frame of the camera, and then fades in at once,
  in 0.25 s. Up to 1.75.0 the spinner went when the venue's features reached the map, and the parts
  of the map came on screen one after another (Nagarro's iOS video, 2026-11-27). The spinner stays
  longer than before, until the map is complete.
- The map shows when the map library reports the idle map after the venue was drawn
  (`venueDrawing == IDLE`): no camera move, tile load or fade is left. A map that was idle before
  the camera was set shows 0.5 s after it.
- New: `GadSettings.exploreMapRevealMaximumSeconds` (default 4 s), the longest wait after the camera
  is set; after it the map shows as it is. A map error shows the map at once, and
  `mapLoadingTimeout` shows it whatever the start does. `Duration.ZERO`: the map shows from the
  start, as up to 1.75.0.
- The level title of the Explore map shows when the first level is known. Before, it read "Level 0"
  until then.
- Field log: `explore map shown: <venue drawn | drawn before the camera was set | after the longest wait | map error | after the loading timeout> · <ms> ms after the view started`.
- Not changed: the journey map.

### [1.75.0] — 2026-11-27

The Android port of iOS 1.75.0 (Metis T-1952). The SDK and Map versions do not change. No change is
needed in the code of a host app.

- New: `GadSettings.followsAgainAfterSeconds` (default 5 s). **Visible:** on the journey map, a pan,
  a zoom or a rotation leaves the camera free; the map follows the visitor again, on their floor,
  when the camera has not moved for this time. The time counts from the last movement of the camera,
  so it starts again while the visitor moves the map. With the default a host app's journey map
  follows again without a change in its code. `followsAgainAfterSeconds = Duration.ZERO` keeps the
  behaviour of 1.74.0: the camera stays free until "Centre on me" or a gallery change
  (`followsAgainAtGalleryChange`).
- The map does not follow again by this time while the journey is paused, while it shows a place
  the visitor picked in the amenity list, the amenity list, the stop without a position, the journey
  list or the lift or stairs view, and while it shows another floor than the visitor's. The time
  starts when such a state ends.
- Field log: `recentre (camera still for 5.0 s) · …` for each such follow.
- Not changed: the Explore map, which does not follow the visitor.

### [1.74.0] — 2026-11-27

The Android port of iOS 1.74.0 (Metis T-1950). Field log only, for the measurements of the contract
KPIs. No change of behaviour, no new API, no new setting. The SDK and Map versions do not change. A
host app raises the version.

Added to the field log:

- `search category <title> (<screen>): <n> places · nearest <title> L<level> · <ms> ms` for each
  amenity category the visitor picks in the search of the journey map (`journey`): the count of the
  category's places, the place the map shows, and the time from the pick to the result. A category
  of the design has its name without the language (`toilet`, `cafe`); an amenity of the venue data
  has its title.
- `explore list <spaces|highlights|amenities>: <n> items · shown in <ms> ms` for each list the visitor
  opens in `ProximiExploreView`: the time from the tap on the tab to the frame that shows the list.
- `destination <title>: <outcome> in <ms> ms` for each `destination` the host app sets on
  `ProximiMapView`: the time from the change to the outcome. The outcome is `routed`,
  `journey stop made the next stop`, `no route` or `no position`. The library has no text search in
  `ProximiMapView` and `ProximiExploreView`: a host app measures its own search up to this change.
- `drawn position <journey|explore>: <lat>,<lng> L<level> · at <epoch ms> · fix <lat>,<lng> ts <epoch ms> · relay <lat>,<lng> ts <epoch ms>`,
  at most one line a second for each open map, and only while a value of the line changes. The first
  coordinate is the centre of the position dot in the last frame the map drew, `at` the time of the
  line. `fix` is the position of the SDK the dot moves toward, with its floor (`L`) and its time.
  `relay` is the last position of the relay-api the binding gave, with the time of the positioning
  engine (the relay-api `ts`); it links the line to the relay's history. Coordinates have 7 decimals.
  `relay -` means the log follows no binding: a host app on `ProximiMapView` gets the relay part
  after `FieldLog.startUploading`.
- `relay positions: <n> in <s> s`, about once a minute: the positions the binding gave in that time.
  The line is written with the first position after the minute, so a gap shows as a longer time.
- `search text <n> chars (<screen>): <n> of <n> places · <ms> ms` for the text search of the screens of
  `ProximiMap`. The line holds the length of the query, not its text.

### [1.73.0] — 2026-11-24

The Android port of iOS 1.73.0 (Metis T-1948). The SDK and Map versions do not change. No change is
needed in the code of a host app.

- New: the library holds Guggenheim Arabic (BETA v2; Light, Regular, Medium, SemiBold, Bold) as
  font resources. While the library's language is Arabic, every text of the library's screens and
  the gallery names on the map use it, in the weight of the design. Up to 1.72.0 Android drew
  Arabic text in the system Arabic font, because Guggenheim Sans Display has no Arabic glyphs
  (tester report "Arabic - Explore Museum > Museum Map", 2026-11-24).
- **Visible:** Latin text and digits in an Arabic screen come from Guggenheim Arabic too. Its
  Latin glyphs have the advance widths of Guggenheim Sans Display. Guggenheim Arabic has a line
  gap, so a text of more than one line can be taller in Arabic than up to 1.72.0. Not measured on
  Android.
- The language of the font is the library's language: `GadSettings.language`, else the language
  of the library's views, else the language of the process.
- Not changed: the labels the map style draws (they use the style's fonts from the glyph server)
  and the stop numbers on the map.
- The AAR is about 300 kB larger (five font files).
- Docs: the comment of `ProximiMapView.Option.PROGRESS` said an artwork is visited when the visitor
  enters its geofence. It now says what the code does: visited when the visitor leaves it, or at
  the entry of another artwork of the journey (Metis T-1946). No change of behaviour.

### [1.72.0] — 2026-11-23

The Android port of iOS 1.72.0 (Metis T-1937). The SDK and Map versions do not change. No change is
needed in the code of a host app. Both additions are for a host app to use.

- New: `GadSettings.language`, a value of the companion object: `"ar"`, `"en"` or `null`. It sets
  the language of every view of the library in the process: the library's texts, the texts of the
  venue data, the layout direction and the map labels of `ProximiMapView`, `ProximiExploreView` and
  `ProximiMapHost`. It goes before the locale of the composition and before the app language, and
  applies at once, also to open maps. An identifier that starts with "ar" counts as Arabic, any
  other as English. `null`, the default, is the behaviour up to 1.71.2. A host app that switches
  its language with its own string tables sets it at the start and at each change:

  ```kotlin
  GadSettings.language = "ar"   // or "en"; null follows the app
  ```

  Field log: `app language <ar|en> (GadSettings.language <value>)`.
- New: `FieldLog.bind(tagID, binding)` binds through the host app's `BlueiotWristbandBinding`, as
  `binding.bind(tagID)` does, and writes the attempt to the field log. A host app that binds
  itself calls it in place of `binding.bind(tagID)`:

  ```kotlin
  val session = FieldLog.bind(tagID = label, binding = binding)
  ```

  Lines: `wristband bind: tag <label> · started` before the request, then
  `wristband bind: tag <label> · binding <id>` or `wristband bind: tag <label> · failed: <error>`.
  Up to 1.71.2 a host app that called `binding.bind(tagID)` itself left no line for a bind, and a
  failed, cancelled or hanging attempt was not in the log.
- The bind of `ProximiMap` writes the `started` line too.

### [1.71.2] — 2026-11-23

The Android port of iOS 1.71.2 (Metis T-1935). The SDK and Map versions do not change. No change is
needed in the code of a host app, and no setting is new.

- Journey list: the skip reads the stop again from the journey. A stop that is skipped or visited
  opens no prompt and sends no `ProximiMapEvent.SkipRequested`; the field log has
  `list skip: <stop id> is not a stop to skip`. Before, the list asked with the stop value of the
  row.
- Not ported: the one pan recognizer of the iOS list. On iOS a swipe on the row of the last artwork
  asked to skip an artwork that was skipped before (Nagarro's video and field log, 2026-11-23).
  The Android rows have a stable key and take the skip action again at each composition; the fault
  was not seen on Android. A swipe can start on any part of a row, as before.

### [1.71.1] — 2026-11-22

The Android port of iOS 1.71.1. The SDK and Map versions do not change. No change is needed in the
code of a host app, and no setting is new.

- **Visible:** "Leave this artwork out?": the space between "Skip it" and "Keep it" is as before
  1.71.0. The 14 dp added in 1.71.0 are taken back (GAD PM, 2026-11-22: no change of the design).

### [1.71.0] — 2026-11-22

The Android port of iOS 1.71.0 (Metis T-1931, T-1928, T-1924). The SDK and Map versions do not
change (SDK 6.0.0-beta.41, Map 6.0.0-beta.40). Build all modules of the app against 1.71.0:
`GadSettings` has two new values.

- **BREAKING:** `ProximiMap.start()` checks the `GadConfiguration` before the SDK starts and throws
  `ProximiMapException.StartFailed` for a value the SDK cannot start with. Its `reason` names the
  value, in English, for the developer; it holds no token. The values: an API base URL without a
  host (`api.example.com` without `https://`), an API or relay-api base URL that is not https
  (http is accepted for localhost), an empty token, a token with a space or a line break. **A
  relay-api base URL over http to another host than localhost started before 1.71.0 and does not
  start now.** The other values failed before too, later and with the SDK's text.
- `GadConfiguration.validate()` runs the same check and throws a `GadConfigurationException`
  (`UrlWithoutHost`, `UrlNotHttps`, `EmptyToken`, `TokenWithWhitespace`). A host app that creates
  the SDK or the wristband binding itself checks its values with
  `GadConfiguration.validate(configuration: ProximiioConfiguration)` and
  `GadConfiguration.validate(configuration: BlueiotBindingConfiguration)` before it creates them:

  ```kotlin
  try {
      GadConfiguration.validate(configuration)
  } catch (error: GadConfigurationException) {
      // error.message: The API base URL "api.example.com" has no host. …
  }
  ```

- **Visible:** `ProximiMapEvent.GalleryNearby` for a gallery that is not the gallery of the current
  artwork (the visitor walked into another gallery that holds an artwork still to visit) is sent
  after the visitor has been inside for `GadSettings.otherGalleryNearbySeconds`. The default
  `null` takes `galleryEntryOrderSeconds` (3 s), so the event comes on the position that orders the
  journey again and sends `NextStop`. Before, the event came on the first position inside the
  outline: a visitor at a gallery's edge got the event and no new route (sandbox test, 2026-11-22:
  52 s between the two). `otherGalleryNearbySeconds = Duration.ZERO` keeps the behaviour of 1.70.0.
  The gallery of the current artwork is reported as before, without a delay.
- **Visible:** the journey list: with `GadSettings.skipsAtSwipe`, a swipe towards either edge asks
  for the skip (`GadSettings.skipsAtSwipeBothWays`, default `true`). Before, only a swipe towards
  the start edge did; a swipe the other way did nothing. `false` keeps the one direction.
- **Visible:** "Leave this artwork out?": 14 dp more space between "Skip it" and "Keep it".
- The name of an amenity is also read from `metadata.title_i18n` (an object of language code to
  text, for example `{"ar": "…"}`), for the languages the amenity's `title_i18n` does not have.
  This applies to the amenity kinds of 1.70.0 and to the other search shortcuts. Language codes
  are read in lower case with `-` for `_`; blank values and values that are no text are left out.
- Not verified on a phone.

### [1.70.0] — 2026-11-22

The Android port of iOS 1.70.0 (Metis T-1924). The SDK and Map versions do not change (SDK
6.0.0-beta.41, Map 6.0.0-beta.40). No change is needed in the code of a host app.

- **Visible:** the amenity kinds the library knows (toilet, café, restaurant, help desk, prayer
  room, stairs, lift, museum shop, theatre) are named with the title of their amenity in the venue
  data, in the app language, in the search shortcuts and the amenity chips over the maps. The names
  are edited in the Proximi portal. Before, a kind always showed the library's own text, so an
  amenity renamed "Accessible Toilet" still showed "Toilet".
  - The title of a language is the amenity's `title_i18n[language]` (the exact code, then the base
    language). The untagged `title` counts only for `GadSettings.venueDataLanguage` (default
    `"en"`): an Arabic app shows the library's Arabic text until the amenity has `title_i18n.ar`.
  - The library's text stays when the data has no title in the app language, and when two
    amenities of one kind have a place (a women's and a men's restroom), as for the icons of
    1.68.0.
  - An amenity of no known kind is unchanged: it shows `ProximiioAmenity.title(language)`, which
    falls back to the untagged `title`.
- `GadSettings.usesVenueAmenityTitles` (default `true`). `false` shows the library's texts, as up
  to 1.69.0.
- `GadSettings.venueDataLanguage` (default `"en"`).

### [1.69.0] — 2026-11-22

The Android port of iOS 1.69.0 (Metis T-1920, T-1912). The SDK moves to 6.0.0-beta.41. The Map stays
at 6.0.0-beta.40: it does not use the SDK types that changed.

- **BREAKING:** SDK `6.0.0-beta.41`. A host app that declares the SDK moves to this version. Build
  all modules of the app against 1.69.0: the constructors of `BlueiotBindingConfiguration` and
  `BlueiotBindingDiagnostics` have new last parameters with defaults. A `when` without `else` over
  `BlueiotBindingError`, `BlueiotBindingTransport` or `ProximiioAPIError` needs the new cases
  (`EdgeChallenge`; `WEB_SOCKET`, `AUTOMATIC`).
- SDK 6.0.0-beta.41 (the port of iOS SDK 6.0.0-beta.75):
  - `BlueiotBindingConfiguration.transport` has `WEB_SOCKET` and `AUTOMATIC` (WebSocket first;
    Server-Sent Events only when a WebSocket cannot be opened). The SDK's default stays
    `SERVER_SENT_EVENTS`.
  - A stream with no frame for 30 s is closed and opened again at once
    (`BlueiotBindingConfiguration.streamSilenceTimeout`; 45 s before). The first reconnect after a
    dropped stream is immediate.
  - A Cloudflare challenge on a relay call (`BlueiotBindingError.EdgeChallenge`) is temporary and
    is tried again; it does not end the binding. The wristband screens show "The museum's server
    is busy. Try again in a moment." for it.
  - The WebSocket path had not run on a phone at this release.
- **Visible:** `GadSettings.wristbandTransport` (`GadWristbandTransport`, default `AUTOMATIC`) sets
  the transport of the binding the library creates through `ProximiMap`. On the DCT production
  installation the client's Azure Application Gateway buffers Server-Sent Events: the positions
  came in bursts and the position dot went grey. WebSocket passes that path.
  `SERVER_SENT_EVENTS` gives the transport of 1.68.0.
- **A host app that creates its own `BlueiotWristbandBinding` sets the transport itself:**
  `BlueiotBindingConfiguration(relayURL = …, appToken = …, transport = BlueiotBindingTransport.AUTOMATIC)`.
  Without it the binding stays on Server-Sent Events.
- The field log names the transport in use in `relay stream: open · binding <id> · <sse|ws|poll>`,
  as before.

### [1.68.0] — 2026-11-22

The Android port of iOS 1.68.0 (Metis T-1916). The SDK and Map versions do not change
(6.0.0-beta.40). No change is needed in the code of a host app.

- **Visible:** the icons of the amenity kinds come from the venue data, so they are edited in the
  Proximi portal (GAD PM, 2026-11-22). The kinds are toilet, café, restaurant, help desk, prayer
  room, stairs, lift, museum shop and theatre. Up to 1.67.0 the library drew its bundled glyph for
  them and did not use the amenity's icon.
  - On the maps a POI of a kind has the design's marker, a white circle, around the icon of its own
    amenity. The marker has the size of the data icon, as before; the icon fills 16/30 of it.
  - In the search chips, the lists, the map legend, the stop card, the red marker of a picked
    amenity and the lift and stairs markers, a kind has the icon of its amenity, tinted. The
    library takes the one amenity of the kind that a POI or a level changer uses.
  - The bundled glyph is drawn when the amenity has no icon. In the chips, lists and legend it is
    also drawn when two amenities of one kind have a POI, as the women's and the men's restroom:
    the bundled "Toilet" glyph stays until the data has one amenity for it.
  - The data icon is a dark glyph on a transparent square, without a circle of its own (120 × 120
    px in the GAD data, the glyph about 100 px). An icon with its own circle or background is drawn
    as it is inside the marker and looks wrong.
  - Until the new icons are in the portal, the kinds show the portal's current icons, not the
    bundled set of 1.67.0.
- `GadSettings.usesVenueAmenityIcons` (default `true`). `false` draws the bundled glyphs, as up to
  1.67.0.
- Not ported: the glyph in the marker of a detour stop stays the bundled one.

### [1.67.0] — 2026-11-22

The Android port of iOS 1.67.0 (Metis T-1911). The SDK and Map versions do not change
(6.0.0-beta.40). No change is needed in the code of a host app, and no setting is new. Android has
no 1.66.4: that iOS version starts a map again that was started on a locked iPhone (iOS data
protection), which Android does not have (T-1908).

- **Visible:** the amenity icons of the GAD PM's set of 2026-11-22.
  - New drawings for the toilet, the elevator, the stairs and the prayer room.
  - Two new kinds with an icon: Restaurant (the amenity's title has "restaurant") and Theatre
    ("theatre" or "theater"). They are in the legend and on the map. They are a search shortcut
    only when the venue data sets `in_search` on their amenity.
  - The café, help desk and museum shop icons do not change. The gallery icons come from the venue
    data as before.
  - Sizes as before: a 16 dp glyph and a 30 dp marker (white circle, stroke `#EEEDED`, glyph
    `#2B2B2B`); each drawing is 13 dp on its longer side, in the centre. The numbers are those of
    the iOS files.
- **Visible:** the women's and the men's restroom are one kind, "Toilet" (Arabic `دورة المياه`,
  needs review), with one icon. An amenity is of the kind when its id or title has `restroom`,
  `toilet`, `women`, `female`, `ladies`, `men's`, `mens` or `gents`. The search has one "Toilet"
  shortcut, which leads to the nearest place of the kind. The strings "Women’s restroom" and
  "Men’s restroom" and the two old icons are removed.
- The order of the kinds: toilet, café, restaurant, help desk, prayer room, stairs, elevator,
  museum shop, theatre. Built-in shortcuts: toilet, café, help desk, prayer room, museum shop.

### [1.66.3] — 2026-11-21

The Android port of iOS 1.66.3 (Metis T-1904). The SDK and Map versions do not change
(6.0.0-beta.40). No change is needed in the code of a host app, and no setting is new.

- Fixed: the field log uploader ended the uploads until the next start on HTTP 401 or 403. The
  production hosts are behind Cloudflare, which answers part of the requests with a managed
  challenge: HTTP 403, header `cf-mitigated: challenge`, an HTML body. Such an answer is now
  handled as a retry: the same chunk goes again at the next upload, and the uploads stay on.
  - An answer counts as the proxy's when it has a non-empty `cf-mitigated` header, or a
    `Content-Type` that starts with `text/html`.
  - A 401 or 403 of the relay itself still ends the uploads until the next start.
- Field log: `log upload: <seq> answered 403 · proxy challenge, not the relay`.
- Only the field log uploads change. The requests of the SDK and the map are not part of this
  library.

### [1.66.2] — 2026-11-21

The Android port of iOS 1.66.2 (Metis T-1899). The SDK and Map versions do not change
(6.0.0-beta.40). No change is needed in the code of a host app, and no setting is new.

- **Visible:** the section headers of the journey list are as in 1.65.2 again: a header before
  each run of neighbouring rows of one gallery. A gallery that the visitor sees twice has two
  headers, also when the visited stops are before the stops still to visit. This is the
  behaviour agreed with the GAD PM (2026-11-21). The change of 1.66.1 is taken back.
- **Do not use 1.66.1.** It was on Maven for less than one hour.

### [1.66.1] — 2026-11-21

The Android port of iOS 1.66.1 (Metis T-1898). The SDK and Map versions do not change
(6.0.0-beta.40). No change is needed in the code of a host app, and no setting is new. Android has
no 1.65.3 and no 1.66.0: the field log of Android already drops a line when a write fails
(T-1889), and iOS 1.66.0 only pins a new iOS map (T-1895).

- **Visible:** a gallery seen in part is one section of the journey list. Before, the list drew a
  header at every change of gallery between neighbouring rows. When a journey map starts with a
  stored journey, the visited stops are before the stops still to visit, and a gallery seen in
  part had two headers: one above its visited artworks and one above the others (Nagarro, video
  of 2026-11-20 15:32 UTC). Now (`VisitPlan.listRows`):
  - The stops still to visit keep their order. A gallery the route enters twice still gets two
    headers.
  - A visited stop goes to the top of the first run of its gallery that has a stop to visit.
  - Visited stops of a gallery without a stop to visit are one run per gallery, before the runs
    with stops to visit.
  - A list without sections (curated tour) keeps its order.

### [1.65.2] — 2026-11-20

The Android port of iOS 1.65.2 (Metis T-1887). The SDK and Map versions do not change
(6.0.0-beta.40). No change is needed in the code of a host app, and no setting is new.

- Fixed: an ended wristband binding (superseded by another app or phone, unbound, or past its end
  time) inside a privacy zone kept `TrackingHealth.PRIVACY_ZONE`, also at every later start of the
  map: an ended binding delivers no more positions, so the SDK never reports the exit from the zone
  (field log of 2026-11-20). The tracking health is now `STOPPED_RESPONDING` as soon as every
  position provider's connection has ended, before the privacy zone check and without the waiting
  time of `trackingStoppedAfter`. The host app gets `TrackingChanged(STOPPED_RESPONDING)`.
- The connections are read when the monitor starts and every 5 s.
- Field log: `wristband binding ended: true|false`.

### [1.65.1] — 2026-11-20

The Android port of iOS 1.64.0, 1.65.0 and 1.65.1 (Metis T-1883, T-1884, T-1886; decisions of the GAD
PM on Monday, 2026-11-20). There is no Android 1.63.1, 1.64.0 or 1.65.0: iOS 1.63.1 adds lines to a
field log Android does not write, and the map fades of iOS 1.64.0 were taken back in 1.65.0. The SDK
and Map versions do not change (6.0.0-beta.40). Build all modules of the app against 1.65.1:
`GadSettings` has new values, and two versions of the library in one APK crash at the first
`GadSettings.copy`.

- **BREAKING:** `GadSettings.skipsAtSwipe` is `true` (was `false`). A swipe on an artwork of the
  journey list asks for the skip at once: the host app gets `SkipRequested` at the swipe, and with
  `Option.SKIP_PROMPT` the dialog opens at the swipe. `GadSettings(skipsAtSwipe = false)` keeps the
  swipe that reveals the skip button.
- **BREAKING:** `GadSettings.galleryFollowZoom` is 20 (was 21.5). **Visible:** the map is less close
  while the visitor is in a gallery. `followZoom` stays 19. `GadSettings(galleryFollowZoom = 21.5)`
  keeps the zoom of 1.63.0.
- **BREAKING:** `GadSettings.shapesGalleryLabelsByType` is `false` (was `true`). **Visible:** every
  gallery label on the journey map is a pill again, as before 1.61.0.
  `GadSettings(shapesGalleryLabelsByType = true)` keeps the rectangle for a thematic gallery.
- `GadSettings.connectsRouteToPosition` (`false`) and `routeConnectorMaximumMeters` (6 m). With
  `true` the journey map draws a line from the visitor to the nearest point of the route ahead, on
  the visitor's floor (GAD PM, Monday "Route drawing feels off"). No line within 2 m of the route's
  end, after the arrival, or further than 6 m from the route. Off by default: the PM parked the
  item. Nothing changes without the setting.
- The stop card needed no change: on Android its caption "GALLERY · <name>" takes the visitor's
  gallery by the gallery's geofence (`Gallery.ofVisitor`) since 1.59.1.

### [1.63.0] — 2026-11-20

The Android port of iOS 1.63.0 (Metis T-1880). The SDK and Map versions do not change
(6.0.0-beta.40). No change is needed in the code of a host app. Build all modules of the app against
1.63.0: `GadSettings` has a new value, and two versions of the library in one APK crash at the first
`GadSettings.copy`.

- `GadSettings.followsAgainAtGalleryChange` (`true`). **Visible:** the journey map follows the
  visitor again each time they enter or leave a gallery, when a gesture left the camera free (GAD
  PM, Monday "map doesn't follow user", 2026-11-20: testers touched the map by accident and it
  stood still from then on). The camera goes to the visitor's floor and centres as "Centre on me"
  does. The next gesture frees the camera again. Not while the journey is paused, on a floor
  without positioning or during the start zoom. `false`: only "Centre on me" takes the follow
  again, as before.
- Field log: `recentre (gallery entered)` and `recentre (gallery left)`.

### [1.62.0] — 2026-11-20

The Android port of iOS 1.61.1 and 1.62.0 (Metis T-1877, T-1879). There is no Android 1.61.1. The SDK
and Map versions do not change (6.0.0-beta.40). No change is needed in the code of a host app. Build
all modules of the app against 1.62.0: `GadSettings` has new values, and two versions of the library
in one APK crash at the first `GadSettings.copy`.

- **Visible:** the highlight red is `#BF3447` (was `#ED3731`; RPR colour scheme of 2026-11-20): the
  active stop and the destination marker, the end of the route gradient, the red gallery label, the
  filled badges, and every place that uses `Palette.activeRed` or `MapStyle.marker`.
- `GadSettings.ordersInOpenArea` (`true`), `openAreaOrderMinimumMeters` (15 m) and
  `openAreaOrderSeconds` (20 s). **Visible:** with `Option.PROGRESS`, a personalised journey is
  ordered again from the visitor while they are in no gallery of the journey (the open area between
  the galleries), when that order starts with another artwork and saves 15 m of walking by the
  route. The journey then leads to the nearer gallery (GAD PM, Monday "Re-routing logic: re-route
  when user is in open areas to closest gallery", 2026-11-20). Checked at most every 20 s. Not while
  paused, during a detour, on a floor without positioning or at a reached artwork. The host app
  gets `StopOrderChanged` and `NextStop` as for every new order. `ordersInOpenArea = false` keeps
  the behaviour of 1.61.0.
- Field log: `open area: <artwork> goes before <artwork> · <m> shorter · journey ordered again`.

### [1.61.0] — 2026-11-20

The Android port of iOS 1.61.0 (Metis T-1876, T-1871, T-1870, K-42). The SDK and Map versions do not
change (6.0.0-beta.40). Build all modules of the app against 1.61.0: `GadSettings` has a new value,
and two versions of the library in one APK crash at the first `GadSettings.copy`.

- **BREAKING (only with warnings as errors):** `ProximiMapEvent.ArtworkReached` and
  `ProximiMapEvent.ArtworkVisitedOutOfOrder` carry `@Deprecated`. Host code that names them gets a
  deprecation warning, and a build error when warnings are treated as errors (`allWarningsAsErrors`).
  Match `ArtworkVisited` in their place, or add `@Suppress("DEPRECATION")`. The library still sends
  both after `ArtworkVisited`.
- Event order: `ArtworkVisited` reaches the host app before the `NextStop` or `JourneyFinished` of
  the same step. Before, the navigator's event could come first.
- One `NextStop` follows a visit, for the stop the visitor walks to after the library has ordered
  the stops ahead. Before, two `NextStop` came within 20 ms, the first for the next stop of the old
  order.
- No `NextStop` follows a visit that leaves the stop walked to unchanged (an artwork visited out of
  order). Before, a `NextStop` for the same stop came.
- The cause `JOURNEY_MOVED_ON` keeps its order: the `NextStop` that moved the journey on comes
  first.
- `GadSettings.shapesGalleryLabelsByType` (`true`). **Visible:** the label with a gallery's name on
  the journey map has the shape of the gallery's type, as on the museum's floor plan: a pill for a
  single-artist gallery, a rectangle with square corners for a thematic one. The type is the title
  of the amenity of the gallery's POI ("single" or "thematic" in it). A gallery of no known type
  keeps the pill. Size, colours and the red and white states do not change. The cones keep the pill.
  `false` draws every label as a pill, as before.
- Field log: `journey event handed on after the visit: <event>` for each held event;
  `gallery labels: rectangle (thematic) · <names>` and, when there are any,
  `gallery labels: no type, drawn as a pill · <names>` at each venue data load.

### [1.60.0] — 2026-11-20

The Android port of iOS 1.60.0 (GAD PM's Monday item "Icons for personalized routes": "also on list
view"). There is no Android 1.59.2: iOS 1.59.2 changes a line of its field log that Android does not
write. No change is needed in the code of a host app. Build all modules of the app against 1.60.0:
two versions of the library in one APK crash at the first `GadSettings.copy`.

- Journey list. **Visible:** with `GadSettings.showsStopIcons` (`true`) and without numbers, the
  badge of each artwork's row holds the pin of the map's stop markers: white on the red badge of
  the current artwork and of a swiped row, dark (`#2B2B2B`) on the others. The pin is 9 × 14 dp in
  the badge of 34 dp. `showsStopIcons = false` removes the pin from the map and from the list. The
  host app has nothing to do.
- **Visible:** the Arabic of "Resume your journey to skip the artwork" is the GAD PM's text
  (`تابع رحلتك لتخطي العمل الفني`). It replaces the developer translation of 1.59.1.

### [1.59.1] — 2026-11-20

The Android port of iOS 1.59.0 and 1.59.1 (GAD PM's Monday items of 2026-11-20). There is no
Android 1.59.0. `GadSettings` has new fields: rebuild every module that uses the library against
this version.

**BREAKING:** the default of `GadSettings.galleryFollowZoom` changes (see "Changed"). The source of
a host app needs no change. A host app that wants the zoom of 1.58.0 sets
`galleryFollowZoom = 22.0`.

#### Changed

- **BREAKING:** `GadSettings.galleryFollowZoom` is 21.5 (was 22; GAD PM, Monday "Zoom level": 22 is
  too close). **Visible:** the map that follows the visitor in a gallery is a little farther out. A
  host app that sets the value keeps it.
- **Visible:** the gallery the visitor is in is found by the gallery geofence, on every position.
  Before, by the gallery polygon the map fills, so a visitor at the edge of the polygon and still
  inside the geofence got the gallery coloured as left (GAD PM, Monday "Gallery blue colour"). A
  gallery without a geofence keeps its polygon. The gallery fills, the artwork markers of the
  visitor's gallery and the follow zoom use this gallery. Where two gallery geofences overlap, the
  polygon that holds the position decides.
- **Visible:** new fill colours of the destination gallery and of a visited gallery, by level (RPR
  colour scheme; GAD PM, Monday "New colour scheme"): level 0 `#2DE09C` and `#96F0CE`, level 1
  `#36A8FE` and `#9BD4FF`, level 2 `#BC5AFF` and `#DEADFF`, level 3 `#FED41D` and `#FFEA8E`,
  level 4 `#FF7342` and `#FFB9A1`. The floor tint of the scheme is in the map style, not in the
  library.

#### Added

- `GadSettings.showsStopIcons` (`true`). **Visible:** the marker of a journey artwork on the map
  has a pin while `showsStopNumbers` is `false`: white in the red marker of the current artwork,
  dark in the white markers of the visited and the open ones (RPR design; GAD PM, Monday "Icons for
  personalized routes"). The detour's marker and a skipped artwork have none. `false` shows the
  circles alone.
- `GadSettings.skipsWhilePaused` (`false`). **Visible:** while the journey is paused (`isPaused`,
  "Add a stop"), a swipe on an artwork of the journey list shows a bottom sheet "Resume your
  journey to skip the artwork" with "Dismiss" as its only button (GAD PM, Monday "Swipe to skip
  disabled when navigation is paused"). The swipe skips nothing and sends no `SkipRequested`, with
  and without `Option.SKIP_PROMPT`. The same sentence replaces the swipe hint. Its Arabic is not
  reviewed. `true` keeps the swipe, as before. Field log line
  `skip refused: the journey is paused · <stop id>`.

### [1.58.0] — 2026-11-20

The Android port of iOS 1.57.0 and 1.58.0. There is no Android 1.57.0. No breaking change: the
source of a host app needs no change. `GadSettings` has new fields: rebuild every module that uses
the library against this version.

#### Added (iOS 1.58.0; GAD PM, on site, 2026-11-19)

- `GadSettings.exploreFramingMaximumMeters` (150 m). **Visible:** the Explore Museum map opens on
  the spaces near the building. A space whose centre is more than this far from the median centre
  of all spaces is left out of the first frame, so the museum fills the screen and sits in its
  centre. `null` frames every space, as before. Field log line
  `explore frame: <framed> of <all> spaces · farthest <m> m · left out: <title> <m> m, …`.

#### Added (iOS 1.57.0; GAD PM, on site, 2026-11-19)

- `GadSettings.ordersDoneStopsFirst` (`true`). **Visible:** `ProximiMapView` with `Option.PROGRESS`,
  personalised journeys: the view takes the states of the journey the host app passes and puts the
  visited and skipped stops before the pending ones, each group in the host app's order. It writes
  that order to `onJourneyChange` and sends `StopOrderChanged`. Before, a host app that stored the
  states and passed its first order after a restart got a visited artwork behind open ones in the
  journey list. `false` keeps the host app's order. Field log line
  `hosted map: visited and skipped stops moved before the pending ones`.

#### Not changed

- iOS 1.57.0 fixed the zoom of a journey opened inside a gallery, and iOS 1.58.0 moved the follow
  zoom from the gallery geofence events to the gallery outline that holds the position. Android
  1.56.0 already takes the gallery of the follow zoom from the outline on every fix, so both hold
  since 1.56.0.

### [1.56.0] — 2026-11-19

The Android port of iOS 1.52.0 to 1.56.0. There is no Android 1.52.0 to 1.55.1. `GadSettings` has
new fields: rebuild every module that uses the library against this version.

**BREAKING:** two defaults of `GadSettings` change (see "Changed"). The source of a host app needs
no change. A host app that wants the zoom of 1.51.2 sets `followZoom = 19.5` and
`galleryFollowZoom = null`.

#### Changed (iOS 1.56.0; operator, 2026-11-19)

- **BREAKING:** `GadSettings.galleryFollowZoom` is 22 (was `null`) and `followZoom` is 19 (was 19.5).
  **Visible:** the map that follows the visitor zooms in when the visitor enters a gallery, and out
  again when they leave it, in personalised and curated journeys. Before, `galleryFollowZoom` held
  in personalised journeys only. A camera the visitor moved stays until "Centre on me". 22 is a
  first value; it may change after a check in the museum. `maximumZoom` stays `null` on Android (the
  map library's limit), so 22 is reachable.

#### Added (iOS 1.52.0; GAD PM's field test and Nagarro's bug list, 2026-11-18)

- `GadSettings.ordersVisitorGalleryFirst` (`true`). **Visible:** with `Option.PROGRESS`, every order
  of a personalised journey from the visitor puts the open artworks of the gallery the visitor is
  in first, also when an artwork of another gallery is nearer by the route. Before, a visitor who
  entered a gallery kept a leg to another gallery when the walking time was no better.
- `GadSettings.galleryEntryOrderSeconds` (3 s). The visitor counts as in a gallery after the
  position has been in it this long. `ordersAtGalleryEntry` now checks the order once per entry,
  after this time. An entry while the journey is paused, during a detour or at a reached artwork is
  checked when that state ends; 1.51.x dropped it (Nagarro: after a resume the route led to another
  gallery).
- `GadSettings.visitsArtworkAtAnotherArtwork` (`true`). `false`: an artwork the visitor arrived at
  is not marked visited at the entry of another artwork of the journey; only
  `artworkVisitedMeters` and `artworkVisitedSeconds` mark it visited.
- `GadSettings.galleryLeftMeters` (5 m): the distance of 1.51.1 as a setting.

#### Added (iOS 1.53.0)

- `GadSettings.orderSwitchMinimumMeters` (3 m). **Visible:** while the visitor walks (the route
  refresh in the gallery, and the order off the route), another artwork becomes the current stop
  only when it is this many metres nearer to the visitor, in a straight line, or when it is in the
  visitor's gallery and the current stop is not. Before, two artworks at about the same distance
  changed places every few seconds (Nagarro's test of 2026-11-18). 0 is the behaviour of 1.51.2.

#### Added (iOS 1.54.0; GAD PM, 2026-11-18)

- `GadSettings.ordersNearestArtworkInGalleryFirst` (`true`). **Visible:** with `Option.PROGRESS`, in
  the gallery of the current artwork the nearest open artwork of that gallery becomes the current
  stop when it is `orderSwitchMinimumMeters` nearer, also for a visitor on the route line. Before,
  the route led past an open artwork 3.7 m away to one 16.5 m away. Checked at most every
  `galleryRouteRefreshSeconds`. The host app gets `StopOrderChanged` and `NextStop` as for every
  new order.

#### Added (iOS 1.55.0 and 1.55.1)

- `GadSettings.artworkArrivalMarginMeters` (0: off) and `artworkArrivalMarginSeconds` (3 s). With a
  distance above 0, the visitor has arrived at the current artwork after that time within that
  distance of its geofence, outside it and in no geofence of another open artwork. Keep it below
  `artworkVisitedMeters`. Off by default: the artwork geofences in the venue data get larger instead.

#### Field log

- `device <maker> <model> · Android <version> (API <level>)` after the `launch` line.
- `journey gallery: <name or ->` when the gallery of an open journey artwork that holds the visitor
  changes; `gallery entered: …` with the result of the check.
- `hosted map: start …` and `journey applied in place …` end with `from the host app: <n> visited,
  <n> skipped`; `hosted map: journey written to the host app · <n> visited, <n> skipped of <n>` at
  every `onJourneyChange`; `host event: nextStop <title>`. They show what the library wrote and
  what the host app passed back.
- `gallery route:` and `off route:` orders name the metres the new stop is nearer.

#### To keep the behaviour of 1.51.2

`GadSettings(followZoom = 19.5, galleryFollowZoom = null, ordersVisitorGalleryFirst = false,
galleryEntryOrderSeconds = Duration.ZERO, orderSwitchMinimumMeters = 0.0,
ordersNearestArtworkInGalleryFirst = false)`.

### [1.51.2] — 2026-11-18

#### Added (iOS 1.51.0)

- `GadSettings.skipsAtSwipe` (`false`). Journey list: `true` makes the swipe on an artwork ask for
  the skip at once. The view sends `SkipRequested` and, with `Option.SKIP_PROMPT`, shows its dialog;
  the row slides back. A swipe shorter than half of the skip button's width does nothing. `false`
  is the behaviour of 1.51.1: the swipe reveals the skip button, and a tap on it asks for the skip
  (Nagarro, 2026-11-18). No change in the host app is needed. `GadSettings` has a new field:
  rebuild every module that uses the library against this version.

### [1.51.1] — 2026-11-17

No breaking change: the source of a host app needs no change.

#### Fixed (GAD PM, test of build 2026111706, 2026-11-17)

- **Visible:** an artwork the visitor missed in a gallery, and walks back to from outside it, leads
  to the gallery again: the leg ends at the gallery and the card names the gallery, as for every
  other gallery ahead. Before, an artwork that had been the next stop
  while the visitor was in its gallery kept the leg to the artwork and its own name for the rest of
  the visit. 1.51.0 made this common, because it orders the stops again in the gallery. The visitor
  has left a gallery when they are more than 5 m outside its outline or on another floor.
- New field log line: `gallery first: left <gallery> · leg to the gallery of <stop>`.
- The host app has nothing to do.
- Not verified on a phone. iOS does not have this change yet.

### [1.51.0] — 2026-11-17

The behaviour of the iOS package 1.51.0. No breaking change: the source of a host app needs no change.
`GadSettings` has four new settings, so rebuild every module of the app against this one version.

#### Added (iOS 1.51.0; GAD PM, field test of 2026-11-17)

- `GadSettings.refreshesRouteInGallery` (`true`), `galleryRouteRefreshMeters` (3 m) and
  `galleryRouteRefreshSeconds` (3 s). **Visible:** in a personalised journey, while the visitor walks
  in the gallery of the current artwork more than 3 m off the leg, the leg is drawn again from the
  visitor, at most every 3 s. With `Option.PROGRESS` the stops ahead are ordered from the visitor
  first, so the leg leads to the nearest artwork. No off-route warning shows. Before, the leg stayed up
  to `offRouteMeters` (12 m), and with `OFF_ROUTE_PROMPT` a personalised journey kept its leg also
  after the warning. A curated tour does not change. Not while the journey is paused, during a detour,
  at a reached artwork or on a floor without positioning.
- `GadSettings.ordersAtGalleryEntry` (`true`). **Visible:** with `Option.PROGRESS`, a personalised
  journey is ordered again from the visitor when they enter the gallery of an artwork still to visit
  that is not the gallery of the current artwork. Once per entry; no warning shows. An entry while the
  journey is paused, during a detour or at a reached artwork orders nothing later.
- A new order reports `StopOrderChanged` and `NextStop`, as every new order does. A host app that
  manages the progress itself (no `Option.PROGRESS`) gets the leg drawn again, and no new order.
- To keep the behaviour of 1.50.5: `GadSettings(refreshesRouteInGallery = false, ordersAtGalleryEntry = false)`.
- New field log lines: `gallery route: <n> m off the leg in <gallery> · leg drawn again from the visitor`,
  `gallery route: <id> is nearer than <stop> · journey ordered again` and
  `gallery entered: <gallery> · <id> is nearer than <stop> · journey ordered again`.
- Known limits: a visitor who only walks through a journey gallery gets a new order too. An artwork
  whose venue data names a gallery it does not stand in gets neither rule.
- Not verified on a phone.

### [1.50.5] — 2026-11-17

The behaviour of the iOS package 1.50.5. No breaking change: the source of a host app needs no change.

#### Changed (iOS 1.50.5; operator's field test of 1.50.4, 2026-11-17)

- **Visible:** the marker of a visited artwork in a gallery shows only while the visitor is in that
  gallery, as the markers of the other artworks do. In 1.50.4 it showed everywhere. Inside the gallery
  it still shows while the leg ends at a gallery, which 1.50.4 added. A visited artwork outside every
  gallery keeps its marker.
- The host app has nothing to do.
- Not verified on a phone.

### [1.50.4] — 2026-11-17

The behaviour of the iOS package 1.50.4. No breaking change: the source of a host app needs no change.

#### Changed (iOS 1.50.4; operator, 2026-11-17, after the PM's "visited artworks disappear")

- **Visible:** the marker of a visited artwork always shows (Figma "In-Gallery Map": "stop 1 dimmed as
  completed", "Gallery 2 finished"). Before, it was hidden in two cases: while the leg ended at a
  gallery (gallery first), which starts when the last artwork of a gallery is visited, and while the
  visitor was outside the outline of the artwork's gallery. The markers of the artworks still to visit
  keep both rules. The markers show no numbers (`GadSettings.showsStopNumbers`, 1.50.1).
- A visited artwork has no stop dot (`GadSettings.showsStopDots`): its marker shows.
- **Visible:** 1.50.3 is taken back: a visited gallery the visitor enters again is the visitor's
  gallery, without the visited fill, so its artworks and furniture show. It is filled as visited again
  once the visitor is out of it. The field log line has no "(stays visited)".
- The host app has nothing to do.
- Not verified on a phone.

### [1.50.3] — 2026-11-17

Taken back in 1.50.4.

- A visited gallery stayed visited when the visitor entered it again: it kept the visited fill and
  name, and its artworks' markers stayed hidden.

### [1.50.2] — 2026-11-17

The behaviour of the iOS package 1.50.2. No breaking change: the source of a host app needs no change.

#### Fixed (iOS 1.50.2; Nagarro, "Rerouting not working at all", 2026-11-17)

- **Visible:** `ProximiMapView` without `Option.OFF_ROUTE_PROMPT`: the route did not follow a visitor who
  left the leg to the current destination while a later leg of the journey was within
  `GadSettings.offRouteMeters` (12 m). The navigator measures against every leg still to walk. The view
  now also measures against the leg to the current destination, as it does with the prompt, and draws
  the leg again from the visitor, at most every 5 s. No warning shows. The host app has nothing to do;
  its route changes more often.
- Not changed: with `OFF_ROUTE_PROMPT` a personalised journey keeps its leg after the warning, and a
  curated tour is routed again. `ProximiMap` uses the prompt, so it does not change.
- Field log: `off route: <n> m off the leg to <stop>`, then `off route: leg drawn again from the visitor`
  (with the prompt: `… after the warning`).
- Not verified on a phone.

### [1.50.1] — 2026-11-17

The behaviour of the iOS package 1.50.1, which includes 1.49.2 and 1.50.0, on SDK 6.0.0-beta.40 and Map
6.0.0-beta.40 as 1.49.1. There is no Android 1.49.2 or 1.50.0.

No breaking change: the source of a host app needs no change. `GadSettings` has a new setting, so every
module of the host app that uses `GadSettings` must be compiled against this version (rebuild all
modules; one version of the library in the whole app).

#### Fixed (iOS 1.50.1; operator, 2026-11-17)

- A journey moved to the next stop at the arrival at an artwork (seen on iOS at four artworks whose
  geofences overlap no other journey artwork; the cause is not confirmed by a log). An artwork geofence
  the SDK counts the visitor inside counted as "inside" at any distance: for `geofenceExitDelay` after
  the exit, and without an end when an exit event did not arrive. Such an artwork ended the visit of the
  artwork the visitor arrived at (`ENTERED_ANOTHER_ARTWORK`), or became the current stop. It now counts
  only while the fix is within `GadSettings.artworkVisitedMeters` (5 m) of the border of its geofence.
- Field log: `artwork geofence of <title>: entered for the SDK, fix <n> m outside · not counted`, once
  per geofence until the fix is inside it again.

#### Fixed (iOS 1.50.0; operator, 2026-11-17)

- An artwork whose geofence overlaps the geofence of another open journey artwork was marked visited at
  the arrival, cause `ENTERED_ANOTHER_ARTWORK`, and the journey moved to the next stop. The geofence of
  another artwork now ends the visit only when the visitor is outside the geofence of the artwork they
  arrived at. 180 pairs of artwork geofences overlap in the GAD data of 2026-11-17. The limit named in
  1.49.0 is gone.

#### Changed (iOS 1.50.0; operator, 2026-11-17)

- **Visible:** the journey shows no artwork numbers. New setting `GadSettings.showsStopNumbers`
  (`false`): the stop markers on the map, the icon of the stop card and the badges in the list are the
  same circles without the number. The circle of the stop card holds the arrow, or the gallery icon
  while the route leads to a gallery. `GadSettings(showsStopNumbers = true)` shows the numbers, as
  before. The host app has nothing to do.
- Not changed: the badge of grouped markers keeps its count (`groupsStopMarkers`), the journey
  notification keeps "Stop 3 of 10", the order of the stops and the events.

#### Added (iOS 1.49.2; relay-api, 2026-11-16)

The field log gets the lines the relay-api needs for its wristband timeline.

- `FieldLog.startUploading(context, binding)` also writes the lines of the binding to the log:
  `wristband:` (state), `wristband session:` (binding id, end, token expiry) and `binding diagnostics:`,
  on every state change, and the diagnostics every 10 s while a session is active. Before, a host app on
  `ProximiMapView` had none of them in its log, so the relay could not link the log to a wristband.
  `ProximiMap` writes them itself, as before.
- `relay stream: open · binding <id> · <sse|ws|poll>` and `relay stream: closed · binding <id> · <cause>`
  when the binding's link goes online and when it leaves it.
- `relay position: ts <engine time, epoch ms> · age <ms>` for the first position, then at most every 5 s.
- `install <id>` when the uploads start, and `log upload: <n> chunks stored · <bytes> bytes` after an
  upload that stored chunks.

### [1.49.1] — 2026-11-16

The behaviour of the iOS package 1.49.1. No breaking change.

#### Changed (iOS 1.49.1)

- No change for the host app. The Proximi GAD app reads the wristband binding of the library for its
  network test panel (`ProximiMap.wristbandBinding`, marked `@ProximiGadAppApi`: not for host apps).
- The uploads of the field log name the library version 1.49.1 (`FieldLog.PACKAGE_VERSION`).

### [1.49.0] — 2026-11-16

The behaviour of the iOS package 1.49.0, which includes 1.48.0, on SDK 6.0.0-beta.40 and Map
6.0.0-beta.40 as 1.47.0. There is no Android 1.48.0.

Breaking for the host app, with no source change: the field log is on by default and is sent to the
relay-api of the build, and an artwork entered out of order is visited when the visitor leaves it, not
at the entry. The entries below say what the host app has to do.

#### Changed (iOS 1.49.0; operator, 2026-11-16: the logs of every tester on site are collected)

- **BREAKING:** the field log is on by default, in every build. `FieldLog.isEnabled` is `true` and can be
  set; before, the log was off until the host app called `FieldLog.start`. `ProximiMap` opens the log file
  when it is created. A host app that wants no log sets `FieldLog.isEnabled = false` at launch, before it
  creates its `ProximiMap`. A host app that calls `FieldLog.start` changes nothing.
- **BREAKING:** the library sends the field log to the relay-api of the build, `POST
  <relayApiBaseUrl>/v1/app-logs` with the relay app token: 10 s after `ProximiMap.start()`, every 15
  minutes, and when the app goes to the background (README "Field log"). The log holds positions, the
  wristband label and the binding id, and no token. A host app that wants no upload sets
  `GadSettings.fieldLogUploadInterval` to zero, or turns the log off.
- A host app on `ProximiMapView` without `ProximiMap` calls `FieldLog.startUploading(context, binding)`
  once, after it created its `BlueiotWristbandBinding`. Without the call nothing is sent.
- New: `GadSettings.fieldLogUploadInterval` (900 s), `FieldLog.startUploading(context, binding, interval)`,
  `FieldLog.startUploading(context, relayUrl, appToken, interval)`, `FieldLog.stopUploading()`,
  `FieldLog.PACKAGE_VERSION`.
- Field log: `log upload: on · every <n> s · <host>`, and one line for each upload that the relay did
  not store.

#### Changed (iOS 1.48.0; GAD PM, 2026-11-16)

- **BREAKING:** in a personalised journey an artwork the visitor enters out of order is no longer visited
  at the entry. It becomes the current stop: the host app gets `NextStop` for it, then `ArtworkArrived`.
  `ArtworkVisited` comes when the visitor is more than `artworkVisitedMeters` from its geofence for
  `artworkVisitedSeconds` (cause `LEFT`), enters the geofence of another artwork of the journey
  (`ENTERED_ANOTHER_ARTWORK`), or the host app marks it. The stops ahead are ordered from the visitor
  when it is visited, not at the entry. `ArtworkVisitedOutOfOrder` and the cause `OUT_OF_ORDER` are no
  longer sent on this path. A host app that acted on them acts on `ArtworkVisited` with any cause.
  `GadSettings.visitsOutOfOrderAtEntry = true` restores the behaviour of 1.47.0; with
  `advancesOnArtworkExit` `false` the artwork is still visited at the entry.
- An artwork is not entered out of order while the journey is paused, during a detour, or while the
  visitor is at another artwork; that artwork is left first ("in another artwork").
- Limit: where the geofences of two open artworks overlap, the visitor arrives at one and is in the
  other, so the first is visited at once (`ENTERED_ANOTHER_ARTWORK`).
- Field log: `artwork entered out of order: <stop> · it is the current stop`.

### [1.47.0] — 2026-11-15

The behaviour of the iOS package 1.47.0, which includes 1.41.0 to 1.46.1, on SDK 6.0.0-beta.40 and Map
6.0.0-beta.40. There is no Android 1.41.0 to 1.46.1. With SDK 6.0.0-beta.40 the library has the network
changes of iOS SDK 6.0.0-beta.73 that 1.40.0 did not take. The zoom range of iOS 1.34.0 is still not
taken (see "Not taken from iOS").

Breaking for the host app: the new `ProximiMapEvent` cases `ArtworkArrived` and `ArtworkVisited`, and SDK
6.0.0-beta.40, with no source or binary change. A host app with an exhaustive `when` over
`ProximiMapEvent` adds the two cases or an `else` branch. The other changes add settings with defaults
or change what the screens show. The entries below say what the host app has to do.

#### Changed (iOS 1.47.0; GAD PM, Monday "Ramp icon is not visible", 2026-11-12)

- **Visible:** a level changer that is not on the route shows its amenity's icon of the venue data when
  that amenity names neither stairs nor a lift, for example a ramp or an escalator. Stairs and lifts keep
  the design's icons, and the level changer of the route keeps its red marker. This applies to the journey
  map, the museum map and the explore map. Nothing to do in the host app.
- **Visible:** a point feature of type `ramp` or `hill` is a level changer on the map, drawn on every
  floor of its `levels`, as a lift, a staircase and an escalator. Nothing to do in the host app.

#### Changed (iOS 1.46.0; GAD PM, Monday "Re-routing going from gallery 104 to 102" and "after pause & resume not picking user's location", 2026-11-15)

- **Visible:** a personalised journey orders the stops ahead again from the visitor when an artwork is
  marked visited while the visitor stands in another gallery than the next stop's, and that gallery has an
  artwork still to visit. The leg then leads to an artwork in the visitor's gallery. Before, the leg led
  back to the next stop's gallery until the visitor entered an artwork geofence or was off the route. A
  curated tour keeps its order. Nothing to do in the host app.
- **Visible:** a resumed journey shows the visitor's floor and follows the visitor again: after "Resume
  your Journey" on the pause card or on the detour card, and after the host app sets `isPaused` to
  `false`. Before, a camera moved or a floor picked during the pause stayed, and the map stood still.
  Without a position the camera stays. Nothing to do in the host app.

#### Added (iOS 1.46.0)

- `GadSettings.ordersFromVisitorGallery` (`true`): `false` keeps the order, as before.

#### Changed (iOS 1.46.1)

- The field log names every skip: the stop, its state, the active stop, and a refused skip.

#### Added (iOS 1.44.0; GAD PM, Monday "Routing Tongari-Kun -> Goroka man", 2026-11-15)

- **Visible:** a route starts at its origin. The SDK's route starts where the origin projects onto the
  path network, so a visitor who stood a few metres from the path saw a gap between the dot and the line.
  The line now has a first straight segment from the origin to that point when the origin is at most
  `GadSettings.routeFromOriginMaximumMeters` (15 m) from it. This applies to every journey leg, also a leg
  to a gallery, and to the "Go here" routes of the journey map and the museum map. The origin is the
  visitor's position when the route is computed; the segment does not move with later positions. The
  remaining distance and the walking time include it. 0 turns it off. Nothing to do in the host app.

#### Added (iOS 1.43.0 and 1.44.0; Nagarro and GAD PM, Monday "Artwork icons disappearing from the map" and "Numbers diappearing", 2026-11-15)

- `GadSettings.showsStopDots` (`false`): `true` shows a journey artwork without a numbered marker as a
  14 dp dot without a number, in the colours of its state: white with a grey ring for an artwork still to
  visit, white with a red ring for a visited one, red with a white ring for the active one, grey for a
  skipped one. This applies to an artwork in a gallery the visitor is not in, to a skipped artwork, and
  to every artwork while the route leads to a gallery. The dots are above the route and below the level
  changers, the gallery names and the numbered markers, on the selected floor only. A detour and a stop
  without a floor have no dot. `true` in iOS 1.43.0; `false` since iOS 1.44.0, as the PM put the dots on
  hold (2026-11-15). With the default the map does not change.

#### Changed (iOS 1.43.0; GAD PM, Monday "Entry POIs, connected to gallery", 2026-11-15)

- **Visible:** the journey map, the museum map and the Explore Museum map do not draw the gallery entrance
  POIs (`GadSettings.galleryEntranceAmenityId`), the search does not list them, and they name no gallery.
  `GalleryNearby` still measures from them. Nothing to do in the host app.

#### Fixed (iOS 1.42.0; Nagarro, Monday "MCP search for artworks & galleries", 2026-11-15)

- **Visible:** a `destination` of `ProximiMapView` that became a detour of a journey paused the journey
  on the map only: `isPaused` stayed `false` and no `JourneyPaused` came. It now does what "Add a stop"
  does: `onPausedChange(true)`, then `JourneyPaused` after `DetourStarted`. "Resume your Journey" calls
  `onPausedChange(false)` and reports `JourneyResumed`. A route that fails (`DestinationUnavailable`)
  pauses nothing. A destination that is a stop of the journey still to visit becomes the next stop,
  without a pause, as before. A host app that keeps `isPaused` passes the new value back.

#### Added (iOS 1.42.0; GAD PM, Monday "Entry POIs, connected to gallery", 2026-11-15)

- `GadSettings.galleryEntranceAmenityId`: the amenity of the gallery entrance POIs.

#### Changed (iOS 1.42.0; GAD PM, 2026-11-15)

- **Visible:** `GalleryNearby` measures `galleryNearbyMeters` from the entrances of the gallery: the POIs
  with the entrance amenity and the gallery's id in `metadata.gallery_id`. A gallery without an entrance
  POI uses its own POI, as before. The PM added entrances for the level 1 galleries.
- **Visible:** `GalleryNearby` also comes when the visitor enters another gallery that has an artwork of
  the journey still to visit. `stop` is the first such artwork. It comes once per entry, and not again
  when that artwork becomes the next stop while the visitor is still inside. Not during a pause or a
  detour. Nothing to do in the host app.

#### Added (iOS 1.41.0; GAD PM, 2026-11-15)

- **BREAKING:** `ProximiMapEvent` has two new cases. A host app with an exhaustive `when` over
  `ProximiMapEvent` adds them, or an `else` branch:
  - `ArtworkArrived(stop)`: the visitor is at an artwork of the journey. Before, no event came at the
    arrival.
  - `ArtworkVisited(stop, cause)`: an artwork of the journey is visited, for every cause. The new enum
    `ArtworkVisitCause` has `LEFT`, `ENTERED_ANOTHER_ARTWORK`, `ADVANCE_DELAY`, `OUT_OF_ORDER`,
    `JOURNEY_MOVED_ON` and `APP`.
- `ArtworkVisited` with the cause `APP` also comes when the host app sets a stop to `VISITED` in the
  journey of `ProximiMapView`, with or without `PROGRESS` (GAD PM: the host app gets the event in every
  case). The host app does not set the stop again for this event.
- `GadSettings.artworkVisitedMeters` (5 m) and `GadSettings.artworkVisitedSeconds` (2 s).

#### Changed (iOS 1.41.0; GAD PM, 2026-11-15)

- **Visible:** with `advancesOnArtworkExit`, the artwork the visitor arrived at is visited when they are
  more than `artworkVisitedMeters` from the border of its geofence for `artworkVisitedSeconds`. Before,
  it was visited on the SDK's `GeofenceExited`, or after `geofenceExitDelay` (5 s) outside the geofence.
  A visitor who stands less than 5 m from the geofence keeps the artwork as the current stop.
- **Visible:** the SDK's `GeofenceExited` of an artwork no longer moves the journey.
  `geofenceExitDelay` still sets when the SDK reports exits.
- **Visible:** in a curated tour, a fix in the geofence of the next artwork ends the visit of the active
  one. Before, only personalised journeys did this, for every open artwork.
- `ArtworkReached` and `ArtworkVisitedOutOfOrder` still come, after `ArtworkVisited`. They are removed in
  a later release; use `ArtworkVisited`. Nothing else to do in the host app.

#### Changed (SDK 6.0.0-beta.40, which includes 6.0.0-beta.39)

- **BREAKING:** the library depends on SDK `6.0.0-beta.40` (was `6.0.0-beta.38`). A host app that
  declares it itself moves to the same version. No source or binary change. Map `6.0.0-beta.40` stays.
- **Visible:** the SDK calls the server less often, as iOS SDK 6.0.0-beta.73 (see 1.40.0): it checks the
  venue data package about once an hour with its `ETag` (changes still come with the change log on
  every sync); a venue record deleted on the server without a change log entry leaves the phone within
  about an hour (was 5 to 15 minutes). Failed analytics uploads wait before the next try (up to 1 min,
  doubling to 30 min), and analytics the server refuses for good are dropped. API requests retried on
  the same host wait between tries (up to 1 s, 2 s, 4 s). Nothing to do in the host app.
  `resetAndRefresh()` still brings the phone in line at once. The relay's polling fallback of
  `proximiio-relay` moves from 1 s to 5 s; the library does not use it (the wristband position comes
  from `BlueiotWristbandBinding`, which is not changed).
- **Visible:** the wristband position comes back after the connection to the relay stalls. Before, a
  reconnect that got no answer waited for ever: the position stopped until the app was restarted, and
  walking did not help (Nagarro and Annina, 2026-11-15). Now a position stream that receives nothing for
  45 s ends and connects again, after 1 s, then up to 30 s between tries; after three failed tries in a
  row the SDK asks for the position every few seconds instead. A quiet stream stays open: the relay
  sends a keep-alive every 15 s. The SDK also checks its connections to the relay every 15 s and closes
  one that does not answer (Android only). Nothing to do in the host app.

#### Added (iOS 1.45.0)

- `ProximiMap.wristbandLabel` (`@ProximiGadAppApi`, for the Proximi GAD app only): the code of the
  connected wristband, as the visitor scanned or typed it, while `wristband` is `Connected`. The
  library now stores that code on the phone, in the app's private storage
  (`SharedPreferences` "io.proximi.gadkit.wristband"), until the session ends, so it survives a
  restart. Nothing to do in the host app.

#### Changed (iOS 1.45.0; Nagarro and Annina, 2026-11-15)

- **Visible:** without new positions the position dot stays where it was and turns grey, at the opacity
  `GadSettings.positionWithoutFixesOpacity` (0.45); it no longer disappears 13 s after the last position.
  The accuracy ring does not grow while the dot is grey. In a privacy zone the dot is the same grey, at
  the last position before the zone; it no longer disappears there either. The museum map shows the same
  grey dot in a privacy zone; before, it showed the map library's grey at full opacity with its ring.
  Nothing to do in the host app.
- `GadSettings.positionWithoutFixesOpacity` (0.45): the opacity of that dot. 0 hides it, as before.

#### Not taken from iOS

- The zoom range of iOS 1.34.0, as in 1.40.0.

### [1.40.0] — 2026-11-13

The behaviour of the iOS package 1.40.0, which includes 1.38.0 and 1.39.0, on SDK 6.0.0-beta.38 and Map
6.0.0-beta.40. There is no Android 1.38.0 or 1.39.0; the `ProximiMap` replay of iOS 1.38.0 is in 1.37.1.
The network changes of iOS SDK 6.0.0-beta.73 and the zoom range of iOS 1.34.0 are not taken (see "Not
taken from iOS").

Breaking for the host app: SDK 6.0.0-beta.38 and Map 6.0.0-beta.40, with no source or binary change.
The position barriers are on by default in the host app's SDK too, and `privacyZoneExitDelay = 1.0` gives
it the behaviour of the Proximi GAD app. The entries below and MIGRATION.md say how.

#### Changed (SDK 6.0.0-beta.38; iOS 1.38.0)

- **BREAKING:** the library depends on SDK `6.0.0-beta.38` (was `6.0.0-beta.37`). A host app that
  declares it itself moves to the same version. No source or binary change: the SDK's API only gains
  members.
- **Visible:** in a venue with barrier features (a line or a polygon with `metadata.type` `"barrier"`
  on a level), a position that jumps through a wall stops 0.4 m short of the wall, on the visitor's
  side. The dot, the follow, the arrival and the geofence events use the stopped point, so a geofence
  behind a wall is entered later, or not at all. After 10 stopped positions over at least 5 s the next
  position is accepted, so a door missing from the map holds the visitor for about 5 s. A venue without
  barriers behaves as before; the GAD venue had none on 2026-11-11. The SDK reads the barriers with the
  route network, which both `ProximiMap` and `ProximiMapView` install. The SDK turns the barriers on by
  default, so this holds for the host app's SDK under `ProximiMapView` too. To turn them off there:
  `positioning = configuration.positioning.copy(barriers = BarrierConfiguration(isEnabled = false))` in `configuration.copy(…)`, which keeps the other positioning sources of the configuration.

#### Changed (Map 6.0.0-beta.40)

- **BREAKING:** the library depends on Map `6.0.0-beta.40` (was `6.0.0-beta.39`). A host app that
  declares it itself moves to the same version. The Map changes only its SDK pin, to `6.0.0-beta.38`:
  no source, binary or behaviour change.

#### Added (iOS 1.39.0)

- `GadSettings.positionBarriers` (`BarrierConfiguration`, the SDK's defaults): how barrier features
  stop a position that jumps through a wall. `ProximiMap` passes it to
  `ProximiioConfiguration.positioning.barriers`. `ProximiMapView` uses the host app's SDK
  configuration. A new setting with a default: the host app changes nothing.

#### Added (SDK 6.0.0-beta.38; iOS 1.40.0; PM, Monday "Takes quite a long time to get position after a privacy zone", 2026-11-11)

- **Visible:** `GadSettings.privacyZoneExitDelay` (1 s). `ProximiMap` passes it to
  `ProximiioConfiguration.privacyZoneExitDelay`: the position comes back about 1 s after the visitor
  leaves a privacy zone. Before, it took 5 s (`geofenceExitDelay`). Artwork geofences still exit after
  5 s. `null` keeps the 5 s. `ProximiMapView` uses the host app's SDK configuration: a host app that
  wants the same sets `privacyZoneExitDelay = 1.0` (see "Privacy zones"). The iOS package has the
  same setting since 1.40.0, on iOS SDK 6.0.0-beta.73.

#### Not taken from iOS

- iOS 1.40.0 moves to iOS SDK 6.0.0-beta.73, which changes how often the SDK calls the server: the
  venue data package about once an hour (it was every 5 minutes), waits between failed uploads (60 s,
  doubling up to 30 min), and the relay's polling fallback every 5 s (it was 1 s). Android SDK
  6.0.0-beta.38 does not have these changes.
- The zoom range of iOS 1.34.0, as in 1.37.1.

### [1.37.1] — 2026-11-12

The behaviour of the iOS package 1.37.1, which includes 1.35.0 to 1.37.0, on SDK 6.0.0-beta.37 and Map
6.0.0-beta.39, with the `ProximiMap` replay of the entered geofences of iOS 1.38.0. There is no Android
1.35.x, 1.36.0 or 1.37.0. The position barriers of iOS 1.38.0 come with the Android SDK release that has
them; the zoom range of iOS 1.34.0 is not taken (see "Not taken from iOS").

Breaking for the host app: SDK 6.0.0-beta.37 and Map 6.0.0-beta.39, the new case
`ProximiMapEvent.GalleryNearby`, four renamed string resources, and two source edges of the SDK and the
Map (a `when` over `JourneyOrderStrategy` without `else`, `sdk::geofenceEvents` as a function reference).
The entries below and MIGRATION.md say what to change.

#### Added (iOS 1.35.0)

- `ProximiMapHost` has `overlay`: the host app's UI over the museum map, Journey ready and the
  journey, for example a notice after the wristband session ended. The overlay is above the screen
  and below Manage journey. A new parameter with a default: the host app changes nothing.

#### Added (iOS 1.36.0)

- `GadSettings.routeToStopMaximumMeters` (15 m). A new setting with a default: the host app changes
  nothing.

#### Added (iOS 1.37.0; Nagarro, PM, Monday "Approaching gallery information", "Sending entered geofences & approaching gallery at start", "Background transparency on map view" and "on list view", 2026-11-10)

- **BREAKING:** `ProximiMapEvent.GalleryNearby(gallery, stop)` and `GadSettings.galleryNearbyMeters`
  (5 m): the gallery of the active stop is nearby. The event is sent for a journey opened near or
  inside the gallery, and again when a paused journey resumes. A host app with a `when` over
  `ProximiMapEvent` without `else` adds the case.
- `ProximiGallery`: the gallery POI of an artwork, with the POI `id`, the `galleryId` (`remote_id`),
  the `title`, the `level`, `latitude` and `longitude`. `ProximiStop.gallery`, a new property with the
  default `null`.
- `GadSettings.mapTopFadeHeight` (110 dp) and `mapBottomFadeHeight` (170 dp): the heights over which
  the journey map fades out at the top and the bottom of its card. The values are those in use. The
  faded map and the List mode show what the host app draws behind `ProximiMapView`; a host app keeps
  only its background there.

#### Added (SDK 6.0.0-beta.37, Map 6.0.0-beta.39; iOS 1.37.0; PM, Monday "Sending entered geofences & approaching gallery at start", "Zoom out limit" and "First stop over birds flight vs along the route", 2026-11-10)

- **BREAKING:** the library depends on SDK `6.0.0-beta.37` (was `6.0.0-beta.36`) and Map
  `6.0.0-beta.39` (was `6.0.0-beta.38`). A host app that declares them itself moves to the same
  versions. No binary change. Two source edges: a `when` over `JourneyOrderStrategy` used as an
  expression without `else` adds `FLOOR_THEN_GALLERY_ROUTED`, and `sdk::geofenceEvents` as a
  function reference without an expected function type is ambiguous (call the function).
- `sdk.geofenceEvents(replayingEntered = true)` on the host app's SDK sends an enter event for every
  geofence the visitor is in when the flow opens. See "Events of ProximiMapView". The library's own
  flows stay on `geofenceEvents()`.
- **Visible:** `GadSettings.cameraBounds` (`GadCameraBounds`, default the PM's box around the museum):
  the screen stays inside the box on the journey map, the museum map and the Explore Museum map. The
  map stops zooming out where the box covers the view. `null` keeps the map unlimited, as before.
  Android only: during a pinch the edge is one frame behind, and the camera is put right when it comes
  to rest (MapLibre on Android limits only the centre; the map library computes the limit itself).
- **Visible:** `GadSettings.ordersGalleriesByWalkingTime` (default `true`): the first gallery on a
  floor and the gallery after a finished one are picked by routed walking time, not by straight-line
  distance. `false` keeps the order of before. The time of a proposal on the GAD venue is not measured.
- Map 6.0.0-beta.39: `ProximiioMap(session)` given a new session shows the new session's map. The
  library already makes a new map for a new session, so nothing changes in it.

#### Fixed (iOS 1.37.1; PM, Monday "Skipping in Arabic goes the wrong way" and "When all artworks skipped, remove 'skip artwork' text", 2026-11-11)

- **Visible:** in a right-to-left layout a quick swipe to the right reveals the skip action. Before,
  the velocity of the swipe counted in the wrong direction, so a quick swipe closed the panel; a slow
  drag worked. The row already slid right with the action at the left.
- **Visible:** the hint under the journey list reads "Swipe right to skip an artwork" in a
  right-to-left layout, in Arabic "إسحب لليمين لتخطي العمل الفني" (the PM's text), new string resource
  `swipe_right_to_skip_an_artwork`. The hint shows only while the list has a stop that can be skipped:
  with every artwork skipped or visited it is hidden.

#### Changed (iOS 1.38.0, without its SDK and Map; the user, 2026-11-11)

- **Visible**, `ProximiMap` only: when the journey opens and when a paused journey resumes, `ProximiMap`
  follows the geofence events again with `geofenceEvents(replayingEntered = true)`. A visitor who is
  already in a geofence gets `ProximiMapEvent.GeofenceEntered` and the geofence notification for it.
  Before, both came only at the next enter. `ProximiMapView` is unchanged: its host app opens the
  replayed flow itself. The host app changes nothing.

#### Changed (iOS 1.37.0; PM, Monday "Translations / copy changes", 2026-11-10)

- **Visible:** the skip panel reads "Leave this artwork out?", "I’ll remove it from your route.",
  "Skip it" and "Keep it". Before: "Skip this artwork?", "It will be removed from your route. Artworks
  you have visited stay saved.", "Skip artwork". A floor without positioning reads "Hey, it looks like
  you’re on a level where I can’t locate you." Before: "Your position is not shown on this level."
  Arabic: "Spaces" is "المناطق" and the count is "مناطق".
- **BREAKING:** with the copy, four string resources of the library have new names:
  `skip_this_artwork` is `leave_this_artwork_out`, `it_will_be_removed_from_your_route` is
  `i_ll_remove_it_from_your_route`, `skip_artwork` is `skip_it`, and
  `your_position_is_not_shown_on_this` is `hey_it_looks_like_you_re_on`. A host app that uses the old
  names takes the new ones.

#### Changed (iOS 1.36.0; the user, 2026-11-09)

- **Visible:** the route goes on from the end of the path to the stop. The SDK's route ends where the
  stop projects onto the path network, so the line ended short of an artwork beside the path. The
  journey legs to an artwork or an amenity and the "Go here" routes of the museum map and the journey
  map now end at the stop, with a straight segment from the path. The remaining distance, the walking
  time and the arrive instruction include the segment. The arrival radius of an amenity counts from
  the amenity, not from the end of the path. A leg to a gallery's POI (gallery first) ends on the
  path. The host app changes nothing.

#### Changed (iOS 1.35.0; field tests at the Guggenheim, 2026-11-06)

- **Visible:** without a live position the journey map shows the active stop (or the detour, or the
  first stop not visited) on its floor at `startZoom`: when the journey starts and after "Centre on
  me". Before, the journey map waited for a position and then showed it, also the SDK's last
  position at any age (44 min old in the field test). A position counts as live while positioning is
  available or was within `trackingLostAfter`, or in a privacy zone. Before positioning was
  available in the journey, only a position younger than `trackingLostAfter` counts. When the
  position is live again, the map shows the visitor at `startZoom` and follows them. The host app
  changes nothing.

#### Not taken from iOS

- iOS 1.34.0: `GadSettings.minimumZoom` 15 and `maximumZoom` 21 as defaults. On Android both stay
  `null` (the map library's limits); the host app sets them (the user, 2026-11-05).
- iOS 1.35.0, Live Activity of killed runs: the journey notification has one id, so the journey of a
  new run replaces the notification a killed run left. No change.
- iOS 1.38.0, SDK 6.0.0-beta.71 and Map 6.0.0-beta.63: position barriers (a position that jumps through
  a wall stops at the wall). The Android SDK has no barriers yet; they come with the Android SDK release
  that has them. The GAD venue had no barrier features on 2026-11-11.

### [1.33.1] — 2026-11-05

The behaviour of the iOS package 1.33.0, on SDK 6.0.0-beta.36 and Map 6.0.0-beta.38, as in 1.33.0, with a
fix for Android only: the map no longer stays still after a change of journey. There is no iOS 1.33.1. The
zoom range of iOS 1.34.0 is not in this release.

No breaking change: the host app changes no code.

#### Fixed (Android only; Nagarro, 2026-11-05)

- **Visible:** `ProximiMapView` shows a live map after a change of journey. Two cases left a still map on
  screen, which no longer moved or drew the route:
  - a `journey` that starts the screen again in the open view: a new `kind`, a journey without a stop on
    the map, or the first journey on a map without one;
  - a new `ProximiMapView` in the same activity, after the view of another journey left. The new view
    also built the screen of the journey before for a moment, and `onNavigator` got that journey's
    navigator first.

  Each new screen now gets a map view of its own. A new view shows its spinner until it has started
  and then only its own journey; `onNavigator` gets one navigator per screen. The host app changes
  nothing.

#### Tooling

- The debug host of `gad.hostedMap` has "Other kind" (the open view gets the journey of the other kind)
  and "Reopen" (a new view opens the journey of the other kind in the same activity), for the UI tests
  of the fix above. Debuggable builds only; nothing changes for the host app.
- The workflow `.github/workflows/release.yml` publishes a pushed tag `X.Y.Z` to
  `maven.eu.proximi.fi`, after the unit tests. Nothing changes for the host app.

### [1.33.0] — 2026-11-02

The behaviour of the iOS package 1.33.0, which includes 1.32.0, on SDK 6.0.0-beta.36 and Map 6.0.0-beta.38. The
changes:

- the fix of a crash when a map leaves the screen (`SIGSEGV` in `MapRenderer::render`);
- the artworks' numbers only in the visitor's gallery;
- zoom 17 at the start, then 19.5 everywhere;
- galleries without a geofence;
- List mode on the host app's background;
- the design's ISA wheelchair on the accessible routes button;
- a scrolling amenity list that ends at its top edge.

**BREAKING:** the Map version; see the first "Changed" section. The host app changes no code. There is no
Android 1.32.0.

#### Changed (Map 6.0.0-beta.38; iOS 1.33.0)

- **BREAKING:** the library depends on Map `6.0.0-beta.38` (was `6.0.0-beta.37`); SDK `6.0.0-beta.36` is
  unchanged. A host app that declares the Map itself moves to the same version. No source or binary change.
  The app gets OkHttp 5.5.1 (was 5.5.0) and `androidx.annotation` 1.11.0 (was 1.10.0) through the Map.
- A map that leaves the screen while the app is in front is paused and stopped before it is destroyed (Map
  6.0.0-beta.38). Before, MapLibre could draw one more frame on a renderer that was already gone, and the
  app ended with `SIGSEGV` in `MapRenderer::render` (Nagarro, 2026-11-02: a tester's app on a Pixel 7 with
  Android 16, after 181 s). The host app does nothing.
- **Visible:** the numbered marker of an artwork in a gallery shows only while the visitor is in that
  gallery, in every state: pending, active and done, in personalised journeys and curated tours (PM,
  Monday "Gallery numbers in gallery navigation", 2026-10-29 and 2026-10-30). Before, the markers of a
  visited gallery stayed until the visitor reached the next gallery. The markers of artworks outside every
  gallery and of detours stay, and a hidden marker keeps its number: with stop 1 hidden, the next stop
  shows 2. The library sets the map's `JourneyStopMarkerStyle.hiddenStopIds` on each change of the
  journey and of the visitor's gallery.

#### Changed (iOS 1.32.0; PM, Monday, 2026-10-30 to 2026-11-02)

- **Visible:** `GadSettings.startZoom` is 17 (was 18) and `followZoom` is 19.5 (was 18.8).
  `galleryFollowZoom` is `null` (was 20): the follow keeps 19.5 inside galleries too, in personalised and
  curated journeys. At 19.5 the map style shows the artworks and the furniture ("Zoom level at start +
  navigation"). A host app that sets these values keeps its own.
- **Visible:** in List mode the journey map is hidden: the list lies on the host app's background, with
  white at 60 % over it (was white at 92 % over the map), as in the Figma list frame 03.P.03D. The map
  stays loaded ("List view transparency").
- **Visible:** the accessible routes button shows the design's ISA wheelchair, 19 × 20 dp (Figma node
  16444:202832), in place of the Material Symbols "accessible" icon ("Accessible route icon").

#### Fixed (iOS 1.32.0)

- **Visible:** a gallery with a polygon feature (`type` `gallery`, `metadata.gallery_id`) and a POI with
  that `remote_id`, but no gallery geofence, was not a gallery: no fill, no label on the maps, not in
  Spaces, and no route to the gallery first. It now uses the polygon as its outline. The GAD venue data
  of 2026-11-02 has 13 such galleries, such as "205" ("Explore Museum view: gallery highlighting").
- **Visible:** a long amenity list that scrolls ends at its top edge: no chip scrolls up over the search
  button ("Amenity search when list is long").

#### Checked (iOS 1.32.0)

- Right to left, Map is the right part of the Map / List control and List the left part, and the
  selection stays inside the control after a tap and a slide. Android had this already; on iOS the
  selection left the control ("Arabic toggle functions to the wrong direction"). UI test
  `HostedMapUiTest.rightToLeftTheMapListSelectionStaysInsideTheControl` of the Proximi GAD app.

### [1.31.3] — 2026-11-02

The behaviour of the iOS package 1.31.3, which includes 1.31.2, on SDK 6.0.0-beta.36 and Map 6.0.0-beta.37, as
in 1.31.1. The journey stops follow a change of the app's language at once. iOS 1.31.2 needs no change on
Android, so there is no Android 1.31.2.

No breaking change: the host app changes no code.

#### Fixed (iOS 1.31.3)

- **Visible:** the journey stops follow a change of the app's language at once, the done stops and the
  detours too (Nagarro, 2026-11-02: the language switching does not work correctly). The places, gallery
  names and search results followed it already; the stops kept the titles of the language the journey
  started in. A new title routes nothing. A done stop whose POI was renamed in the venue data keeps the
  title the visitor saw. The host app does nothing.
- **Visible:** `ProximiMap` gives the stored journey the titles in the app's language, also after a change
  of the language while no journey screen is open.
- Field log: `journey: <n> stop titles in <ar|en>`, and `app language <ar|en> (host locale <tag>)` for each
  language the library's views take.
- README "Languages": the language rule, what follows a change, and an example.
- README "The navigator" → "Any change of the journey": `StopOrderChanged` and the navigator's `journey`, as
  in the events and UI document for Nagarro of 1.7.0.

#### Checked (iOS 1.31.2)

- The open amenity list leaves the stop card's height, on the journey map and on the museum map: the
  list takes the height that is left above the buttons and the card, and scrolls. Android had this
  already. UI test `AddStopUiTest.theAmenityListLeavesTheStopCardsHeight` of the Proximi GAD app, on a
  360 × 640 dp screen.

### [1.31.1] — 2026-10-30

The behaviour of the iOS package 1.31.1, which includes 1.23.0 to 1.31.0, on SDK 6.0.0-beta.36 and Map
6.0.0-beta.37. The changes:

- the venue data in memory and `ProximiMapView.prepare`;
- every gallery filled but the visitor's, and the start zoom;
- stop groups and a slower heading-up map;
- gallery names that give way, and every `in_search` amenity in the search;
- the journey map screen as in Figma;
- the host app's resume after "Add a stop", and the texts in the host app's language at runtime;
- the next stop at the exit of the artwork's geofence, with the next leg shown while the visitor is at the artwork;
- the walked part of the route only near the route;
- a journey map drawn sooner: on the Pixel 9 Pro 1.5–2.0 s after a first open (was 3.0–3.4 s) and 0.7 s after a
  later one.

**BREAKING:** the SDK and Map versions; see the first "Changed" section. There is no Android 1.23.0 to 1.31.0. iOS
1.30.0 changed only the iOS deployment target.

#### Changed (SDK 6.0.0-beta.36, Map 6.0.0-beta.37; iOS 1.25.0, 1.27.0)

- **BREAKING:** the library depends on SDK `6.0.0-beta.36` (was `6.0.0-beta.35`) and Map `6.0.0-beta.37`
  (was `6.0.0-beta.31`). A host app that declares them itself moves to the same versions. No source or
  binary change. The SDK's lists of the stored venue data are read-only: code that changes a returned
  list in place gets `UnsupportedOperationException` (MIGRATION.md section 1).
- The SDK answers repeated reads of the stored venue data from memory until the data changes, and the
  map reads the venue's features once per open, not twice. On the Pixel 9 Pro one `features()` call of
  the GAD venue took about 0.5 s.
- The map asks for no floor-plan tile outside the style's `proximiio:raster:bounds` (the GAD style has
  it since 2026-10-30). Those tiles answered 403 and drew nothing; the first drawn frame waited for them.
- The map asks the API host for up to 20 requests at once, not 5 (Map 6.0.0-beta.34 and later): a first open with
  an empty map cache gets its style, sprite, glyphs and floor-plan tiles sooner. Nothing is drawn
  differently. `adb shell setprop log.tag.ProximiioMapTiming DEBUG` turns on the map library's timing log.
- The journey map is drawn sooner: the map encodes the venue's features in parallel (Map 6.0.0-beta.36).
  On the Pixel 9 Pro the first map in the app process is drawn 2.0–2.4 s after it opens (was 3.0–3.4 s),
  and a later one 1.0–1.1 s after it opens (was 1.4–1.5 s).
- A map opened again draws sooner still: the map encodes the venue's features once per app process, as soon as
  it has them (Map 6.0.0-beta.37); a few MB stay in memory after the map closes. On the Pixel 9 Pro the first
  journey map in the process is drawn 1.5–2.0 s after it opens, a later one 0.7 s after it opens.

#### Added (iOS 1.23.0, 1.24.0)

- `ProximiMapView.prepare(context, sdk)`: installs the route network and reads the venue's features,
  geofences and amenities into memory before the first `ProximiMapView` or `ProximiExploreView` on the
  SDK opens. Optional; see "Preparing the view" (Nagarro: the map starts in 2 to 2.5 s).
- `GadSettings.startZoom` (18) and `startZoomDuration` (2 s). **Visible:** when the journey starts, on
  the first fix and when the position comes back, the journey map shows the visitor at zoom 18 for
  2 s, then follows them at the follow zoom. "Centre on me" in the 2 s ends it. `null` follows at once
  (PM, Monday "Zoom level at start + navigation", 2026-10-29).

#### Added (iOS 1.25.0)

- `GadSettings.groupsStopMarkers` (`true`). **Visible:** journey stop markers that would overlap show as
  one: the active stop when it is in the group, else the first in journey order, with a 16 dp black
  badge at its top-right holding the number of the others in white (RPR design; PM, Monday
  "Clustering", 2026-10-29; Map 6.0.0-beta.32). Only stops on the same floor group; a detour never does.
  A tap on a group zooms in until it splits. The markers hidden by gallery first never group. `false`
  draws every marker.
- `GadSettings.bearingSettlingTime` (1.5 s) and `bearingDeadband` (5°). **Visible:** the heading-up map
  turns more slowly and does not turn for a heading change under 5° (Nagarro: the rotation was too fast,
  2026-10-29). The map library's defaults are 0.9 s and 0°. The heading arrow of the position dot stays
  live.

#### Added (iOS 1.29.0)

- `GadSettings.advancesOnArtworkExit` (`true`). **Visible:** the journey moves to the next stop when the
  visitor leaves the active artwork's geofence, not 2 s after they entered it (Nagarro call, 2026-10-30:
  the next stop comes from the exit event). The audio guide can play while the visitor is at the
  artwork. The visitor leaves on the SDK's `GeofenceEvent.Exited`, after `geofenceExitDelay` (5 s)
  outside it without that event, or at once at a fix in another open artwork's geofence.
  `ArtworkReached` and the stop's `VISITED` come at that moment. While the visitor is at the artwork, the
  card and the route still show it as the next stop. `false` keeps the move `artworkAdvanceDelay` after
  the enter.
- Field log: `artwork geofence arrival: … · next stop at the exit` and `artwork left (<exit event |
  outside for n s | in another artwork>): … · next stop`.

#### Added (iOS 1.31.0)

- `GadSettings.progressCorridorMeters` (3 m). **Visible:** the walked part of the route moves only while the
  position is within this distance of the leg (`RouteFollowRules.progressCorridorMeters`). Before, a visitor a few
  metres beside the path, or cutting a corner, marked the route walked ahead of them (PM, Monday "Route marked as
  walked too far", 2026-10-30). `null` keeps the old behaviour.
- Field log: `artwork reached: … · route to …` and `artwork left (the journey moved on): …`.

#### Changed (iOS 1.23.0 to 1.24.1)

- The screens read the venue's features, geofences and amenities once and keep them in memory; a kind
  is read again only when `venueDataChanges()` names it. The SDK decodes every stored row on each
  `features()` call, and the map library's own read waited behind the screens' reads. A change of the
  amenity catalogue now updates the screens' icons and lists. Field log: `venue data: <n> features read
  in <s>` (also geofences and amenities) and `hosted map: route network <n> paths in <s>`.
- `ProximiMapView` and `ProximiExploreView` keep the route network and the venue data for the next view
  on the same SDK; they no longer stop following `venueDataChanges()` when they close.
- **Visible:** every gallery but the one the visitor is in has a fill on the journey map: the
  destination and the visited galleries as before, every other gallery in the venue style's gallery
  colour (`proximiio-gallery`, #E6E6E6) over its artworks and furniture. The artworks and the
  furniture show only in the visitor's gallery, from zoom 19 (PM, Monday "Artwork + furniture
  polygons", 2026-10-29).
- **Visible:** a curated tour shows the galleries' pills and fills as a personalised journey does; the
  destination is the gallery of the active artwork, unless the visitor is in it (PM, Monday "Gallery
  numbers in gallery navigation", 2026-10-29). A curated tour still routes straight to the artwork.
- **Visible:** a gallery is visited only once the visitor is out of it (PM, Monday "Visited gallery
  visualization", 2026-10-29: "when user exits the gallery").
- **Visible:** a long amenity list under the search button scrolls and fades out at the bottom, above
  the map's buttons, on the journey map and the museum map (PM, Monday "Amenity search when list is
  long", 2026-10-29). A list that fits does not scroll.

#### Changed (iOS 1.25.0 to 1.26.1)

- **Visible:** the galleries' names give way to each other and to the stop markers: of names that
  would overlap, one shows, a visited gallery's first. The destination's name always shows. Zoomed out,
  every name showed over the others (the PM's screenshot, 2026-10-29). The names are in two new layers,
  `gad-gallery-names` and `gad-gallery-destination-name`, above `gad-level-changer`.
- **Visible:** the maps' amenity search lists every amenity with `metadata.in_search` true that has a
  place, also one that is none of the built-in kinds (Women's restroom, Men's restroom, Café, Help
  Desk, Prayer Room, Stairs, Elevator, Museum Shop). Such an amenity shows with its title in the app
  language and its icon from the venue data, in its `search_order`, and the shortcut leads to its
  nearest place. Before, only the built-in kinds showed: "Learning & Engagement", "Single Artist
  Gallery", "Performance Gallery" and "Artwork" did not (PM, 2026-10-29). Without an amenity flagged
  true the shortcuts stay the built-in ones.
- **Visible:** a chip's title stays on one line.
- **Visible:** the journey map puts its camera at the SDK's last position (`Proximiio.lastPosition()`), at
  the start zoom and without animation, and selects that position's floor, before the venue's features
  are on the map. A position older than `GadSettings.trackingLostAfter` is not used. The start zoom's
  move to the visitor has no animation either. Before, on the Pixel 9 Pro, the first fix moved the
  camera from the world view to the visitor, animated, while the map still loaded the venue; the map
  was drawn 2.6 to 2.9 s after that move. Field log: `camera at the last position before the venue`.

#### Changed (iOS 1.27.1, 1.28.0)

- **Visible:** the journey map screen is laid out as the Figma frame 10889:108085 (Nagarro, 2026-10-30:
  the Map / List control and search sat too close to the drag handle; the owner asked for the screen as
  close to Figma as possible):
  - The Map / List control and search are 32 dp below the map card's top edge (were 22 dp), 17 dp below
    the drag handle.
  - The drag handle is 60 × 6 dp at 20 % black with a 2 dp white stroke outside it, its fill 9 dp below
    the card's top edge.
  - The map card is 3 dp below the status bar (was 8 dp), with a 1 dp white stroke outside its edge and
    the design's shadow outside it (blur 50, y −3, 15 % black).
  - The bottom bar is 11.5 dp under the card, 93.5 dp high, and 21 dp into the navigation bar inset.
  - The controls in the card are 21 dp from its sides, with 12 dp between the buttons and the stop card.
  - The stop card is 23 dp above the card's bottom edge, and its instruction line is 18.5 dp high.
- **Visible:** "Add a stop" sets `isPaused` to `true` itself (`onPausedChange(true)`, before
  `JourneyPaused`), and the view does not treat its own write as the host app's pause: the card shows
  the detour. The host app's `false` then does what "Resume your Journey" on the detour's card does: the
  detour ends (on a floor without positioning the map goes back to the visitor's floor first), with no
  event. "Resume your Journey" on the detour's card, and the end of the detour, set it back to `false`.
  "Add a stop" during the host app's own pause keeps the detour after the resume and sets `isPaused` to
  `true` again. Before, the host app's resume after "Add a stop" left the detour, and its card offered
  "Resume your Journey" again (Nagarro, 2026-10-30). A host app that passes `onPausedChange` back as
  `isPaused`, as the docs ask, needs no change.
- **Visible:** the library's texts follow the host app's language while a view is open. The language
  is the first locale of the composition's `LocalConfiguration`: the one the host app gives
  `ProximiMapView`, `ProximiExploreView` or `ProximiMapHost`, or the activity's (the app language,
  `LocaleManager`). "ar" for Arabic, else "en". The texts, the layout direction (right to left in
  Arabic), the journey notification and the error messages of `ProximiMap` follow it; the map labels
  followed it before. Before, a host app that changed the locale only in its composition got the map
  labels in the new language and the texts in the old one (Nagarro, 2026-10-30: the language changed
  wrongly while the app ran).
- Debuggable builds: the debug host of `gad.hostedMap` has "Locale ar/en" (the view's own locale) and
  "App ar/en" (the app language, Android 13 and later), for the UI tests of the Proximi GAD app.

#### Changed (iOS 1.30.1, 1.31.0, 1.31.1)

- **Visible:** with `advancesOnArtworkExit`, entering the active artwork's geofence marks the stop reached
  (`JourneyNavigator.markReached`, Map 6.0.0-beta.37). The card keeps the artwork, without an instruction or a
  distance, and the artwork's marker stays the destination. The route shows the leg to the next stop from the
  visitor (`drawsNextLegWhileReached`). At the exit the stop is visited and that leg is the live leg, routed again
  only when the visitor is off it. `ArtworkReached` and the stop's `VISITED` still come at the exit. At a reached
  artwork the off-route warning of `OFF_ROUTE_PROMPT` is off, there is no gallery ahead, and `StopNearby` measures
  the straight line to it (GAD PM and Nagarro, 2026-10-30).
- **Visible:** a detour or a stop chosen in the list while the visitor is at the artwork makes it visited, with
  `ArtworkReached`. At a reached amenity the route waits for "Resume your Journey", as before.
- A visitor who reached the artwork inside the gallery of the next one gets no second route to that artwork at the
  first fix after the exit (iOS 1.31.1).
- **Visible:** the amenity list under the search button may reach under the Map / List control's column instead
  of sharing a row with it, so the widest chip no longer squeezes it on a narrow screen (iOS 1.30.1).

#### Fixed (iOS 1.23.0)

- Since 1.22.2 the map did not report the venue as drawn after a floor change: the cones of the other
  floors were hidden raster layers, MapLibre does not load the image source of a hidden layer, and an
  unloaded source keeps every frame from counting as fully rendered. The other floors' cones are now
  removed from the map. Only the field log's `map timing` line was affected.

#### Changed (debuggable builds)

- Debuggable builds: the debug host of `gad.hostedMap` shows its `destination` ("destination none",
  test tag `hostedDestination`), for the UI tests of the Proximi GAD app; `gad.hostedDestination`
  takes the place with that title first, as iOS ("Prayer room" also matched "DCT prayer room"). No
  change for the host app.

### [1.22.2] — 2026-10-29

The behaviour of the iOS package 1.22.2, which includes 1.21.1, 1.22.0 and 1.22.1, on SDK 6.0.0-beta.35
and Map 6.0.0-beta.31: the off-route warning on the leg to the current destination, and the building's
cones with the design's metal gradient. No change for the host app's code. There is no Android 1.21.1,
1.22.0 or 1.22.1.

#### Added (iOS 1.22.0 to 1.22.2)

- **Visible:** the journey map, the Explore Museum map and the museum map fill the building's cones
  (polygon features of type `cone`, nine on each floor) as in the Figma kiosk: the design's floor
  colour #FAFAFB, the metal gradient #D4DEE6, #F8FAFC, #E8EEF2, #CBD6DF, #AEBCC9 across the cone at
  32 %, and a white edge inside the outline (PM, Monday "Cone visualization", 2026-10-29). A map style
  fills a polygon with one colour only, so the library draws each cone as an image over the floor
  plan, under the venue style's galleries (`proximiio-gallery`), so a cone that is a gallery keeps the
  gallery's colour. The style's cone outlines (`proximiio-cones`) are #95A6B5 at 48 %, a hairline:
  0.3 dp at zoom 16, 0.6 dp at 19, 1.2 dp at 21.

#### Changed (iOS 1.21.1)

- **Visible:** "Looks like you've left your route" also shows `GadSettings.offRouteMeters` (12 m) off
  the leg to the current destination, where a later leg of the journey passes. The navigator's
  `LeftRoute` measures against every leg still to walk, so a visitor heading to another artwork got
  no warning (PM's log of 2026-10-28, 22:39 UTC: 56 m off the leg). Once per episode, only with
  `OFF_ROUTE_PROMPT`, not while paused, during a detour or on a floor without positioning; the episode
  ends within two thirds of the distance. A curated tour is then routed again from the visitor, and a
  personalised journey is ordered again when another artwork is nearer, as after `LeftRoute`. The
  legs' guidance rules use `GadSettings.offRouteMeters` (`RouteGuidance.isOffRoute`).

#### Fixed

- **Visible:** Explore Museum: a floor or a place the visitor picks while the venue loads stays. The
  first framing showed the lowest floor with a gallery over it. Explore Museum reads the venue's
  features once per load.

### [1.21.0] — 2026-10-29

The behaviour of the iOS package 1.21.0, on SDK 6.0.0-beta.35 and Map 6.0.0-beta.31: every gallery
as a pill with its title, no destination fill in the visitor's gallery, the ride's end floor held
after the lift or stairs view, Map / List slides with the finger. No change for the host app's code,
except a host app that declares the SDK itself (see "Changed").

#### Added (iOS 1.21.0)

- `GadSettings.rideFloorHoldMeters` (20 m). After the lift or stairs view the map shows the floor the
  ride ends on and keeps it until a fix on another floor than the ride's start, or a fix on that floor
  this far from the lift or stairs (PM, Monday "Elevator/Staircase animation", 2026-10-28). "Centre on
  me" and "Follow my floor" end it. The PM drew privacy zones around the lifts and stairs, so the dot
  is hidden during the ride.
- **Visible:** the Map / List selection slides with the finger to the other part, as on the system's
  segmented control (PM, Monday "Native elements", 2026-10-28 evening). A tap still picks the part
  under the finger.
- Field log: on each Explore Museum load, how many galleries are filled on their polygon and how many
  on their geofence ("explore: 26 galleries · 26 filled on their polygon, 0 on their geofence · 41
  gallery polygons in the venue data"; PM, Monday "Explore Museum view: gallery highlighting",
  2026-10-29).

#### Changed (iOS 1.21.0, SDK 6.0.0-beta.35)

- **Visible:** every gallery's POI is a 30 dp pill with its title: red with a white border and white
  text for the gallery the leg leads to, white with a red outline for a visited gallery, white with a
  black outline for the others. The POIs' own icons are hidden, and the gallery the visitor is in has
  no pill. A curated tour shows every pill in the white style. Before, only the destination and the
  visited galleries had a marker, a visited one the amenity icon in a circle (PM, Monday "Gallery
  numbers in gallery navigation", 2026-10-28).
- **Visible:** the gallery the visitor is in has no destination fill: the venue's own gallery colour
  shows, under the artworks and furniture, with the artwork numbers (PM, Monday "Navigation to a
  gallery", 2026-10-28).
- **BREAKING:** the library depends on SDK `6.0.0-beta.35` (was `6.0.0-beta.34`); Map stays
  `6.0.0-beta.31`. A host app that declares the SDK itself moves to the same version. No source or
  binary change. A configuration that scans for iBeacons or Eddystone (not `relayOnly`, which
  `ProximiMap` uses) now gets beacon events and `bleTrilateration` fixes: MIGRATION.md section 1.

### [1.20.1] — 2026-10-29

The behaviour of the iOS package 1.20.1, which includes 1.15.0 to 1.20.0, on SDK 6.0.0-beta.34 and Map
6.0.0-beta.31: one option per prompt, `destination`, `isPaused`, `StopOrderChanged`, "Add a stop", the
off-route card from 12 m, "Rerouting you…", the way back from a floor without positioning, the lift and
stairs animations, galleries on their polygons, amenity kinds by the amenity, map icons at one dp per
pixel, the Explore Museum card with a line to the place, the offline start and the refused token.
There is no Android 1.16 to 1.20.0.

#### Added (iOS 1.15.0, 1.17.0; Nagarro, 2026-10-26 to 2026-10-28)

- One option per prompt: `ProximiMapView.Option.SKIP_PROMPT`, `OFF_ROUTE_PROMPT`,
  `UNCERTAIN_POSITION_PROMPT` and `LEAVE_TOUR_PROMPT`. `PROMPTS` still turns on all four. Without one,
  the view behaves as without prompts for that prompt only. See "Options".
- `ProximiMapView(destination, onDestinationChange)` and `ProximiDestination`: the host app routes
  the visitor to a POI at once, for example from the audio guide. New event
  `ProximiMapEvent.DestinationUnavailable(poiId, reason)`. See "Routing to a place".
- `ProximiMapView(isPaused, onPausedChange)`: the host app pauses and resumes the journey. New event
  `ProximiMapEvent.JourneyPaused` after "Add a stop". See "Pausing the journey".
- `ProximiMapEvent.StopOrderChanged(journey)`: with `PROGRESS`, after a new order of the stops. See
  "Events of ProximiMapView".
- `GadSettings.offRouteWarningDuration` (10 s), `wrongFloorAfter` (10 s) and `galleryFollowZoom` (20).
- A `when` over `ProximiMapEvent` without `else` adds the three new events.

#### Changed (iOS 1.15.0 to 1.20.1)

- **Visible:** during a journey the amenity card has "Add a stop" and "Close". "Add a stop" starts the
  detour at once and takes the map back to the visitor. "Change your route?" is gone (PM, Monday "Add
  stop confirmation", 2026-10-26).
- **Visible:** off the route, "Looks like you've left your route" / "Your next stop is …." /
  "Dismiss" takes the place of the stop card; the bottom sheet "You've left your route" and "Show the
  route from here" are gone. The warning comes before any routing and stays 10 s. A personalised
  journey keeps its leg until another open artwork is nearer; a curated tour is routed again from the
  visitor. A floor the route does not take counts as off the route after 10 s.
- **BREAKING:** `GadSettings.offRouteMeters` is 12 (was 30): the navigator's `leftRouteMeters`, 3
  fixes (PM, Monday "Personalized tour: off-route and re-route behaviour", 2026-10-28).
- **BREAKING:** `GadSettings.followZoom` is 18.8 (was 21; RPR, Monday "Need to determine correct zoom
  levels on-site", 2026-10-28).
- **Visible:** galleries are filled on their polygon in the venue data (`metadata.gallery_id`, else the
  one around the gallery POI); the gallery geofence still decides whether the visitor is in it. The
  journey map knows every gallery with a `gallery_id`, named by its POI, then the other gallery
  outlines (PM, Monday "Explore Museum view: gallery highlighting", 2026-10-26, and "Visited gallery
  visualization", 2026-10-28).
- **Visible:** a gallery is visited when its artworks of the journey are all visited or skipped and at
  least one is visited; being in the gallery no longer counts. A visited gallery is filled over the
  venue's artworks, furniture and inner walls, and its marker is its amenity's icon in the white
  circle with the red ring of a visited artwork, with its title under it (the customer, Monday
  "Visited gallery visualization", 2026-10-28).
- **Visible:** the gallery the leg ends at (gallery first) is a red pill with a white border and the
  gallery's whole title in white, in place of the red label with its first word; it is filled over the
  inner walls too (RPR, Monday "Gallery numbers in gallery navigation", 2026-10-28).
- **Visible:** the stop card's icon: while the leg ends at a gallery, the icon of the gallery POI's
  amenity; while the next stop is on another floor, the lift or stairs of the next level change from
  the visitor's floor (PM, Monday "Stairs&elevator icon disappeared from instructions", 2026-10-27).
- **Visible:** the map icons from the venue data are one dp per pixel, as MapTap and the portal draw
  them (MapLibre GL JS registers an image at pixel ratio 1), so the style's `icon-size` gives the same
  size on the phone and in MapTap: 120 px at 0.2 is 24 dp. Before, an icon was drawn at the screen's
  density, about a third of that. The design's amenity markers and the Explore Museum gallery
  circles take the data icon's pixel size (PM, 2026-10-27).
- **Visible:** the journey map draws the stop numbers, the detour included, over the visitor's dot
  (`drawsAbovePosition`, Map 6.0.0-beta.31; RPR, Monday "Stop markers.", 2026-10-28).
- **Visible:** the top 44 dp of the journey map card do not pan the map; with `BOTTOM_BAR` and
  `onClose` a drag down there is Back (PM, Monday "More space for the pull down functionality",
  2026-10-26).
- Field log: each wristband bind names the band as scanned and the relay's binding ("wristband bind:
  tag <label> · binding <id>", or "· failed: <error>"), so the relay team can look up the band without
  asking the tester (relay-api, 2026-10-28; iOS 1.20.1).
- Field log: the state of each map when it changes, checked every second ("map state journey:
  features … · dropped … · style … · L1 · zoom … · camera ready …", with the style's missing fonts);
  the time of `start()` ("map: ready · … · start 4.92 s") and of each map until it draws the venue
  ("map timing journey: … · drawn 1.80 s, 2.82 s after open()"; `venueDrawing`).
- **Visible:** the journey map's Map / List control is two buttons on glass, 150 × 50 dp with 16 dp
  corners; the selected part is white at 60 % with a 1.5 dp ink outline (PM, Monday "Native
  elements", 2026-10-28). It replaces the Material segmented button of 1.15.0.
- **Visible:** the glass buttons and the search shortcuts have a 1 dp ink outline while pressed, over
  the ripple (PM, Monday "Buttons to have black border when pressed", 2026-10-28). The accessible
  routes button, when on, has the ink outline and no blue fill (RPR, Monday "Accessible routing").
- **Visible:** the search shortcuts have a white haze behind them (RPR, Monday "White blur behind
  amenity list", 2026-10-28).
- **Visible:** the journey map fades out under the controls at the top (110 dp) and over the card at
  the bottom (170 dp; RPR, Monday "Map fade at top & bottom", 2026-10-28).
- **Visible:** the floor on the journey map is a label, not a button (PM, Monday "Current level
  button", 2026-10-28). "Centre on me" follows the visitor's floor.
- **Visible:** "Skip this artwork?" has 12 dp under "Keep it" (was 40; PM, Monday "Skip artwork popup
  too large", 2026-10-28).
- **Visible:** the lift or stairs view plays RPR's animation of a lift or stairs, going up or down,
  looped, in place of the icon in a circle (PM, Monday "Elevator/Staircase animation", 2026-10-27).
  The library depends on `com.airbnb.android:lottie-compose` 6.7.1 (`implementation`); a host app
  that declares another Lottie version gets the higher one.
- **Visible:** the lift or stairs view shows at every ride of the route, within
  `GadSettings.levelChangerReachedMeters` of the lift or stairs, for `levelChangeViewDuration`, once
  per lift or stairs and floors. "Your position is not shown on this level." only on the way to a
  floor without positioning (PM, Monday "Elevator/Staircase animation", 2026-10-28).
- **Visible:** Explore Museum: a picked place's card is over the map, with a line down to the place,
  drawn as a black dot in a ring with its title under it; the map frames the place at 31 % / 75 % of
  the map. A selected amenity is that dot too, not the red marker. The amenities' own icons are not
  drawn on this map (PM, Monday "Explore Museum view: gallery POI view", 2026-10-26 and 2026-10-27).
- **Visible:** Explore Museum: the floor changer opens a column of glass buttons, one per level,
  highest first, the shown level in bold, and a chevron that closes it (PM, Monday "Explore museum:
  Level selector dropdown", 2026-10-28).
- **Visible:** Explore Museum: "Level N" is Regular 24, the card's title Bold 18 and its text Regular
  16, the legend's title SemiBold 14; the lists fade out over 90 dp above the tab bar (was 30). New
  `GadTextStyle.BodyRegular` and `BodySmallSemiBold`.
- **Visible:** on the Explore Museum map a gallery's icon is the data icon on a white circle at 30 %
  with a white border (PM, Monday "Explore museum view: default map view", 2026-10-26).
- **Visible:** a place matches an amenity kind by its amenity, not by its title: the prayer room
  shortcut led to the artwork "Endless Prayers XIII" (PM, Monday "Amenity search & Map legend views",
  2026-10-28). The search shortcuts, the Explore Museum amenities, the legend, the detour icon and the
  card subtitle use it.
- **Visible:** the amenity's `metadata` chooses and orders the search shortcuts (`in_search`,
  `search_order`) and the Explore Museum facilities (`in_facilities`, `facilities_order`). On the GAD
  data of 2026-10-28 only Museum Shop has `in_search` true, so it is the only shortcut. See "Amenity
  lists".
- **Visible:** an Explore Museum space's text is the POI's description, else its category (PM, Monday
  "Explore Museum view: gallery POI view", 2026-10-26).
- **Visible:** an artwork visited out of order moves before the stops still to visit, so the numbers
  in the list and on the map follow the visit order. No `NextStop` is sent for that moment.
- **Visible:** "Rerouting you…" in a white card in the middle of the faded map while the journey is
  routed again for longer than 0.5 s (PM, Monday "Rerouting calculation view", 2026-10-26).
- **Visible:** inside a gallery of a personalised journey the follow zooms to
  `GadSettings.galleryFollowZoom` (20); a camera the visitor moved stays.
- **Visible:** the position dot disappears when the position is lost, and in a privacy zone, instead of
  turning grey (PM, Monday "Privacy zone to have the same position marker as position disappearing",
  2026-10-26).
- **Visible:** the stop card keeps its instruction line while the route is routed again, so the card
  and the buttons above it do not move (RPR, Monday "Accessible routing", 2026-10-28).
- **Visible:** a floor without positioning shows no route, with the destination highlighted. "Resume
  your Journey" there starts the way back: the map stays on that floor, the lift or stairs to the next
  stop's floor nearest the destination is highlighted, and the card reads "NEXT STOP IS LEVEL n" /
  "Head to Level n by lift or stairs". The first new fix ends it (PM, Monday "POIs on floors with no
  positioning", 2026-10-26).
- **Visible:** gallery first (personalised journeys): the artworks' numbers are hidden while the leg
  ends at a gallery, and while the visitor is outside every gallery and the active artwork is in one;
  a detour keeps its marker. The POI of the gallery the visitor is in is not drawn (PM, Monday
  "Navigation to a gallery", 2026-10-26 and 2026-10-27).

#### Changed (SDK 6.0.0-beta.34, Map 6.0.0-beta.31; iOS 1.15.0, 1.16.0, 1.20.0)

- **BREAKING:** the library depends on SDK `6.0.0-beta.34` (was `6.0.0-beta.31`) and Map
  `6.0.0-beta.31` (was `6.0.0-beta.27`). A host app that declares them itself moves to the same
  versions. MIGRATION.md section 1 lists the SDK and Map changes; the host app of `ProximiMapView`
  installs the cached route network when it starts offline (SDK 6.0.0-beta.33).
- **Visible:** `ProximiMap.start()` works without a connection on a phone where the API accepted the
  token before. The route network then comes from the stored features.
- **Visible:** a token the API refused for at least two hours: the SDK deletes the venue data,
  `ProximiMap` closes its screens and `status` is `Failed` with `StartFailed`. The stored journey is
  kept. `start()` starts the same SDK again once the API accepts the token.
- **Visible:** the maps draw the illustrated map of the GAD style (its raster tiles) under the floor
  plan (Map 6.0.0-beta.29; PM, Monday "Illustrated map not visible").
- **Visible:** places, floors and geofences deleted on the server leave the phone within about 15
  minutes (SDK 6.0.0-beta.34).
- `GadSettings.minimumZoom` and `maximumZoom` go to `MapOptions`: the camera keeps to the range in
  every frame the map sets too, not only in the visitor's gestures.

#### Fixed

- **Visible:** in Arabic the counts of the Explore Museum lists ("5 spaces", "3 levels", the works
  and the amenities) are in Arabic. Before, they were in English: the import of the iOS catalog wrote
  them as plain strings beside the English plurals.
- `./gradlew check` passes: lint found two `remember` calls that return `Unit` and two `StateFlow`
  reads in composition. No change for the host app.

### [1.15.0] — 2026-10-28

The behaviour of the iOS package 1.14.0, which includes 1.13.0 and 1.13.1, and `ProximiExploreView` of
iOS 1.15.0, on SDK 6.0.0-beta.31 and Map 6.0.0-beta.27: the Explore Museum map legend and data icons,
the Journey Complete option, zoom limits, the position dot drawn on each fix, the map spinner, no
"Undo skip", the Android glass with the system's pressed state, and the Explore Museum map as a UI
component on the host app's SDK. The other changes of iOS 1.15.0 (the prompt options, `destination`,
SDK 6.0.0-beta.33 and Map 6.0.0-beta.30) come in a later release. There is no Android 1.13 or 1.14.

#### Added (iOS 1.15.0)

- `ProximiExploreView(sdk, modifier, settings)`: the Explore Museum map as a UI component on the host
  app's SDK, without title, Back and background (Nagarro, 2026-10-28: their app uses
  `ProximiMapView`, not `ProximiMap`). See "Explore Museum". `open(Screen.MUSEUM_MAP)` is unchanged.

#### Added (iOS 1.13.0, 1.13.1)

- `ProximiMapView.Option.JOURNEY_COMPLETE`: Journey Complete when the last stop is done. `ALL`
  includes it (Nagarro, Monday "Journey finished view", 2026-10-26).
- `GadSettings.minimumZoom` and `maximumZoom` (default `null`): zoom limits for every map of the
  library.
- `GadSettings.smoothsPosition` (default `false`), `notifiesGeofenceEvents` (default `true`) and
  `mapLoadingTimeout` (default 20 s). See "Settings".
- **Visible:** the Explore Museum map legend. The button left of the tabs opens it (PM, Monday
  "Explore Museum: Map legend missing"). The lists, the cards and the legend use the amenity icons of
  the venue data, the icons the map draws (PM, Monday "Explore Museum: thematic gallery icon"). See
  "Explore Museum".

#### Changed (iOS 1.13.0, 1.13.1)

- **BREAKING:** `ProximiMapView.Option.PROMPTS` no longer shows Journey Complete. A host app that
  passes `PROMPTS` without `ALL` adds `JOURNEY_COMPLETE` to keep it. `ProximiMap` is unchanged.
- **BREAKING:** the position dot is drawn on each fix, not slid toward it (PM, Monday "Visual delay",
  2026-10-23). `smoothsPosition = true` restores the sliding.
- **Visible:** the journey map, the Explore Museum map and the museum map show a spinner in the middle
  until the venue's features are on the map, the map reports an error or `mapLoadingTimeout` passes.
  The journey map also keeps it while the first leg is routed; the stop card shows an arrow there
  (PM, Monday "Spinner on map loading center", 2026-10-26).

#### Changed (iOS 1.14.0)

- **Visible:** the library's glass is the Android glass of the Figma "Glass review: iOS 26, iOS 27
  and Android" (node 16349:60996, 2026-10-24; Nagarro and RPR, 2026-10-26: the app leans on native
  Android components): a frosted surface, white 60 % over the blurred backdrop, with a light shadow,
  without the earlier gradient and white edge. Every `GlassStrength` draws it.
- **Visible:** the buttons are glass: `GhostButton` and the "Go here" and "Close" buttons of the map
  cards are no longer outlined. A selected button or chip has a 1 dp ink outline; a disabled one is
  at 40 %. The system ripple draws the pressed state; the buttons no longer shrink.
- **Visible:** the Map / List toggle of the journey map is the Material 3 segmented button.
- **Visible:** the Explore Museum lists fade out above the tab bar, so the rows do not show through
  its glass.

#### Removed (iOS 1.13.0)

- **Visible:** "Undo skip" in the journey list (PM, Monday "Undo skip removed", 2026-10-23).
  `ProximiMapEvent.SkipUndone` is deprecated and not sent.

#### Fixed

- **Visible:** an Explore Museum list opened after another starts at its top. Before, it kept the
  scroll position of the other list.

### [1.12.0] — 2026-10-24

The behaviour of the iOS package 1.12.0, which includes 1.10.0, 1.11.0, 1.11.1 and 1.11.2, on SDK
6.0.0-beta.31 and Map 6.0.0-beta.27 (as iOS SDK 6.0.0-beta.64 and Map 6.0.0-beta.51): privacy zones,
the Explore Museum map, maps that fade out at their edges, and curated tours that ignore the
artworks further on. There is no Android 1.10 or 1.11.

#### Changed (SDK 6.0.0-beta.31, Map 6.0.0-beta.27)

- **BREAKING:** the library depends on SDK `6.0.0-beta.31` (was `6.0.0-beta.30`) and Map
  `6.0.0-beta.27` (was `6.0.0-beta.26`). The Map requires SDK `6.0.0-beta.31`. A host app that
  declares these artifacts itself moves them to the same versions. The SDK adds
  `BlueiotBindingSignal.PrivacyZone(since)` and `ProximiioDiagnostics.NoPositionReason.PRIVACY_ZONE`,
  the Map `PositionStage.PRIVACY_ZONE`: a `when` over them without `else` adds the case.
- **BREAKING:** new `TrackingHealth.PRIVACY_ZONE`. A `when` over `TrackingHealth` without `else`
  adds the case.
- **Visible:** the binding reads relay-api's `private` (a band silent in a privacy zone) as
  `BlueiotBindingSignal.PrivacyZone(since)`; SDK 6.0.0-beta.30 read it as `Ok`.
- **Visible:** while the SDK is private, the map holds the dot grey at the last fix before the zone,
  and the navigator takes no fix: no off-route, re-route, deviation, passed stop or arrival. In
  `ProximiMapView` this also happens with the SDK option off.

#### Changed (Explore Museum)

- **Visible:** `open(Screen.MUSEUM_MAP)` shows the Explore Museum map of the PM's screens
  (2026-10-23), as iOS 1.11.0 (see "Explore Museum"): "Explore Museum" with the back button,
  "Level N" and a new floor changer, the galleries in the level colour, the Spaces, Highlights and
  Amenities lists and a card for a picked place. It has no position dot, no route, no search and no
  gallery legend. No host app change.
- **Visible:** the journey map and the Explore Museum map fade out over about 28 dp at every edge,
  so the background behind the view shows through (Figma map card; PM 2026-10-23), as iOS 1.11.1.
  The cards and buttons over the map do not fade. Touches on the faded edge still reach the map. No
  host app change. iOS 1.11.1 also centres the spinner of `ProximiMapView` without `BACKGROUND`;
  on Android it was already in the middle.

#### Changed (curated tours)

- **Visible:** a curated tour ignores the artworks further on (PM, Monday "Curated tours: ignore other
  artworks", 2026-10-23), as iOS 1.12.0. Only the next artwork counts as visited; an artwork the
  visitor passes or stays at out of order stays open, and no `ArtworkVisitedOutOfOrder` is sent.
  Personalised journeys are unchanged. Applies to `ProximiMap` and to `ProximiMapView` with
  `PROGRESS`. No host app change.

#### Fixed (Explore Museum)

- The Explore Museum map shows its floor changer once the museum's levels are loaded, as iOS 1.11.2.
  Before, a tap right after the map opened showed an empty menu.

#### Added

- Privacy zones (see "Privacy zones"): `ProximiMap` turns on `withholdsPositionsInPrivacyZones` and
  passes the wristband binding's `private` signal to the SDK (`setPositioningSourcePrivate`). A host
  app with `ProximiMapView` does both on its own SDK.
- **Visible:** `TrackingChanged(PRIVACY_ZONE)` while the visitor is in a privacy zone, instead of
  `LOST_PLACE` or `STOPPED_RESPONDING`.
- Field log: "wristband privacy: …", "privacy zone: private … · zone … · relay …", "privacy zone
  since …" on the binding session line, and "active, <link>, privacy zone" on the state line.

### [1.9.0] — 2026-10-23

The behaviour of the iOS package 1.9.0, which includes 1.8.0, on SDK 6.0.0-beta.30 and Map
6.0.0-beta.26 (as iOS SDK 6.0.0-beta.63 and Map 6.0.0-beta.50). There is no Android 1.8.0.
[MIGRATION.md](MIGRATION.md) lists the SDK and Map changes since SDK 6.0.0-beta.23 and Map
6.0.0-beta.21.

#### Added

- The library is on Maven: `io.proximi.gadkit:proximiio-gadkit` on
  `https://maven.eu.proximi.fi/releases/`, the repository of the SDK and the Map, from version
  1.9.0. A host app no longer needs the git submodule. It adds `includeGroup("io.proximi.gadkit")`
  to that repository and a version to the dependency (see "Adding the library"). The submodule with
  `includeBuild` still works.
- `GadSettings.geofenceExitDelay` (iOS 1.9.0): the time the position stays outside an entered
  geofence or privacy zone before the SDK reports the exit, 5 s by default. `ProximiMap` sets it in
  the SDK it starts. `ProximiMapView` runs on the host app's SDK, which has its own
  `ProximiioConfiguration.geofenceExitDelay` (SDK default 3 s). See "Settings".

#### Changed (iOS 1.8.0)

- **Visible:** the screens follow `Proximiio.venueDataChanges()`. The library no longer downloads
  the venue's features every 300 s and when the app returns to the foreground. The SDK's audit sync
  brings the changes (`ProximiioConfiguration.syncInterval`, 300 s by default).
  `GadSettings.venueDataRefreshInterval` is deprecated and has no effect: a host app that sets it
  gets a deprecation warning and can remove it.
- **Visible:** after a change of features the open journey routes its legs again
  (`JourneyNavigator.routeNetworkChanged()`). A stop whose POI changed takes the new title,
  position, floor and gallery on the open screen (`replace`), not only when the screen closes.
- **Visible:** `ProximiMapView` hands every change of `journey` to the navigator's `update(to)`. A
  stop the host app removes leaves the open screen; the screen no longer starts again and
  `onNavigator` is not called again. The navigator keeps a detour and the steps it has already
  made.

#### Changed (SDK 6.0.0-beta.30, Map 6.0.0-beta.26)

- **BREAKING:** the library depends on SDK `6.0.0-beta.30` (was `6.0.0-beta.28`) and Map
  `6.0.0-beta.26` (was `6.0.0-beta.25`). The Map requires SDK `6.0.0-beta.30`. A host app that
  declares these artifacts itself moves them to the same versions. No source change.
- **Visible:** an entered geofence exits only after the position has stayed outside it for a
  delay (SDK 6.0.0-beta.29). A return within the delay sends no exit and no new enter. The enter
  still arrives at once.
  - `ProximiMap`: 5 s (`GadSettings.geofenceExitDelay`). `ProximiMapView`: the host app's SDK, 3 s
    by default. `ProximiioConfiguration(geofenceExitDelay = 0.0)` gives the previous behaviour.
  - `ProximiMapEvent.GeofenceExited` arrives up to the delay after the visitor leaves.
  - The visit screen shows the gallery name up to the delay longer.
  - With `GadSettings.outOfOrderDwell` above 0, the time in another artwork's geofence counts up to
    the delay longer, so a shorter crossing marks that artwork visited out of order. The default of
    0 does not change.
- **Visible:** SDK 6.0.0-beta.30 changes, as iOS SDK 6.0.0-beta.63. No host app change.
  - The route network leaves out paths, level changers and obstacles with a position that is not
    in degrees, for example in EPSG:3857 metres. `features()` and the map still get them.
  - A level that is not a finite number, or one too large for a floor key, is on no floor and has
    no route.
  - A list page the API cut short no longer loses rows.
  - `journeys()` lists every journey, not only the 100 most recently edited.

### [1.7.0] — 2026-10-22

The behaviour of the iOS package 1.7.0 on newer SDK and Map versions (see
"Differences from the iOS package"). It is the first release since 0.14.0:
the 1.0.0 entries below were never tagged. One entry point, `ProximiMap`, replaces the screens and
services of 0.14.0 (Nagarro, 2026-10-16: "a single exposed wrapper component that encapsulates all
internal UI components and logic"). `ProximiMapView` is the journey map alone on the host app's SDK.
From 1.0.0 a minor or patch version does not break the public API.

#### Added (iOS 1.7.0)

- `ProximiMapView`'s `onNavigator`: the `JourneyNavigator` that draws the journey. The host app
  collects its `events` and sets `onCue` itself. See "The navigator".
- `ProximiJourney.ofJourney(journey, kind)`: a `ProximiJourney` from a map library `Journey`.
- [MIGRATION.md](MIGRATION.md): moving from `ProximiioMap` and an own `JourneyNavigator` on SDK
  6.0.0-beta.23 and Map 6.0.0-beta.21 to `ProximiMapView`.

#### Changed (SDK 6.0.0-beta.28, Map 6.0.0-beta.25)

- **BREAKING:** the library depends on SDK `6.0.0-beta.28` (was `6.0.0-beta.25`) and Map
  `6.0.0-beta.25` (was `6.0.0-beta.21`). A host app that declares these artifacts itself moves them
  to the same versions. No source change. The first start moves the SDK's database to a new schema:
  a test install that goes back to an older SDK clears the app's data first.
- **Visible:** the SDK router connects a lift, staircase or escalator only to the floors in its
  `properties.levels` (iOS 1.4.0). Routes can change: the venue data gives every level changer its
  `levels` and a path to it on each of these floors. No change in the host app.
- **Visible:** a ride over several floors is one level change: one instruction and one floor-change
  marker, from the floor boarded to the floor left (iOS 1.4.0).
- **Visible:** after the relay-api refuses the refresh token, a wristband session the relay-api
  gives no verdict on ends with "session lost", and the visitor scans the wristband again (iOS
  1.4.0).
- **Visible:** the map background is clear, as on iOS (0.15.0): the screen behind the map shows
  until the style's first frame. The map draws into a `TextureView`.
- **Visible:** a map shown again centres on the visitor at the zoom that shows their whole place.
- **Visible:** the open map draws venue data changes at once. See "Venue data changes".
- **Visible:** the map no longer crashes when it loads the organisation's style over the cached one
  (`Calling getLayer when a newer style is loading`), for example on the first start after the
  installation.
- **Visible:** a venue feature with a position in metres, not in degrees, no longer ends the app
  when the map opens or centres on it. The map does not draw, frame or centre on such a feature, and
  logs its id under the logcat tag `ProximiioMap.features`. Every map from 6.0.0-beta.14 to
  6.0.0-beta.23 crashes on such a feature once the SDK has stored it.
- **Visible:** other bad venue data no longer ends the app either. A floor level that is not a
  number reads as a level that does not parse, in the SDK and in the map, and a feature with a
  number too large for a `Double` is stored without its properties. A sync or position pass that fails is logged and skipped. No
  change in the host app.
- **Visible:** `setRouteOptions` keeps the leg to a reached stop and a leg the options do not
  change; a changed amenity icon is drawn again.
- MapLibre requests to `apiBaseUrl` carry `X-Visitor-Id` and `X-Proximiio-SDK` too. See "Privacy".

No change in the host app's code. MIGRATION.md section 1 lists every change.

#### Added (iOS 1.1.0 to 1.6.0)

- `ProximiMapView(sdk, journey, onJourneyChange, modifier, options, settings, routeAccessibility,
  mode, onEvent, onClose)`: the journey map as a UI component on the host app's SDK, with
  `ProximiJourney` and `ProximiMapView.Option` (`BOTTOM_BAR`, `BACKGROUND`, `PROMPTS`, `PROGRESS`,
  `JOURNEY_NOTIFICATION`, `ALL`). See "ProximiMapView". (iOS 1.2.0, 1.3.0)
- `ProximiMapEvent.PositionUncertain(stop)` and `StopPlaceDeleted(stop)`. A `when` over
  `ProximiMapEvent` with `else` keeps compiling. (iOS 1.3.0)
- Venue data changes while the app runs: the features are downloaded every
  `GadSettings.venueDataRefreshInterval` (300 s) in the foreground and when the app returns to the
  foreground; routes, screens and the stored journey follow. See "Venue data changes". One download
  of `GET /v7/geo/features` is about 90 KB compressed. (iOS 1.1.0)
- **Visible:** gallery first in personalised journeys (PM, Monday "Navigation to a gallery"): a leg
  to an artwork in another gallery ends at the gallery's POI, with the gallery filled and a red label
  on the map; the first fix inside the gallery routes the leg to the artwork. See "Gallery first".
  No change in the host app. (iOS 1.5.0, 1.6.0)
- **Visible:** an amenity picked in the menu of the journey map or the museum map gets the red
  marker with its white icon. On the visitor's floor the map shows the visitor and the amenity; on
  another floor it shows the amenity's floor around the amenity. (iOS 1.5.0)
- **Visible:** "AR" and audio badges on the stop card. (iOS 1.5.0)
- `GadSettings.venueDataRefreshInterval` (300 s), `amenityFramingMinimumMeters` (40 m) and
  `galleryFirstMarginMeters` (50 m), at the end of the parameters. (iOS 1.1.0, 1.5.0, 1.6.0)
- `FieldLog.file`, `FieldLog.TIME_STAMP` and `FieldLog.share(context, file)`. (iOS 1.4.2)
- For the Proximi GAD app, behind `@ProximiGadAppApi`: `ProximiMap.sdk`,
  `wristbandBindingStates()` and `postNotification(tag, title, body, group)`. (iOS 1.4.1, 1.4.2)
- Debug extra `gad.hostedMap`. (iOS 1.2.0)

#### Changed (iOS 1.1.0 to 1.6.0)

- **Visible:** the library posts no "next stop nearby" notification. `ProximiMapEvent.StopNearby` is
  unchanged; a host app that wants the notification posts it for the event. (iOS 1.3.0)
- **Visible:** the arrival at an artwork and out of order are checked on every fix, and a geofence
  the SDK counts the visitor inside (`enteredGeofenceIds`) counts as inside. A journey opened inside
  the first artwork's geofence now marks the arrival. (iOS 1.6.0)
- **Visible:** the arrival, out of order, gallery first and "Resume your Journey" change the journey
  one after another. (iOS 1.6.0)
- **Visible:** a lift, staircase or escalator is drawn on the floors in its `properties.levels` only.
  Its own floor is used only when `levels` is missing, empty or unreadable. In the GAD data lift
  9f411e5a and stairs 488d5bd3 (level 0, `levels` [1, 2, 3, 4]) no longer show on level 0. (iOS
  1.4.0)
- **Visible:** the badges also read `metadata.augmented_reality` and `metadata.audio` with the value
  `"enabled"`. (iOS 1.5.0)
- **Visible:** the stop card names the gallery of the next artwork only while the leg ends at that
  gallery. The gallery comes from the artwork's `gallery_id`, not from the gallery outline that holds
  the artwork. The caption names the visitor's gallery ("GALLERY · …") in a curated tour too. (iOS
  1.5.0)
- **Visible:** the stored journey drops a stop whose POI was deleted and moves a stop whose POI
  moved. Journey ready → "Start the Journey" starts the stored journey. (iOS 1.1.0)
- Field log time stamps have the date in UTC: `2026-10-19T12:52:10.123Z` instead of the local
  `14:52:10.123`. The field log no longer writes the SDK's geofence events during a visit. (iOS 1.4.2)
- The library depends on `androidx.lifecycle:lifecycle-process` for the foreground downloads.

#### Changed (iOS 0.15.0)

- **BREAKING:** the library depends on the Proximi.io Android SDK `6.0.0-beta.25` (was
  `6.0.0-beta.24`); the Map stays `6.0.0-beta.21`. A host app that declares the SDK artifacts itself
  moves them to `6.0.0-beta.25`. The SDK's `BlueiotBindingError` has the cases `SwapBandsApart`,
  `SwapAtReception` and `SigningUnavailable(retryAfter)`: a `when` over it without `else` needs
  them. `BlueiotBindingPolicy` has a new parameter `swapNearMeters` after `bindReceptionRequired`:
  a positional `copy` or destructuring of it needs a change.
- **Visible:** every request to `apiBaseUrl` carries `X-Visitor-Id` and `X-Proximiio-SDK`. The host
  app's Data safety form declares the device identifier for App functionality as well as Analytics
  (see "Privacy").
- **Visible:** the wristband errors of a refused swap and of the relay-api's signing outage have
  their own text: "Hold your current wristband next to the new one and scan again.", "Your
  wristband isn't reachable. Please swap it at the reception desk." and "The museum’s server is
  busy. Try again in a moment." (`ProximiMapException.Wristband`, `message`).

#### Changed (iOS 1.0.0)

- **BREAKING:** these are no longer public; `ProximiMap` and `ProximiMapHost` do what they did:

  | 0.14.0 | 1.0.0 |
  |---|---|
  | `WristbandSession(context, configuration, scope)` + `VenueService.start(context, configuration, wristband.binding)` | `ProximiMap(context, configuration, scope)` + `start()` |
  | `venue.sdk` | `ProximiMapEvent` (for example `GeofenceEntered`, `ArtworkReached`). The host app does not use the SDK instance. |
  | `WristbandSession.connect(code)`, `end()`, `state`, `isActive`, `endNotice`, `WristbandCopy.message(error)`, `BindingError` | `connectWristband(code)`, `endVisit()`, `wristband`, `ProximiMapException.Wristband` and its `message` |
  | `WristbandLocationDialogHost(wristband)`, the location request before `VenueService.start`, `AskNotificationPermission(isNeeded)` | `ProximiMapHost` asks. |
  | `MuseumMapScreen`, `VisitScreen`, `JourneyReadyScreen`, `VisitPlanPicker`, `ManageJourneySheet` | `ProximiMapHost(map)` and `open(Screen.MUSEUM_MAP)`, `JOURNEY`, `JOURNEY_READY`, `PLAN_JOURNEY`, `MANAGE_JOURNEY` |
  | `VisitPlan.journey(poiIds, places, galleries)`, `VisitStore`, `VisitMeta`, `venue.places(language)`, `venue.galleries(language)` | `setJourney(JourneyPlan)`, `deleteJourney()`, `journey` |
  | `VisitScreen(onVisitEvent = { VisitEvent })` | `map.events.collect { ProximiMapEvent }` |
  | `CompositionLocalProvider(LocalRouteAccessibility provides …)` | `map.routeAccessibility.value = …` |
  | `GeofenceNotifier(context).run(venue.sdk)` | `GadSettings.postsGeofenceNotifications` (default `true`) |
  | `DebugLaunch.read(activity)` + `DebugLaunch.run(options, venue, places)` | `start()` runs the debug extras in debuggable builds. |
  | `VenueService.settings` | `GadConfiguration.settings` |
  | `VenuePlace`, `Gallery`, `Journey`, `JourneyStop`, `StopState`, `StopKind`, `Coordinate`, `UiText`, `BindingState`, `JourneyKind.of` and the `JourneyKind` rules, `RouteAccessibility.routeOptions`, `PREFERENCES_FILE`, `ACCESSIBLE_ROUTES_KEY` | Internal. |
  | `WristbandPairingFlow.of(wristband, scope)`, `WristbandPairingScreen`, the design system (`Palette`, `GadTextStyle`, `GuggenheimSansDisplay`, the buttons, `glassSurface`, the glass backdrop, `AuroraBox`, `LabeledField`), `BackButton`, `OverlaySheet`, `asHeading`, `DebugLaunch` | Behind `@ProximiGadAppApi`: not for host apps. |

- **BREAKING:** `ProximiMapEvent` has library payloads (`ProximiStop`, `ProximiGeofence`) instead of
  the library's `JourneyStop` and `VenuePlace` and the map library's `JourneyEvent`.
- **BREAKING:** the library depends on the Proximi.io Android SDK `6.0.0-beta.24` (was
  `6.0.0-beta.23`); the Map stays `6.0.0-beta.21`. A host app that declares the SDK artifacts
  itself moves them to `6.0.0-beta.24`. The SDK's `ProximiioConfiguration` has a new parameter
  `eventBatching` before `positioning`: a host app that builds a `ProximiioConfiguration` passes
  `positioning` and the parameters after it by name, and recompiles.
- **Visible:** each geofence enter and exit is sent to `apiBaseUrl` at once, not in the batch every
  60 s. Beacon and privacy-zone events are no longer uploaded; the SDK still delivers them to the
  app. See "Privacy". No change in the host app.
- **Visible:** `ProximiMapHost` asks for location once per process when it is first composed, and
  for notifications once a wristband is connected. Remove the host app's own requests for the
  library.

#### Added (iOS 1.0.0)

- `ProximiMap`: `start()`, `status`, `connectWristband(code)`, `endVisit()`, `wristband`,
  `setJourney(plan)`, `deleteJourney()`, `journey`, `open(screen)`, `close()`, `screen`, `events`,
  `isAtMuseum`, `isLocationDenied`, `routeAccessibility`.
- `ProximiMapHost(map, modifier, content)` presents the screens and sheets; one at a time, the next
  after the previous one has gone.
- Journeys by artwork collection id (`remote_id`) or POI id (`JourneyPlan.artworks`).
- `ProximiMapEvent.GeofenceEntered` and `GeofenceExited` for every geofence, with or without a
  journey.
- `NextStop`, `DetourEnded`, `OffRoute`, `BackOnRoute` and `JourneyFinished` events from the journey
  navigator.
- Manage journey sends `CraftNewJourneyRequested` and, for a curated tour,
  `CuratedTourChangeRequested`.
- `GadSettings.postsGeofenceNotifications` (default `true`), after
  `journeyNotificationMinimumInterval`.
- `isAtMuseum` and `ArrivedAtMuseum`, moved from the Proximi GAD app. A phone fix counts within
  400 m of any place of the venue. The app compared it with the mean of all places, which for the
  two GAD venues 11 km apart is near neither.
- Debug extras `gad.openMap` and `gad.pairWristband`, as the iOS launch arguments `-openMap` and
  `-pairWristband`. `gad.visit` stores the journey before it opens it.

#### Fixed (iOS 1.0.0)

- **Visible:** the position dot no longer stops during the visitor-analytics upload, which ran
  every 60 s for up to the request timeout. No change in the host app.

### [0.14.0] — 2026-10-15

The behaviour of the iOS package 0.14.0.

#### Removed

- **BREAKING:** `VisitScreen` has no `wristband` and no `wristbandConnectionScreen` parameter. Remove
  both arguments: `VisitScreen(venue, journey, onClose, kind, onVisitEvent)`. The screen no longer
  offers "Connect a wristband"; the host app handles an ended wristband session itself
  (`WristbandSession.state`, `endNotice`).
- **BREAKING:** `VenuePlace.welcomeDesk(places)` is removed. It served the route to the Welcome Desk
  of the tracking alert. Remove the call. A host app that needs the desk finds it in
  `venue.places(language)` by its title or `amenityId`.
- **Visible:** the tracking alerts "We've lost your place in the room" and "Your wristband has
  stopped responding", and the "Your wristband is no longer connected" sheet with "Connect a
  wristband" and the route to the Welcome Desk. The host app handles the wristband states
  (PM 2026-10-15). Use `VisitEvent.TrackingChanged` to show your own.
- **Visible:** the level change animation over the map ("Level up", "In the lift"). The map still
  moves to the visitor's floor. No change in the host app.

#### Added

- **Visible:** floors without positioning (see the section): at the lift or stairs to such a floor
  the lift or stairs view shows, then the map of that floor with the rest of the route, on the
  journey map and the museum map. In stage 1 that is GAD level 0. No change in the host app; set
  `GadSettings.levelsWithoutPositioning` to change the floors.
- **BREAKING:** `GadSettings.levelsWithoutPositioning` ([0]), `levelChangerReachedMeters` (5 m),
  `levelChangeViewDuration` (5 s) and `floorWithoutPositioningMaximum` (1800 s). The four parameters
  follow `liftExitFixes`, so a positional call of the constructor gets other values. Pass the
  arguments of `GadSettings` by name.
- **BREAKING:** `VisitEvent.FloorWithoutPositioningEntered(level)` and
  `FloorWithoutPositioningLeft(level)`. A `when` over `VisitEvent` without `else` needs the cases.
- **BREAKING:** `VisitEvent.TrackingChanged(health)` with the public enum `TrackingHealth`
  (`WAITING`, `TRACKING`, `LOST_PLACE` after `GadSettings.trackingLostAfter`, `STOPPED_RESPONDING`
  after `trackingStoppedAfter`). A `when` over `VisitEvent` without `else` needs the case.
- `SmallButton(…, strength = …)`: the glass of the button, `GlassStrength.Light` by default.

#### Changed

- **Visible:** the gallery headers of the journey list show the title of the POI whose `remote_id`
  is the artwork's `metadata.gallery_id` ("G403 Weaving"), not the name of the gallery geofence.
  No change in the host app.
- **Visible:** the stop card, the instruction and the journey notification name the floor where a
  ride in one staircase or lift ends ("Take the stairs to level 4"). The SDK router splits a ride
  into one level change per floor, and the card named the first one ("level 3"). No change in the
  host app.
- **Visible:** lifts, staircases and escalators show on their floor and on every floor in their
  `levels`, on the journey map and the museum map. The route's next one stays red. No change in the
  host app.
- **Visible:** the amenity buttons of the map search use the frosted glass, so their titles are
  readable over the map. No change in the host app.

#### Fixed

- **Visible:** the map's amenity markers (restrooms, café, help desk, prayer room, shop, stairs,
  elevator) are white circles with a dark icon, as in the iOS package. In 0.12.0 the circles were
  black, and the icons were hard to see. No change in the host app.
- **Visible:** an amenity button picks the nearest place in the venue (`place_id`) of the nearest
  one, then prefers the visitor's level. From level 1 of the Guggenheim the café button chose the
  DCT office café, on level 1 but 11 km away, over the Guggenheim café on level 0. No change in the
  host app.
- **Visible:** an artwork with several geofences of the same `remote_id` is reached in any of them.
  Each DCT test artwork shares its `remote_id` with the Guggenheim artwork, and only the first
  geofence counted, so a visitor in the DCT geofence did not reach "DCT Mother/Earth", at the start
  of a journey or out of order. No change in the host app.

### [0.12.0] — 2026-10-15

First release, with the behaviour of the iOS package 0.12.0. The section "Differences from the iOS
package" lists what Android does differently.

#### Added

- `GadConfiguration`, `GadSettings` and `VenueService.start`: the SDK start, the map style cache,
  and every time and distance of the screens.
- `WristbandSession` with `connect(code)` for a host app with its own QR scanner, and
  `VisitScreen(wristbandConnectionScreen = …)` for the host's connection screen.
- `MuseumMapScreen` and `VisitScreen` (the journey map and list), and `VisitEvent` for analytics.
- `JourneyKind`: personalised journeys and curated tours. A curated tour keeps the curators' order.
- `RouteAccessibility` and the accessible routes button on both maps.
- The journey list: gallery headers by `metadata.gallery_id`, else by the gallery outline, else by
  the level; one flat list; artist and AR and audio badges.
- Amenity markers at 30 dp.
- The card names the route's next level change, and the map marks that lift or stairs in red.
  "Change your route?" is a card on the map.
- `GeofenceNotifier`, the "next stop nearby" notification and the ongoing journey notification.
- `FieldLog` and `DebugLaunch` for debuggable builds.
