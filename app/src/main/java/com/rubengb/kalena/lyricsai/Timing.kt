package com.rubengb.kalena.lyricsai

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * An isolated voice: the alignment model's log-probabilities ([frames] × [classes]), how long
 * each frame lasts and its energy (dB every 10 ms).
 */
class Voice(var name: String, val emissions: FloatArray, val classes: Int, val frameMs: Double, val energy: DoubleArray) {
    val frames: Int get() = emissions.size / classes
    val durationMs: Double get() = frames * frameMs
}

/**
 * Word times for the lines of a lyric from the emissions of each voice (Kalena Letras' timing.py):
 *
 * - Lead vocals: what is not between brackets, aligned on the isolated lead voice, each line
 *   together with its neighbours (so no sound of theirs is mistaken for this line's).
 * - Backing vocals: what is between brackets, aligned on the backing track.
 * - A line that is not clear on the lead voice is tried on the full voice (lead + backing).
 * - A line only gets word times when the confidence reaches the minimum; otherwise it is left as
 *   it was.
 */
object Timing {
    /**
     * Provisional (0.30, the value used until 2.11): not to be changed until precision and coverage
     * are measured with several reference songs. Kept apart for lyrics with and without line times
     * so each can be measured on its own.
     */
    const val MIN_LINE_CONFIDENCE = 0.30
    const val MIN_LINE_CONFIDENCE_SYNCED = 0.30
    /** Below this, a line is also tried on the full voice (lead + backing) and counts as unclear. */
    const val FULL_VOICE_BELOW = 0.45
    const val MIN_BACKING_CONFIDENCE = 0.35
    const val MIN_BACKING_WORD_CONFIDENCE = 0.5
    const val BACKING_ENERGY_RANGE_DB = 25.0
    const val LINE_MARGIN_MS = 400
    const val MAX_LINE_SHIFT_MS = 1_500
    const val MIN_WORD_MS = 60

    class Pairs(val pairs: List<Pair<AiWord, Ctc.WordTiming>>, val confidence: Double)

    class LineReport(val index: Int, val line: String, val confidence: Double, val voice: String, val timed: Boolean, val reason: String?)

    class Report(val lines: List<LineReport>, val fallbackFull: Int, val backingFromFull: Int, val timed: Int, val total: Int)

    private fun usable(words: List<AiWord>, ids: (String) -> IntArray) = words.filter { ids(it.tokens).isNotEmpty() }

    /** Aligns [words] within [startMs, endMs) of [voice]; [before]/[after] are the neighbour lines' words. */
    fun alignWords(
        voice: Voice, words: List<AiWord>, ids: (String) -> IntArray, startMs: Double, endMs: Double,
        before: List<AiWord> = emptyList(), after: List<AiWord> = emptyList(),
    ): Pairs? {
        val b4 = usable(before, ids)
        val mine = usable(words, ids)
        val aft = usable(after, ids)
        if (mine.isEmpty()) return null
        val every = b4 + mine + aft
        val idsPerWord = every.map { ids(it.tokens) }
        val a = max(0, (startMs / voice.frameMs).toInt())
        val b = min(voice.frames, (endMs / voice.frameMs).toInt() + 1)
        if (b - a < 2) return null
        val targets = idsPerWord.flatMap { it.asList() }.toIntArray()
        val al = Ctc.viterbi(voice.emissions, voice.classes, a, b, targets) ?: return null
        val timings = Ctc.wordTimings(al, idsPerWord.map { it.size }.toIntArray(), voice.frameMs, a * voice.frameMs)
        val own = timings.subList(b4.size, b4.size + mine.size)
        val n0 = idsPerWord.take(b4.size).sumOf { it.size }
        val n1 = n0 + idsPerWord.subList(b4.size, b4.size + mine.size).sumOf { it.size }
        var c = 0.0
        for (i in n0 until n1) c += al.conf[i]
        return Pairs(mine.zip(own), c / (n1 - n0))
    }

