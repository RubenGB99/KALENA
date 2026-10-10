package com.rubengb.kalena.medir

import com.rubengb.kalena.data.lyrics.LiriqoSource
import com.rubengb.kalena.data.lyrics.LrclibSource
import com.rubengb.kalena.data.lyrics.LyricsFlow
import com.rubengb.kalena.data.lyrics.LyricsProvider
import com.rubengb.kalena.data.lyrics.LyricsSearchModel
import com.rubengb.kalena.data.lyrics.ProviderResult
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.lyricsai.AiLine
import com.rubengb.kalena.lyricsai.AiLyricLines
import com.rubengb.kalena.lyricsai.AiModelStore
import com.rubengb.kalena.lyricsai.AiRefine
import com.rubengb.kalena.lyricsai.AiStage
import com.rubengb.kalena.lyricsai.Dispute
import com.rubengb.kalena.lyricsai.alignAudio
import com.rubengb.kalena.lyricsai.alignLines
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Mide la IA rápida (2.15) con una canción de Jellyfin preparada por e2e/ia_rapida.py:
 *
 *     medir <entrada.json> <carpeta de trabajo> [anterior]
 *
 * - «Por líneas»: la letra de Jellyfin con solo sus tiempos de línea, por el camino rápido
 *   (alignLines: solo los trozos cantados, sin segunda pasada salvo coros). Tiempo por fase y
 *   precisión palabra a palabra contra la letra de Jellyfin (la referencia, sin validar a mano).
 * - «Fuentes»: LRCLIB y LiriQo para el texto de Jellyfin, el mejor resultado y las palabras en que
 *   dos fuentes no coinciden; la IA repasa solo esas (alignLines con esas líneas + AiRefine).
 *   Cuántas de esas palabras quedan a ≤ 150 ms de la referencia antes y después.
 * - Con «anterior»: también el camino de antes (alignAudio, canción entera), para comparar en la
 *   misma máquina.
 *
 * Solo escribe cifras y el nombre de la canción; nunca letras ni credenciales.
 */
