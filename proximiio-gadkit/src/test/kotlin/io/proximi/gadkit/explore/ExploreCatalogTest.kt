package io.proximi.gadkit.explore

import io.proximi.gadkit.Coordinate
import io.proximi.gadkit.map.AmenityKind
import io.proximi.gadkit.map.Gallery
import io.proximi.gadkit.map.GalleryDestination
import io.proximi.gadkit.map.VenuePlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Port of guggenheim-ios `ExploreCatalogTests`. */
class ExploreCatalogTest {
    private companion object {
        const val MUSEUM = "museum"
        const val OFFICE = "office"
        const val THEMATIC = "org:thematic"
        const val SINGLE = "org:single"

        fun place(id: String, title: String, level: Double, amenity: String? = null, placeId: String = MUSEUM, details: String? = null) =
            VenuePlace(id = id, title = title, details = details, coordinate = Coordinate(24.54, 54.40), level = level, amenityId = amenity, placeId = placeId)

        fun destination(galleryId: String, name: String, level: Double, poi: String): GalleryDestination {
            val ring = listOf(Coordinate(24.5, 54.4), Coordinate(24.5, 54.41), Coordinate(24.51, 54.41), Coordinate(24.51, 54.4))
            return GalleryDestination(Gallery(galleryId, name, level, ring), entry = Coordinate(24.505, 54.405), placeId = poi)
        }

        val catalog: ExploreCatalog = run {
            val highlight = place("art", "Tongari-kun", level = 1.0).copy(
                isArtwork = true,
                artist = "Yayoi Kusama",
                galleryId = "g202",
                includedAmenityIds = listOf(VenuePlace.HIGHLIGHT_AMENITY_ID),
            )
            val artwork = place("art2", "Untitled", level = 2.0).copy(isArtwork = true)
            val places = listOf(
                place("p303", "G303 Language", level = 3.0, amenity = THEMATIC, details = "Words and signs")
                    .copy(remoteId = "e1a3b2a6-2e71-5d0e-b032-6a9ac310727e"),
                place("p202", "G202 Yayoi Kusama", level = 2.0, amenity = SINGLE),
                highlight, artwork,
                place("cafe", "Café", level = 0.0, amenity = "org:cafe").copy(amenityKind = AmenityKind.CAFE),
                place("lift", "Elevator 1", level = 1.0, amenity = "org:elevator").copy(amenityKind = AmenityKind.ELEVATOR),
                place("dctPrayer", "DCT prayer room", level = 1.0, amenity = "org:prayer", placeId = OFFICE).copy(amenityKind = AmenityKind.PRAYER_ROOM),
            )
            val destinations = mapOf(
                "g303" to destination("g303", "G303 Language", 3.0, "p303"),
                "g202" to destination("g202", "G202 Yayoi Kusama", 2.0, "p202"),
            )
            ExploreCatalog.of(places, destinations, mapOf(THEMATIC to "Thematic Gallery", SINGLE to "Single Artist Gallery"))
        }
    }

    @Test
    fun spacesAreTheGalleriesWithCategoryAndDescription() {
        val spaces = catalog.spaces
        assertEquals(listOf("G202 Yayoi Kusama", "G303 Language"), spaces.map { it.title })
        // The POI's description, else its category (PM, Monday "Explore Museum view: gallery POI view", 2026-10-26).
        assertEquals(listOf(listOf("Single Artist Gallery"), listOf("Words and signs")), spaces.map { it.lines })
        assertEquals("p202", spaces.first().id)
        assertEquals("g202", spaces.first().gallery?.id)
    }

    @Test
    fun aSpaceCarriesTheRemoteIdOfItsPoi() {
        // The gallery GUID for the host app's video (operator, 2026-12-02, Metis T-2006).
        assertEquals(listOf(null, "e1a3b2a6-2e71-5d0e-b032-6a9ac310727e"), catalog.spaces.map { it.remoteId })
        assertEquals(listOf(null), catalog.highlights.map { it.remoteId })
    }

    @Test
    fun highlightsAreTheArtworksWithTheHighlightAmenity() {
        assertEquals(listOf("Tongari-kun"), catalog.highlights.map { it.title })
        assertEquals(listOf("Yayoi Kusama", "G202 Yayoi Kusama"), catalog.highlights.first().lines)
    }

