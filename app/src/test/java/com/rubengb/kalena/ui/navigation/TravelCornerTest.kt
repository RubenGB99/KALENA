package com.rubengb.kalena.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Jorge's video of 25-nov («las esquinas siguen mal», RadioFest and ClassicFest going back into
 * their cards): the picture was clipped rounder than the window round it, so the page showed as a
 * crescent at its corners and the playlist's frame lost its corners.
 */
class TravelCornerTest {
    @Test fun aFramedPlaylistKeepsTheCardsCorner() = assertEquals(0.06f, travelCorner(0.06f, 0.11f, roundArtist = false, framed = true), 0f)

    @Test fun anAlbumGoesToTheHeaders() = assertEquals(0.11f, travelCorner(0.06f, 0.11f, roundArtist = false, framed = false), 0f)

    @Test fun aRoundArtistStaysRound() = assertEquals(0.5f, travelCorner(0.5f, 0f, roundArtist = true, framed = false), 0f)

    @Test fun thePictureHasTheWindowsCornerWhileClosed() {
        // Closed round it: the same corner as the window, so nothing of the page shows at its corners.
        assertEquals(30f, standCorner(30f, 70f, 0f), 0.001f)
        // Open: the header's own.
        assertEquals(70f, standCorner(30f, 70f, 1f), 0.001f)
        assertEquals(50f, standCorner(30f, 70f, 0.5f), 0.001f)
    }
}
