package io.proximi.gadkit.visit

/**
 * The field log line of the geofences the SDK counts the visitor inside (Metis T-2034, 2026-12-05;
 * iOS `GeofenceInsideLog`, 1.86.0):
 *
 *     geofences inside: <n> · <name> (<id>), <name> (<id>), …
 *     geofences inside: 0
 *
 * The list is `Proximiio.enteredGeofenceIds()`, the SDK's own set, not a list kept from the geofence
 * events: a list kept from events holds a geofence whose exit event was not read. The journey map
 * writes the line when it opens and after a geofence event that changed the set. A geofence whose
 * exit waits for `geofenceExitDelay` is still in the set. A geofence that is no longer in the venue
 * data has the name `?`, one without a name `-`.
 */
internal class GeofenceInsideLog {
    /** The set of the line before; `null` before the first line. */
    private var last: Set<String>? = null

    /** The line for [ids] when it differs from the set of the line before, else `null`. */
    fun lineIfChanged(ids: Set<String>, names: Map<String, String?>): String? {
        if (ids == last) return null
        last = ids
        return line(ids, names)
    }

    companion object {
        /**
         * The line for [ids], ordered by name and then by id. [names] holds the name of each geofence
         * of the venue data by id.
         */
        fun line(ids: Set<String>, names: Map<String, String?>): String {
            if (ids.isEmpty()) return "geofences inside: 0"
            val entries = ids
                .map { id -> (if (names.containsKey(id)) names[id] ?: "-" else "?") to id }
                .sortedWith(compareBy<Pair<String, String>>({ it.first }, { it.second }))
                .joinToString(", ") { (name, id) -> "$name ($id)" }
            return "geofences inside: ${ids.size} · $entries"
        }
    }
}
