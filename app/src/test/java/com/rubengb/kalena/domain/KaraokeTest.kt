package com.rubengb.kalena.domain

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricGap
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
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
    fun pausesAreFoundBeforeTheFirstLineAtEmptyLinesAndInKnownSilences() {
        val lyrics = Lyrics(
            listOf(
                LyricLine("Uno", 6_000, emptyList()),
                LyricLine("", 8_000, emptyList()),
                LyricLine("Dos", 14_000, listOf(LyricCue(0, 3, 14_000, 15_000))),
                LyricLine("Tres", 21_000, emptyList()),
                LyricLine("", 22_000, emptyList()),
                LyricLine("Cuatro", 23_000, emptyList()),
            ),
            LyricsSync.WORD,
            "LRC",
        )
        val gaps = lyrics.gaps()
        assertEquals(
            listOf(LyricGap(0, 0, 6_000), LyricGap(2, 8_000, 14_000), LyricGap(3, 15_000, 21_000)),
            gaps,
        )
        assertEquals(gaps[1], Lyrics.gapAt(gaps, 10_000))
        assertEquals(null, Lyrics.gapAt(gaps, 14_500))
        // Line sync gives no word end: no pause is guessed between two lines.
        assertTrue(Lyrics(lyrics.lines.filter { it.text.isNotBlank() }, LyricsSync.LINE, "LRC").gaps().none { it.beforeLine > 0 })
    }

    @Test
    fun estimatedWordsFollowSyllablesAndBreatheAtCommas() {
        assertEquals(2, Lyrics.syllables("canción"))
        assertEquals(1, Lyrics.syllables("tres"))
        assertEquals(1, Lyrics.syllables("mmm"))
        assertEquals(4, Lyrics.syllables("corazones,"))
        val lyrics = Lyrics(
            listOf(LyricLine("a corazones, ya", 0, emptyList()), LyricLine("fin", 10_000, emptyList())),
            LyricsSync.LINE,
            "LRCLIB",
        )
        val (a, corazones, ya) = lyrics.karaokeWords(0)
        // Four syllables take longer than one, whatever the letters.
        assertTrue(corazones.endMs - corazones.startMs > 3 * (a.endMs - a.startMs))
        // A breath after the comma: "ya" does not start right where "corazones," ends.
        assertTrue(ya.startMs - corazones.endMs > 100)
        assertEquals(a.endMs, corazones.startMs)
    }

    @Test
    fun unsyncedLyricsHaveNoKaraoke() {
        val lyrics = Lyrics(listOf(LyricLine("texto", null, emptyList())), LyricsSync.NONE, "Jellyfin")
        assertTrue(lyrics.karaokeWords(0).isEmpty())
    }
}