fun main(args: Array<String>) {
    val json = Json { ignoreUnknownKeys = true }
    val input = json.parseToJsonElement(File(args[0]).readText()).jsonObject
    val work = File(args[1])
    val previous = args.getOrNull(2) == "anterior"
    val name = input.getValue("nombre").jsonPrimitive.content
    val reference = input.getValue("letra").jsonArray.map { lineOf(it.jsonObject) }
    val mix = readMix(File(input.getValue("mezcla").jsonPrimitive.content))
    val song = Song(
        id = "medir", title = input.getValue("titulo").jsonPrimitive.content,
        artists = listOf(ArtistRef(null, input.getValue("artista").jsonPrimitive.content)), albumArtist = null, album = null, albumId = null,
        durationMs = input.getValue("duracion_ms").jsonPrimitive.long, trackNumber = null, discNumber = null, year = null, artwork = null,
        isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = true,
    )
    val out = StringBuilder()
    val cores = Runtime.getRuntime().availableProcessors()
    val store = AiModelStore(work, OkHttpClient(), json)
    val download = System.currentTimeMillis()
    runBlocking { store.download() }
    val manifest = store.manifest() ?: error("Sin modelos")
    out.appendLine("### $name")
    out.appendLine()
    out.appendLine("$cores núcleos; la IA usa ${(cores / 2).coerceIn(1, 4)} hilos, como en el móvil. Canción de ${clock(song.durationMs)}. Modelos: ${clock(System.currentTimeMillis() - download)} (descarga, aparte).")
    out.appendLine()
    out.appendLine("| Modo | Separar la voz | Colocar palabras | Coros | Resto | Total | Resultado |")
    out.appendLine("|---|---|---|---|---|---|---|")
    val details = ArrayList<String>()
    val withWords = reference.indices.filter { reference[it].cues.size >= 2 }

    JvmModels(store, manifest).use { models ->
        // Por líneas: lo que hace Kalena cuando la letra solo trae tiempos de línea.
        val lineOnly = reference.map { LyricLine(it.text, it.startMs, emptyList()) }
        run {
            // Una sola pasada aceptando todas las líneas; luego, cada umbral se queda con las que lo superan.
            val ai = AiLyricLines.toAiLines(lineOnly)
            val watch = Watch()
            val result = alignLines(models, copy(mix), ai, null, { stage, _ -> watch.stage(stage) }, minConfidence = 0.0)
            val total = watch.end()
            val conf = result.report.lines.associate { it.index to it.confidence }
            fun at(cut: Double): Triple<Int, Int, Int> {
                val kept = result.report.lines.filter { it.timed && it.confidence >= cut }.map { it.index }.toSet()
                val (ok, n) = precision(ai, reference, withWords.filter { it in kept })
                return Triple(kept.size, ok, n)
            }
            val (lines30, ok30, n30) = at(0.30)
            out.appendLine(
                "| Por líneas (rápida) | ${watch.text(AiStage.SEPARATING_LEAD)} | ${watch.text(AiStage.ALIGNING)} | ${watch.text(AiStage.SEPARATING_VOCALS)} | " +
                    "${watch.text(AiStage.FINISHING)} | **${clock(total)}** | con el umbral actual (0,30): $lines30 de ${result.report.total} líneas; " +
                    (if (n30 > 0) "${pct(ok30, n30)} de $n30 palabras a ≤ 150 ms" else "sin referencia por palabra") + " |",
            )
            details += "- Por líneas: audio separado ${result.vocalsSeconds} s de ${song.durationMs / 1000} s. Según el umbral de confianza:"
            details += ""
            details += "| Umbral | Líneas con tiempo | Palabras a ≤ 150 ms |"
            details += "|---|---|---|"
            for (cut in listOf(0.0, 0.05, 0.10, 0.15, 0.20, 0.25, 0.30)) {
                val (k, ok, n) = at(cut)
                details += "| %.2f | $k de ${result.report.total} | ${if (n > 0) "${pct(ok, n)} de $n" else "—"} |".format(cut)
            }
            details += ""
            if (conf.isNotEmpty()) details += "- Confianza de las líneas: mediana %.2f.".format(conf.values.sorted()[conf.size / 2])
        }
        if (previous) {
            val ai = AiLyricLines.toAiLines(lineOnly)
            val watch = Watch()
            val result = alignAudio(models, copy(mix), ai, true, null) { stage, _ -> watch.stage(stage) }
            val total = watch.end()
            val (n150, n) = precision(ai, reference, withWords)
            out.appendLine(
                "| Por líneas (antes) | ${watch.text(AiStage.SEPARATING_LEAD)} | ${watch.text(AiStage.ALIGNING)} | ${watch.text(AiStage.SEPARATING_VOCALS)} | " +
                    "${watch.text(AiStage.FINISHING)} | **${clock(total)}** | ${result.report.timed} de ${result.report.total} líneas; " +
                    (if (n > 0) "${pct(n150, n)} de $n palabras a ≤ 150 ms" else "sin referencia por palabra") + " |",
            )
        }

        // Fuentes: el mejor resultado para el texto de Jellyfin y las palabras en que no coinciden.
        val client = OkHttpClient()
        val results = mapOf(
            LyricsProvider.LRCLIB to LrclibSource(client, json).candidates(song),
            LyricsProvider.LIRIQO to LiriqoSource(client, json).candidates(song),
        )
        results.forEach { (p, r) ->
            details += "- ${p.label}: " + when (r) {
                is ProviderResult.Found -> r.candidates.joinToString { LyricsSearchModel.sourceLabel(it) }
                ProviderResult.NotFound -> "no la tiene"
                is ProviderResult.Failed -> "no responde (${r.reason})"
            }
        }
        val text = reference.map { LyricLine(it.text, null, emptyList()) }
        // Cada versión: qué tiene de verdad, por qué no se usaría y cuánto encaja con la letra de Jellyfin.
        LyricsFlow.checked(results, true, song, text).forEach { c ->
            val t = if (c.lineTimesUsable) com.rubengb.kalena.data.lyrics.TimingTransfer.transfer(text, c).report else null
            details += "  - ${LyricsSearchModel.sourceLabel(c.candidate)} (${c.candidate.originLabel}, dice «${c.candidate.declaredSync}»): " +
                "${LyricsSearchModel.levelLabel(c)}; ${c.timedLines} líneas con tiempo, ${c.wordLines} con palabras" +
                (c.estimated?.let { "; estimada" } ?: "") +
                (if (c.problems.isNotEmpty()) "; fallos: ${c.problems.joinToString()}" else "") +
                (if (c.wordProblems.isNotEmpty()) "; fallos en palabras: ${c.wordProblems.joinToString()}" else "") +
                (if (c.warnings.isNotEmpty()) "; ${c.warnings.size} avisos (otra canción o duración)" else "") +
                (c.textMatch?.let { "; encaja ${(it * 100).toInt()} %" } ?: "") +
                (t?.let { "; en la letra de Jellyfin: ${it.wordLines} líneas por palabra y ${it.lineOnlyLines} por línea" } ?: "")
        }
        val best = LyricsFlow.best(results, true, song, text)
        if (best == null) {
            out.appendLine("| Fuentes | | | | | | ninguna fuente con tiempos |")
        } else {
            val source = LyricsSearchModel.sourceLabel(best.checked.candidate)
            val vs = best.comparedWith?.let { LyricsSearchModel.sourceLabel(it.candidate) }
            val (src150, srcN) = sourcePrecision(best.transfer.lines, reference, withWords)
            details += "- Mejor resultado: $source (${LyricsFlow.syncText(best)}, ${best.coverage} % de las líneas)" +
                (if (srcN > 0) "; contra Jellyfin, ${pct(src150, srcN)} de $srcN palabras a ≤ 150 ms" else "") +
                (vs?.let { "; comparado con $it: ${best.agreed} palabras coinciden y ${best.disagreements.size} no" } ?: "; sin otra fuente palabra a palabra para comparar") + "."
            if (best.disagreements.isEmpty()) {
                out.appendLine("| Palabras en duda | | | | | — | ninguna: no hace falta la IA |")
            } else {
                val disputes = best.disagreements.map { Dispute(it.line, it.startChar, it.otherMs) }
                val ai = AiLyricLines.toAiLines(best.transfer.lines)
                val watch = Watch()
                alignLines(models, copy(mix), ai, disputes.map { it.line }.toSet(), { stage, _ -> watch.stage(stage) })
                val total = watch.end()
                val judged = AiRefine.decide(best.transfer.lines, ai, disputes)
                // Antes y después, contra la referencia (solo las palabras en duda que la referencia tiene).
                var before = 0
                var after = 0
                var n = 0
                for (d in best.disagreements) {
                    val truth = reference.getOrNull(d.line)?.cues?.firstOrNull { it.startChar == d.startChar }?.startMs ?: continue
                    val now = judged.lines[d.line].cues.firstOrNull { it.startChar == d.startChar }?.startMs ?: continue
                    n++
                    if (abs(d.ms - truth) <= 150) before++
                    if (abs(now - truth) <= 150) after++
                }
                out.appendLine(
                    "| ${disputes.size} palabras en duda | ${watch.text(AiStage.SEPARATING_LEAD)} | ${watch.text(AiStage.ALIGNING)} | ${watch.text(AiStage.SEPARATING_VOCALS)} | " +
                        "${watch.text(AiStage.FINISHING)} | **${clock(total)}** | ${judged.changed} cambiadas, ${judged.confirmed} confirmadas, " +
                        "${disputes.size - judged.changed - judged.confirmed} sin decidir" +
                        (if (n > 0) "; a ≤ 150 ms de Jellyfin: ${pct(before, n)} antes → ${pct(after, n)} después ($n)" else "") + " |",
                )
            }
        }
        details += "- Cargar los modelos: ${clock(models.loadMs)} en total (incluido arriba)."
    }
    println(out.toString())
    println(details.joinToString("\n"))
}

