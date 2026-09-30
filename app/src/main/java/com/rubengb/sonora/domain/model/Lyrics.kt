package com.rubengb.sonora.domain.model

import com.rubengb.sonora.core.ticksToMs
import com.rubengb.sonora.data.jellyfin.dto.LyricDto

enum class LyricsSync { NONE, LINE, WORD }

data class LyricCue(val startChar: Int, val endChar: Int, val startMs: Long, val endMs: Long?)

data class LyricLine(val text: String, val startMs: Long?, val cues: List<LyricCue>)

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
                LyricLine(
                    text = line.text,
                    startMs = line.start?.ticksToMs(),
                    cues = line.cues.orEmpty()
                        .filter { it.endPosition > it.position && it.position >= 0 && it.endPosition <= line.text.length }
                        .map { LyricCue(it.position, it.endPosition, it.start.ticksToMs(), it.end?.ticksToMs()) },
                )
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
    }
}
