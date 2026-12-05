package io.proximi.gadkit.visit

import io.proximi.gadkit.Coordinate

/**
 * Holds the artwork rules of a journey after a gap in the positions (Metis T-2034, 2026-12-05; iOS
 * `PositionGapGate`, 1.87.0).
 *
 * The first position after a gap can lie metres from the visitor: on 2026-12-05 a phone in gallery
 * 105 got no position for 11 s, then one 14.3 m away, and the next positions were back in the
 * gallery. One such position starts the exit timer of the artwork the visitor is at
 * ([io.proximi.gadkit.GadSettings.artworkVisitedSeconds], 2 s).
 *
 * Rule: the first position after more than `gapMillis` without one is unconfirmed, and the artwork
 * rules do not run on it. The next position confirms it when it comes within `gapMillis` and lies
 * within `agreeMeters` of it. A position that does not confirm is the unconfirmed position itself, so
 * the hold ends at the first two positions in a row that agree. There is no time limit.
 *
 * The time is the time the app got the position, as on iOS, not the time of the positioning engine.
 */
internal class PositionGapGate {
    /** What a position did to the gate. */
    sealed interface Outcome {
        /** No gap: the rules run. */
        data object Passed : Outcome

        /** The first position after a gap of [gapMillis], or one that did not confirm: the rules wait. */
        data class Held(val gapMillis: Long) : Outcome

        /** The position confirmed the one before: the rules run again. */
        data object Confirmed : Outcome
    }

    private var lastMillis: Long? = null
    private var unconfirmed: Coordinate? = null

    /** Whether the artwork rules wait for a confirming position. */
    val isHolding: Boolean get() = unconfirmed != null

    /**
     * Takes the position the app got at [timeMillis]. [gapMillis] 0 or less turns the gate off. Pure
     * but for its own state; covered by tests.
     */
    fun take(coordinate: Coordinate, timeMillis: Long, gapMillis: Long, agreeMeters: Double): Outcome {
        val last = lastMillis
        lastMillis = timeMillis
        if (gapMillis <= 0) {
            unconfirmed = null
            return Outcome.Passed
        }
        // The first position of a journey has no position before it to differ from.
        last ?: return Outcome.Passed
        val elapsed = timeMillis - last
        val waiting = unconfirmed
        if (waiting != null) {
            if (elapsed <= gapMillis && waiting.distanceTo(coordinate) <= agreeMeters) {
                unconfirmed = null
                return Outcome.Confirmed
            }
            unconfirmed = coordinate
            return Outcome.Held(elapsed)
        }
        if (elapsed <= gapMillis) return Outcome.Passed
        unconfirmed = coordinate
        return Outcome.Held(elapsed)
    }
}
