package com.rubengb.kalena.lyricsai

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiRefineTest {
    /** «Cuando la noche cae», word starts 10,0 / 10,4 / 10,8 / 11,5 s (source A). */
    private val line = LyricLine(
        "Cuando la noche cae", 10_000,
        listOf(LyricCue(0, 7, 10_000, 10_400), LyricCue(7, 10, 10_400, 10_800), LyricCue(10, 16, 10_800, 11_500), LyricCue(16, 19, 11_500, 12_000)),
    )

    /** What the AI heard: the line with these word starts (null: not sure of the line). */
    private fun heard(vararg starts: Int?): AiLine = AiLine(line.text, 10_000).also { l ->
        l.words.forEachIndexed { i, w -> w.startMs = starts.getOrNull(i) }
        l.timed = starts.any { it != null }
    }

    @Test
    fun theSourceTheAiAgreesWithWins() {
        // «noche»: A says 10,8 s, B says 11,2 s; the AI heard 11,15 s: B.
        val r = AiRefine.decide(listOf(line), listOf(heard(10_000, 10_400, 11_150, 11_500)), listOf(Dispute(0, 10, 11_200)))
        val cues = r.lines[0].cues
        assertEquals(11_200L, cues[2].startMs)
        // The word before ends where it starts now; the text never changes.
        assertEquals(11_200L, cues[1].endMs)
        assertEquals(line.text, r.lines[0].text)
        assertEquals(1, r.changed)
        assertTrue(r.doubtful.isEmpty())
    }

    @Test
    fun whenTheAiAgreesWithTheFirstSourceNothingMoves() {
        val r = AiRefine.decide(listOf(line), listOf(heard(10_000, 10_400, 10_850, 11_500)), listOf(Dispute(0, 10, 11_200)))
        assertEquals(line, r.lines[0])
        assertEquals(1, r.confirmed)
    }

    @Test
    fun notSureOrFarFromBothKeepsItAndMarksTheLine() {
        val far = AiRefine.decide(listOf(line), listOf(heard(10_000, 10_400, 12_400, 12_600)), listOf(Dispute(0, 10, 11_200)))
        assertEquals(line, far.lines[0])
        assertEquals(setOf(0), far.doubtful)
        val unsure = AiRefine.decide(listOf(line), listOf(heard()), listOf(Dispute(0, 10, 11_200)))
        assertEquals(line, unsure.lines[0])
        assertEquals(setOf(0), unsure.doubtful)
    }

    @Test
    fun neverOutOfOrder() {
        // B puts «noche» after «cae»: even if the AI agreed, it is not moved there.
        val r = AiRefine.decide(listOf(line), listOf(heard(10_000, 10_400, 11_620, 11_700)), listOf(Dispute(0, 10, 11_600)))
        assertEquals(line, r.lines[0])
        assertEquals(setOf(0), r.doubtful)
    }

    @Test
    fun theFirstWordMovesTheLine() {
        val r = AiRefine.decide(listOf(line), listOf(heard(10_190, 10_400, 10_800, 11_500)), listOf(Dispute(0, 0, 10_200)))
        assertEquals(10_200L, r.lines[0].startMs)
        assertEquals(10_200L, r.lines[0].cues[0].startMs)
    }
}
