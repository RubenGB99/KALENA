package com.rubengb.kalena.lyricsai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLyricsTest {
    private val day = 24L * 60 * 60 * 1000

    private val data = LibraryLyricsData(
        songs = mapOf(
            "a" to SongLyricsEntry(SongLyricsState.EXACT, 0),
            "b" to SongLyricsEntry(SongLyricsState.LINES, 0),
            "c" to SongLyricsEntry(SongLyricsState.AI_DONE, 0, timed = 30, total = 40),
            "d" to SongLyricsEntry(SongLyricsState.AI_DONE, 0, timed = 0, total = 40),
            "e" to SongLyricsEntry(SongLyricsState.NONE, 0),
            "f" to SongLyricsEntry(SongLyricsState.LINES, 0),
        ),
        // Most played first; "g" is new.
        order = listOf("f", "a", "b", "c", "d", "e", "g"),
    )

    @Test
    fun summaryCountsWhatEachSongHas() {
        val s = data.summary()
        assertEquals(7, s.total)
        assertEquals(6, s.checked)
        // Word by word: already exact, or the AI placed some lines.
        assertEquals(2, s.exact)
        // By lines: waiting for the AI, or the AI was not sure of any line.
        assertEquals(3, s.lines)
        assertEquals(1, s.without)
    }

    @Test
    fun theAiGoesThroughTheMostPlayedSongsWithLinesFirst() {
        assertEquals(listOf("f", "b"), data.forAi())
    }

    @Test
    fun newSongsAndOldMissesAreLookedAtAgain() {
        assertTrue(data.needsCheck("g", 0))
        assertFalse(data.needsCheck("a", 100 * day))
        assertFalse(data.needsCheck("e", day))
        assertTrue("LRCLIB grows: a month later it is tried again", data.needsCheck("e", 31 * day))
    }
}