    @Test
    fun amenitiesLeaveOutLiftsArtworksAndOtherBuildings() {
        assertEquals(listOf("cafe"), catalog.amenities.map { it.id })
        assertEquals(ExploreItem.Kind.Amenity(AmenityKind.CAFE), catalog.amenities.first().kind)
    }

    @Test
    fun levelsAndGroupsGoFromTheLowest() {
        assertEquals(listOf(0.0, 1.0, 2.0, 3.0), catalog.levels)
        val groups = ExploreCatalog.byLevel(catalog.spaces + catalog.amenities)
        assertEquals(listOf(0.0, 2.0, 3.0), groups.map { it.level })
        assertEquals(listOf(listOf("cafe"), listOf("p202"), listOf("p303")), groups.map { group -> group.items.map { it.id } })
    }

    @Test
    fun aTapInsideAGalleryFindsItsSpaceOnItsLevel() {
        val inside = Coordinate(24.505, 54.405)
        assertEquals("p303", catalog.space(inside, level = 3.0)?.id)
        assertNull(catalog.space(inside, level = 1.0))
        assertNull(catalog.space(Coordinate(24.6, 54.5), level = 3.0))
    }

    @Test
    fun aSpaceFramesItsOutline() {
        assertEquals(4, catalog.spaces.first().framedPoints.size)
        assertEquals(1, catalog.amenities.first().framedPoints.size)
    }

    @Test
    fun theSymbolFollowsTheCategory() {
        assertEquals(ExploreItem.Symbol.PALETTE, ExploreItem.symbol("Single Artist Gallery"))
        assertEquals(ExploreItem.Symbol.GRID, ExploreItem.symbol("Thematic Gallery"))
        assertEquals(ExploreItem.Symbol.STAR, ExploreItem.symbol("Learning & Engagement"))
        assertEquals(ExploreItem.Symbol.COLUMNS, ExploreItem.symbol(null))
    }

    @Test
    fun theLegendSplitsGalleriesFromFacilitiesAndLeavesOutOtherBuildings() {
        val places = listOf(
            place("p303", "G303 Language", level = 3.0, amenity = THEMATIC),
            place("perf", "Performance hall", level = 1.0, amenity = "org:performance"),
            place("lift", "Elevator 1", level = 1.0, amenity = "org:elevator"),
            place("wc", "Women's Restroom", level = 2.0, amenity = "org:women"),
            place("dctShop", "DCT shop", level = 1.0, amenity = "org:shop", placeId = OFFICE),
            place("art", "Untitled", level = 1.0, amenity = "org:artwork").copy(isArtwork = true),
        )
        val catalog = ExploreCatalog.of(
            places,
            mapOf("g303" to destination("g303", "G303 Language", 3.0, "p303")),
            mapOf(
                THEMATIC to "Thematic Gallery", "org:performance" to "Performance Gallery", "org:elevator" to "Elevator",
                "org:women" to "Women's Restroom", "org:shop" to "Shop", "org:artwork" to "Artwork",
            ),
            levelChangerTitles = mapOf("elevator" to "Elevator", "staircase" to "Stairs"),
        )
        assertEquals(listOf("Performance Gallery", "Thematic Gallery"), catalog.legendGalleries.map { it.title })
        // The POI "Elevator" names the lift already; the staircases add "Stairs".
        assertEquals(listOf("Elevator", "Stairs", "Women's Restroom"), catalog.legendFacilities.map { it.title })
        assertEquals(THEMATIC, catalog.spaces.first().amenityId)
    }

