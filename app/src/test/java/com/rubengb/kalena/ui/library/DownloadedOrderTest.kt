package com.rubengb.kalena.ui.library

import com.rubengb.kalena.data.repository.AlbumSort
import com.rubengb.kalena.data.repository.SongSort
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.offline.OfflineCollection
import org.junit.Assert.assertEquals
import org.junit.Test

/** «Descargadas» searched and ordered, in both styles (3.17.0). */
class DownloadedOrderTest {
    private fun s(t: String, by: String, album: String, n: Int, year: Int, ms: Long) = Song(
        id = t, title = t, artists = listOf(ArtistRef("a", by)), albumArtist = by, album = album, albumId = album, durationMs = ms, trackNumber = n, discNumber = 1, year = year,
        artwork = null, isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
    )
    private val songs = listOf(s("Zeta", "Aitana", "Beta", 2, 2020, 100), s("ángel", "Aitana", "Beta", 1, 2020, 300), s("Bola", "Zahara", "Alfa", 1, 2024, 200))
    private fun names(o: SongSort) = downloadedInOrder(songs, o).map { it.title }

    @Test fun songsInOrder() {
        assertEquals(listOf("ángel", "Bola", "Zeta"), names(SongSort.TITLE))
        assertEquals(listOf("Bola", "ángel", "Zeta"), names(SongSort.ALBUM))
        assertEquals(listOf("Bola", "Zeta", "ángel"), names(SongSort.YEAR))
        assertEquals(listOf("ángel", "Bola", "Zeta"), names(SongSort.DURATION))
        // What the phone does not know: as they come, by artist.
        for (o in listOf(SongSort.ARTIST, SongSort.RECENT, SongSort.ADDED, SongSort.PLAYS, SongSort.RANDOM)) assertEquals(songs.map { it.title }, names(o))
    }

    @Test fun searched() {
        assertEquals(listOf("Bola"), songs.filter { it.matches("zaha") }.map { it.title })
        assertEquals(2, songs.count { it.matches("beta") })
        val c = listOf(OfflineCollection("1", OfflineCollection.Type.ALBUM, "Zumo", "Aitana"), OfflineCollection("2", OfflineCollection.Type.ALBUM, "Agua", "Zahara"), OfflineCollection("3", OfflineCollection.Type.PLAYLIST, "Coche", "Aitana"))
        assertEquals(listOf("Agua", "Zumo"), c.found(OfflineCollection.Type.ALBUM, "", AlbumSort.RECENT).map { it.title })
        assertEquals(listOf("Zumo", "Agua"), c.found(OfflineCollection.Type.ALBUM, "", AlbumSort.ARTIST).map { it.title })
        assertEquals(listOf("Zumo"), c.found(OfflineCollection.Type.ALBUM, "aitana", AlbumSort.TITLE).map { it.title })
        assertEquals(emptyList<String>(), c.found(OfflineCollection.Type.PLAYLIST, "aitana", AlbumSort.TITLE).map { it.title })
    }
}
