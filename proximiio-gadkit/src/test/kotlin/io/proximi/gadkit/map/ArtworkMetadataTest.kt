package io.proximi.gadkit.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Port of ProximiioGADKit `ArtworkMetadataTests`. */
class ArtworkMetadataTest {
    private fun place(metadata: Map<String, Any?>): VenuePlace = assertNotNull(
        VenuePlace.from(
            VenueFeature(
                id = "a",
                type = "poi",
                geometry = Geometry("Point", listOf(54.4, 24.5)),
                properties = mapOf("title" to "Untitled (Mirrored Room)", "metadata" to metadata),
                level = 1.0,
            ),
            language = "en",
        ),
    )

    @Test
    fun readsTheGalleryId() {
        assertEquals("e07fe5d7", place(mapOf("artwork_id" to "x", "gallery_id" to "e07fe5d7")).galleryId)
    }

    @Test
    fun readsArtistAndBadges() {
        val place = place(mapOf("artist_name" to "Lucas Samaras", "has_ar_experience" to true, "has_audio" to "true"))
        assertEquals("Lucas Samaras", place.artist)
        assertTrue(place.hasAR)
        assertTrue(place.hasAudio)
    }

    @Test
    fun theArtistCanBeAnI18nObject() {
        val place = place(mapOf("artist_name" to mapOf("en" to "Lucas Samaras", "ar" to "لوكاس ساماراس")))
        assertEquals("Lucas Samaras", place.artist)
    }

    @Test
    fun readsTheEditorKeyForTheAudioBadge() {
        // Tongari-kun 01c4cf17 in the GAD data, 2026-10-15.
        assertTrue(place(mapOf("status" to "draft", "audio" to "enabled")).hasAudio)
    }

    @Test
    fun arFollowsHasArExperienceOnly() {
        // DCT and the operator, 2026-12-02 (Metis K-55).
        assertTrue(place(mapOf("has_ar_experience" to true)).hasAR)
        assertTrue(place(mapOf("has_ar_experience" to "true")).hasAR)
        assertFalse(place(mapOf("has_ar_experience" to false)).hasAR)
        assertFalse(place(mapOf("artwork_id" to "x")).hasAR)
    }

    @Test
    fun theEditorKeyAndTheDerivedKeyGiveNoAr() {
        // Two artworks showed AR while the editor said "disabled" (2026-12-02).
        assertFalse(place(mapOf("augmented_reality" to "enabled", "has_ar_experience" to false)).hasAR)
        assertFalse(place(mapOf("augmented_reality" to "enabled")).hasAR)
        assertFalse(place(mapOf("has_ar" to true)).hasAR)
    }

    @Test
    fun withoutTheKeysThereIsNoArtistAndNoBadge() {
        val place = place(mapOf("artwork_id" to "x", "artist_id" to "y"))
        assertNull(place.artist)
        assertFalse(place.hasAR)
        assertFalse(place.hasAudio)
    }

    @Test
    fun flagValues() {
        assertTrue(VenuePlace.flag(true))
        assertTrue(VenuePlace.flag("TRUE"))
        assertTrue(VenuePlace.flag("Enabled"))
        assertFalse(VenuePlace.flag("disabled"))
        assertTrue(VenuePlace.flag(1))
        assertFalse(VenuePlace.flag(false))
        assertFalse(VenuePlace.flag("yes"))
        assertFalse(VenuePlace.flag(0))
        assertFalse(VenuePlace.flag(null))
    }

    /** A gallery POI is open with `metadata.status` "open", trimmed, in any case (T-2027). */
    @Test
    fun readsTheOpenStatus() {
        assertTrue(place(mapOf("status" to "open")).isOpen)
        assertTrue(place(mapOf("status" to " Open ")).isOpen)
        assertFalse(place(mapOf("status" to "closed")).isOpen)
        assertFalse(place(mapOf("status" to "published")).isOpen)
        assertFalse(place(mapOf("status" to true)).isOpen)
        assertFalse(place(emptyMap()).isOpen)
    }
}
