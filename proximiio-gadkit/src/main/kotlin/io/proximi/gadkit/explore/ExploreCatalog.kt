package io.proximi.gadkit.explore

import io.proximi.gadkit.Coordinate
import io.proximi.gadkit.map.AmenityKind
import io.proximi.gadkit.map.AmenityListing
import io.proximi.gadkit.map.Gallery
import io.proximi.gadkit.map.GalleryDestination
import io.proximi.gadkit.map.StandardTitleOrder
import io.proximi.gadkit.map.VenuePlace
import kotlin.math.roundToLong

/*
 * The lists of the Explore Museum map (Figma "Explore Museum", node 12129:102006; PM screens
 * 2026-10-23), each grouped by level, as iOS `ExploreCatalog`:
 *
 * - Spaces: the galleries. The gallery geofence (`geofence_type` gallery) gives the outline, else the
 *   gallery's polygon feature with the id in `metadata.gallery_id`; the POI with the same `remote_id`
 *   gives the name, the level, the category (its amenity, such as
 *   "Thematic Gallery") and the description (`Gallery.destinations`).
 * - Highlights: the artworks that list the highlight amenity in `included_amenities`.
 * - Amenities: the POIs of an `AmenityKind` other than stairs and lifts.
 * - The map legend: each amenity a museum POI uses, other than artworks. Galleries are the amenities
 *   of the spaces and the amenities named "… Gallery", "… Exhibition" or "Learning …"; the others are
 *   facilities, with "Elevator" and "Stairs" when the venue has lifts or staircases
 *   (`LevelChangerPlace`, features of their own, not POIs). The legend and the spaces show each
 *   amenity's name in the app language; the columns, the glyphs and the symbols follow its
 *   untranslated title (the operator, 2026-12-03, Metis T-2026).
 *
 * The GAD organisation also holds the DCT office. Only the POIs with the `place_id` of the gallery
 * POIs are listed.
 */

/** A row of the Explore Museum lists and the place its card shows. */
internal data class ExploreItem(
    /** The POI's id. */
    val id: String,
    val kind: Kind,
    val title: String,
    /** The lines under the title: a space's category and description; a highlight's artist and gallery. */
    val lines: List<String>,
    val level: Double,
    val coordinate: Coordinate,
    /** A space's outline. */
    val gallery: Gallery? = null,
    /**
     * A space's category: the untranslated title of its POI's amenity, for its symbol. The lines show
     * the amenity's name in the app language.
     */
    val category: String? = null,
    /** The POI's amenity, for its icon in the venue data. */
    val amenityId: String? = null,
    /**
     * A space's gallery id for the host app: its POI's `properties.remote_id` as stored (a GUID, or a
     * temporary value such as `cone1`), `null` when the POI has none or an empty one.
     */
    val remoteId: String? = null,
    /** A space's gallery POI has `metadata.status` "open" ([VenuePlace.isOpen]): its card shows "Play video". */
    val isOpen: Boolean = false,
) {
    sealed interface Kind {
        data object Space : Kind
        data object Highlight : Kind
        data class Amenity(val kind: AmenityKind) : Kind
    }

    /** The symbol of a space's category ([symbol]). */
    enum class Symbol { PALETTE, GRID, STAR, COLUMNS }

    /** The points the map frames for this item: the outline of a space, else the POI. */
    val framedPoints: List<Coordinate> get() = gallery?.ring?.takeIf { it.isNotEmpty() } ?: listOf(coordinate)

    companion object {
        /**
         * The symbol of a space's [category]: a palette for a single-artist gallery, a grid for a
         * thematic one, a star for Learning & Engagement, columns for any other space. Pure; covered
         * by tests.
         */
        fun symbol(category: String?): Symbol {
            val text = category?.lowercase().orEmpty()
            return when {
                "single" in text -> Symbol.PALETTE
                "thematic" in text -> Symbol.GRID
                "learning" in text -> Symbol.STAR
                else -> Symbol.COLUMNS
            }
        }
    }
}

