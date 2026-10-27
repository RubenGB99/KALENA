package com.rubengb.kalena.player

import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

/** «Reproducción continua» switched off: only autoplay's songs still to play leave the queue. */
class AutoplayStillToPlayTest {
    private fun entry(index: Int, auto: Boolean) = QueueEntry(
        index,
        Song(
            id = "s$index", title = "t", artists = listOf(ArtistRef(null, "a")), albumArtist = null, album = null, albumId = null,
            durationMs = 1, trackNumber = null, discNumber = null, year = null, artwork = null, isFavorite = false,
            playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
        ),
        if (auto) PlaybackContext.Autoplay else PlaybackContext(ContextType.ALBUM, "x", "Álbum"),
    )

    @Test fun onlyAutoplayAfterTheOnePlaying() {
        // 0 1 2 from the album, 3 4 5 from autoplay; playing 1.
        val queue = listOf(entry(0, false), entry(1, false), entry(2, false), entry(3, true), entry(4, true), entry(5, true))
        assertEquals(listOf(5, 4, 3), autoplayStillToPlay(queue, current = 1))
    }

    @Test fun anAutoplaySongPlayingStays() {
        val queue = listOf(entry(0, false), entry(1, true), entry(2, true))
        assertEquals(listOf(2), autoplayStillToPlay(queue, current = 1))
    }

    @Test fun shuffledOrderCounts() {
        // Shuffled: plays 4, 0, 3, 1, 2; playing 0. Still to play: 3 (auto), 1, 2 (auto). Already played: 4 (auto).
        val queue = listOf(entry(4, true), entry(0, false), entry(3, true), entry(1, false), entry(2, true))
        assertEquals(listOf(3, 2), autoplayStillToPlay(queue, current = 0))
    }

    @Test fun nothingPlaying() {
        assertEquals(emptyList<Int>(), autoplayStillToPlay(listOf(entry(0, true)), current = -1))
    }
}
