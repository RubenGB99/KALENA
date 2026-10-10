package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import kotlin.math.abs
import kotlin.math.sqrt

/** The sync a version really has, measured in its data (not what the provider says). */
enum class SyncLevel { NONE, LINE, WORD, SYLLABLE }

/** A version after [CandidateCheck] has looked at it: what it really has and what is wrong with it. */
data class CheckedCandidate(
    val candidate: LyricsCandidate,
    val level: SyncLevel,
    /** Lines with text and a time. */
    val timedLines: Int,
    /** Of those, lines with the time of every word. */
    val wordLines: Int,
    /** Of those, lines with a word in several pieces (syllables). */
    val syllableLines: Int,
    /** Why its word times look estimated (spread over the line, not measured); null: they look real. */
    val estimated: String?,
    /** Problems in its times that make them unusable (out of order, past the end…). */
    val problems: List<String>,
    /** Problems in its word times only: then only its line times can be used. */
    val wordProblems: List<String>,
    /** Another song or another version of it (different title, artist or length). */
    val warnings: List<String>,
    /** Share of the user's lines (0..1) found in this version; null when there is nothing to compare. */
    val textMatch: Float?,
) {
    val sameRecording: Boolean get() = warnings.isEmpty()

    /** Its line times can be used. */
    val lineTimesUsable: Boolean get() = level >= SyncLevel.LINE && problems.isEmpty()

    /** Its word times are real and can be used. An estimate never counts as real. */
    val wordTimesUsable: Boolean get() = lineTimesUsable && level >= SyncLevel.WORD && estimated == null && wordProblems.isEmpty()
}

/** Looks at what a provider gave: the real sync level, estimated word times, broken times, other versions. */
object CandidateCheck {
    /** Same length as LRCLIB's own exact match: ±2 s. */
    private const val DURATION_SLACK_MS = 2_000L

    /** Below this spread of time per letter, the words were shared out by length, not measured. */
    private const val ESTIMATED_SPREAD = 0.08

    fun check(candidate: LyricsCandidate, song: Song, userLines: List<LyricLine> = emptyList()): CheckedCandidate {
        val lines = candidate.lines
        val timed = lines.filter { it.startMs != null && it.text.isNotBlank() }
        var wordLines = 0
        var syllableLines = 0
        for (line in timed) {
            val groups = LyricsText.piecesByWord(line) ?: continue
            val words = LyricsText.words(line.text)
            // Every word (punctuation aside) has its own time.
            val complete = words.indices.all { words[it].token.isEmpty() || groups[it].isNotEmpty() } && groups.any { it.isNotEmpty() }
            if (!complete) continue
            wordLines++
            if (groups.any { it.size >= 2 }) syllableLines++
        }
        val level = when {
            timed.isEmpty() -> SyncLevel.NONE
            wordLines * 2 < timed.size -> SyncLevel.LINE
            syllableLines * 5 >= wordLines -> SyncLevel.SYLLABLE
            else -> SyncLevel.WORD
        }
        return CheckedCandidate(
            candidate = candidate,
            level = level,
            timedLines = timed.size,
            wordLines = wordLines,
            syllableLines = syllableLines,
            estimated = if (level >= SyncLevel.WORD) estimated(candidate) else null,
            problems = problems(timed, candidate.durationMs ?: song.durationMs.takeIf { it > 0 }),
            wordProblems = wordProblems(timed),
            warnings = warnings(candidate, song),
            textMatch = textMatch(lines, userLines),
        )
    }

    /** Best first: real times, the same recording, word times, Apple Music (checked by ear), closest to the user's lyric. */
    fun rank(checked: List<CheckedCandidate>): List<CheckedCandidate> = checked.sortedWith(
        compareBy<CheckedCandidate> {
            when {
                it.lineTimesUsable && it.estimated == null -> 0
                it.lineTimesUsable -> 1
                it.level == SyncLevel.NONE && it.problems.isEmpty() -> 2
                else -> 3
            }
        }
            .thenBy { if (it.sameRecording) 0 else 1 }
            .thenByDescending { if (it.wordTimesUsable) 2 else if (it.lineTimesUsable) 1 else 0 }
            .thenBy { if (it.candidate.origin == LyricsOrigin.APPLE_MUSIC) 0 else 1 }
            .thenByDescending { it.textMatch ?: 0f }
    )

