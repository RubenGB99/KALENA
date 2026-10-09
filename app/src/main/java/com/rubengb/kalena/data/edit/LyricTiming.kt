package com.rubengb.kalena.data.edit

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine

/**
 * The timing operations of the lyrics editor («Escribir», «Sincronizar tocando», «Revisar»), kept
 * apart from the screens: what happens to the times when the text changes, when the user taps
 * along with the song, and when a word or a line is moved.
 */
object LyricTiming {
    /** Smallest distance kept between two words when one is moved. */
    const val MIN_WORD_GAP_MS = 30L

    /** The words of a line, as the editor and the AI split it (runs of non-space characters). */
    fun words(text: String): List<IntRange> = Regex("""\S+""").findAll(text).map { it.range }.toList()

    /** The lyric as plain text, one line per verse (what «Escribir» shows). */
    fun plainText(lines: List<LyricLine>): String = lines.joinToString("\n") { it.text }

    /** True when [text] has LRC times (`[mm:ss.xx]`), e.g. pasted from another app. */
    fun looksLikeLrc(text: String): Boolean = Regex("""(?m)^\s*\[\d{1,3}:\d{2}""").containsMatchIn(text)

    /**
     * The lyric after its text was edited as a whole: the lines that did not change keep their
     * times (word times included); a changed line keeps them too when it is in the same place
     * ([LrcWriter.retext]); new lines come without times. LRC pasted with its times is taken as is.
     */
    fun mergeText(old: List<LyricLine>, text: String): List<LyricLine> {
        if (looksLikeLrc(text)) {
            LrcParser.parse(text, "Jellyfin")?.let { return it.lines }
        }
        val texts = text.split('\n').map { it.trimEnd('\r') }.dropLastWhile { it.isBlank() }
        if (texts.isEmpty()) return emptyList()
        // Longest common subsequence of the lines (by their trimmed text).
        val a = old.map { it.text.trim() }
        val b = texts.map { it.trim() }
        val lcs = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            lcs[i][j] = if (a[i] == b[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
        val out = ArrayList<LyricLine>(texts.size)
        val pendingOld = ArrayList<LyricLine>()
        val pendingNew = ArrayList<String>()
        fun flush() {
            // Lines changed in place: the n-th changed line takes the n-th old one's times.
            pendingNew.forEachIndexed { k, t ->
                val o = pendingOld.getOrNull(k)
                out += if (o != null) LrcWriter.retext(o, t) else LyricLine(t, null, emptyList())
            }
            pendingOld.clear()
            pendingNew.clear()
        }
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) {
            when {
                i < a.size && j < b.size && a[i] == b[j] -> {
                    flush()
                    out += old[i].copy(text = texts[j]).let { if (it.text == old[i].text) it else LrcWriter.retext(old[i], texts[j]) }
                    i++
                    j++
                }
                j < b.size && (i >= a.size || lcs[i][j + 1] >= lcs[i + 1][j]) -> pendingNew += texts[j++]
                else -> pendingOld += old[i++]
            }
        }
        flush()
        return out
    }

    /** [line] starting at [ms]; its word times move with it. */
    fun startLineAt(line: LyricLine, ms: Long): LyricLine {
        val start = line.startMs ?: return line.copy(startMs = ms.coerceAtLeast(0), cues = emptyList())
        return LrcWriter.shift(line, ms - start)
    }

    /**
     * [line] with the times tapped for its words ([times], one per word, in order; may be fewer
     * than the words: the rest keep no time). The line starts with its first word.
     */
    fun withTappedWords(line: LyricLine, times: List<Long>): LyricLine {
        val spans = words(line.text)
        val n = minOf(spans.size, times.size)
        if (n == 0) return line
        val cues = (0 until n).map { k ->
            LyricCue(spans[k].first, spans[k].last + 1, times[k], times.getOrNull(k + 1)?.takeIf { k + 1 < n })
        }
        return line.copy(startMs = times[0], cues = if (n >= 2) cues else emptyList())
    }

    /**
     * Moves word [index] of [line] by [deltaMs], never past its neighbours. The previous word now
     * ends where this one starts; moving the first word moves the line's time too.
     */
    fun moveWord(line: LyricLine, index: Int, deltaMs: Long): LyricLine {
        val cues = line.cues.sortedBy { it.startChar }
        val cue = cues.getOrNull(index) ?: return line
        return setWordStart(line, index, cue.startMs + deltaMs)
    }

    /** Word [index] of [line] starting at [ms] (kept between its neighbours). */
    fun setWordStart(line: LyricLine, index: Int, ms: Long): LyricLine {
        val cues = line.cues.sortedBy { it.startChar }.toMutableList()
        if (index !in cues.indices) return line
        val low = cues.getOrNull(index - 1)?.startMs?.plus(MIN_WORD_GAP_MS) ?: 0L
        val high = cues.getOrNull(index + 1)?.startMs?.minus(MIN_WORD_GAP_MS) ?: Long.MAX_VALUE
        val start = ms.coerceIn(low, maxOf(low, high))
        cues[index] = cues[index].copy(startMs = start)
        if (index > 0) cues[index - 1] = cues[index - 1].copy(endMs = start)
        cues[index].endMs?.let { end -> if (end <= start) cues[index] = cues[index].copy(endMs = null) }
        return line.copy(startMs = if (index == 0) start else line.startMs, cues = cues)
    }

    /** Where line [index] stops sounding: the next line with a time, else its last word's end. */
    fun lineEnd(lines: List<LyricLine>, index: Int): Long? {
        val line = lines.getOrNull(index) ?: return null
        val start = line.startMs ?: return null
        val next = lines.drop(index + 1).firstNotNullOfOrNull { it.startMs }?.takeIf { it > start }
        return next ?: line.cues.maxOfOrNull { it.endMs ?: it.startMs }?.takeIf { it > start } ?: (start + 5_000)
    }

    /** Index of the word of [line] being sung at [positionMs] (-1 before the first). */
    fun activeWord(line: LyricLine, positionMs: Long): Int =
        line.cues.sortedBy { it.startChar }.indexOfLast { it.startMs <= positionMs }
}
