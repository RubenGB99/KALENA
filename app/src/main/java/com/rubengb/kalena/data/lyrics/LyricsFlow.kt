package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import kotlin.math.abs
import kotlin.math.roundToInt

/** A text to choose in «Buscar letra»: the best version of it and where else the same text is. */
data class TextVersion(
    val checked: CheckedCandidate,
    /** How well it fits the song searched (title, artist, length and, if there is one, the user's lyric), 0..100. */
    val score: Int,
    /** Other versions with exactly the same text (their sources are shown as badges). */
    val same: List<CheckedCandidate>,
) {
    val sources: List<CheckedCandidate> get() = listOf(checked) + same
    fun has(provider: LyricsProvider): Boolean = sources.any { it.candidate.provider == provider }
}

/** One row of «Buscar sincronización»: a source and what it has for the song. */
data class SyncRow(val name: String, val provider: LyricsProvider, val status: SyncRowStatus)

enum class SyncRowStatus { SEARCHING, WORDS, LINES, ESTIMATED, TEXT_ONLY, BROKEN, NOT_FOUND, FAILED, OFF }

/** Two sources that disagree on when a word starts (in the chosen lyric). */
data class WordDisagreement(val line: Int, val startChar: Int, val endChar: Int, val ms: Long, val otherMs: Long) {
    val differenceMs: Long get() = ms - otherMs
}

/** The best times found for the chosen lyric, and how far another source agrees with them. */
data class BestSync(
    val checked: CheckedCandidate,
    val transfer: TransferResult,
    /** Words that got their own time. */
    val timedWords: Int,
    /** Share (0..100) of the lyric's lines that got a time. */
    val coverage: Int,
    /** Another source with real word times, compared word by word (null: none to compare). */
    val comparedWith: CheckedCandidate?,
    /** Words both have and agree on (within [LyricsFlow.AGREE_MS]). */
    val agreed: Int,
    val disagreements: List<WordDisagreement>,
)

/** What is left for the AI once the times found are used. */
enum class AiNeed {
    /** Every line has its words: nothing to do. */
    NONE,

    /** Words where two sources disagree: only those are listened to again. */
    REFINE_WORDS,

    /** Lines with their time but not their words: the AI places the words inside each line. */
    WORDS_IN_LINES,

    /** No times at all: the AI listens to the whole song. */
    FULL,
}

/**
 * The guided lyrics editor without the screens: the texts to choose, what each source has, the
 * best times for the chosen text and what is left for the AI. Pure, tested on its own.
 */
object LyricsFlow {
    /** Two sources agree on a word when they are this close (the same as «far» in the comparison). */
    const val AGREE_MS = ComparedLine.FAR_MS

    /** A lyric «has its words» when at least this share of its lines has them. */
    private const val WORDS_ENOUGH = 0.9

    /** Sources LiriQo asks; shown even when they have nothing, so the user sees they were asked. */
    private val LIRIQO_SOURCES = listOf(LyricsOrigin.APPLE_MUSIC, LyricsOrigin.KUGOU, LyricsOrigin.QQ_MUSIC)

    /** Every version found, checked against the song (and the user's lyric, if any). */
    fun checked(results: Map<LyricsProvider, ProviderResult?>, liriqoOn: Boolean, song: Song, userLines: List<LyricLine>): List<CheckedCandidate> =
        LyricsProvider.entries
            .filter { it != LyricsProvider.LIRIQO || liriqoOn }
            .flatMap { (results[it] as? ProviderResult.Found)?.candidates.orEmpty() }
            .map { CandidateCheck.check(it, song, userLines) }

    // ------------------------------------------------------------------------------ Buscar letra

    /** The texts found, the same text once, best first. */
    fun textVersions(results: Map<LyricsProvider, ProviderResult?>, liriqoOn: Boolean, song: Song, userLines: List<LyricLine>): List<TextVersion> {
        val checked = CandidateCheck.rank(checked(results, liriqoOn, song, userLines))
            .filter { c -> c.candidate.lines.any { it.text.isNotBlank() } }
        val groups = LinkedHashMap<String, MutableList<CheckedCandidate>>()
        for (c in checked) groups.getOrPut(textKey(c.candidate)) { ArrayList() } += c
        return groups.values
            .map { g -> TextVersion(g.first(), score(g.first(), song), g.drop(1)) }
            .sortedByDescending { it.score }
    }

    /** How well a version fits the song: title, artist, length and the user's lyric (0..100). */
    fun score(c: CheckedCandidate, song: Song): Int {
        val cand = c.candidate
        val wantTitle = LyricsText.simple(song.title)
        val title = cand.title?.let(LyricsText::simple)
        val titleFit = when {
            title == null -> 0.5
            title == wantTitle -> 1.0
            title.startsWith(wantTitle) || wantTitle.startsWith(title) -> 0.85
            else -> overlap(title, wantTitle)
        }
        val wantArtist = LyricsText.simple(song.primaryArtist?.name ?: song.albumArtist.orEmpty())
        val artist = cand.artist?.let(LyricsText::simple)
        val artistFit = when {
            artist == null || wantArtist.isEmpty() -> 0.5
            artist == wantArtist || wantArtist in artist || artist in wantArtist -> 1.0
            else -> overlap(artist, wantArtist)
        }
        val d = cand.durationMs
        val durationFit = when {
            d == null || song.durationMs <= 0 -> 0.5
            abs(d - song.durationMs) <= 2_000 -> 1.0
            abs(d - song.durationMs) <= 8_000 -> 0.6
            else -> 0.2
        }
        val fit = 0.45 * titleFit + 0.3 * artistFit + 0.25 * durationFit
        val total = c.textMatch?.let { 0.5 * fit + 0.5 * it } ?: fit
        return (total * 100).roundToInt().coerceIn(0, 100)
    }

