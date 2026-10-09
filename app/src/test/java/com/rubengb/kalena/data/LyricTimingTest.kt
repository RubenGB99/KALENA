package com.rubengb.kalena.data

import com.rubengb.kalena.data.edit.LyricTiming
import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricTimingTest {
    private val timed = listOf(
        LyricLine("Hoy camino", 1_000, listOf(LyricCue(0, 3, 1_000, 1_500), LyricCue(4, 10, 1_500, 2_000))),
        LyricLine("por la ciudad", 3_000, emptyList()),
        LyricLine("cuando cae la noche", 6_000, emptyList()),
    )

    @Test
    fun editingTheTextKeepsTheTimesOfTheLinesThatDidNotChange() {
        // A line added in the middle and the last one retouched.
        val out = LyricTiming.mergeText(timed, "Hoy camino\nnueva línea\npor la ciudad\ncuando cae la tarde")
        assertEquals(listOf("Hoy camino", "nueva línea", "por la ciudad", "cuando cae la tarde"), out.map { it.text })
        assertEquals(timed[0], out[0])
        assertNull(out[1].startMs)
        assertEquals(3_000L, out[2].startMs)
        assertEquals(6_000L, out[3].startMs)
        // A line removed: the others keep theirs.
        val removed = LyricTiming.mergeText(timed, "Hoy camino\ncuando cae la noche\n\n")
        assertEquals(listOf(1_000L, 6_000L), removed.map { it.startMs })
        // LRC pasted with its times is taken as is.
        val lrc = LyricTiming.mergeText(emptyList(), "[00:01.00]Uno\n[00:02.50]Dos")
        assertEquals(listOf(1_000L, 2_500L), lrc.map { it.startMs })
    }

    @Test
    fun tappingAlongGivesTimesToLinesAndWords() {
        val line = LyricTiming.startLineAt(timed[0], 4_000)
        assertEquals(4_000L, line.startMs)
        assertEquals(listOf(4_000L, 4_500L), line.cues.map { it.startMs })
        val words = LyricTiming.withTappedWords(timed[2], listOf(6_100, 6_600, 6_900, 7_200))
        assertEquals(6_100L, words.startMs)
        assertEquals(listOf(0, 7, 11, 14), words.cues.map { it.startChar })
        assertEquals(listOf(6_600L, 6_900L, 7_200L, null), words.cues.map { it.endMs })
    }

    @Test
    fun movingAWordStaysBetweenItsNeighbours() {
        val moved = LyricTiming.moveWord(timed[0], 1, 100)
        assertEquals(1_600L, moved.cues[1].startMs)
        assertEquals(1_600L, moved.cues[0].endMs)
        // Not before the previous word.
        val clamped = LyricTiming.moveWord(timed[0], 1, -2_000)
        assertEquals(1_000L + LyricTiming.MIN_WORD_GAP_MS, clamped.cues[1].startMs)
        // The first word carries the line.
        val first = LyricTiming.moveWord(timed[0], 0, -200)
        assertEquals(800L, first.startMs)
        assertTrue(LyricTiming.lineEnd(timed, 0) == 3_000L)
        assertEquals(1, LyricTiming.activeWord(timed[0], 1_700))
    }

    @Test
    fun lyricsCopiedFromAWebPageKeepTheirTimes() {
        // As copied from a lyrics site: a header, a blank line and a time with «:» before the hundredths.
        val pasted = "[ar:ADÉLA]\n[ti:Ain't In LA]\n\n[00:12.50]Primera línea\n[00:16:20]Segunda línea\n"
        assertTrue(LyricTiming.looksLikeLrc(pasted))
        val lines = LyricTiming.mergeText(timed, pasted)
        assertEquals(listOf("Primera línea", "Segunda línea"), lines.map { it.text })
        assertEquals(listOf(12_500L, 16_200L), lines.map { it.startMs })
    }
}
