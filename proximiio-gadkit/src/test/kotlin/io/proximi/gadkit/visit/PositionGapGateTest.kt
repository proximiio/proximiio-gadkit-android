package io.proximi.gadkit.visit

import io.proximi.gadkit.Coordinate
import io.proximi.gadkit.GadSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/** The gate of the artwork rules after a gap in the positions (Metis T-2034, 1.87.0), as the iOS tests. */
class PositionGapGateTest {
    private val start = 1_796_000_000_000L

    /** A place in gallery 105. */
    private val here = Coordinate(24.5403174, 54.3986033)

    /** [metres] north of [here]. */
    private fun north(metres: Double) = Coordinate(here.latitude + metres / 111_320, here.longitude)

    private fun PositionGapGate.take(coordinate: Coordinate, after: Double, gap: Double = 5.0): PositionGapGate.Outcome =
        take(coordinate, start + (after * 1000).toLong(), (gap * 1000).toLong(), 5.0)

    @Test
    fun positionsOneSecondApartPass() {
        val gate = PositionGapGate()
        assertEquals(PositionGapGate.Outcome.Passed, gate.take(here, after = 0.0))
        assertEquals(PositionGapGate.Outcome.Passed, gate.take(north(20.0), after = 1.0))
        assertEquals(PositionGapGate.Outcome.Passed, gate.take(here, after = 6.0))
        assertFalse(gate.isHolding)
    }

    @Test
    fun theFirstPositionAfterAGapWaitsForTheNext() {
        val gate = PositionGapGate()
        gate.take(here, after = 0.0)
        assertEquals(PositionGapGate.Outcome.Held(11_000), gate.take(north(1.0), after = 11.0))
        assertTrue(gate.isHolding)
        assertEquals(PositionGapGate.Outcome.Confirmed, gate.take(north(2.0), after = 12.0))
        assertFalse(gate.isHolding)
        assertEquals(PositionGapGate.Outcome.Passed, gate.take(north(3.0), after = 13.0))
    }

    /** The field case of 2026-12-05: 11 s without a position, one 14.3 m away, then back. */
    @Test
    fun aPositionThatDoesNotAgreeIsTheUnconfirmedOneItself() {
        val gate = PositionGapGate()
        gate.take(here, after = 0.0)
        assertEquals(PositionGapGate.Outcome.Held(11_000), gate.take(north(14.3), after = 11.0))
        assertEquals(PositionGapGate.Outcome.Held(1_000), gate.take(here, after = 12.0))
        assertTrue(gate.isHolding)
        assertEquals(PositionGapGate.Outcome.Confirmed, gate.take(north(0.5), after = 13.0))
    }

    @Test
    fun aSecondGapKeepsTheHold() {
        val gate = PositionGapGate()
        gate.take(here, after = 0.0)
        gate.take(here, after = 10.0)
        // Near, but too late to confirm.
        assertEquals(PositionGapGate.Outcome.Held(10_000), gate.take(here, after = 20.0))
        assertEquals(PositionGapGate.Outcome.Confirmed, gate.take(here, after = 21.0))
    }

    @Test
    fun zeroSecondsTurnsTheGateOff() {
        val gate = PositionGapGate()
        gate.take(here, after = 0.0, gap = 0.0)
        assertEquals(PositionGapGate.Outcome.Passed, gate.take(north(50.0), after = 60.0, gap = 0.0))
        assertFalse(gate.isHolding)
    }

    @Test
    fun theDefaultsAreFiveSecondsAndFiveMetres() {
        val settings = GadSettings()
        assertEquals(5.seconds, settings.positionGapSeconds)
        assertEquals(5.0, settings.positionGapAgreeMeters, 0.0)
    }
}
