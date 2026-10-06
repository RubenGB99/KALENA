package com.rubengb.kalena.settings

import com.rubengb.kalena.data.settings.PlaylistSort
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistSortTest {

    private fun song(title: String, artist: String, album: String, track: Int, disc: Int = 1) = Song(
        id = title, title = title, artists = listOf(ArtistRef(id = artist, name = artist)), albumArtist = artist,
        album = album, albumId = album, durationMs = 1, trackNumber = track, discNumber = disc, year = null,
        artwork = null, isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
    )

    // Playlist order: as saved in Jellyfin (the last one was added last).
    private val playlist = listOf(
        song("Morenito", "INNA", "Morenito", 1),
        song("ain't in LA", "ADÉLA", "PRIMA", 2),
        song("Ángel", "Zahara", "Reputación", 1),
        song("Bebé", "ADÉLA", "PRIMA", 1),
    )

    @Test
    fun customKeepsThePlaylistOrder() {
        assertEquals(playlist, PlaylistSort.CUSTOM.apply(playlist))
    }

    @Test
    fun titleIgnoresCaseAndAccents() {
        assertEquals(listOf("ain't in LA", "Ángel", "Bebé", "Morenito"), PlaylistSort.TITLE.apply(playlist).map { it.title })
    }

    @Test
    fun artistThenAlbumThenTrack() {
        assertEquals(listOf("Bebé", "ain't in LA", "Morenito", "Ángel"), PlaylistSort.ARTIST.apply(playlist).map { it.title })
    }

    @Test
    fun albumThenTrack() {
        assertEquals(listOf("Morenito", "Bebé", "ain't in LA", "Ángel"), PlaylistSort.ALBUM.apply(playlist).map { it.title })
    }

    @Test
    fun recentlyAddedFirst() {
        assertEquals(listOf("Bebé", "Ángel", "ain't in LA", "Morenito"), PlaylistSort.RECENT.apply(playlist).map { it.title })
    }
}
