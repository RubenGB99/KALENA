package com.rubengb.kalena.data.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a station says against a song (Jorge, 3-nov: the song's cover in Radio's card). */
class LiveCoverTest {
    @Test
    fun titlesMatchWithoutAccentsCaseOrExtras() {
        assertEquals("delejitos", LiveCover.norm("De Lejitos"))
        assertTrue(LiveCover.same("Canción (feat. Otro)", "cancion"))
        assertTrue(LiveCover.same("Whistle - Remastered 2020", "WHISTLE"))
        assertFalse(LiveCover.same("Whistle", "Wild Ones"))
        assertFalse(LiveCover.same("", ""))
    }

    @Test
    fun anArtistOfTheOnesSaidIsEnough() {
        assertTrue(LiveCover.sameArtist("Omar Courtz", "Jay Wheeler, Omar Courtz"))
        assertTrue(LiveCover.sameArtist("Jay Wheeler", "Jay Wheeler feat. Omar Courtz"))
        assertTrue(LiveCover.sameArtist("Farruko", "Farruko & Greeicy"))
        assertFalse(LiveCover.sameArtist("Aitana", "Jay Wheeler, Omar Courtz"))
        // Short names only count whole.
        assertFalse(LiveCover.sameArtist("Ana", "Mariana Seoane"))
    }

    @Test
    fun aTitleCutShortOrWithAnExtraWordIsClose() {
        assertTrue(LiveCover.closeTitle("Despechá Remix", "Despechá"))
        assertTrue(LiveCover.closeTitle("MONACO", "Monaco Versión Radio"))
        // Too short to tell.
        assertFalse(LiveCover.closeTitle("Tusa", "Tus ojos"))
        assertFalse(LiveCover.closeTitle("Whistle", "Wild Ones"))
    }
}