    /**
     * In Arabic the legend and the space line show the amenity names from the data; the columns, the
     * symbols and the lift check follow the English titles. An amenity without a translation shows
     * its English title (the operator, 2026-12-03, Metis T-2026).
     */
    @Test
    fun theLegendShowsTheNamesInTheAppLanguageAndSortsOnTheEnglishTitles() {
        val places = listOf(
            place("p303", "G303 Language", level = 3.0, amenity = THEMATIC),
            place("learn", "Learning studio", level = 1.0, amenity = "org:learning"),
            place("lift", "Elevator 1", level = 1.0, amenity = "org:elevator"),
            place("shop", "Shop", level = 1.0, amenity = "org:shop"),
        )
        val catalog = ExploreCatalog.of(
            places,
            mapOf("g303" to destination("g303", "G303 Language", 3.0, "p303")),
            mapOf(THEMATIC to "Thematic Gallery", "org:learning" to "Learning & Engagement", "org:elevator" to "Elevator", "org:shop" to "Museum Shop"),
            levelChangerTitles = mapOf("elevator" to "Elevator", "staircase" to "Stairs"),
            names = mapOf(THEMATIC to "معرض موضوعي", "org:learning" to "التعلم والمشاركة", "org:elevator" to "مصعد"),
            levelChangerNames = mapOf("staircase" to "الدرج"),
        )
        assertEquals(listOf("التعلم والمشاركة", "معرض موضوعي"), catalog.legendGalleries.map { it.title }.sorted())
        assertEquals(ExploreItem.Symbol.STAR, ExploreItem.symbol(catalog.legendGalleries.first { it.amenityId == "org:learning" }.kindTitle))
        // The amenity "Elevator" names the lift already (its English title is the library's text); the
        // staircases add the venue's name of the kind, "الدرج" (iOS 1.83.0).
        assertEquals(setOf("مصعد", "الدرج", "Museum Shop"), catalog.legendFacilities.map { it.title }.toSet())
        assertEquals("Stairs", catalog.legendFacilities.first { it.amenityId == "level-changer-staircase" }.kindTitle)
        val space = catalog.spaces.single()
        assertEquals(listOf("معرض موضوعي"), space.lines)
        assertEquals(ExploreItem.Symbol.GRID, ExploreItem.symbol(space.category))
    }

    /** A space takes the open status of its gallery POI (T-2027). */
    @Test
    fun aSpaceIsOpenWhenItsGalleryPoiIs() {
        val places = listOf(
            place("p101", "101 Popular Culture", level = 1.0, amenity = THEMATIC).copy(isOpen = true),
            place("p104", "104 Shilpa Gupta", level = 1.0, amenity = SINGLE),
        )
        val catalog = ExploreCatalog.of(
            places,
            mapOf("g101" to destination("g101", "101 Popular Culture", 1.0, "p101"), "g104" to destination("g104", "104 Shilpa Gupta", 1.0, "p104")),
            mapOf(THEMATIC to "Thematic Gallery", SINGLE to "Single Artist Gallery"),
        )
        assertEquals(mapOf("p101" to true, "p104" to false), catalog.spaces.associate { it.id to it.isOpen })
    }
}

/** Port of ProximiioGADKit `ExploreCalloutTests`: where the card of a picked place puts the place. */
class ExploreCalloutTest {
    @Test
    fun thePlaceGoesWhereTheDesignHasItAndIsFramedAroundIt() {
        val (x, y) = ExploreCalloutLayout.target(402f, 874f)
        assertEquals(124.5f, x, 0.01f)
        assertEquals(657f, y, 0.01f)
        val insets = ExploreCalloutLayout.framingInsets(402f, 874f)
        // The padded box is centred on the target.
        assertEquals(x, (insets.left + 402f - insets.right) / 2, 0.01f)
        assertEquals(y, (insets.top + 874f - insets.bottom) / 2, 0.01f)
        kotlin.test.assertTrue(insets.bottom >= 110 && insets.top >= 140)
    }

    @Test
    fun theFrameIsCentredOnThePlace() {
        val ring = listOf(Coordinate(24.0, 54.0), Coordinate(24.002, 54.004))
        val item = ExploreItem(
            id = "p", kind = ExploreItem.Kind.Space, title = "G101", lines = emptyList(), level = 1.0,
            coordinate = Coordinate(24.0005, 54.001), gallery = Gallery("g", "G101", 1.0, ring),
        )
        val points = ExploreCalloutLayout.framedPoints(item)
        assertEquals(24.0005, (points.minOf { it.latitude } + points.maxOf { it.latitude }) / 2, 1e-9)
        assertEquals(54.001, (points.minOf { it.longitude } + points.maxOf { it.longitude }) / 2, 1e-9)
    }
}
