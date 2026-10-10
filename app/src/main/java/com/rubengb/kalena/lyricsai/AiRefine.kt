package com.rubengb.kalena.lyricsai

import com.rubengb.kalena.domain.model.LyricLine
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** A word two sources disagree on: where it is ([line], [startChar]) and the other source's start. */
@Serializable
data class Dispute(val line: Int, val startChar: Int, val otherMs: Long)

/**
 * «IA rápida» for lyrics with word times from two sources: the AI only listens to the lines where
 * they disagree, and acts as the judge. Each disputed word takes the source time that is closer to
 * what the AI heard, if the AI is sure of the line and one of them is close; otherwise it keeps the
 * time it had and its line is marked as doubtful. The AI's own times are never written: every time
 * comes from a source, measured by people. The other words are not touched.
 */
object AiRefine {
    /** One source counts as right when the AI heard the word this close to it. */
    const val AGREE_MS = 250

    data class Outcome(val lines: List<LyricLine>, val doubtful: Set<Int>, val changed: Int, val confirmed: Int)

    fun decide(original: List<LyricLine>, ai: List<AiLine>, disputes: List<Dispute>): Outcome {
        val out = original.toMutableList()
        val doubtful = HashSet<Int>()
        var changed = 0
        var confirmed = 0
        for ((lineIndex, group) in disputes.groupBy { it.line }) {
            val aiLine = ai.getOrNull(lineIndex)
            var line = out.getOrNull(lineIndex) ?: continue
            if (aiLine == null || !aiLine.timed) {
                doubtful += lineIndex
                continue
            }
            for (d in group) {
                val cues = line.cues.sortedBy { it.startChar }
                val k = cues.indexOfFirst { it.startChar == d.startChar }
                val heard = aiLine.words.firstOrNull { d.startChar >= it.startChar && d.startChar < it.endChar }?.startMs?.toLong()
                if (k < 0 || heard == null) {
                    doubtful += lineIndex
                    continue
                }
                val mine = cues[k].startMs
                val pick = if (abs(mine - heard) <= abs(d.otherMs - heard)) mine else d.otherMs
                if (abs(pick - heard) > AGREE_MS) {
                    doubtful += lineIndex
                    continue
                }
                if (pick == mine) {
                    confirmed++
                    continue
                }
                // Never out of order with the words around it.
                val before = cues.getOrNull(k - 1)?.startMs ?: Long.MIN_VALUE
                val after = cues.getOrNull(k + 1)?.startMs ?: Long.MAX_VALUE
                if (pick <= before || pick >= after) {
                    doubtful += lineIndex
                    continue
                }
                val moved = cues.mapIndexed { i, c ->
                    when (i) {
                        k -> c.copy(startMs = pick)
                        k - 1 -> if (c.endMs == mine) c.copy(endMs = pick) else c
                        else -> c
                    }
                }
                line = line.copy(startMs = if (k == 0) pick else line.startMs, cues = moved)
                changed++
            }
            out[lineIndex] = line
        }
        return Outcome(out, doubtful, changed, confirmed)
    }
}
