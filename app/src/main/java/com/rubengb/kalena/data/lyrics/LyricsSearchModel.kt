package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import java.util.Locale
import kotlin.math.abs

/** Where «Buscar letra y tiempos» asks. Blocking calls: the screen runs them off the main thread. */
class LyricsSources(
    val lrclib: (Song) -> ProviderResult,
    val liriqo: (Song) -> ProviderResult,
)

/** What the search screen shows for each provider. */
sealed interface ProviderStatus {
    /** Turned off in Settings (LiriQo): not asked. */
    data object Off : ProviderStatus
    data object Searching : ProviderStatus
    data class Found(val versions: Int) : ProviderStatus
    data object NothingFound : ProviderStatus

    /** Could not ask: never shown as «no lyrics». */
    data class Failed(val reason: String, val retryable: Boolean) : ProviderStatus
}

/** The versions found, checked and in order, in the groups the screen shows them. */
data class SearchState(
    val providers: Map<LyricsProvider, ProviderStatus>,
    /** Real times (word or line): best first. */
    val real: List<CheckedCandidate>,
    /** Word times estimated, not measured: only their line times are used. */
    val estimated: List<CheckedCandidate>,
    /** Only the text, without times. */
    val textOnly: List<CheckedCandidate>,
    /** Times with problems: only their text could be used. */
    val broken: List<CheckedCandidate>,
) {
    val searching: Boolean get() = providers.values.any { it == ProviderStatus.Searching }
    val all: List<CheckedCandidate> get() = real + estimated + textOnly + broken
}

/** A line of a version next to the same line in another one, to compare their times. */
data class ComparedLine(val text: String, val startMs: Long, val otherMs: Long?) {
    val differenceMs: Long? get() = otherMs?.let { startMs - it }

    /** Far enough apart to hear it (more than 0,15 s). */
    val far: Boolean get() = differenceMs?.let { abs(it) > FAR_MS } ?: false

    companion object {
        const val FAR_MS = 150L
    }
}

/** The search screen without the screen: states, groups, comparisons and texts. Pure, tested on its own. */
object LyricsSearchModel {

    /** [results]: what each provider answered (null: still searching); [liriqoOn]: LiriQo turned on. */
    fun state(results: Map<LyricsProvider, ProviderResult?>, liriqoOn: Boolean, song: Song, userLines: List<LyricLine>): SearchState {
        val statuses = LinkedHashMap<LyricsProvider, ProviderStatus>()
        val checked = ArrayList<CheckedCandidate>()
        for (provider in LyricsProvider.entries) {
            if (provider == LyricsProvider.LIRIQO && !liriqoOn) {
                statuses[provider] = ProviderStatus.Off
                continue
            }
            statuses[provider] = when (val r = results[provider]) {
                null -> ProviderStatus.Searching
                ProviderResult.NotFound -> ProviderStatus.NothingFound
                is ProviderResult.Failed -> ProviderStatus.Failed(r.reason, r.retryable)
                is ProviderResult.Found -> {
                    r.candidates.mapTo(checked) { CandidateCheck.check(it, song, userLines) }
                    ProviderStatus.Found(r.candidates.size)
                }
            }
        }
        val ranked = CandidateCheck.rank(checked)
        return SearchState(
            providers = statuses,
            real = ranked.filter { it.lineTimesUsable && it.estimated == null },
            estimated = ranked.filter { it.lineTimesUsable && it.estimated != null },
            textOnly = ranked.filter { it.level == SyncLevel.NONE && it.problems.isEmpty() },
            broken = ranked.filter { !it.lineTimesUsable && !(it.level == SyncLevel.NONE && it.problems.isEmpty()) },
        )
    }

    /** The version to compare [chosen] with: the best other one with line times. */
    fun otherFor(chosen: CheckedCandidate, state: SearchState): CheckedCandidate? =
        (state.real + state.estimated).firstOrNull { it !== chosen && it.lineTimesUsable }