    /** The chosen version's text, without times: from now on it is the lyric, exactly as it is. */
    fun textOf(c: CheckedCandidate): List<LyricLine> = c.candidate.lines.map { LyricLine(it.text, null, emptyList()) }

    // ------------------------------------------------------------------------ Buscar sincronización

    /** What each source has for the song, as the rows of «Buscar sincronización». */
    fun syncRows(results: Map<LyricsProvider, ProviderResult?>, liriqoOn: Boolean, song: Song, lines: List<LyricLine>): List<SyncRow> {
        val rows = ArrayList<SyncRow>()
        if (!liriqoOn) {
            rows += SyncRow(LyricsProvider.LIRIQO.label, LyricsProvider.LIRIQO, SyncRowStatus.OFF)
        } else {
            when (val r = results[LyricsProvider.LIRIQO]) {
                null -> LIRIQO_SOURCES.forEach { rows += SyncRow(it.label, LyricsProvider.LIRIQO, SyncRowStatus.SEARCHING) }
                is ProviderResult.Failed -> rows += SyncRow(LyricsProvider.LIRIQO.label, LyricsProvider.LIRIQO, SyncRowStatus.FAILED)
                ProviderResult.NotFound -> LIRIQO_SOURCES.forEach { rows += SyncRow(it.label, LyricsProvider.LIRIQO, SyncRowStatus.NOT_FOUND) }
                is ProviderResult.Found -> {
                    val byOrigin = r.candidates.map { CandidateCheck.check(it, song, lines) }.groupBy { it.candidate.origin }
                    val origins = LIRIQO_SOURCES + byOrigin.keys.filter { it !in LIRIQO_SOURCES }
                    origins.forEach { o ->
                        val name = if (o == LyricsOrigin.LRCLIB) "LRCLIB (vía LiriQo)" else o.label
                        rows += SyncRow(name, LyricsProvider.LIRIQO, byOrigin[o]?.let(::bestStatus) ?: SyncRowStatus.NOT_FOUND)
                    }
                }
            }
        }
        rows += SyncRow(
            LyricsProvider.LRCLIB.label, LyricsProvider.LRCLIB,
            when (val r = results[LyricsProvider.LRCLIB]) {
                null -> SyncRowStatus.SEARCHING
                is ProviderResult.Failed -> SyncRowStatus.FAILED
                ProviderResult.NotFound -> SyncRowStatus.NOT_FOUND
                is ProviderResult.Found -> bestStatus(r.candidates.map { CandidateCheck.check(it, song, lines) })
            },
        )
        return rows
    }

    private fun bestStatus(versions: List<CheckedCandidate>): SyncRowStatus = versions.map { c ->
        when {
            c.wordTimesUsable -> SyncRowStatus.WORDS
            c.lineTimesUsable && c.level >= SyncLevel.WORD && c.estimated != null -> SyncRowStatus.ESTIMATED
            c.lineTimesUsable -> SyncRowStatus.LINES
            c.level == SyncLevel.NONE -> SyncRowStatus.TEXT_ONLY
            else -> SyncRowStatus.BROKEN
        }
    }.minByOrNull { it.ordinal } ?: SyncRowStatus.NOT_FOUND

    /**
     * The best times for [lines] (the chosen lyric, which keeps every character): the version
     * that times most of its lines, with real word times when one comes close (90 %), Apple Music
     * first among equals. Compared word by word with the next source with real word times.
     */
    fun best(results: Map<LyricsProvider, ProviderResult?>, liriqoOn: Boolean, song: Song, lines: List<LyricLine>): BestSync? {
        val total = lines.count { it.text.isNotBlank() }
        if (total == 0) return null
        val usable = CandidateCheck.rank(checked(results, liriqoOn, song, lines)).filter { it.lineTimesUsable }
        val transfers = usable.map { it to TimingTransfer.transfer(lines, it) }
            .filter { (_, t) -> t.report.wordLines + t.report.lineOnlyLines > 0 }
        if (transfers.isEmpty()) return null
        val most = transfers.maxOf { (_, t) -> covered(t) }
        val (checked, transfer) = transfers
            .filter { (_, t) -> covered(t) >= most * WORDS_ENOUGH }
            .maxWith(compareBy<Pair<CheckedCandidate, TransferResult>> { (_, t) -> t.report.wordLines }.thenByDescending { (c, _) -> usable.indexOf(c) })
        val other = transfers.firstOrNull { (c, t) -> c !== checked && c.wordTimesUsable && c.candidate.origin != checked.candidate.origin && t.report.wordLines > 0 }
        val (agreed, disagreements) = if (other != null && checked.wordTimesUsable) compare(transfer.lines, other.second.lines) else 0 to emptyList()
        return BestSync(
            checked = checked,
            transfer = transfer,
            timedWords = transfer.lines.sumOf { it.cues.size },
            coverage = (covered(transfer) * 100 / total),
            comparedWith = other?.first?.takeIf { checked.wordTimesUsable },
            agreed = agreed,
            disagreements = disagreements,
        )
    }

