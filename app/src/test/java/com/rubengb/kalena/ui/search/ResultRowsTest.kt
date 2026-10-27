package com.rubengb.kalena.ui.search

import com.rubengb.kalena.data.repository.SearchResults
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

/** Buscar's results (Inmersivo): «Todo» as Apple's top results, and each kind on its own. */
class ResultRowsTest {
    private fun song(i: Int) = Song(
        id = "s$i", title = "Canción $i", artists = emptyList(), albumArtist = null, album = null, albumId = null,
        durationMs = 0, trackNumber = null, discNumber = null, year = null, artwork = null, isFavorite = false,
        playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
    )
    private fun album(i: Int) = Album("a$i", "Álbum $i", emptyList(), null, null, null, null, false, null)
    private fun artist(i: Int) = Artist("r$i", "Artista $i", null, null, null, false)
    private fun playlist(i: Int) = Playlist("p$i", "Playlist $i", null, null, null)

    private val results = SearchResults(
        "x", songs = (1..8).map(::song), albums = (1..7).map(::album), artists = (1..5).map(::artist), playlists = (1..4).map(::playlist),
    )

    @Test fun everythingAsTopResults() {
        val keys = resultRows(results, ResultKind.ALL).map { it.key }
        assertEquals(
            listOf("rr1", "ss1", "ss2", "ss3", "ss4", "ss5", "aa1", "aa2", "aa3", "aa4", "aa5", "rr2", "rr3", "rr4", "pp1", "pp2", "pp3"),
            keys,
        )
    }

    @Test fun eachKindWhole() {
        assertEquals(8, resultRows(results, ResultKind.SONGS).size)
        assertEquals(7, resultRows(results, ResultKind.ALBUMS).size)
        assertEquals(5, resultRows(results, ResultKind.ARTISTS).size)
        assertEquals(4, resultRows(results, ResultKind.PLAYLISTS).size)
    }
}
