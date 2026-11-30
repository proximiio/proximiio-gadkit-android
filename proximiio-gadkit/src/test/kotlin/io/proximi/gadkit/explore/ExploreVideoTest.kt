package io.proximi.gadkit.explore

import io.proximi.gadkit.Coordinate
import io.proximi.gadkit.GadSettings
import io.proximi.gadkit.map.AmenityKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The "Play video" button of the Explore map and the shorter list panel (iOS 1.77.0). */
class ExploreVideoTest {
    private fun item(kind: ExploreItem.Kind) = ExploreItem(
        id = "poi-102", kind = kind, title = "102", lines = emptyList(), level = 1.0, coordinate = Coordinate(24.54, 54.40),
    )

    @Test
    fun aGalleryCardPassesItsPoiIdWhenTheHostSetsTheAction() {
        assertEquals("poi-102", ExploreVideo.poiId(item(ExploreItem.Kind.Space), hasAction = true))
    }

    @Test
    fun noButtonWithoutTheAction() {
        assertNull(ExploreVideo.poiId(item(ExploreItem.Kind.Space), hasAction = false))
    }

    @Test
    fun noButtonOnAHighlightOrAnAmenity() {
        assertNull(ExploreVideo.poiId(item(ExploreItem.Kind.Highlight), hasAction = true))
        assertNull(ExploreVideo.poiId(item(ExploreItem.Kind.Amenity(AmenityKind.CAFE)), hasAction = true))
    }

    @Test
    fun theTapIsLoggedWithTheTextOfIos() {
        assertEquals("explore: play video · poi poi-102", ExploreVideo.logLine("poi-102"))
    }

    @Test
    fun thePanelsTakeTheFractionOfIos() {
        assertEquals(0.62, GadSettings.STANDARD.exploreListPanelHeightFraction)
        assertEquals(0.62, GadSettings.STANDARD.exploreLegendPanelHeightFraction)
    }
}
