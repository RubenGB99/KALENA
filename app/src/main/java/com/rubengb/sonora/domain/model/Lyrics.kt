package com.rubengb.sonora.domain.model

import com.rubengb.sonora.core.ticksToMs
import com.rubengb.sonora.data.jellyfin.dto.LyricDto
import kotlinx.serialization.Serializable

@Serializable
enum class LyricsSync { NONE, LINE, WORD }

@Serializable
data class LyricCue(val startChar: Int, val endChar: Int, val startMs: Long, val endMs: Long?)

@Serializable
data class LyricLine(val text: String, val startMs: Long?, val cues: List<LyricCue>)

/** Instrumental pause from [startMs] to [endMs], shown just before line [beforeLine]. */
data class LyricGap(val beforeLine: Int, val startMs: Long, val endMs: Long)

/** A word of a lyric line and when it is sung. */
data class KaraokeWord(
    val startChar: Int,
    val endChar: Int,
    val startMs: Long,
    val endMs: Long,
    /** False when the end is a guess (estimated words, or a last word with no end time). */
    val endKnown: Boolean = true,
)

@Serializable
data class Lyrics(
    val lines: List<LyricLine>,
    val sync: LyricsSync,
    /** e.g. "Jellyfin" or "LRCLIB" — shown to the user. */
    val source: String,
) {
    /** Index of the line active at [positionMs], or -1 before the first line. */
    fun activeLineIndex(positionMs: Long): Int {
        if (sync == LyricsSync.NONE) return -1
        var result = -1
        for (i in lines.indices) {
            val start = lines[i].startMs ?: continue
            if (start <= positionMs) result = i else break
        }
        return result
    }

    /**
     * Instrumental pauses, shown as "•••" while they last: before the first sung line when it
     * starts late, where the lyrics have empty (instrumental) lines, and — when the end of the
     * last word is known — in long silences between two lines.
     */
    fun gaps(): List<LyricGap> {
        if (sync == LyricsSync.NONE) return emptyList()
        val sung = lines.indices.filter { lines[it].text.isNotBlank() && lines[it].startMs != null }
        if (sung.isEmpty()) return emptyList()
        val out = ArrayList<LyricGap>()
        val first = sung.first()
        val firstStart = lines[first].startMs!!
        if (firstStart >= INTRO_GAP_MS) out += LyricGap(first, 0L, firstStart)
        for ((a, b) in sung.zipWithNext()) {
            val nextStart = lines[b].startMs!!
            val blankStart = (a + 1 until b).firstNotNullOfOrNull { i -> lines[i].takeIf { it.text.isBlank() }?.startMs }
            val start: Long
            val minimum: Long
            if (blankStart != null) {
                start = blankStart
                minimum = BLANK_GAP_MS
            } else {
                start = karaokeWords(a).lastOrNull()?.takeIf { it.endKnown }?.endMs ?: continue
                minimum = SILENT_GAP_MS
            }
            if (start >= lines[a].startMs!! && nextStart - start >= minimum) out += LyricGap(b, start, nextStart)
        }
        return out
    }

    /** True when karaoke timings have to be estimated (lyrics synced by line only). */
    val karaokeIsApproximate: Boolean get() = sync == LyricsSync.LINE

    /**
     * Words of line [index] with the time each one is sung, for the karaoke fill. Real per-word
     * cues are used when the lyrics have them; with line sync only, the words are spread over
     * the line by length (an estimate, see [karaokeIsApproximate]). Empty for unsynced lyrics.
     */
    fun karaokeWords(index: Int): List<KaraokeWord> {
        val line = lines.getOrNull(index) ?: return emptyList()
        val start = line.startMs ?: return emptyList()
        val text = line.text
        val nextStart = lines.drop(index + 1).firstNotNullOfOrNull { it.startMs }
        if (sync == LyricsSync.WORD && line.cues.isNotEmpty()) {
            val cues = line.cues.sortedBy { it.startChar }
            return cues.mapIndexed { i, c ->
                val end = c.endMs ?: cues.getOrNull(i + 1)?.startMs ?: nextStart ?: (c.startMs + 600)
                val known = c.endMs != null || i + 1 < cues.size
                KaraokeWord(c.startChar, c.endChar.coerceAtMost(text.length), c.startMs, end.coerceAtLeast(c.startMs + 1), known)
            }
        }
        if (sync == LyricsSync.NONE) return emptyList()
        val words = Regex("""\S+""").findAll(text).toList()
        if (words.isEmpty()) return emptyList()
        // Estimated singing time of the line: proportional to its length, never beyond the next line.
        val gap = (nextStart ?: (start + 6_000)) - start
        val chars = words.sumOf { it.value.length + 1 }
        val duration = minOf((gap * 0.92).toLong(), chars * 85L + 600L).coerceAtLeast(minOf(gap, 800L)).coerceAtLeast(1)
        var t = start.toDouble()
        val perChar = duration.toDouble() / chars
        return words.map { w ->
            val d = (w.value.length + 1) * perChar
            KaraokeWord(w.range.first, w.range.last + 1, t.toLong(), (t + d).toLong(), endKnown = false).also { t += d }
        }
    }

    companion object {
        /** Shortest pauses shown as "•••": before the first line, at empty lines, in silences. */
        const val INTRO_GAP_MS = 4_000L
        const val BLANK_GAP_MS = 3_000L
        const val SILENT_GAP_MS = 4_000L

        /** The pause playing at [positionMs], if any. */
        fun gapAt(gaps: List<LyricGap>, positionMs: Long): LyricGap? =
            gaps.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }

        /**
         * How far into the line the singing is, in characters (fractional): every character
         * before it is "sung". Used to paint the karaoke fill smoothly inside the current word.
         */
        fun sungChars(words: List<KaraokeWord>, textLength: Int, positionMs: Long): Float {
            if (words.isEmpty()) return 0f
            var sung = 0f
            for (w in words) {
                when {
                    positionMs >= w.endMs -> sung = w.endChar.toFloat()
                    positionMs < w.startMs -> return sung
                    else -> {
                        val p = (positionMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1)
                        return w.startChar + p.coerceIn(0f, 1f) * (w.endChar - w.startChar)
                    }
                }
            }
            return if (positionMs >= words.last().endMs) textLength.toFloat() else sung
        }

        /**
         * Word-level sync is only claimed when the server actually returned per-word timings,
         * i.e. at least one line has two or more cues. A single cue per line spans the whole
         * line and is equivalent to line sync.
         */
        fun fromJellyfin(dto: LyricDto): Lyrics? {
            if (dto.lyrics.isEmpty()) return null
            val lines = dto.lyrics.map { line ->
                val cues = line.cues.orEmpty()
                    .filter { it.endPosition > it.position && it.position >= 0 && it.endPosition <= line.text.length }
                    .sortedBy { it.position }
                    .map { LyricCue(it.position, it.endPosition, it.start.ticksToMs(), it.end?.ticksToMs()) }
                respace(LyricLine(text = line.text, startMs = line.start?.ticksToMs(), cues = cues))
            }
            val hasLineTimes = lines.count { it.startMs != null } >= lines.size / 2 && lines.any { it.startMs != null } &&
                dto.metadata?.isSynced != false
            val hasWordTimes = hasLineTimes && lines.any { it.cues.size >= 2 }
            val sync = when {
                hasWordTimes -> LyricsSync.WORD
                hasLineTimes -> LyricsSync.LINE
                else -> LyricsSync.NONE
            }
            return Lyrics(if (sync == LyricsSync.NONE) lines.map { it.copy(startMs = null, cues = emptyList()) } else lines, sync, "Jellyfin")
        }

        /**
         * Jellyfin's enhanced-LRC parser trims every timed segment, so a line such as
         * `<00:01>Gemstones <00:02>in <00:03>the` arrives as "Gemstonesinthe" with cues pointing
         * into the glued text. When no cue boundary of a line touches whitespace (the tell-tale
         * sign of that trimming) a space is inserted between consecutive cues and the cue
         * offsets are shifted accordingly. Scripts written without spaces (CJK, Thai) are left
         * untouched.
         */
        internal fun respace(line: LyricLine): LyricLine {
            val text = line.text
            val cues = line.cues
            if (cues.size < 2 || text.any { it.isNoSpaceScript() }) return line
            val boundaries = (1 until cues.size).map { cues[it].startChar }
            val glued = boundaries.none { b ->
                b <= 0 || b >= text.length || text[b - 1].isWhitespace() || text[b].isWhitespace()
            }
            if (!glued) return line
            val out = StringBuilder(text.length + cues.size)
            val shifted = ArrayList<LyricCue>(cues.size)
            var copied = 0
            var shift = 0
            cues.forEachIndexed { i, cue ->
                out.append(text, copied, cue.startChar)
                if (i > 0 && out.isNotEmpty() && !out.last().isWhitespace()) {
                    out.append(' ')
                    shift++
                }
                out.append(text, cue.startChar, cue.endChar)
                copied = cue.endChar
                shifted += cue.copy(startChar = cue.startChar + shift, endChar = cue.endChar + shift)
            }
            out.append(text.substring(copied))
            return line.copy(text = out.toString(), cues = shifted)
        }

        private fun Char.isNoSpaceScript(): Boolean = when (Character.UnicodeScript.of(code)) {
            Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
            Character.UnicodeScript.MYANMAR -> true
            else -> false
        }
    }
}