    private fun covered(t: TransferResult) = t.report.wordLines + t.report.lineOnlyLines

    /** Word by word (same lyric, so the same characters): how many agree and where they do not. */
    fun compare(mine: List<LyricLine>, theirs: List<LyricLine>): Pair<Int, List<WordDisagreement>> {
        var agreed = 0
        val out = ArrayList<WordDisagreement>()
        mine.forEachIndexed { i, line ->
            val other = theirs.getOrNull(i)?.cues?.associateBy { it.startChar } ?: return@forEachIndexed
            for (c in line.cues) {
                val o = other[c.startChar] ?: continue
                if (abs(c.startMs - o.startMs) <= AGREE_MS) agreed++
                else out += WordDisagreement(i, c.startChar, c.endChar, c.startMs, o.startMs)
            }
        }
        return agreed to out
    }

    // -------------------------------------------------------------------------------------- IA

    /** What is left for the AI in [lines] (with [disagreements] from comparing two sources). */
    fun aiNeed(lines: List<LyricLine>, disagreements: List<WordDisagreement> = emptyList()): AiNeed {
        val sung = lines.filter { it.text.isNotBlank() }
        if (sung.isEmpty() || sung.none { it.startMs != null }) return AiNeed.FULL
        val withWords = sung.count { it.cues.size >= 2 || (it.cues.size == 1 && LyricsText.words(it.text).count { w -> w.token.isNotEmpty() } <= 1) }
        if (withWords < sung.size * WORDS_ENOUGH) return AiNeed.WORDS_IN_LINES
        return if (disagreements.isNotEmpty()) AiNeed.REFINE_WORDS else AiNeed.NONE
    }

    /** Lines with a word two sources disagree on, to mark them in the karaoke. */
    fun doubtfulLines(disagreements: List<WordDisagreement>): Set<Int> = disagreements.map { it.line }.toSet()

    // ----------------------------------------------------------------------------------- Texts

    fun statusText(s: SyncRowStatus): String = when (s) {
        SyncRowStatus.SEARCHING -> "Buscando…"
        SyncRowStatus.WORDS -> "Encontrada · Palabras"
        SyncRowStatus.LINES -> "Encontrada · Líneas"
        SyncRowStatus.ESTIMATED -> "Palabras estimadas · Líneas"
        SyncRowStatus.TEXT_ONLY -> "Solo texto"
        SyncRowStatus.BROKEN -> "Tiempos con fallos"
        SyncRowStatus.NOT_FOUND -> "Sin resultados"
        SyncRowStatus.FAILED -> "No responde"
        SyncRowStatus.OFF -> "Desactivado"
    }

    /** «Sincronización por palabra», as the best result says it. */
    fun syncText(b: BestSync): String = when {
        b.transfer.report.wordLines > 0 && b.transfer.report.lineOnlyLines == 0 -> "Sincronización por palabra"
        b.transfer.report.wordLines > 0 -> "Por palabra y por línea"
        b.checked.estimated != null && b.checked.level >= SyncLevel.WORD -> "Por línea (sus palabras son estimadas)"
        else -> "Sincronización por línea"
    }

    /** «356 palabras · 97 % de las líneas». */
    fun bestFacts(b: BestSync): String = buildList {
        if (b.timedWords > 0) add("${b.timedWords} palabras")
        add("${b.coverage} % de las líneas")
    }.joinToString(" · ")

    /** How the other source agrees, in a sentence (null: nothing compared). */
    fun agreementText(b: BestSync): String? {
        val other = b.comparedWith ?: return null
        val name = LyricsSearchModel.sourceLabel(other.candidate)
        val n = b.disagreements.size
        return when {
            b.agreed + n == 0 -> null
            n == 0 -> "Coincide con $name en las ${b.agreed} palabras que comparten."
            n == 1 -> "Coincide con $name en ${b.agreed} palabras; en 1 no coinciden."
            else -> "Coincide con $name en ${b.agreed} palabras; en $n no coinciden."
        }
    }

    private fun textKey(c: LyricsCandidate): String = c.lines.joinToString("\n") { LyricsText.simple(it.text) }.trim()

    /** Share of words of [a] also in [b] (0..1). */
    private fun overlap(a: String, b: String): Double {
        val x = a.split(' ').filter { it.isNotEmpty() }.toSet()
        val y = b.split(' ').filter { it.isNotEmpty() }.toSet()
        if (x.isEmpty() || y.isEmpty()) return 0.0
        return (x intersect y).size.toDouble() / maxOf(x.size, y.size)
    }
}
