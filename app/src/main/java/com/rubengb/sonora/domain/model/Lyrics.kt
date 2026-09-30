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

    companion object {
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