    /** Copies the times to the words with the fine adjustment and without overlapping. */
    fun apply(pairs: List<Pair<AiWord, Ctc.WordTiming>>, voice: Voice, earliestMs: Int) {
        var prev = earliestMs
        for ((word, t) in pairs) {
            // First out of the silence if the AI went early; then the fine adjustment to the onset.
            var start = Ctc.skipSilence(t.startMs, t.endMs, voice.energy)
            start = Ctc.refineStart(start, voice.energy, earliestMs = prev)
            start = max(start, prev)
            val end = max(t.endMs, start + MIN_WORD_MS)
            word.startMs = start
            word.endMs = end
            word.confidence = t.confidence
            prev = start + 1
        }
    }

    /** Like [apply], only with the backing words that really sound in their track. */
    fun applyBacking(pairs: List<Pair<AiWord, Ctc.WordTiming>>, voice: Voice, earliestMs: Int): Int {
        val loud = if (voice.energy.isNotEmpty()) percentile(voice.energy, 95.0) else 0.0
        val keep = pairs.filter { (_, t) ->
            val a = t.startMs / Ctc.ENERGY_HOP_MS
            val b = max(a + 1, t.endMs / Ctc.ENERGY_HOP_MS)
            val level = if (a < voice.energy.size) voice.energy.copyOfRange(a, min(b, voice.energy.size)).average() else -120.0
            t.confidence >= MIN_BACKING_WORD_CONFIDENCE && level >= loud - BACKING_ENERGY_RANGE_DB && t.startMs >= earliestMs
        }
        apply(keep, voice, earliestMs)
        return keep.size
    }

    /** numpy.percentile (linear interpolation). */
    fun percentile(values: DoubleArray, q: Double): Double {
        val sorted = values.sortedArray()
        val pos = (sorted.size - 1) * q / 100.0
        val lo = pos.toInt()
        val hi = min(lo + 1, sorted.size - 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo)
    }

    /** Where to look for each line: from its time to the next one's, with a margin. */
    fun windows(lines: List<AiLine>, totalMs: Double, globalStarts: Map<Int, Int>?): Map<Int, Pair<Double, Double>> {
        val starts = LinkedHashMap<Int, Int>()
        lines.forEachIndexed { i, l ->
            if (l.leadWords.isEmpty() && l.backingWords.isEmpty()) return@forEachIndexed
            val s = l.startMs ?: globalStarts?.get(i)
            if (s != null) starts[i] = s
        }
        val order = starts.keys.sorted()
        val out = LinkedHashMap<Int, Pair<Double, Double>>()
        order.forEachIndexed { n, i ->
            val s = starts.getValue(i).toDouble()
            val nxt = if (n + 1 < order.size) starts.getValue(order[n + 1]).toDouble() else totalMs
            out[i] = max(0.0, s - LINE_MARGIN_MS) to min(totalMs, max(nxt, s + 1_000) + LINE_MARGIN_MS)
        }
        return out
    }

    /** Lyrics without line times: the whole lead voice is aligned at once to know where each line goes. */
    fun globalLineStarts(lines: List<AiLine>, voice: Voice, ids: (String) -> IntArray): Map<Int, Int>? {
        val words = ArrayList<AiWord>()
        val owner = ArrayList<Int>()
        lines.forEachIndexed { i, l ->
            for (w in l.leadWords) if (ids(w.tokens).isNotEmpty()) {
                words += w
                owner += i
            }
        }
        if (words.isEmpty()) return null
        val res = alignWords(voice, words, ids, 0.0, voice.durationMs) ?: return null
        val starts = LinkedHashMap<Int, Int>()
        res.pairs.forEachIndexed { k, (_, t) -> starts.putIfAbsent(owner[k], t.startMs) }
        return starts
    }

    fun lineWindows(lines: List<AiLine>, lead: Voice, ids: (String) -> IntArray, synced: Boolean): Map<Int, Pair<Double, Double>> {
        val global = if (synced) null else globalLineStarts(lines, lead, ids)
        return windows(lines, lead.durationMs, global)
    }