/**
 * An amenity of the map legend: [title] is its name in the app language, [kindTitle] its
 * untranslated title, for the column and the glyph.
 */
internal data class ExploreLegendEntry(val amenityId: String, val title: String, val kindTitle: String = title)

/** The Explore Museum lists of the museum. */
internal data class ExploreCatalog(
    val spaces: List<ExploreItem> = emptyList(),
    val highlights: List<ExploreItem> = emptyList(),
    val amenities: List<ExploreItem> = emptyList(),
    val legendGalleries: List<ExploreLegendEntry> = emptyList(),
    val legendFacilities: List<ExploreLegendEntry> = emptyList(),
) {
    /** The levels with a space, a highlight or an amenity, lowest first. */
    val levels: List<Double> get() = (spaces + amenities + highlights).map { rounded(it.level) }.distinct().sorted()

    /** Every item of the catalogue, for a tap on the map. */
    val all: List<ExploreItem> get() = spaces + highlights + amenities

    /** The space whose outline holds [coordinate] on [level]. */
    fun space(coordinate: Coordinate, level: Double): ExploreItem? = spaces.firstOrNull { it.gallery?.contains(coordinate, level) == true }

    /** The items of one level. */
    data class LevelGroup(val level: Double, val items: List<ExploreItem>)

    companion object {
        /**
         * [categories] maps an amenity id to its untranslated title. [levelChangerTitles] names the
         * venue's kinds of lift and staircase by feature type (`elevator`, `staircase`), in the app's
         * language. [facilities] chooses and orders the Amenities list and the legend's facilities
         * (`in_facilities`, `facilities_order`). [names] maps an amenity id to its name in the app
         * language (`VenueTitles.name`); an amenity without one shows its title. [levelChangerNames]
         * are the venue's names of the lift and staircase kinds in the app language (keys `elevator`,
         * `staircase`); a kind without one shows [levelChangerTitles]. Pure; covered by tests.
         */
        fun of(
            places: List<VenuePlace>,
            destinations: Map<String, GalleryDestination>,
            categories: Map<String, String>,
            levelChangerTitles: Map<String, String> = emptyMap(),
            facilities: AmenityListing = AmenityListing.ALL,
            names: Map<String, String> = emptyMap(),
            levelChangerNames: Map<String, String> = emptyMap(),
        ): ExploreCatalog {
            val byId = LinkedHashMap<String, VenuePlace>().apply { places.forEach { putIfAbsent(it.id, it) } }
            val museum = museumPlaceId(destinations, byId)
            val inMuseum = { place: VenuePlace -> museum == null || place.placeId == museum }

            val spaces = destinations.values.mapNotNull { destination ->
                val poi = byId[destination.placeId]?.takeIf(inMuseum) ?: return@mapNotNull null
                val category = poi.amenityId?.let { categories[it] }
                // The POI's description, else its category in the app language (PM, Monday "Explore
                // Museum view: gallery POI view", 2026-10-26).
                val line = poi.details ?: poi.amenityId?.let { names[it] } ?: category
                ExploreItem(
                    id = poi.id, kind = ExploreItem.Kind.Space, title = destination.gallery.name,
                    lines = listOfNotNull(line), level = poi.level,
                    coordinate = destination.entry, gallery = destination.shown, category = category,
                    amenityId = poi.amenityId, remoteId = poi.remoteId, isOpen = poi.isOpen,
                )
            }.sortedWith(ORDER)

            val galleryNames = buildMap { spaces.forEach { item -> item.gallery?.let { putIfAbsent(it.id, item.title) } } }
            val highlights = places.filter { it.isHighlight && inMuseum(it) }.map { place ->
                ExploreItem(
                    id = place.id, kind = ExploreItem.Kind.Highlight, title = place.title,
                    lines = listOfNotNull(place.artist, place.galleryId?.let { galleryNames[it] }),
                    level = place.level, coordinate = place.coordinate,
                )
            }.sortedWith(ORDER)

            val amenities = places.mapNotNull { place ->
                if (place.isArtwork || !inMuseum(place)) return@mapNotNull null
                val kind = AmenityKind.entries.firstOrNull { it.matches(place) } ?: return@mapNotNull null
                if (kind == AmenityKind.STAIRS || kind == AmenityKind.ELEVATOR || facilities.rank(place.amenityId) == null) return@mapNotNull null
                ExploreItem(place.id, ExploreItem.Kind.Amenity(kind), place.title, listOfNotNull(place.details), place.level, place.coordinate, amenityId = place.amenityId)
            }
                // Level, then the data's order, then title.
                .sortedWith(compareBy<ExploreItem> { it.level }.thenBy { facilities.rank(it.amenityId) ?: 0.0 }.thenBy(StandardTitleOrder) { it.title })

            val galleryAmenities = spaces.mapNotNull { it.amenityId }.toSet()
            val used = places.filter { !it.isArtwork && inMuseum(it) }.mapNotNull { it.amenityId }.toSet()
            val entries = used.mapNotNull { id -> categories[id]?.let { ExploreLegendEntry(id, names[id] ?: it, kindTitle = it) } }
                .sortedWith(LEGEND_ORDER)
            val isGallery = { entry: ExploreLegendEntry -> entry.amenityId in galleryAmenities || GALLERY_TITLE.containsMatchIn(entry.kindTitle) }
            val kindTitles = entries.map { it.kindTitle.lowercase() }.toSet()
            // A lift or staircase entry ranks as the amenity named after its feature type. It shows the
            // venue's name of the kind when the data has one ([levelChangerNames]), else the library's
            // text (T-2026, iOS 1.83.0).
            val changers = listOf("elevator", "staircase").mapNotNull { type ->
                val title = levelChangerTitles[type]?.takeIf { it.lowercase() !in kindTitles } ?: return@mapNotNull null
                facilities.rankOfTitle(type)?.let { ExploreLegendEntry("level-changer-$type", levelChangerNames[type] ?: title, kindTitle = title) to it }
            }
            val ranked = entries.filterNot(isGallery).mapNotNull { entry -> facilities.rank(entry.amenityId)?.let { entry to it } }
            val legendFacilities = (ranked + changers)
                .sortedWith(compareBy<Pair<ExploreLegendEntry, Double>> { it.second }.thenBy(StandardTitleOrder) { it.first.title })
                .map { it.first }

            return ExploreCatalog(spaces, highlights, amenities, entries.filter(isGallery), legendFacilities)
        }

        /** [items] by level, lowest first. Pure; covered by tests. */
        fun byLevel(items: List<ExploreItem>): List<LevelGroup> =
            items.groupBy { rounded(it.level) }.toSortedMap().map { (level, group) -> LevelGroup(level, group) }

        /** The `place_id` most of the gallery POIs share: the museum. A tie goes to the smaller id. */
        private fun museumPlaceId(destinations: Map<String, GalleryDestination>, places: Map<String, VenuePlace>): String? =
            destinations.values.mapNotNull { places[it.placeId]?.placeId }
                .groupingBy { it }.eachCount()
                .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .firstOrNull()?.key

        /** Level, then title. */
        private val ORDER: Comparator<ExploreItem> = compareBy<ExploreItem> { it.level }.thenBy(StandardTitleOrder) { it.title }

        private val LEGEND_ORDER: Comparator<ExploreLegendEntry> = compareBy(StandardTitleOrder) { it.title }

        /** The untranslated title of an amenity the legend counts as a gallery. */
        private val GALLERY_TITLE = Regex("gallery|exhibition|learning", RegexOption.IGNORE_CASE)

        private fun rounded(level: Double): Double = level.roundToLong().toDouble()
    }
}
