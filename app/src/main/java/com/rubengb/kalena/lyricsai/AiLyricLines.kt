package com.rubengb.kalena.lyricsai

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine

/** Between Kalena's lyric lines and the AI's. */
object AiLyricLines {
    /** Kalena's lines -> lines for the AI (the ones that already had word times are marked). */
    fun toAiLines(lines: List<LyricLine>): List<AiLine> {
        val english = Numbers.isEnglish(lines.map { it.text })
        return lines.map { AiLine(it.text, it.startMs?.toInt(), hadWordTimes = it.cues.size >= 2, english = english) }
    }

    /**
     * The AI's result back as Kalena's lines: word times for the lines it was sure of; the
     * others exactly as they were (with their word times if they had them). Same as the LRC that
     * Kalena Letras writes: a word without a time (backing vocals not heard) stays inside the
     * previous word's span.
     */
    fun toLyricLines(original: List<LyricLine>, ai: List<AiLine>): List<LyricLine> =
        original.mapIndexed { i, line ->
            val a = ai[i]
            val timed = a.words.filter { it.startMs != null }
            if (!a.timed || timed.isEmpty()) return@mapIndexed line
            val lastEnd = timed.maxByOrNull { it.startMs!! }!!.endMs?.toLong()
            val cues = timed.mapIndexed { k, w ->
                val next = timed.getOrNull(k + 1)
                LyricCue(
                    startChar = w.startChar,
                    endChar = next?.startChar ?: a.text.length,
                    startMs = w.startMs!!.toLong(),
                    endMs = next?.startMs?.toLong() ?: lastEnd,
                )
            }
            LyricLine(line.text, timed.minOf { it.startMs!! }.toLong(), cues)
        }
}
