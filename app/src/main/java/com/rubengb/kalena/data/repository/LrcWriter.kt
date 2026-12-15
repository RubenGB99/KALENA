package com.rubengb.kalena.data.repository

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync

/**
 * Writes lyrics as an LRC file, the way Jellyfin keeps them: `[mm:ss.xx]` per line and, when the
 * words have their own times, `<mm:ss.xx>` before each word (enhanced LRC), with the end of the
 * last word when it is known. Lyrics without times are written as plain lines.
 *
 * Jellyfin trims every timed piece of a line, so syllables would arrive glued together: they are
 * written as whole words (a word starts at its first syllable and ends with its last). Background
 * vocals go as a line of their own, wholly in parentheses, right after their line: Kalena reads
 * such a line back as background vocals ([Lyrics.withBackgroundLines]); other apps show it as is.
 */
object LrcWriter {
    /** The tag listing the second voice's lines (their start, in ms): `[kv2:12340,15000]`. */
    const val VOICES_TAG = "kv2"

    /**
     * [keepSyllables]: syllables as pieces of their own (`<t>Ca<t>sa…`), for Kalena's own copy of
     * lyrics edited by hand kept in Jellyfin's user storage (3.6.11), never for Jellyfin's file.
     */
    fun write(lyrics: Lyrics, keepSyllables: Boolean = false): String = buildString {
        // Lyrics edited in Kalena say so, so the internet never replaces them (on any device). Only
        // in timed lyrics: a file without times is read as plain text and the tag would show.
        if (lyrics.edited && lyrics.sync != LyricsSync.NONE) append("[by:").append(Lyrics.EDITED_MARK).append("]\n")
        // The lines of the duet's second voice (3.6.95), by their start: a tag of its own, which
        // other apps (and Jellyfin) do not show; Kalena reads it back ([LrcParser]).
        if (lyrics.sync != LyricsSync.NONE) lyrics.lines.filter { it.voice == 2 && it.startMs != null }.takeIf { it.isNotEmpty() }?.let { two ->
            append('[').append(VOICES_TAG).append(':').append(two.joinToString(",") { (it.startMs!!.coerceAtLeast(0) / 10 * 10).toString() }).append("]\n")
        }
        for (line in lyrics.lines) {
            appendLine(lyrics.sync, line, line.startMs, keepSyllables)
            val back = line.background?.takeIf { it.text.isNotBlank() } ?: continue
            // Always after its line, never at the same time (Jellyfin orders the lines by time).
            val at = line.startMs?.let { maxOf(back.startMs ?: it, it + 10) } ?: back.startMs
            appendLine(lyrics.sync, inParentheses(back), at, keepSyllables)
        }
    }

    private fun StringBuilder.appendLine(sync: LyricsSync, line: LyricLine, start: Long?, keepSyllables: Boolean = false) {
        if (sync == LyricsSync.NONE || start == null) {
            append(line.text)
        } else {
            append('[').append(stamp(start)).append(']')
            val words = if (keepSyllables) pieces(line) else wordCues(line)
            if (sync == LyricsSync.WORD && words.isNotEmpty()) appendWords(line.text, words) else append(line.text)
        }
        append('\n')
    }

    /** [line] wholly in parentheses (its words keep their times), as background vocals are written. */
    fun inParentheses(line: LyricLine): LyricLine =
        if (Lyrics.isBackgroundText(line.text)) line else retext(line, "(" + line.text.trim().removePrefix("(").removeSuffix(")") + ")")

    /** [line] without the parentheses around it (its words keep their times). */
    fun outOfParentheses(line: LyricLine): LyricLine {
        val t = line.text.trim()
        return if (t.startsWith("(") && t.endsWith(")") && t.length > 2) retext(line, t.substring(1, t.length - 1).trim()) else line
    }

    /** The cues of [line] as they are (syllables apart), in order and within its text. */
    internal fun pieces(line: LyricLine): List<LyricCue> =
        line.cues.sortedBy { it.startChar }.filter { it.startChar in 0 until line.text.length && it.endChar > it.startChar }

    /** The cues of [line] as whole words: syllables of the same word joined into one cue. */
    internal fun wordCues(line: LyricLine): List<LyricCue> {
        val text = line.text
        val out = ArrayList<LyricCue>()
        for (cue in line.cues.sortedBy { it.startChar }.filter { it.startChar in 0 until text.length && it.endChar > it.startChar }) {
            val last = out.lastOrNull()
            // Same word: nothing but letters between the previous piece and this one.
            if (last != null && cue.startChar >= last.endChar && text.substring(last.endChar, cue.startChar).none { it.isWhitespace() } &&
                !text[cue.startChar - 1].isWhitespace()
            ) {
                out[out.lastIndex] = last.copy(endChar = cue.endChar, endMs = cue.endMs ?: last.endMs)
            } else {
                out += cue
            }
        }
        return out
    }

    /**
     * [line] with [text] corrected by the user. The words keep their times when the line still
     * has as many words (each word keeps its time, in order); otherwise the line keeps only its
     * own time.
     */
    fun retext(line: LyricLine, text: String): LyricLine {
        val clean = text.trim()
        if (clean == line.text) return line
        if (line.cues.isEmpty()) return line.copy(text = clean)
        val words = Regex("""\S+""").findAll(clean).toList()
        val cues = wordCues(line)
        if (words.size != cues.size) return line.copy(text = clean, cues = emptyList())
        return line.copy(
            text = clean,
            cues = words.mapIndexed { i, w -> LyricCue(w.range.first, w.range.last + 1, cues[i].startMs, cues[i].endMs) },
        )
    }

    private fun StringBuilder.appendWords(text: String, cues: List<LyricCue>) {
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
}
