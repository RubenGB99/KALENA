package com.rubengb.kalena.data.repository

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync

/**
 * Parser for LRC text used by the optional external lyrics provider. Supports multiple line
 * timestamps (`[00:12.30][01:02.00]text`) and enhanced word tags (`<00:12.50>word`).
 * Word sync is only reported when word tags are really present.
 */
object LrcParser {
    private val lineTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)

    fun parse(text: String, source: String): Lyrics? {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val lines = mutableListOf<LyricLine>()
        for (raw in text.lines()) {
            val tags = lineTag.findAll(raw).toList()
            if (tags.isEmpty()) continue
            // Only leading tags are timestamps.
            var consumed = 0
            val times = mutableListOf<Long>()
            for (m in tags) {
                if (m.range.first != consumed) break
                times += toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]) - offset
                consumed = m.range.last + 1
            }
            if (times.isEmpty()) continue
            val (plain, cues) = parseWords(raw.substring(consumed), offset)
            times.forEach { t -> lines += LyricLine(plain.trim(), t.coerceAtLeast(0), cues) }
        }
        if (lines.isEmpty()) return null
        // The duet's second voice, as Kalena writes it ([LrcWriter.VOICES_TAG]).
        val second = Regex("\\[" + LrcWriter.VOICES_TAG + ":([\\d,\\s]+)]").find(text)?.groupValues?.get(1)
            ?.split(',')?.mapNotNull { it.trim().toLongOrNull()?.minus(offset) }?.toSet().orEmpty()
        val sorted = lines.sortedBy { it.startMs }.map { if (it.startMs in second) it.copy(voice = 2) else it }
        val sync = if (sorted.any { it.cues.size >= 2 }) LyricsSync.WORD else LyricsSync.LINE
        // Timed by syllables (some word in more than one piece): held notes glow, as with the
        // syllable lyrics found online (Rubén, 16-oct: his own syllable .lrc did not glow, nor did
        // syllable lyrics once saved in Jellyfin).
        val syllables = sync == LyricsSync.WORD && sorted.any { OnlineLyrics.splitsWords(it) }
        return Lyrics(sorted, sync, source, syllables = syllables)
    }

    /**
     * A lyrics file the person picked on their device (Rubén, 14-oct): an .lrc with times (by line
     * or by word), or else plain text, one line per line. Null if it has no lyrics at all.
     */
    fun fromFile(text: String): Lyrics? {
        val clean = text.removePrefix("\uFEFF")
        return parse(clean, FILE_SOURCE) ?: plain(clean.trim(), FILE_SOURCE)
    }

    const val FILE_SOURCE = "Archivo"

    fun plain(text: String, source: String): Lyrics? {
        val lines = text.lines().map { LyricLine(it.trim(), null, emptyList()) }
        if (lines.all { it.text.isBlank() }) return null
        return Lyrics(lines, LyricsSync.NONE, source)
    }

    private fun parseWords(body: String, offset: Long): Pair<String, List<LyricCue>> {
        val matches = wordTag.findAll(body).toList()
        if (matches.isEmpty()) return body to emptyList()
        val plain = StringBuilder()
        val starts = mutableListOf<Pair<Int, Long>>()
        var last = 0
        for (m in matches) {
            plain.append(body, last, m.range.first)
            starts += plain.length to (toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]) - offset)
            last = m.range.last + 1
        }
        plain.append(body.substring(last))
        val text = plain.toString()
        val cues = starts.mapIndexedNotNull { i, (pos, start) ->
            val end = if (i + 1 < starts.size) starts[i + 1].first else text.length
            if (end <= pos || text.substring(pos, end).isBlank()) null
            else LyricCue(pos, end, start.coerceAtLeast(0), starts.getOrNull(i + 1)?.second)
        }
        // Positions refer to the untrimmed text; keep leading whitespace out of the count.
        val leading = text.length - text.trimStart().length
        return text.trim() to cues.map {
            it.copy(startChar = (it.startChar - leading).coerceAtLeast(0), endChar = (it.endChar - leading).coerceAtMost(text.trim().length))
        }.filter { it.endChar > it.startChar }
    }

    private fun toMs(min: String, sec: String, frac: String): Long {
        val fraction = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return min.toLong() * 60_000 + sec.toLong() * 1_000 + fraction
    }
}
