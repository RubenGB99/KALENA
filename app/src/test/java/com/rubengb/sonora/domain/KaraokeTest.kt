package com.rubengb.sonora.domain

import com.rubengb.sonora.domain.model.LyricCue
import com.rubengb.sonora.domain.model.LyricLine
import com.rubengb.sonora.domain.model.Lyrics
import com.rubengb.sonora.domain.model.LyricsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeTest {

    @Test
    fun realWordCuesAreUsedAsIs() {
        val line = LyricLine(
            "Hola mundo",
            startMs = 1_000,
            cues = listOf(LyricCue(0, 4, 1_000, 1_400), LyricCue(5, 10, 1_500, 2_000)),
        )
        val lyrics = Lyrics(listOf(line, LyricLine("Fin", 3_000, emptyList())), LyricsSync.WORD, "Jellyfin")
        val words = lyrics.karaokeWords(0)
        assertEquals(2, words.size)
        assertEquals(1_500L, words[1].startMs)
        assertFalse(lyrics.karaokeIsApproximate)
        assertTrue(words.all { it.endKnown })
        // Half of "Hola" sung at 1 200 ms; between words the fill waits at the end of "Hola".
        assertEquals(2f, Lyrics.sungChars(words, 10, 1_200), 0.01f)
        assertEquals(4f, Lyrics.sungChars(words, 10, 1_450), 0.01f)
        assertEquals(10f, Lyrics.sungChars(words, 10, 2_500), 0.01f)
        assertEquals(0f, Lyrics.sungChars(words, 10, 500), 0.01f)
    }

    @Test
    fun lineSyncIsSpreadOverTheLineAndNeverPastTheNextOne() {
        val lyrics = Lyrics(
            listOf(LyricLine("uno dos tres", 10_000, emptyList()), LyricLine("cuatro", 11_000, emptyList())),
            LyricsSync.LINE,
            "LRCLIB",
        )
        assertTrue(lyrics.karaokeIsApproximate)
        val words = lyrics.karaokeWords(0)
        assertEquals(3, words.size)
        assertEquals(10_000L, words.first().startMs)
        assertTrue("ends before the next line", words.last().endMs <= 11_000L)
        assertTrue(words.zipWithNext().all { (a, b) -> a.endMs <= b.startMs + 1 })
        assertEquals(12f, Lyrics.sungChars(words, 12, 11_000), 0.01f)
        // Estimated timings never count as a held note.
        assertTrue(words.none { it.endKnown })
    }

    @Test
    fun lastWordWithoutEndTimeIsNotTakenAsHeld() {
        val line = LyricLine(
            "Hola mundo",
            startMs = 1_000,
            cues = listOf(LyricCue(0, 4, 1_000, null), LyricCue(5, 10, 1_500, null)),
        )
        val lyrics = Lyrics(listOf(line, LyricLine("Fin", 9_000, emptyList())), LyricsSync.WORD, "LRC")
        val words = lyrics.karaokeWords(0)
        assertTrue("ends where the next word starts", words[0].endKnown)
        assertFalse("runs until the next line: a guess", words[1].endKnown)
    }

    @Test
    fun unsyncedLyricsHaveNoKaraoke() {
        val lyrics = Lyrics(listOf(LyricLine("texto", null, emptyList())), LyricsSync.NONE, "Jellyfin")
        assertTrue(lyrics.karaokeWords(0).isEmpty())
    }
}
