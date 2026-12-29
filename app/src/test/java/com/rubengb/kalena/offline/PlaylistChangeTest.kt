package com.rubengb.kalena.offline

import com.rubengb.kalena.offline.OfflineManager.Companion.playlistChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.19.15: a downloaded playlist follows the playlist, and nothing is deleted by itself. */
class PlaylistChangeTest {
    private fun list(vararg ids: String, excluded: Set<String> = emptySet()) =
        OfflineCollection("p", OfflineCollection.Type.PLAYLIST, "P", songIds = ids.toList(), excluded = excluded)

    @Test fun nothingChanged() = assertNull(playlistChange(list("a", "b"), listOf("a", "b")))

    @Test fun theNewOnesAreAdded() {
        val c = playlistChange(list("a", "b"), listOf("n", "a", "b", "m"))!!
        assertEquals(setOf("n", "m"), c.added)
        assertEquals(listOf("n", "a", "b", "m"), c.songIds)
        assertTrue(c.left.isEmpty())
    }

    @Test fun theOnesTakenOutAreOnlyLetGo() {
        val c = playlistChange(list("a", "b"), listOf("b"))!!
        assertEquals(listOf("a"), c.left)
        assertEquals(listOf("b"), c.songIds)
        assertTrue(c.added.isEmpty())
    }

    @Test fun onlyTheOrder() {
        val c = playlistChange(list("a", "b"), listOf("b", "a"))!!
        assertTrue(c.added.isEmpty() && c.left.isEmpty())
        assertEquals(listOf("b", "a"), c.songIds)
    }

    @Test fun oneDeletedByHandIsNotDownloadedAgain() {
        assertNull(playlistChange(list("a", excluded = setOf("b")), listOf("a", "b")))
        // Out of the playlist and in again later: a new one.
        val out = playlistChange(list("a", excluded = setOf("b")), listOf("a"))!!
        assertTrue(out.excluded.isEmpty())
    }

    @Test fun anEmptyAnswerChangesNothing() = assertNull(playlistChange(list("a"), emptyList()))
}
