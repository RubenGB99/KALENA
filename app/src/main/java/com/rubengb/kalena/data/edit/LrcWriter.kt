package com.rubengb.kalena.data.edit

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync

/**
 * Writes lyrics as an LRC file, the way Jellyfin keeps them: `[mm:ss.xx]` per line and, when the
 * words have their own times, `<mm:ss.xx>` before each word (enhanced LRC), with the end of the
 * last word when it is known. Lyrics without times are written as plain lines.
 */
object LrcWriter {

    fun write(lyrics: Lyrics): String = buildString {
        for (line in lyrics.lines) {
            val start = line.startMs
            if (lyrics.sync == LyricsSync.NONE || start == null) {
                append(line.text)
            } else {
                append('[').append(stamp(start)).append(']')
                if (lyrics.sync == LyricsSync.WORD && line.cues.isNotEmpty()) appendWords(line) else append(line.text)
            }
            append('\n')
        }
    }

    private fun StringBuilder.appendWords(line: LyricLine) {
        val text = line.text
        val cues = line.cues.sortedBy { it.startChar }.filter { it.startChar in 0..text.length }
        append(text, 0, cues.first().startChar)
        cues.forEachIndexed { i, cue ->
            val end = cues.getOrNull(i + 1)?.startChar ?: text.length
            append('<').append(stamp(cue.startMs)).append('>')
            append(text, cue.startChar, end.coerceAtLeast(cue.startChar))
        }
        cues.last().endMs?.let { append('<').append(stamp(it)).append('>') }
    }

    /** `mm:ss.xx` (minutes may pass 99). */
    fun stamp(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        val minutes = t / 60_000
        val seconds = (t / 1000) % 60
        val hundredths = (t % 1000) / 10
        return String.format(java.util.Locale.ROOT, "%02d:%02d.%02d", minutes, seconds, hundredths)
    }

    /** Moves every time of [lyrics] by [deltaMs] (never before 0). */
    fun shift(lyrics: Lyrics, deltaMs: Long): Lyrics = lyrics.copy(lines = lyrics.lines.map { shift(it, deltaMs) })

    fun shift(line: LyricLine, deltaMs: Long): LyricLine = line.copy(
        startMs = line.startMs?.let { (it + deltaMs).coerceAtLeast(0) },
        cues = line.cues.map { c ->
            c.copy(startMs = (c.startMs + deltaMs).coerceAtLeast(0), endMs = c.endMs?.let { (it + deltaMs).coerceAtLeast(0) })
        },
    )

    /**
     * New text for [line]. Word times are kept when the line still has as many words (each
     * word keeps its time, in order); otherwise they are dropped and the line keeps only its
     * own time.
     */
    fun retext(line: LyricLine, text: String): LyricLine {
        if (line.cues.isEmpty()) return line.copy(text = text)
        val words = Regex("""\S+""").findAll(text).toList()
        val cues = line.cues.sortedBy { it.startChar }
        if (words.size != cues.size) return line.copy(text = text, cues = emptyList())
        return line.copy(
            text = text,
            cues = words.mapIndexed { i, w -> LyricCue(w.range.first, w.range.last + 1, cues[i].startMs, cues[i].endMs) },
        )
    }

    /** The sync a list of edited lines has. */
    fun syncOf(lines: List<LyricLine>): LyricsSync = when {
        lines.none { it.startMs != null } -> LyricsSync.NONE
        lines.any { it.cues.size >= 2 } -> LyricsSync.WORD
        else -> LyricsSync.LINE
    }

    /** The sung text of [lyrics], to compare two versions whatever their format. */
    fun fingerprint(lyrics: Lyrics?): String =
        lyrics?.lines.orEmpty().map { it.text.trim().replace(Regex("""\s+"""), " ") }.filter { it.isNotEmpty() }.joinToString("\n")
}
