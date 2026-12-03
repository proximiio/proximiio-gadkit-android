package io.proximi.gadkit.explore

import io.proximi.gadkit.Coordinate
import io.proximi.gadkit.GadSettings
import io.proximi.gadkit.map.AmenityKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The "Play video" button of the Explore map (iOS 1.77.0, the value since 1.80.0) and the shorter list panel (iOS 1.77.0). */
class ExploreVideoTest {
    private fun item(kind: ExploreItem.Kind, remoteId: String? = "e1a3b2a6-2e71-5d0e-b032-6a9ac310727e", isOpen: Boolean = true) = ExploreItem(
        id = "org:poi-105", kind = kind, title = "105 Abstractions", lines = emptyList(), level = 1.0,
        coordinate = Coordinate(24.54, 54.40), remoteId = remoteId, isOpen = isOpen,
    )

    /** Operator, 2026-12-03 (Metis T-2027): only an open gallery has the button. */
    @Test
    fun noButtonOnAGalleryThatIsNotOpen() {
        assertNull(ExploreVideo.video(item(ExploreItem.Kind.Space, isOpen = false), hasAction = true))
    }

    @Test
    fun aGalleryCardPassesTheRemoteIdOfItsPoi() {
        // Operator, 2026-12-02 (Metis T-2006): the gallery's GUID, not its POI id.
        val video = ExploreVideo.video(item(ExploreItem.Kind.Space), hasAction = true)
        assertEquals("e1a3b2a6-2e71-5d0e-b032-6a9ac310727e", video?.galleryRemoteId)
        assertEquals("org:poi-105", video?.poiId)
    }

    @Test
    fun aTemporaryRemoteIdIsPassedAsStored() {
        assertEquals("cone1", ExploreVideo.video(item(ExploreItem.Kind.Space, remoteId = "cone1"), hasAction = true)?.galleryRemoteId)
    }

    @Test
    fun aGalleryWithoutARemoteIdPassesNullAndNeverItsPoiId() {
        for (remoteId in listOf(null, "")) {
            val video = ExploreVideo.video(item(ExploreItem.Kind.Space, remoteId = remoteId), hasAction = true)
            assertNull(video?.galleryRemoteId)
            assertEquals("org:poi-105", video?.poiId)
        }
    }

    @Test
    fun noButtonWithoutTheAction() {
        assertNull(ExploreVideo.video(item(ExploreItem.Kind.Space), hasAction = false))
    }

    @Test
    fun noButtonOnAHighlightOrAnAmenity() {
        assertNull(ExploreVideo.video(item(ExploreItem.Kind.Highlight), hasAction = true))
        assertNull(ExploreVideo.video(item(ExploreItem.Kind.Amenity(AmenityKind.CAFE)), hasAction = true))
    }

    @Test
    fun theTapIsLoggedWithBothValues() {
        assertEquals(
            "explore: play video · remote_id e1a3b2a6-2e71-5d0e-b032-6a9ac310727e · poi org:poi-105",
            ExploreVideo.logLine(ExploreVideo.Video("e1a3b2a6-2e71-5d0e-b032-6a9ac310727e", "org:poi-105")),
        )
        assertEquals("explore: play video · remote_id none · poi org:poi-105", ExploreVideo.logLine(ExploreVideo.Video(null, "org:poi-105")))
    }

    @Test
    fun thePanelsTakeTheFractionOfIos() {
        assertEquals(0.62, GadSettings.STANDARD.exploreListPanelHeightFraction)
        assertEquals(0.62, GadSettings.STANDARD.exploreLegendPanelHeightFraction)
    }
}