private fun lineOf(o: JsonObject): LyricLine {
    val text = o.getValue("texto").jsonPrimitive.content
    val words = (o["palabras"] as? JsonArray).orEmpty().map { it.jsonObject }.sortedBy { it.getValue("pos").jsonPrimitive.int }
    val cues = words.mapIndexed { i, w ->
        val pos = w.getValue("pos").jsonPrimitive.int.coerceIn(0, text.length)
        val end = words.getOrNull(i + 1)?.getValue("pos")?.jsonPrimitive?.int?.coerceIn(pos, text.length) ?: text.length
        LyricCue(pos, end, w.getValue("inicio").jsonPrimitive.long, null)
    }
    return LyricLine(text, o["inicio"]?.jsonPrimitive?.longOrNull, cues)
}

/** La mezcla en float32, estéreo intercalado, 44,1 kHz (ffmpeg -f f32le -ac 2 -ar 44100). */
private fun readMix(file: File): Array<FloatArray> {
    val buffer = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    val frames = buffer.remaining() / 2
    val left = FloatArray(frames)
    val right = FloatArray(frames)
    for (i in 0 until frames) {
        left[i] = buffer.get()
        right[i] = buffer.get()
    }
    return arrayOf(left, right)
}

private fun copy(mix: Array<FloatArray>) = Array(mix.size) { mix[it].copyOf() }

