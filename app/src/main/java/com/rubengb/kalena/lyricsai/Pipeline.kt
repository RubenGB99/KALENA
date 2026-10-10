package com.rubengb.kalena.lyricsai

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How a separation model is used (from the models' manifest). */
class SeparationSpec(
    val sampleRate: Int,
    val channels: Int,
    val nFft: Int,
    val hop: Int,
    val window: Int,
    val chunk: Int,
    val frames: Int,
    val stepSeconds: Double,
    /** Names of the model's outputs; with [secondaryIsRest], the second voice is the mix minus the first. */
    val voices: List<String>,
    val secondaryIsRest: Boolean,
)

/**
 * The separation network: the STFT of a chunk ([channels]·bins × frames × 2, frequencies of both
 * channels interleaved) to the complex masks (voices × the same).
 */
fun interface MaskNetwork {
    fun run(stft: FloatArray): FloatArray
}

/** The alignment network: audio at 16 kHz to log-probabilities (frames × classes). */
fun interface AlignmentNetwork {
    fun run(audio: FloatArray): FloatArray
}

/**
 * Splits [mix] (one array per channel) into the model's voices, chunk by chunk (Kalena Letras'
 * movil/referencia.py): STFT, mask, inverse STFT, chunks added with a Hamming window.
 */
fun demix(spec: SeparationSpec, network: MaskNetwork, mix: Array<FloatArray>, progress: (Float) -> Unit = {}): List<Array<FloatArray>> {
    val channels = spec.channels
    val length = mix[0].size
    val source = if (length < spec.chunk) Array(channels) { c -> mix[c].copyOf(spec.chunk) } else mix
    val total = source[0].size
    val stft = Dsp.Stft(spec.nFft, spec.hop, Dsp.hann(spec.window))
    val bins = stft.bins
    val frames = stft.frames(spec.chunk)
    check(frames == spec.frames) { "frames $frames != ${spec.frames}" }
    val weights = Dsp.hamming(spec.chunk)
    val step = (spec.stepSeconds * spec.sampleRate).toInt()
    val stems = spec.voices.size
    val result = Array(stems) { Array(channels) { FloatArray(total) } }
    val counter = FloatArray(total)
    val re = Array(channels) { DoubleArray(frames * bins) }
    val im = Array(channels) { DoubleArray(frames * bins) }
    val input = FloatArray(bins * channels * frames * 2)
    val maskedRe = DoubleArray(frames * bins)
    val maskedIm = DoubleArray(frames * bins)
    val starts = (0 until total step step).toList()
    starts.forEachIndexed { n, i ->
        val start = if (i + spec.chunk <= total) i else total - spec.chunk
        for (c in 0 until channels) stft.forward(source[c], start, spec.chunk, re[c], im[c])
        // (1, bins·channels, frames, 2) with index (f·channels + c).
        for (f in 0 until bins) for (c in 0 until channels) for (t in 0 until frames) {
            val o = (((f * channels + c) * frames) + t) * 2
            input[o] = re[c][t * bins + f].toFloat()
            input[o + 1] = im[c][t * bins + f].toFloat()
        }
        val mask = network.run(input)
        val perStem = bins * channels * frames * 2
        for (k in 0 until stems) for (c in 0 until channels) {
            for (f in 0 until bins) for (t in 0 until frames) {
                val o = k * perStem + (((f * channels + c) * frames) + t) * 2
                val mr = mask[o].toDouble()
                val mi = mask[o + 1].toDouble()
                val sr = re[c][t * bins + f]
                val si = im[c][t * bins + f]
                maskedRe[t * bins + f] = sr * mr - si * mi
                maskedIm[t * bins + f] = sr * mi + si * mr
            }
            stft.inverseAdd(maskedRe, maskedIm, frames, result[k][c], start, weights, spec.chunk)
        }
        for (j in 0 until spec.chunk) counter[start + j] += weights[j].toFloat()
        progress((n + 1).toFloat() / starts.size)
    }
    for (k in 0 until stems) for (c in 0 until channels) {
        val r = result[k][c]
        for (j in 0 until total) r[j] = r[j] / max(counter[j], 1e-10f)
    }
    return result.map { stem -> Array(channels) { c -> stem[c].copyOf(length) } }
}

/** Log-probabilities of [samples] (16 kHz mono) in 30 s windows with 2 s of context (align.py). */
fun emissions(network: AlignmentNetwork, classes: Int, samples: FloatArray, windowS: Int = 30, contextS: Int = 2): Pair<FloatArray, Double> {
    val rate = 16_000
    var peak = 0f
    for (v in samples) peak = max(peak, kotlin.math.abs(v))
    val audio = if (peak > 0) FloatArray(samples.size) { samples[it] / peak * 0.9f } else samples.copyOf()
    val window = windowS * rate
    val context = contextS * rate
    val total = audio.size
    val expected = max(1, total / 320)
    val parts = ArrayList<FloatArray>()
    var pos = 0
    while (pos < total) {
        val a = max(0, pos - context)
        val b = min(total, pos + window + context)
        val logp = network.run(audio.copyOfRange(a, b))
        val frames = logp.size / classes
        val perSample = frames.toDouble() / max(1, b - a)
        val skip = Ctc.pyRound((pos - a) * perSample)
        val keep = Ctc.pyRound((min(total, pos + window) - pos) * perSample)
        val from = min(skip, frames)
        val to = min(skip + keep, frames)
        parts += logp.copyOfRange(from * classes, to * classes)
        pos += window
    }
    var all = FloatArray(parts.sumOf { it.size })
    var o = 0
    for (p in parts) {
        p.copyInto(all, o)
        o += p.size
    }
    if (all.size / classes > expected) all = all.copyOf(expected * classes)
    val frameMs = total / rate.toDouble() * 1000.0 / (all.size / classes)
    return all to frameMs
}

/** Pieces of the song listened to again: (start ms, end ms, where it goes in the joined audio ms). */
data class Piece(val startMs: Double, val endMs: Double, val offsetMs: Double)

object Pieces {
    const val GAP_MS = 1_000

    /** Joins the windows that overlap and lays them one after another with 1 s of silence between them. */
    fun layout(windowsMs: List<Pair<Double, Double>>, totalMs: Double): List<Piece> {
        val merged = ArrayList<DoubleArray>()
        for ((a, b) in windowsMs.map { (a, b) -> max(0.0, a) to min(totalMs, b) }.sortedWith(compareBy({ it.first }, { it.second }))) {
            if (merged.isNotEmpty() && a <= merged.last()[1] + GAP_MS) merged.last()[1] = max(merged.last()[1], b)
            else merged += doubleArrayOf(a, b)
        }
        var offset = 0.0
        return merged.map { (a, b) -> Piece(a, b, offset).also { offset += (b - a) + GAP_MS } }
    }

    /** The pieces of [samples] laid out by [layout], one after another with silence. */
    fun cut(samples: FloatArray, rate: Int, layout: List<Piece>): FloatArray {
        val gap = GAP_MS * rate / 1000
        val out = ArrayList<FloatArray>()
        for (p in layout) {
            val a = (p.startMs * rate / 1000).toInt()
            val b = min(samples.size, (p.endMs * rate / 1000).toInt())
            out += samples.copyOfRange(min(a, b), b)
            out += FloatArray(gap)
        }
        val all = FloatArray(out.sumOf { it.size })
        var o = 0
        for (x in out) {
            x.copyInto(all, o)
            o += x.size
        }
        return all
    }

    /** The opposite of [cut]: each piece back in its place in [length] samples. */
    fun scatter(parts: FloatArray, rate: Int, layout: List<Piece>, length: Int): FloatArray {
        val out = FloatArray(length)
        for (p in layout) {
            val i = (p.startMs * rate / 1000).toInt()
            val j = (p.endMs * rate / 1000).toInt()
            val k = (p.offsetMs * rate / 1000).toInt()
            val n = min(min(j - i, max(0, parts.size - k)), length - i)
            if (n > 0) parts.copyInto(out, i, k, k + n)
        }
        return out
    }
}

/** The steps of a sync, for the progress shown to the user. */
enum class AiStage { SEPARATING_LEAD, ALIGNING, SEPARATING_VOCALS, FINISHING }

/** What the separation and alignment models give the aligner. */
interface AiModels {
    val karaoke: SeparationSpec
    val vocals: SeparationSpec
    val classes: Int
    fun tokenIds(tokens: String): IntArray
    fun karaokeNetwork(): MaskNetwork
    fun vocalsNetwork(): MaskNetwork
    fun alignmentNetwork(): AlignmentNetwork
}

class AiResult(val report: Timing.Report, val leadScores: Pair<Double, Double>, val vocalsSeconds: Int)

/**
 * The whole sync of [lines] against [mix] (44.1 kHz, one array per channel), like Kalena Letras'
 * align_audio:
 * 1. Karaoke separation of the whole song: the lead voice (always needed).
 * 2. A first pass with the lead voice only.
 * 3. Only for the lines with written backing vocals or that were not clear: the full voice of
 *    those pieces (not of the whole song, the slowest part) and a second pass with it.
 */
fun alignAudio(
    models: AiModels, mix: Array<FloatArray>, lines: List<AiLine>, synced: Boolean,
    cache: SeparationCache? = null,
    progress: (AiStage, Float) -> Unit = { _, _ -> },
): AiResult {
    val ids: (String) -> IntArray = { models.tokenIds(it) }
    val karaoke = models.karaoke
    Dsp.normalize(mix)
    // Loaded only after the separation, so both models are never in memory at once.
    val network by lazy { models.alignmentNetwork() }
    fun voice(name: String, samples: FloatArray): Voice {
        val (em, frameMs) = emissions(network, models.classes, samples)
        return Voice(name, em, models.classes, frameMs, Ctc.energyDb(samples))
    }
    // The karaoke separation and what the model hears in each voice: from the cache when this
    // song (the same file) was synced before, which is the slow part.
    val separated = cache?.load() ?: run {
        progress(AiStage.SEPARATING_LEAD, 0f)
        val stems = demix(karaoke, models.karaokeNetwork(), mix) { progress(AiStage.SEPARATING_LEAD, it) }.toMutableList()
        if (karaoke.secondaryIsRest) stems += Array(mix.size) { c -> FloatArray(mix[c].size) { mix[c][it] - stems[0][c][it] } }
        stems.forEach { Dsp.normalize(it) }
        val monoA = Dsp.resample(Dsp.mono(stems[0]), karaoke.sampleRate, 16_000)
        val monoB = Dsp.resample(Dsp.mono(stems[1]), karaoke.sampleRate, 16_000)
        stems.clear()
        progress(AiStage.ALIGNING, 0f)
        val a = voice("voz_a", monoA)
        progress(AiStage.ALIGNING, 0.25f)
        val b = voice("voz_b", monoB)
        Separated(monoA, monoB, a, b).also { cache?.save(it) }
    }
    val monoA = separated.monoA
    val monoB = separated.monoB
    val a = separated.a.also { it.name = "voz_a" }
    val b = separated.b.also { it.name = "voz_b" }
    progress(AiStage.ALIGNING, 0.5f)
    // The lead voice is the one that fits the whole lyric; the other is the music with the backing vocals.
    fun globalConf(v: Voice): Double {
        val targets = lines.flatMap { l -> l.leadWords.flatMap { ids(it.tokens).asList() } }.toIntArray()
        if (targets.isEmpty()) return 0.0
        return Ctc.viterbi(v.emissions, v.classes, 0, v.frames, targets)?.score ?: 0.0
    }
    val scoreA = globalConf(a)
    val scoreB = globalConf(b)
    val lead = if (scoreA >= scoreB) a else b
    lead.name = "principal"
    val leadSamples = if (lead === a) monoA else monoB

    val first = lines.map { it.copy() }
    val report = Timing.timeLines(first, lead, null, { null }, ids, synced)
    val unclear = report.lines.filter { it.confidence < Timing.FULL_VOICE_BELOW }.map { it.index }.toSet()
    val need = unclear + lines.indices.filter { lines[it].backingWords.isNotEmpty() }
    val windows = Timing.lineWindows(lines, lead, ids, synced)
    val wanted = need.sorted().mapNotNull { windows[it] }
    if (wanted.isEmpty()) {
        lines.forEachIndexed { i, l -> l.takeFrom(first[i]) }
        progress(AiStage.FINISHING, 1f)
        return AiResult(report, scoreA to scoreB, 0)
    }

    val layout = Pieces.layout(wanted, lead.durationMs)
    val seconds = layout.sumOf { it.endMs - it.startMs } / 1000
    progress(AiStage.SEPARATING_VOCALS, 0f)
    val vocalsSpec = models.vocals
    val partsMix = Array(mix.size) { c -> Pieces.cut(mix[c], karaoke.sampleRate, layout) }
    val vocalStems = demix(vocalsSpec, models.vocalsNetwork(), partsMix) { progress(AiStage.SEPARATING_VOCALS, it) }.toMutableList()
    if (vocalsSpec.secondaryIsRest) vocalStems += Array(partsMix.size) { c -> FloatArray(partsMix[c].size) { partsMix[c][it] - vocalStems[0][c][it] } }
    val names = vocalsSpec.voices + if (vocalsSpec.secondaryIsRest) listOf("resto") else emptyList()
    val pick = names.indexOfFirst { it.contains("vocal", ignoreCase = true) }.let { if (it < 0) 0 else it }
    val vocalsStereo = vocalStems[pick]
    Dsp.normalize(vocalsStereo)
    val vocalsParts = Dsp.resample(Dsp.mono(vocalsStereo), vocalsSpec.sampleRate, 16_000)

    progress(AiStage.FINISHING, 0f)
    val length = leadSamples.size
    fun voiceOnParts(name: String, samples: FloatArray, parts: FloatArray): Voice {
        val (emParts, frameMs) = emissions(network, models.classes, parts)
        val classes = models.classes
        val partFrames = emParts.size / classes
        val frames = max(1, (length / 16_000.0 * 1000 / frameMs).roundToInt())
        val em = FloatArray(frames * classes) { if (it % classes == 0) 0f else -30f }
        for (p in layout) {
            val i = (p.startMs / frameMs).toInt()
            val j = (p.endMs / frameMs).toInt()
            val k = (p.offsetMs / frameMs).toInt()
            val n = max(0, min(min(j - i, partFrames - k), frames - i))
            if (n > 0) emParts.copyInto(em, i * classes, k * classes, (k + n) * classes)
        }
        return Voice(name, em, classes, frameMs, Ctc.energyDb(samples))
    }
    val vocals = Pieces.scatter(vocalsParts, 16_000, layout, length)
    val full = voiceOnParts("voz_completa", vocals, vocalsParts)
    val leadParts = Pieces.cut(leadSamples, 16_000, layout)
    val n = min(vocalsParts.size, leadParts.size)
    val backingParts = FloatArray(n) { vocalsParts[it] - leadParts[it] }
    val backing = voiceOnParts("coros", Pieces.scatter(backingParts, 16_000, layout, length), backingParts)
    val finalReport = Timing.timeLines(lines, lead, backing, { full }, ids, synced)
    progress(AiStage.FINISHING, 1f)
    return AiResult(finalReport, scoreA to scoreB, seconds.roundToInt())
}

/**
 * Emissions of [parts] (the pieces of [layout] one after another, 16 kHz) put back in their place
 * in a song of [length] samples; outside the pieces, only silence (the blank class). The energy is
 * that of the pieces in their place.
 */
internal fun voiceOnPieces(name: String, network: AlignmentNetwork, classes: Int, parts: FloatArray, layout: List<Piece>, length: Int): Voice {
    val (emParts, frameMs) = emissions(network, classes, parts)
    val partFrames = emParts.size / classes
    val frames = max(1, (length / 16_000.0 * 1000 / frameMs).roundToInt())
    val em = FloatArray(frames * classes) { if (it % classes == 0) 0f else -30f }
    for (p in layout) {
        val i = (p.startMs / frameMs).toInt()
        val j = (p.endMs / frameMs).toInt()
        val k = (p.offsetMs / frameMs).toInt()
        val n = max(0, min(min(j - i, partFrames - k), frames - i))
        if (n > 0) emParts.copyInto(em, i * classes, k * classes, (k + n) * classes)
    }
    return Voice(name, em, classes, frameMs, Ctc.energyDb(Pieces.scatter(parts, 16_000, layout, length)))
}

/**
 * The pieces needed to time [targets] of [lines] (with line times): each line from its time to the
 * next one's, together with its neighbours (the aligner listens to them too). Never the intro, the
 * solos or the ending.
 */
fun piecesFor(lines: List<AiLine>, targets: Collection<Int>, totalMs: Double): List<Piece> {
    val windows = Timing.windows(lines, totalMs, null)
    val order = windows.keys.sorted().filter { lines[it].leadWords.isNotEmpty() }
    val wanted = targets.filter { it in windows }.map { i ->
        val n = order.indexOf(i).coerceAtLeast(0)
        windows.getValue(order[max(0, n - 1)]).first to windows.getValue(order[min(order.size - 1, n + 1)]).second
    }
    return Pieces.layout(wanted, totalMs)
}

/**
 * The fast sync (2.15) of lyrics that already have line times: only what is missing is listened to.
 * 1. The karaoke separation (the lead voice) only of the pieces where [only] lines (all, if null)
 *    are sung, not of the whole song.
 * 2. Their words are placed inside each line.
 * 3. The second separation (the full voice) only of the pieces of lines with backing vocals written
 *    between brackets; not for every unclear line, which was as slow as the first one.
 * Lines outside [only] are left as they were.
 */
fun alignLines(
    models: AiModels, mix: Array<FloatArray>, lines: List<AiLine>, only: Set<Int>? = null,
    progress: (AiStage, Float) -> Unit = { _, _ -> },
    /** Only to measure: another minimum confidence for a line (see [Timing.timeLines]). */
    minConfidence: Double? = null,
): AiResult {
    val ids: (String) -> IntArray = { models.tokenIds(it) }
    val karaoke = models.karaoke
    Dsp.normalize(mix)
    val totalMs = mix[0].size * 1000.0 / karaoke.sampleRate
    val length = (mix[0].size.toLong() * 16_000 / karaoke.sampleRate).toInt()
    val targets = lines.indices.filter { (only == null || it in only) && lines[it].leadWords.isNotEmpty() && lines[it].startMs != null }
    val empty = Timing.Report(emptyList(), 0, 0, 0, 0)
    if (targets.isEmpty()) return AiResult(empty, 0.0 to 0.0, 0)
    val layout = piecesFor(lines, targets, totalMs)
    if (layout.isEmpty()) return AiResult(empty, 0.0 to 0.0, 0)

    // 1. The lead voice of those pieces only.
    progress(AiStage.SEPARATING_LEAD, 0f)
    val partsMix = Array(mix.size) { c -> Pieces.cut(mix[c], karaoke.sampleRate, layout) }
    val stems = demix(karaoke, models.karaokeNetwork(), partsMix) { progress(AiStage.SEPARATING_LEAD, it) }.toMutableList()
    if (karaoke.secondaryIsRest) stems += Array(partsMix.size) { c -> FloatArray(partsMix[c].size) { partsMix[c][it] - stems[0][c][it] } }
    stems.forEach { Dsp.normalize(it) }
    val partsA = Dsp.resample(Dsp.mono(stems[0]), karaoke.sampleRate, 16_000)
    val partsB = Dsp.resample(Dsp.mono(stems[1]), karaoke.sampleRate, 16_000)
    stems.clear()

    // 2. What the alignment model hears in each voice; the lead one is the one that fits the lyric.
    progress(AiStage.ALIGNING, 0f)
    val network = models.alignmentNetwork()
    val a = voiceOnPieces("voz_a", network, models.classes, partsA, layout, length)
    progress(AiStage.ALIGNING, 0.4f)
    val b = voiceOnPieces("voz_b", network, models.classes, partsB, layout, length)
    progress(AiStage.ALIGNING, 0.8f)
    fun fit(v: Voice): Double {
        val words = targets.flatMap { lines[it].leadWords }.flatMap { ids(it.tokens).asList() }.toIntArray()
        if (words.isEmpty()) return 0.0
        return Ctc.viterbi(v.emissions, v.classes, 0, v.frames, words)?.score ?: 0.0
    }
    val scoreA = fit(a)
    val scoreB = fit(b)
    val lead = if (scoreA >= scoreB) a else b
    lead.name = "principal"
    val leadParts = if (lead === a) partsA else partsB

    // 3. Backing vocals written: the full voice of their pieces.
    val withBacking = targets.filter { lines[it].backingWords.isNotEmpty() }
    var backing: Voice? = null
    var full: Voice? = null
    var seconds = layout.sumOf { it.endMs - it.startMs } / 1000
    if (withBacking.isNotEmpty()) {
        val backLayout = piecesFor(lines, withBacking, totalMs)
        seconds += backLayout.sumOf { it.endMs - it.startMs } / 1000
        progress(AiStage.SEPARATING_VOCALS, 0f)
        val vocalsSpec = models.vocals
        val backMix = Array(mix.size) { c -> Pieces.cut(mix[c], karaoke.sampleRate, backLayout) }
        val vocalStems = demix(vocalsSpec, models.vocalsNetwork(), backMix) { progress(AiStage.SEPARATING_VOCALS, it) }.toMutableList()
        if (vocalsSpec.secondaryIsRest) vocalStems += Array(backMix.size) { c -> FloatArray(backMix[c].size) { backMix[c][it] - vocalStems[0][c][it] } }
        val names = vocalsSpec.voices + if (vocalsSpec.secondaryIsRest) listOf("resto") else emptyList()
        val pick = names.indexOfFirst { it.contains("vocal", ignoreCase = true) }.let { if (it < 0) 0 else it }
        val vocalsStereo = vocalStems[pick]
        Dsp.normalize(vocalsStereo)
        val vocalsParts = Dsp.resample(Dsp.mono(vocalsStereo), vocalsSpec.sampleRate, 16_000)
        full = voiceOnPieces("voz_completa", network, models.classes, vocalsParts, backLayout, length)
        // The lead voice of the same pieces, taken out of the full voice: the backing vocals.
        val leadSamples = Pieces.scatter(leadParts, 16_000, layout, length)
        val leadBack = Pieces.cut(leadSamples, 16_000, backLayout)
        val n = min(vocalsParts.size, leadBack.size)
        backing = voiceOnPieces("coros", network, models.classes, FloatArray(n) { vocalsParts[it] - leadBack[it] }, backLayout, length)
    }
    progress(AiStage.FINISHING, 0f)
    val fullVoice = full
    val report = Timing.timeLines(lines, lead, backing, { fullVoice }, ids, synced = true, only = targets.toSet(), minConfidence = minConfidence)
    progress(AiStage.FINISHING, 1f)
    return AiResult(report, scoreA to scoreB, seconds.roundToInt())
}
