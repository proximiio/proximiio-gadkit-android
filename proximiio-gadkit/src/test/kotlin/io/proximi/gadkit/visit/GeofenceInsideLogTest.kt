package io.proximi.gadkit.visit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The `geofences inside:` line of the field log (Metis T-2034, 1.86.0), as the iOS tests. */
class GeofenceInsideLogTest {
    @Test
    fun theInsideLineListsTheGeofencesByName() {
        val names = mapOf("g105" to "Gallery 105", "a1" to "No.1228 Mesh", "a2" to null)
        assertEquals("geofences inside: 0", GeofenceInsideLog.line(emptySet(), names))
        assertEquals("geofences inside: 2 · Gallery 105 (g105), No.1228 Mesh (a1)", GeofenceInsideLog.line(setOf("a1", "g105"), names))
        // No name in the data, and an id that is not in the data.
        assertEquals("geofences inside: 2 · - (a2), ? (gone)", GeofenceInsideLog.line(setOf("a2", "gone"), names))
    }

    @Test
    fun twoGeofencesWithOneNameAreOrderedById() {
        val names = mapOf("b" to "Gallery", "a" to "Gallery")
        assertEquals("geofences inside: 2 · Gallery (a), Gallery (b)", GeofenceInsideLog.line(setOf("b", "a"), names))
    }

    @Test
    fun theInsideLineIsWrittenOnlyWhenTheSetChanges() {
        val log = GeofenceInsideLog()
        assertEquals("geofences inside: 0", log.lineIfChanged(emptySet(), emptyMap()))
        assertNull(log.lineIfChanged(emptySet(), emptyMap()))
        assertEquals("geofences inside: 1 · A (a)", log.lineIfChanged(setOf("a"), mapOf("a" to "A")))
        assertNull(log.lineIfChanged(setOf("a"), mapOf("a" to "A")))
    }
}
