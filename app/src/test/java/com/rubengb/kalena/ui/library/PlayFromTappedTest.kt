package com.rubengb.kalena.ui.library

import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

/** Jorge, 23-nov: tapping a song in Canciones sometimes played another one. */
class PlayFromTappedTest {
    private fun song(id: String) = Song(
        id = id, title = id, artists = listOf(ArtistRef("a1", "A")), albumArtist = "A",
        album = "Álbum", albumId = "al1", durationMs = 200_000, trackNumber = 1, discNumber = 1, year = 2024, artwork = null,
        isFavorite = false, playCount = 0, container = "flac", trackGainDb = null, albumGainDb = null, hasLyrics = true,
    )

    @Test fun theTappedSongIsFirstEvenWithPagesNotLoadedBefore() {
        // Two placeholders (pages not loaded) before; the tapped one is at index 3.
        val shown = listOf(null, null, song("x"), song("tapped"), song("next"), null, song("far"))
        assertEquals(listOf("tapped", "next"), shownFrom(3, shown).map { it.id })
    }

    @Test fun theServerRestDoesNotRepeatWhatIsShown() {
        // The server moved by one (a song just played went to the top): «next» comes back again.
        val head = listOf(song("tapped"), song("next"))
        val rest = listOf(song("next"), song("after"), song("tapped"), song("last"))
        assertEquals(listOf("tapped", "next", "after", "last"), joinQueue(head, rest).map { it.id })
    }

    @Test fun neverMoreThanFiveHundred() {
        val head = (1..300).map { song("h$it") }
        val rest = (1..400).map { song("r$it") }
        assertEquals(500, joinQueue(head, rest).size)
        assertEquals(500, shownFrom(0, (1..700).map { song("s$it") }).size)
    }
}