    /**
     * Word times shared out over the line by length look alike: every word takes the same time
     * per letter. Real singing does not (held notes, quick words). Also when the provider says so.
     */
    private fun estimated(candidate: LyricsCandidate): String? {
        if ("wordsync" in candidate.originLabel.lowercase()) {
            return "La fuente reparte las palabras de cada línea; no están medidas"
        }
        val spreads = candidate.lines.mapNotNull { line ->
            val pieces = line.pieces.filter { it.endMs != null && it.text.isNotBlank() }
            if (pieces.size < 3) return@mapNotNull null
            // A share by length may or may not count the space after the word: the closest one.
            (0..1).mapNotNull { extra ->
                val perLetter = pieces.map { (it.endMs!! - it.startMs).toDouble() / (it.text.trim().length + extra).coerceAtLeast(1) }
                val mean = perLetter.average()
                if (mean <= 0) null else sqrt(perLetter.sumOf { (it - mean) * (it - mean) } / perLetter.size) / mean
            }.minOrNull()
        }
        if (spreads.isEmpty()) return null
        val median = spreads.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }
        return if (median < ESTIMATED_SPREAD) "Todas las palabras duran lo mismo por letra: están repartidas, no medidas" else null
    }

    private fun problems(timed: List<CandidateLine>, durationMs: Long?): List<String> {
        // Only text: no times to check.
        if (timed.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val starts = timed.map { it.startMs!! }
        if (starts.size < 3) out += "Muy pocas líneas con tiempo"
        if (starts.size > 1 && starts.distinct().size == 1) out += "Todas las líneas en el mismo instante"
        if (starts.any { it < 0 }) out += "Tiempos negativos"
        val zeros = starts.count { it == 0L }
        if (zeros > 1) out += "$zeros líneas en el segundo 0"
        val disorder = starts.zipWithNext().count { (a, b) -> b < a }
        if (disorder > 0) out += "$disorder líneas desordenadas"
        val badEnd = timed.count { it.endMs != null && it.endMs <= it.startMs!! }
        if (badEnd > 0) out += "$badEnd líneas acaban antes de empezar"
        if (durationMs != null && durationMs > 0) {
            val late = starts.count { it > durationMs + DURATION_SLACK_MS }
            if (late > 0) out += "$late líneas después del final de la canción"
        }
        return out
    }

    private fun wordProblems(timed: List<CandidateLine>): List<String> {
        val pieces = timed.flatMap { it.pieces }
        val out = ArrayList<String>()
        val reversed = pieces.count { it.endMs != null && it.endMs < it.startMs }
        if (reversed > 0) out += "$reversed palabras acaban antes de empezar"
        if (pieces.any { it.startMs < 0 }) out += "Palabras con tiempos negativos"
        val disorder = timed.count { l -> l.pieces.zipWithNext().any { (a, b) -> b.startMs < a.startMs } }
        if (disorder > 0) out += "$disorder líneas con las palabras desordenadas"
        return out
    }

    private fun warnings(candidate: LyricsCandidate, song: Song): List<String> {
        val out = ArrayList<String>()
        val title = candidate.title?.let(LyricsText::simple)
        val artist = candidate.artist?.let(LyricsText::simple)
        val wantArtist = LyricsText.simple(song.primaryArtist?.name ?: song.albumArtist.orEmpty())
        if ((title != null && !title.startsWith(LyricsText.simple(song.title))) ||
            (artist != null && wantArtist.isNotEmpty() && wantArtist !in artist)
        ) {
            out += "Puede ser otra canción: «${candidate.title.orEmpty()}» de ${candidate.artist.orEmpty()}"
        }
        val d = candidate.durationMs
        if (d != null && song.durationMs > 0 && abs(d - song.durationMs) > DURATION_SLACK_MS) {
            out += "Dura ${clock(d)} y tu canción ${clock(song.durationMs)}: puede ser otra versión"
        }
        return out
    }

    /** Share of the user's lines that this version has, in the same order. */
    private fun textMatch(lines: List<CandidateLine>, userLines: List<LyricLine>): Float? {
        val mine = userLines.map { LyricsText.simple(it.text) }.filter { it.isNotEmpty() }
        val theirs = lines.map { LyricsText.simple(it.text) }.filter { it.isNotEmpty() }
        if (mine.isEmpty() || theirs.isEmpty()) return null
        return Alignment.lcsLength(mine, theirs).toFloat() / mine.size
    }

    private fun clock(ms: Long): String = String.format(java.util.Locale.ROOT, "%d:%02d", ms / 60_000, ms / 1000 % 60)
}
