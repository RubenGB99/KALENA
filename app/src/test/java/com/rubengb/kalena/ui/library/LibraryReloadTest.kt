package com.rubengb.kalena.ui.library

import com.rubengb.kalena.data.sync.LibraryEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Jorge, 27-oct: adding a song to a playlist made the list of songs jump. */
class LibraryReloadTest {
    private val playlists = setOf("aa11bb22cc33dd44ee55ff6600112233")
    private val now = 1_000_000L
    private val long = now - LibraryReload.OWN_PLAYLIST_WINDOW_MS - 1

    private fun changed(added: List<String> = emptyList(), updated: List<String> = emptyList(), removed: List<String> = emptyList()) =
        LibraryEvent.Changed(added, updated, removed)

    @Test
    fun aChangeOfAPlaylistDoesNotReloadTheLists() {
        // Jellyfin writes it with dashes and in capitals: the same playlist.
        assertFalse(LibraryReload.needed(changed(updated = listOf("AA11BB22-CC33-DD44-EE55-FF6600112233")), playlists, long, now))
    }

    @Test
    fun itsEchoesRightAfterAddingFromKalenaDoNotEither() {
        // The song itself or the folder of playlists may come too: just after Kalena changed a playlist.
        assertFalse(LibraryReload.needed(changed(updated = listOf("song1", "folder")), playlists, now - 2_000, now))
    }

    @Test
    fun aRealChangeStillReloads() {
        assertTrue(LibraryReload.needed(changed(updated = listOf("song1")), playlists, long, now))
        // Something added or removed for real, even just after a playlist change.
        assertTrue(LibraryReload.needed(changed(added = listOf("newSong")), playlists, now - 2_000, now))
        assertTrue(LibraryReload.needed(changed(removed = listOf("oldSong")), playlists, now - 2_000, now))
    }

    @Test
    fun nothingSaidNothingDone() {
        assertFalse(LibraryReload.needed(changed(), playlists, long, now))
    }
}
