package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine

/** The user's lyric with the times of another version, and what happened to each line. */
data class TransferResult(val lines: List<LyricLine>, val report: TransferReport)

data class TransferReport(
    val origin: LyricsOrigin,
    val provider: LyricsProvider,
    /** Lines with text. */
    val totalLines: Int,
    /** Lines that got the time of every word. */
    val wordLines: Int,
    /** Lines that got only their own time. */
    val lineOnlyLines: Int,
    /** Lines (indices) left without time: nothing in the version matched them. */
    val unmatched: List<Int>,
    /** Lines (indices) left without time because they could match more than one place. */
    val ambiguous: List<Int>,
    /** Words that came in several pieces (syllables): kept as one word, from its first piece to its last. */
    val syllableWords: Int,
    /** The version's word times were estimated: only its line times were used. */
    val estimatedWords: Boolean,
)

/**
 * Puts the times of a version found online onto the user's own lyric, which stays exactly as it
 * is: not a character changes. Words are matched without accents, case or punctuation, in order
 * (repeated choruses one after another). A line gets:
 * - the time of every word when every word matched, in one way only, and the version's word
 *   times are real;
 * - only its own time when its first word is the first of a line of the version and most of its
 *   words matched there (also when the version's word times are estimated);
 * - no time when nothing matched or it could match more than one place.
 * Syllables become one word (Kalena keeps times by word).
 */
object TimingTransfer {
    /** Share of a line's words that must match for it to take the version's line time. */
    private const val LINE_MATCH = 0.6

    /** A line of the user's lyric can take its words from up to three lines of the version. */
    private const val MAX_LINES_SPANNED = 2

    fun transfer(userLines: List<LyricLine>, checked: CheckedCandidate): TransferResult {
        val candidate = checked.candidate
        val useWords = checked.wordTimesUsable
        val theirs = theirWords(candidate, useWords)
        val mine = userLines.flatMapIndexed { i, line ->
            LyricsText.words(line.text).mapIndexedNotNull { w, word -> if (word.token.isEmpty()) null else MyWord(i, w, word) }
        }
        val a = mine.map { it.word.token }
        val b = theirs.map { it.token }
        // Two equally good matchings: the earliest and the latest. Where they differ, it is ambiguous.
        val early = Alignment.earliest(a, b)
        val late = Alignment.latest(a, b)

        val out = ArrayList<LyricLine>(userLines.size)
        val unmatched = ArrayList<Int>()
        val ambiguous = ArrayList<Int>()
        var wordLines = 0
        var lineOnly = 0
        var syllableWords = 0
        var lastStart = -1L
        val byLine = mine.indices.groupBy { mine[it].line }
        userLines.forEachIndexed { i, line ->
            val idx = byLine[i]
            if (line.text.isBlank() || idx == null) {
                out += LyricLine(line.text, null, emptyList())
                return@forEachIndexed
            }
            val sure = idx.all { early[it] >= 0 && early[it] == late[it] }
            val fromWords = if (useWords && sure) {
                val words = idx.map { theirs[early[it]] }
                val starts = words.map { it.startMs }
                // From one line of the version, or a few in a row (versions split lines differently).
                val close = words.last().line - words.first().line <= MAX_LINES_SPANNED
                if (close && starts.all { it != null } && starts.zipWithNext().all { (x, y) -> x!! <= y!! }) {
                    LyricLine(line.text, starts.first(), idx.mapIndexed { k, m ->
                        val w = mine[m].word
                        LyricCue(w.range.first, w.range.last + 1, words[k].startMs!!, words[k].endMs)
                    })
                } else null
            } else null
            val result = fromWords ?: lineTime(idx, early, late, theirs, candidate)?.let { LyricLine(line.text, it, emptyList()) }
            when {
                result == null -> {
                    out += LyricLine(line.text, null, emptyList())
                    if (idx.any { early[it] != late[it] }) ambiguous += i else unmatched += i
                }
                // Out of order with the lines before: a wrong match, not a time to trust.
                result.startMs!! < lastStart -> {
                    out += LyricLine(line.text, null, emptyList())
                    ambiguous += i
                }
                else -> {
                    out += result
                    lastStart = result.startMs
                    if (result.cues.isNotEmpty()) {
                        wordLines++
                        syllableWords += idx.count { theirs[early[it]].pieces > 1 }
                    } else {
                        lineOnly++
                    }
                }
            }
        }
        // The user's text, character by character: if this ever failed, nothing is applied.
        check(out.size == userLines.size && out.indices.all { out[it].text == userLines[it].text }) { "El texto de la letra ha cambiado" }
        return TransferResult(
            out,
            TransferReport(
                origin = candidate.origin,
                provider = candidate.provider,
                totalLines = userLines.count { it.text.isNotBlank() },
                wordLines = wordLines,
                lineOnlyLines = lineOnly,
                unmatched = unmatched,
                ambiguous = ambiguous,
                syllableWords = syllableWords,
                estimatedWords = checked.level >= SyncLevel.WORD && checked.estimated != null,
            ),
        )
    }

