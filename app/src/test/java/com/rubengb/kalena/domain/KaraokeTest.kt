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
    fun aHeldWordKeepsItsLineLitWithTheNextOne() {
        // "more" is held until 19 s while the next line starts at 16 s (as in "Dance No More").
        val lyrics = Lyrics(
            listOf(
                LyricLine("no more", 14_000, listOf(LyricCue(0, 2, 14_000, 14_500), LyricCue(3, 7, 14_500, 19_000))),
                LyricLine("It's feeling", 16_000, listOf(LyricCue(0, 4, 16_000, 16_400), LyricCue(5, 12, 16_400, 17_200))),
                LyricLine("heaven-sent", 20_000, listOf(LyricCue(0, 11, 20_000, 21_000))),
            ),
            LyricsSync.WORD,
            "LyricsPlus",
        )
        val ends = lyrics.sungEnds()
        assertEquals(listOf(19_000L, 17_200L, 21_000L), ends)
        assertEquals(0, Lyrics.heldFrom(ends, lyrics.activeLineIndex(17_000), 17_000))
        assertEquals(1, Lyrics.heldFrom(ends, lyrics.activeLineIndex(19_000), 19_000))
        assertEquals(2, Lyrics.heldFrom(ends, lyrics.activeLineIndex(20_500), 20_500))
        // Line-synced lyrics do not say when a line ends: only the current one is lit.
        val lines = Lyrics(lyrics.lines.map { it.copy(cues = emptyList()) }, LyricsSync.LINE, "LRCLIB")
        assertEquals(1, Lyrics.heldFrom(lines.sungEnds(), 1, 17_000))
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
        assertFalse("its end is a guess", words[1].endKnown)
        // Sung at the pace of the line (500 ms for «Hola»: 125 ms per letter), not until the next line at 9 s.
        assertEquals(1_500L + 5 * 125L, words[1].endMs)
    }

    @Test
    fun jellyfinsMadeUpEndOfTheLastWordIsNotTakenAsReal() {
        // Jellyfin ends the last word where the next line starts when the lyric does not say it.
        val made = LyricLine("Hola mundo", 1_000, listOf(LyricCue(0, 4, 1_000, 1_500), LyricCue(5, 10, 1_500, 9_000)))
        val words = Lyrics(listOf(made, LyricLine("Fin", 9_000, emptyList())), LyricsSync.WORD, "Jellyfin").karaokeWords(0)
        assertFalse("its end is a guess", words[1].endKnown)
        assertEquals(1_500L + 5 * 125L, words[1].endMs)
        // A real end written in the lyric (anything but the next line's start) is kept.
        val real = LyricLine("Hola mundo", 1_000, listOf(LyricCue(0, 4, 1_000, 1_500), LyricCue(5, 10, 1_500, 4_200)))
        val kept = Lyrics(listOf(real, LyricLine("Fin", 9_000, emptyList())), LyricsSync.WORD, "Jellyfin").karaokeWords(0)
        assertTrue(kept[1].endKnown)
        assertEquals(4_200L, kept[1].endMs)
    }

    @Test
    fun lastWordIsNeverStretchedOverAPauseNorPastTheNextLine() {
        // A slow line (0,5 s per letter): the long last word would take 7 s at that pace.
        val cues = listOf(LyricCue(0, 3, 1_000, null), LyricCue(4, 18, 2_500, null))
        val slow = Lyrics(listOf(LyricLine("muy largaaaaaaaaaa", 1_000, cues), LyricLine("Fin", 30_000, emptyList())), LyricsSync.WORD, "LRC")
        assertEquals("at most 1,2 s", 2_500L + 1_200L, slow.karaokeWords(0)[1].endMs)
        val soon = Lyrics(listOf(LyricLine("muy largaaaaaaaaaa", 1_000, cues), LyricLine("Fin", 2_900, emptyList())), LyricsSync.WORD, "LRC")
        assertEquals("never past the next line", 2_900L, soon.karaokeWords(0)[1].endMs)
        val alone = Lyrics(listOf(LyricLine("Hola", 1_000, listOf(LyricCue(0, 4, 1_000, null))), LyricLine("Fin", 9_000, emptyList())), LyricsSync.WORD, "LRC")
        assertEquals("one word: 80 ms per letter, at least 0,25 s", 1_000L + 320L, alone.karaokeWords(0)[0].endMs)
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

    @Test
    fun backgroundVocalsShowWithoutParentheses() {
        val words = listOf(
            com.rubengb.kalena.domain.model.KaraokeWord(1, 3, 1000, 1200),
            com.rubengb.kalena.domain.model.KaraokeWord(4, 11, 1200, 1500),
            com.rubengb.kalena.domain.model.KaraokeWord(12, 18, 1500, 1800),
        )
        val (text, moved) = Lyrics.unwrapBackground("(Mi próximo error)", words)
        assertEquals("Mi próximo error", text)
        assertEquals(listOf(0 to 2, 3 to 10, 11 to 16), moved.map { it.startChar to it.endChar })
        assertEquals("Mi", text.substring(moved[0].startChar, moved[0].endChar))
        assertEquals("error", text.substring(moved[2].startChar, moved[2].endChar))
        // Not wholly in parentheses: left as it is.
        assertEquals("ooh (yeah)", Lyrics.unwrapBackground("ooh (yeah)", emptyList()).first)
    }

    @Test
    fun thePreviewShowsTheLineBeingSung() {
        // Jorge's Housewife (8-dic): «You you you» is timed at 42 s while the long line before is
        // sung until 47 s; its words start at 48 s. The preview kept «You you you», unlit.
        val lyrics = Lyrics(
            listOf(
                LyricLine("You could be the one", 39_000, listOf(LyricCue(0, 3, 39_000, 40_000), LyricCue(4, 19, 40_000, 47_000))),
                LyricLine("You you you", 42_000, listOf(LyricCue(0, 3, 48_000, 48_400), LyricCue(4, 11, 48_400, 49_000))),
                LyricLine("Acres of open stars", 50_000, listOf(LyricCue(0, 19, 50_000, 52_000))),
            ),
            LyricsSync.WORD,
            "lrc.red",
        )
        assertEquals(0, lyrics.previewLineIndex(44_000))
        assertEquals(1, lyrics.previewLineIndex(47_500))
        assertEquals(1, lyrics.previewLineIndex(48_200))
        assertEquals(2, lyrics.previewLineIndex(50_500))
        // Only by lines, three seconds apart: as always, the last one started.
        assertEquals(1, lyrics.copy(sync = LyricsSync.LINE).previewLineIndex(44_000))
    }

    @Test
    fun thePreviewKeepsTheLineWhoseEndJellyfinLost() {
        // Rubén's Housewife (24-dic), as Jellyfin gives it: the backing line 10 ms after its line and
        // the last word «ending» when the next line starts, before it even begins. (Times as measured.)
        val lyrics = Lyrics(
            listOf(
                LyricLine("uno dos", 36_970, listOf(LyricCue(0, 3, 36_970, 40_665), LyricCue(4, 7, 40_665, 42_580))),
                LyricLine("tres cuatro cinco", 42_580, listOf(LyricCue(0, 4, 42_580, 45_610), LyricCue(5, 11, 45_610, 47_860), LyricCue(12, 17, 47_860, 42_590))),
                LyricLine("seis siete", 42_590, listOf(LyricCue(0, 4, 49_740, 50_260), LyricCue(5, 10, 50_260, 51_370))),
                LyricLine("ocho", 51_370, listOf(LyricCue(0, 4, 51_370, 52_000))),
            ),
            LyricsSync.WORD, "Jellyfin",
        )
        for (t in 42_580L..47_900L step 20) assertEquals("at $t", 1, lyrics.previewLineIndex(t))
        assertEquals(2, lyrics.previewLineIndex(49_800))
        assertEquals(3, lyrics.previewLineIndex(51_400))
        // Never back: once on a line, not on one before it.
        var last = -1
        for (t in 36_000L..52_000L step 10) { val i = lyrics.previewLineIndex(t); org.junit.Assert.assertTrue("at $t", i >= last); last = i }
    }

    @Test
    fun twoLinesStartingTogetherBothShow() {
        fun of(sync: LyricsSync) = Lyrics(
            listOf(LyricLine("una frase bastante larga que cantan los dos", 10_000, emptyList()), LyricLine("oh oh", 10_010, emptyList()), LyricLine("fin", 20_000, emptyList())), sync, "LRC",
        )
        val l = of(LyricsSync.LINE)
        assertEquals(0, l.previewLineIndex(10_500)); assertEquals(0, l.previewLineIndex(12_000)); assertEquals(1, l.previewLineIndex(19_000)); assertEquals(2, l.previewLineIndex(20_000))
    }

    @Test
    fun noDotsOverALongLineWithAShortBackingOne() {
        val l = Lyrics(
            listOf(
                LyricLine("una muy larga", 10_000, listOf(LyricCue(0, 3, 10_000, 14_000), LyricCue(4, 13, 14_000, 18_000))),
                LyricLine("oh oh", 10_010, listOf(LyricCue(0, 2, 10_010, 11_000), LyricCue(3, 5, 11_000, 12_000))),
                LyricLine("sigue aquí", 23_000, listOf(LyricCue(0, 5, 23_000, 24_000), LyricCue(6, 10, 24_000, 25_000))),
            ), LyricsSync.WORD, "x",
        )
        assertEquals(18_000L, l.gaps().last().startMs)
        assertEquals(0, l.previewLineIndex(15_000))
        // The whole lyrics light both voices: there the last one timed leads.
        assertEquals(1, l.leadLineIndex(11_500))
    }

    /**
     * Every line of real lyrics (not in the repository: KALENA_LYRICS, a folder of .ttml), as they
     * come and as Jellyfin gives them back (the backing vocals as lines, the last word's end lost;
     * only by lines): none is ever left out of the preview, nor goes back to one before.
     */
    @Test
    fun noLineOfRealLyricsIsLeftOut() {
        val dir = System.getenv("KALENA_LYRICS"); org.junit.Assume.assumeTrue(dir != null)
        val report = StringBuilder(); var total = 0; val missing = ArrayList<String>(); var longest = 0; var short = 0; var back = 0
        for (f in java.io.File(dir!!).listFiles { x -> x.extension == "ttml" }!!.sorted()) {
            val raw = com.rubengb.kalena.data.repository.OnlineLyrics.parseTtml(f.readText(), "Apple Music") ?: continue
            val saved = com.rubengb.kalena.data.repository.LrcParser.parse(com.rubengb.kalena.data.repository.LrcWriter.write(raw.cleaned()), "Jellyfin") ?: continue
            // Jellyfin: the end of the last word is the next line's start.
            val lost = saved.copy(lines = saved.lines.mapIndexed { i, l -> if (l.cues.isEmpty()) l else l.copy(cues = l.cues.dropLast(1) + l.cues.last().copy(endMs = saved.lines.getOrNull(i + 1)?.startMs)) })
            val byLine = saved.copy(sync = LyricsSync.LINE, lines = saved.lines.map { it.copy(cues = emptyList()) })
            for ((kind, l) in listOf("tal cual" to raw.cleaned(), "coros sueltos" to saved, "Jellyfin" to lost, "Jellyfin limpia" to lost.cleaned(), "por frases" to byLine)) {
                if (l.sync == LyricsSync.NONE) continue
                val seen = LongArray(l.lines.size); var last = -1
                val end = (l.lines.mapNotNull { it.startMs }.maxOrNull() ?: 0L) + 8_000
                var t = 0L; val gaps = l.gaps()
                // (As the card: in a pause, the one coming, dimmed; it does not count as shown.)
                while (t < end) { if (Lyrics.gapAt(gaps, t) != null) { t += 20; continue }; val i = l.previewLineIndex(t); if (i >= 0) { seen[i] += 20L; if (i < last) back++; last = i }; t += 20 }
                for (i in l.lines.indices) {
                    val line = l.lines[i]; if (!Lyrics.hasWords(line.text) || line.startMs == null) continue
                    total++; longest = maxOf(longest, line.text.length)
                    val main = !Lyrics.isBackgroundText(line.text)
                    if (seen[i] == 0L && main) missing += "$kind ${f.name} línea $i (${line.text.length} letras) ${line.startMs}, siguiente ${l.lines.getOrNull(i + 1)?.startMs}"
                    val sung = l.karaokeWords(i).lastOrNull()?.endMs?.minus(line.startMs!!) ?: 0L
                    if (main && seen[i] < sung * 0.5 && seen[i] < 1_000) { short++; report.append("$kind ${f.name} línea $i vista ${seen[i]} de $sung ms\n") }
                }
            }
        }
        java.io.File("/tmp/letras.txt").writeText("frases $total, sin salir ${missing.size}, a medias $short, atrás $back, la más larga $longest\n" + missing.joinToString("\n") + "\n---\n" + report)
        assertTrue("$total: ${missing.take(10)}", missing.isEmpty())
        assertEquals("never back", 0, back)
    }

    @Test
    fun invisibleLinesAreEmptyLines() {
        // «Oh Na Na» on Jorge's tablet (11-dic): the empty lines carried a zero-width space.
        val zw = "\u200B"
        val lyrics = Lyrics(
            listOf(
                LyricLine("Yo te quiero para mí na' ma'", 4_600, emptyList()),
                LyricLine(zw, 6_900, emptyList()),
                LyricLine("Darte mucha labia está dema'", 9_000, emptyList()),
                LyricLine(zw, 10_700, emptyList()),
                LyricLine("Oh-na-na-na", 20_300, emptyList()),
            ),
            LyricsSync.LINE, "Jellyfin",
        )
        assertFalse(Lyrics.hasWords(zw))
        assertFalse(Lyrics.hasWords(" \u00A0\uFEFF ♪ … "))
        assertTrue(Lyrics.hasWords("Oh-na-na-na"))
        // The invisible line at 10.7 s opens a pause until the next sung line.
        assertEquals(LyricGap(4, 10_700, 20_300), Lyrics.gapAt(lyrics.gaps(), 12_000))
        // Between two sung lines without a long silence, no pause.
        assertEquals(null, Lyrics.gapAt(lyrics.gaps(), 7_500))
    }
}
