package com.rubengb.kalena.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Jorge's video of 25-nov («las esquinas siguen mal», RadioFest and ClassicFest going back into
 * their cards): the picture was clipped rounder than the window round it, so the page showed as a
 * crescent at its corners and the playlist's frame lost its corners.
 */
class TravelCornerTest {
    @Test fun thePictureHasTheWindowsCornerWhileClosed() {
        // Closed round it: the same corner as the window, so nothing of the page shows at its corners.
        assertEquals(30f, standCorner(30f, 70f, 0f), 0.001f)
        // Open: the header's own.
        assertEquals(70f, standCorner(30f, 70f, 1f), 0.001f)
        assertEquals(50f, standCorner(30f, 70f, 0.5f), 0.001f)
    }

    @Test fun inItsCardItKeepsTheCardsCornerUntilTheCardHasFaded() {
        // The card's corner all the way while the window is closed (the card round it whole).
        assertEquals(0f, cornerShare(travel = 0.8f, open = 0f, inItsCard = true), 0f)
        // The header's once the card round it is gone.
        assertEquals(1f, cornerShare(travel = 1f, open = 0.25f, inItsCard = true), 0.001f)
        // Without a card round it, by the journey (as before).
        assertEquals(0.8f, cornerShare(travel = 0.8f, open = 0f, inItsCard = false), 0f)
    }
}
