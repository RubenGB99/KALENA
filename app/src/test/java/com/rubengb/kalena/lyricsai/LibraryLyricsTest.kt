package com.rubengb.kalena.lyricsai

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLyricsTest {
    private val day = 24L * 60 * 60 * 1000
    private val song = 200_000L

    private fun timed(vararg starts: Long, sync: LyricsSync = LyricsSync.LINE) =
        Lyrics(starts.mapIndexed { i, t -> LyricLine("Línea $i", t, emptyList()) }, sync, "LRCLIB")

    private val valid = timed(10_000, 20_000, 30_000, 40_000)
    private val plain = Lyrics(listOf(LyricLine("Mi letra escrita a mano", null, emptyList())), LyricsSync.NONE, "Jellyfin")

    @Test
    fun lyricsAlreadyThereAreNeverOverwritten() {
        // Without times, by lines or word by word: whatever LRCLIB has, nothing is added.
        assertEquals(FillDecision.KEEP, LibraryLyricsRules.decide(plain, valid, song))
        assertEquals(FillDecision.KEEP, LibraryLyricsRules.decide(timed(1_000, 2_000, 3_000), valid, song))
        assertEquals(FillDecision.EXACT, LibraryLyricsRules.decide(timed(1_000, 2_000, 3_000, sync = LyricsSync.WORD), valid, song))
    }

    @Test
    fun onlySongsWithoutLyricsAreFilledAndOnlyWithValidOnes() {
        assertEquals(FillDecision.FILL, LibraryLyricsRules.decide(null, valid, song))
        assertEquals(FillDecision.NOTHING, LibraryLyricsRules.decide(null, null, song))
        // Times past the end of the song: another version of it.
        assertEquals(FillDecision.NOTHING, LibraryLyricsRules.decide(null, timed(10_000, 20_000, 230_000), song))
    }

    @Test
    fun invalidCandidatesAreNotTakenAsASync() {
        assertTrue(LibraryLyricsRules.usable(valid, song))
        assertTrue("unknown length: only the times themselves are checked", LibraryLyricsRules.usable(valid, 0))
        assertFalse("too few lines with times", LibraryLyricsRules.usable(timed(1_000, 2_000), song))
        assertFalse("every line at the same instant", LibraryLyricsRules.usable(timed(0, 0, 0, 0), song))
        assertFalse("no times at all", LibraryLyricsRules.usable(plain, song))
        assertFalse("past the end", LibraryLyricsRules.usable(timed(10_000, 20_000, song + 5_000), song))
        val badCue = Lyrics(
            valid.lines.mapIndexed { i, l -> if (i == 0) l.copy(cues = listOf(LyricCue(0, 5, 12_000, 11_000))) else l },
            LyricsSync.WORD,
            "LRCLIB",
        )
        assertFalse("a word that ends before it starts", LibraryLyricsRules.usable(badCue, song))
    }

    private val data = LibraryLyricsData(
        songs = mapOf(
            "a" to SongLyricsEntry(SongLyricsState.EXACT, 0),
            "b" to SongLyricsEntry(SongLyricsState.FILLED, 0, added = true),
            "c" to SongLyricsEntry(SongLyricsState.AI_PENDING, 0, timed = 30, total = 40, added = true),
            "d" to SongLyricsEntry(SongLyricsState.AI_DONE, 0, added = true),
            "e" to SongLyricsEntry(SongLyricsState.NONE, 0),
            "f" to SongLyricsEntry(SongLyricsState.FILLED, 0, added = true),
            "h" to SongLyricsEntry(SongLyricsState.HAS_LYRICS, 0),
        ),
        // Most played first; "g" is new.
        order = listOf("f", "a", "b", "c", "d", "e", "g", "h"),
    )

    @Test
    fun theAiOnlyGoesThroughTheSongsKalenaFilledMostPlayedFirst() {
        assertEquals(listOf("f", "b"), data.forAi())
        assertEquals(listOf("c"), data.pending())
    }

    @Test
    fun summaryTellsAddedFromUntouched() {
        val s = data.summary()
        assertEquals(8, s.total)
        assertEquals(7, s.checked)
        assertEquals(4, s.added)
        assertEquals(1, s.pending)
        assertEquals(2, s.untouched)
        assertEquals(1, s.without)
    }

    @Test
    fun onlyNewSongsAndOldMissesAreLookedAtAgain() {
        assertTrue(data.needsCheck("g", 0))
        assertFalse("a song with lyrics is never looked at again", data.needsCheck("h", 100 * day))
        assertFalse(data.needsCheck("b", 100 * day))
        assertFalse(data.needsCheck("e", day))
        assertTrue("LRCLIB grows: a month later it is tried again", data.needsCheck("e", 31 * day))
    }
}
