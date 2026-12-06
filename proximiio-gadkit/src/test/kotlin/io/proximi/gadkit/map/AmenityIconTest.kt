package io.proximi.gadkit.map

import io.proximi.sdk.core.model.ProximiioAmenity
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Port of ProximiioGADKit `AmenityIconTests.gadAmenitiesMapToTheirKinds`. The marker size needs
 * Android graphics; the UI tests cover it.
 */
class AmenityIconTest {
    /**
     * A kind takes the icon of its one amenity with a place. Two amenities of a kind (the women's
     * and the men's restroom) leave the bundled glyph; so does an amenity no place uses (the "Cafe"
     * of another category) and one without an icon. iOS `aKindTakesTheIconOfItsOnlyUsedAmenity`.
     */
    @Test
    fun aKindTakesTheIconOfItsOnlyUsedAmenity() {
        val amenities = listOf(
            ProximiioAmenity(id = "a-cafe", title = "Cafe"), ProximiioAmenity(id = "a-cafe-other", title = "Cafe"),
            ProximiioAmenity(id = "a-women", title = "Women's Restroom"), ProximiioAmenity(id = "a-men", title = "Men's Restroom"),
            ProximiioAmenity(id = "a-prayer", title = "Prayer Room"), ProximiioAmenity(id = "a-stairs", title = "Staircase"),
            ProximiioAmenity(id = "a-gallery", title = "Thematic Gallery"),
        )
        val ids = VenueGlyphs.amenityIds(
            amenities,
            used = setOf("a-cafe", "a-women", "a-men", "a-prayer", "a-stairs", "a-gallery"),
            withIcon = setOf("a-cafe", "a-cafe-other", "a-women", "a-men", "a-stairs", "a-gallery"),
        )
        assertEquals(mapOf(AmenityKind.CAFE to "a-cafe", AmenityKind.STAIRS to "a-stairs"), ids)
    }

    /** iOS `aGlyphKeepsItsProportions`. */
    @Test
    fun aGlyphKeepsItsProportions() {
        val box = VenueGlyphs.Box(7f, 7f, 16f, 16f)
        assertEquals(box, VenueGlyphs.aspectFit(120f, 120f, box))
        assertEquals(VenueGlyphs.Box(7f, 11f, 16f, 8f), VenueGlyphs.aspectFit(120f, 60f, box))
        assertEquals(box, VenueGlyphs.aspectFit(0f, 0f, box))
    }

    @Test
    fun gadAmenitiesMapToTheirKinds() {
        val cases = listOf(
            "Women's Restroom" to AmenityKind.RESTROOM,
            "Men's Restroom" to AmenityKind.RESTROOM,
            "Toilet" to AmenityKind.RESTROOM,
            "Cafe" to AmenityKind.CAFE,
            "Restaurant" to AmenityKind.RESTAURANT,
            "Theatre" to AmenityKind.THEATRE,
            "Helpdesk" to AmenityKind.HELP_DESK,
            "Prayer Room" to AmenityKind.PRAYER_ROOM,
            "Staircase" to AmenityKind.STAIRS,
            "Elevator" to AmenityKind.ELEVATOR,
            "Museum Shop" to AmenityKind.MUSEUM_SHOP,
            "Womens restroom visited" to null,
            "Womens restroom distination" to null,
            "Artwork" to null,
            "Gallery" to null,
            "Escalator" to null,
            "Ticketing" to null,
            "Theatre Ticketing" to null,
            "Bag Check" to null,
        )
        for ((title, kind) in cases) assertEquals(kind, AmenityKind.kind("org:id", title), title)
    }

    /**
     * Metis K-67: "Ticketing", "Theatre Ticketing" and "Bag Check" get the map marker, without a kind;
     * artworks, galleries and the visited variants do not.
     */
    @Test
    fun servicesWithoutAKindGetTheMarker() {
        val marked = listOf("Ticketing", "Theatre Ticketing", "Bag Check", "Toilet", "Theatre", "Helpdesk")
        for (title in marked) assertTrue(AmenityKind.hasMarker("org:id", title), title)
        val plain = listOf("Artwork", "Gallery", "Thematic Gallery", "Escalator", "Ticketing visited", "Womens restroom visited")
        for (title in plain) assertFalse(AmenityKind.hasMarker("org:id", title), title)
    }

    /**
     * Metis K-67: an icon uploaded with its marker circle in the image is drawn as it is. The GAD
     * data's glyphs are dark on a transparent background.
     */
    @Test
    fun anIconWithItsOwnCircleIsKnown() {
        val side = 30
        fun icon(pixel: (Int, Int) -> Int) = IntArray(side * side) { pixel(it % side, it / side) }
        fun inCircle(x: Int, y: Int, radius: Double) = Math.hypot(x - side / 2.0 + 0.5, y - side / 2.0 + 0.5) <= radius
        val dark = 0xFF2B2B2B.toInt()
        val glyph = icon { x, y -> if (x in 8..21 && y in 8..21) dark else 0 }
        val circled = icon { x, y ->
            when {
                x in 8..21 && y in 8..21 -> dark
                inCircle(x, y, 14.5) -> 0xFFFFFFFF.toInt()
                else -> 0
            }
        }
        val whiteGlyph = icon { x, y -> if (x in 10..19 && y in 10..19) 0xFFFFFFFF.toInt() else 0 }
        assertFalse(VenueGlyphs.hasOwnBackground(glyph))
        assertTrue(VenueGlyphs.hasOwnBackground(circled))
        assertFalse(VenueGlyphs.hasOwnBackground(whiteGlyph))
        assertFalse(VenueGlyphs.hasOwnBackground(IntArray(0)))
    }

    /**
     * The map markers of the iOS package (`Icon*Marker.svg`): a white circle with a #EEEDED edge
     * and a #2B2B2B glyph. The SVG files name the circle colour `white`; a conversion to a vector
     * drawable made it black (PM 2026-10-15).
     */
    @Test
    fun amenityMarkersAreWhiteCirclesWithDarkGlyphs() {
        val markers = File("src/main/res/drawable").listFiles { file -> file.name.endsWith("_marker.xml") }.orEmpty()
        // One marker per kind: the women's and the men's restroom share one since iOS 1.67.0.
        assertEquals(AmenityKind.entries.size, markers.size)
        for (marker in markers) {
            val text = marker.readText()
            val fills = Regex("android:fillColor=\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.toList()
            assertEquals("#FFFFFFFF", fills.first(), marker.name)
            assertTrue(fills.drop(1).all { it == "#FF2B2B2B" }, marker.name)
            // The design's size: a 30 dp marker and a 16 dp glyph (iOS `everyAmenityIconHasTheDesignsSize`).
            assertTrue(text.contains("android:width=\"30dp\"") && text.contains("android:viewportWidth=\"30\""), marker.name)
            val glyph = File(marker.parentFile, marker.name.replace("_marker.xml", ".xml")).readText()
            assertTrue(glyph.contains("android:width=\"16dp\"") && glyph.contains("android:viewportWidth=\"16\""), marker.name)
        }
    }

    /** PM, 2026-10-27: a map icon is the data icon's pixel size in dp; without an icon 120 × 120, the venue data's icons. */
    @Test
    fun aMapIconTakesTheDataIconsPixelSize() {
        assertEquals(120 to 120, MapStyle.styleIconSize(null, null))
        assertEquals(30 to 30, MapStyle.styleIconSize(30, 30))
        assertEquals(120 to 60, MapStyle.styleIconSize(120, 60))
    }
}