    /**
     * Word times for [lines] (changes them). [full] gives the full voice when it is needed.
     * [only]: just these lines (the others are left as they are, but still help as neighbours).
     * [minConfidence]: instead of the usual minimum (only to measure: 0 times every line).
     */
    fun timeLines(
        lines: List<AiLine>, lead: Voice, backing: Voice?, full: () -> Voice?, ids: (String) -> IntArray, synced: Boolean,
        only: Set<Int>? = null, minConfidence: Double? = null,
    ): Report {
        val windows = lineWindows(lines, lead, ids, synced)
        var fullVoice: Voice? = null
        var fullAsked = false
        fun fullVoice(): Voice? {
            if (!fullAsked) {
                fullAsked = true
                fullVoice = full()
            }
            return fullVoice
        }
        val reports = ArrayList<LineReport>()
        var fallbackFull = 0
        var backingFromFull = 0
        var timedCount = 0
        var total = 0
        val order = windows.keys.sorted().filter { lines[it].leadWords.isNotEmpty() }
        order.forEachIndexed { n, i ->
            if (only != null && i !in only) return@forEachIndexed
            val line = lines[i]
            total++
            val prev = if (n > 0) order[n - 1] else null
            val nxt = if (n + 1 < order.size) order[n + 1] else null
            val a = if (prev != null) windows.getValue(prev).first else windows.getValue(i).first
            val b = if (nxt != null) windows.getValue(nxt).second else windows.getValue(i).second
            val before = if (prev != null) lines[prev].leadWords else emptyList()
            val after = if (nxt != null) lines[nxt].leadWords else emptyList()
            var used = lead.name
            var res = alignWords(lead, line.leadWords, ids, a, b, before, after)
            var conf = res?.confidence ?: 0.0
            if (conf < FULL_VOICE_BELOW) {
                val fv = fullVoice()
                if (fv != null) {
                    val alt = alignWords(fv, line.leadWords, ids, a, b, before, after)
                    if (alt != null && alt.confidence > conf) {
                        res = alt
                        conf = alt.confidence
                        used = fv.name
                        fallbackFull++
                    }
                }
            }
            val voice = if (used == lead.name) lead else fullVoice!!
            var ok = res != null && conf >= (minConfidence ?: if (synced) MIN_LINE_CONFIDENCE_SYNCED else MIN_LINE_CONFIDENCE)
            var reason: String? = if (ok) null else if (res == null) "no encaja en su trozo de audio" else "confianza baja"
            if (ok && synced && line.startMs != null) {
                val first = res!!.pairs[0].second.startMs
                if (abs(first - line.startMs) > MAX_LINE_SHIFT_MS) {
                    ok = false
                    reason = "se aleja de su tiempo de línea"
                }
            }
            if (ok) {
                val (wa, wb) = windows.getValue(i)
                apply(res!!.pairs, voice, earliestMs = max(0.0, wa).toInt())
                if (line.backingWords.isNotEmpty()) {
                    val firstLead = line.leadWords.mapNotNull { it.startMs }.min()
                    val earliest = max(wa.toInt(), firstLead - 300)
                    if (backing != null) {
                        val bres = alignWords(backing, line.backingWords, ids, wa, wb)
                        if (bres != null && bres.confidence >= MIN_BACKING_CONFIDENCE) applyBacking(bres.pairs, backing, earliest)
                    }
                    // Not in the backing track (the model left them with the lead voice): the whole line,
                    // in its order, on the full voice, and the backing words from there.
                    val missing = line.backingWords.filter { it.startMs == null }
                    if (missing.isNotEmpty()) {
                        val fv = fullVoice()
                        if (fv != null) {
                            val fres = alignWords(fv, line.words, ids, wa, wb)
                            if (fres != null) {
                                val pairs = fres.pairs.filter { (w, _) -> missing.any { it === w } }
                                backingFromFull += applyBacking(pairs, fv, earliest)
                            }
                        }
                    }
                }
                line.timed = true
                line.confidence = conf
                timedCount++
            }
            reports += LineReport(i, line.text, conf, used, ok, reason)
        }
        return Report(reports, fallbackFull, backingFromFull, timedCount, total)
    }
}