/** Palabras de la IA a ≤ 150 ms de la referencia (las líneas que la IA cronometró). */
private fun precision(ai: List<AiLine>, reference: List<LyricLine>, considered: List<Int>): Pair<Int, Int> {
    var ok = 0
    var n = 0
    for (i in considered) {
        val line = ai[i]
        if (!line.timed) continue
        for (w in line.words) {
            val start = w.startMs ?: continue
            val truth = reference[i].cues.firstOrNull { it.startChar >= w.startChar && it.startChar < w.endChar }?.startMs ?: continue
            n++
            if (abs(start - truth) <= 150) ok++
        }
    }
    return ok to n
}

/** Lo mismo para los tiempos de una fuente puestos en la letra de Jellyfin. */
private fun sourcePrecision(lines: List<LyricLine>, reference: List<LyricLine>, considered: List<Int>): Pair<Int, Int> {
    var ok = 0
    var n = 0
    for (i in considered) {
        for (c in lines.getOrNull(i)?.cues.orEmpty()) {
            val truth = reference[i].cues.firstOrNull { it.startChar == c.startChar }?.startMs ?: continue
            n++
            if (abs(c.startMs - truth) <= 150) ok++
        }
    }
    return ok to n
}

/** Cuánto dura cada fase (de un cambio de fase al siguiente). */
private class Watch {
    private val start = System.currentTimeMillis()
    private var current: AiStage? = null
    private var since = start
    private val spent = HashMap<AiStage, Long>()

    fun stage(s: AiStage) {
        if (s == current) return
        val now = System.currentTimeMillis()
        current?.let { spent[it] = (spent[it] ?: 0) + now - since }
        current = s
        since = now
    }

    fun end(): Long {
        val now = System.currentTimeMillis()
        current?.let { spent[it] = (spent[it] ?: 0) + now - since }
        current = null
        return now - start
    }

    fun text(s: AiStage): String = spent[s]?.let(::clock) ?: "—"
}

private fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

private fun pct(a: Int, b: Int): String = if (b == 0) "—" else "${a * 100 / b} %"
