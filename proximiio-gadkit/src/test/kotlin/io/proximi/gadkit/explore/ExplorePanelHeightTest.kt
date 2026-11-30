package io.proximi.gadkit.explore

import kotlin.test.Test
import kotlin.test.assertEquals

/** The Explore panel stays under the open floor changer (iOS 1.78.0). */
class ExplorePanelHeightTest {
    private val mapHeight = 2000f
    private val gap = 36f

    @Test
    fun theClosedFloorChangerLeavesThePanelItsFraction() {
        // A closed changer ends at 250 px; 62 % of the map (1240 px) stays well under it.
        assertEquals(1240f, ExplorePanelHeight.px(mapHeight, 0.62f, floorChangerBottom = 250f, gap = gap))
    }

    @Test
    fun theOpenFloorChangerShrinksThePanel() {
        // An open changer ends at 1100 px: the panel's top stays 36 px under it.
        assertEquals(864f, ExplorePanelHeight.px(mapHeight, 0.62f, floorChangerBottom = 1100f, gap = gap))
    }

    @Test
    fun thePanelNeverGetsANegativeHeight() {
        assertEquals(0f, ExplorePanelHeight.px(mapHeight, 0.62f, floorChangerBottom = 1990f, gap = gap))
    }

    @Test
    fun withoutAFloorChangerThePanelKeepsItsFraction() {
        assertEquals(1240f, ExplorePanelHeight.px(mapHeight, 0.62f, floorChangerBottom = 0f, gap = gap))
    }
}