    /**
     * «Usar también su letra»: the version's own text, with its times (only its line times when its
     * word times are estimated). The text is the version's, exactly as the provider gave it.
     */
    fun adopt(checked: CheckedCandidate): TransferResult =
        transfer(checked.candidate.lines.map { LyricLine(it.text, null, emptyList()) }, checked)

    /** The version's line time for a user line, if the line clearly is that line of the version. */
    private fun lineTime(idx: List<Int>, early: IntArray, late: IntArray, theirs: List<TheirWord>, candidate: LyricsCandidate): Long? {
        val first = idx.first()
        val start = early[first]
        if (start < 0 || late[first] != start || !theirs[start].firstInLine) return null
        val home = theirs[start].line
        // Most of its words matched there (or in the next line of the version: lines split differently).
        val matched = idx.count { m ->
            val e = early[m]
            val l = late[m]
            e >= 0 && l >= 0 && theirs[e].line in home..home + 1 && theirs[l].line in home..home + 1
        }
        if (matched < LINE_MATCH * idx.size) return null
        return candidate.lines[home].startMs ?: theirs[start].startMs
    }

    private data class MyWord(val line: Int, val index: Int, val word: LyricsText.Word)

    private class TheirWord(
        val token: String,
        val line: Int,
        val firstInLine: Boolean,
        val startMs: Long?,
        val endMs: Long?,
        val pieces: Int,
    )

    /** The version's words in order, with their times when [withTimes] (and the version has them). */
    private fun theirWords(candidate: LyricsCandidate, withTimes: Boolean): List<TheirWord> {
        val out = ArrayList<TheirWord>()
        candidate.lines.forEachIndexed { j, line ->
            if (line.text.isBlank() || (line.startMs == null && line.pieces.isEmpty())) return@forEachIndexed
            val words = LyricsText.words(line.text)
            val groups = if (withTimes) LyricsText.piecesByWord(line) else null
            var first = true
            words.forEachIndexed { w, word ->
                if (word.token.isEmpty()) return@forEachIndexed
                val pieces = groups?.get(w).orEmpty()
                out += TheirWord(
                    token = word.token,
                    line = j,
                    firstInLine = first,
                    startMs = pieces.firstOrNull()?.startMs,
                    endMs = pieces.lastOrNull()?.endMs,
                    pieces = pieces.size,
                )
                first = false
            }
        }
        return out
    }
}

/** Longest common subsequence, for matching words and lines in order. */
internal object Alignment {
    fun lcsLength(a: List<String>, b: List<String>): Int = suffixTable(a, b)[0]

    /** For each item of [a], the item of [b] it matches (-1: none), choosing the earliest matches. */
    fun earliest(a: List<String>, b: List<String>): IntArray {
        val n = a.size
        val m = b.size
        val dp = suffixTable(a, b)
        val w = m + 1
        val out = IntArray(n) { -1 }
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] && dp[i * w + j] == dp[(i + 1) * w + j + 1] + 1 -> { out[i] = j; i++; j++ }
                dp[(i + 1) * w + j] >= dp[i * w + j + 1] -> i++
                else -> j++
            }
        }
        return out
    }

    /** Like [earliest], choosing the latest matches instead. */
    fun latest(a: List<String>, b: List<String>): IntArray {
        val n = a.size
        val m = b.size
        val reversed = earliest(a.asReversed(), b.asReversed())
        return IntArray(n) { i -> reversed[n - 1 - i].let { if (it < 0) -1 else m - 1 - it } }
    }

    /** dp[i][j] = LCS of a[i:] and b[j:], flattened. */
    private fun suffixTable(a: List<String>, b: List<String>): IntArray {
        val n = a.size
        val m = b.size
        val w = m + 1
        val dp = IntArray((n + 1) * w)
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i * w + j] = if (a[i] == b[j]) dp[(i + 1) * w + j + 1] + 1 else maxOf(dp[(i + 1) * w + j], dp[i * w + j + 1])
            }
        }
        return dp
    }
}