    /**
     * The first [max] timed lines of [chosen] with the start of the same line in [other] (matched
     * in order, only when there is no doubt which line it is).
     */
    fun compare(chosen: CheckedCandidate, other: CheckedCandidate?, max: Int = 8): List<ComparedLine> {
        val mine = chosen.candidate.lines.filter { it.startMs != null && it.text.isNotBlank() }
        val theirs = other?.candidate?.lines?.filter { it.startMs != null && it.text.isNotBlank() }.orEmpty()
        val a = mine.map { LyricsText.simple(it.text) }
        val b = theirs.map { LyricsText.simple(it.text) }
        val early = Alignment.earliest(a, b)
        val late = Alignment.latest(a, b)
        return mine.indices.take(max).map { i ->
            val j = early[i].takeIf { it >= 0 && it == late[i] }
            ComparedLine(mine[i].text, mine[i].startMs!!, j?.let { theirs[it].startMs })
        }
    }

    // ------------------------------------------------------------------------------------ Texts

    /** «Apple Music · vía LiriQo», «LRCLIB». */
    fun sourceLabel(c: LyricsCandidate): String =
        if (c.provider == LyricsProvider.LIRIQO) "${c.origin.label} · vía LiriQo" else c.origin.label

    /** What the version really has, as the badge says it. */
    fun levelLabel(c: CheckedCandidate): String = when {
        c.level == SyncLevel.NONE -> "Solo texto"
        c.level >= SyncLevel.WORD && c.estimated != null -> "Palabras estimadas"
        c.level >= SyncLevel.WORD && c.wordProblems.isEmpty() -> "Palabra a palabra"
        else -> "Por línea"
    }

    /** About syllables: what the source has and what Kalena keeps. Null when there are none. */
    fun syllableNote(c: CheckedCandidate): String? =
        if (c.syllableLines > 0 && c.wordTimesUsable) {
            "La fuente trae sílabas en ${c.syllableLines} de ${c.wordLines} líneas. Kalena guarda el comienzo de cada palabra: no es karaoke por sílabas."
        } else null

    /** About estimated word times: what they are and what is used of them. Null for real ones. */
    fun estimatedNote(c: CheckedCandidate): String? = c.estimated?.let {
        "$it. Se usarán solo sus tiempos de línea."
    }

    /** One line about a version: length, lines with time and match with the user's lyric. */
    fun facts(c: CheckedCandidate): String = buildList {
        c.candidate.durationMs?.let { add("Dura ${clock(it)}") }
        if (c.timedLines > 0) add("${c.timedLines} líneas con tiempo")
        c.textMatch?.let { add("Coincide con tu letra: ${(it * 100).toInt()} %") }
    }.joinToString(" · ")

    /** The summary shown in «Revisar» after using a version. */
    fun summary(r: TransferReport, sourceLabel: String): String {
        val timed = r.wordLines + r.lineOnlyLines
        if (timed == 0) return "Letra de $sourceLabel, sin tiempos. Aún no está guardado."
        val how = when {
            r.wordLines > 0 && r.lineOnlyLines == 0 -> "palabra a palabra"
            r.wordLines > 0 -> "${r.wordLines} palabra a palabra y ${r.lineOnlyLines} por línea"
            else -> "por línea"
        }
        val parts = mutableListOf("Tiempos de $sourceLabel, $how: $timed de ${r.totalLines} líneas.")
        if (r.estimatedWords) parts += "Sus palabras eran estimadas: solo se han usado los tiempos de línea."
        if (r.syllableWords > 0) parts += "La fuente traía sílabas; se guarda el comienzo de cada palabra."
        val untimed = r.unmatched.size + r.ambiguous.size
        if (untimed > 0) {
            parts += if (untimed == 1) "1 línea sin tiempo: no encajaba sin dudas." else "$untimed líneas sin tiempo: no encajaban sin dudas."
        }
        parts += "Aún no está guardado."
        return parts.joinToString(" ")
    }

    fun clock(ms: Long): String = String.format(Locale.ROOT, "%d:%02d", ms / 60_000, ms / 1000 % 60)

    /** «0:13.69» */
    fun stamp(ms: Long): String = String.format(Locale.ROOT, "%d:%02d.%02d", ms / 60_000, ms / 1000 % 60, ms % 1000 / 10)

    /** «+0,27» */
    fun seconds(ms: Long): String = String.format(Locale.ROOT, "%+.2f", ms / 1000.0).replace('.', ',')
}
