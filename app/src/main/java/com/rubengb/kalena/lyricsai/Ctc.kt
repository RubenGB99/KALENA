package com.rubengb.kalena.lyricsai

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Where each letter of the lyrics is sung: the most likely CTC path through the letters, in
 * order, over the alignment model's log-probabilities. It does not guess words: it only finds
 * where the written ones sound. Same algorithm as Kalena Letras (align.py).
 */
object Ctc {
    const val BLANK = 0

    /** For each letter: first and last frame and its confidence (0-1). */
    class Alignment(val first: IntArray, val last: IntArray, val conf: DoubleArray) {
        val score: Double get() = if (conf.isEmpty()) 0.0 else conf.average()
    }

    class WordTiming(val startMs: Int, val endMs: Int, val confidence: Double)

    /**
     * [logProbs]: frames × classes (row-major, [classes] per frame), from frame [from] (inclusive)
     * to [to] (exclusive). Null when the text does not fit (audio shorter than the text).
     */
    fun viterbi(logProbs: FloatArray, classes: Int, from: Int, to: Int, targets: IntArray): Alignment? {
        val t0 = from
        val frames = to - from
        val letters = targets.size
        if (letters == 0 || frames <= 0) return null
        val ext = IntArray(2 * letters + 1) { if (it % 2 == 1) targets[it / 2] else BLANK }
        val states = ext.size
        var repeats = 0
        for (i in 1 until letters) if (targets[i] == targets[i - 1]) repeats++
        if (frames < letters + repeats) return null
        val canSkip = BooleanArray(states) { s -> s >= 2 && ext[s] != BLANK && ext[s] != ext[s - 2] }

        val neg = -1e30
        var alpha = DoubleArray(states) { neg }
        var next = DoubleArray(states)
        alpha[0] = logProbs[t0 * classes + ext[0]].toDouble()
        alpha[1] = logProbs[t0 * classes + ext[1]].toDouble()
        val back = Array(frames) { ByteArray(states) }
        for (t in 1 until frames) {
            val row = (t0 + t) * classes
            val choice = back[t]
            for (s in 0 until states) {
                val stay = alpha[s]
                val step = if (s >= 1) alpha[s - 1] else neg
                val skip = if (canSkip[s]) alpha[s - 2] else neg
                // Same ties as numpy: stay, then step, then skip.
                var best = stay
                var c = 0
                if (step > best) { best = step; c = 1 }
                if (skip > best) { best = skip; c = 2 }
                choice[s] = c.toByte()
                next[s] = best + logProbs[row + ext[s]]
            }
            val tmp = alpha
            alpha = next
            next = tmp
        }
        val end = if (alpha[states - 1] >= alpha[states - 2]) states - 1 else states - 2
        if (alpha[end] <= neg / 2) return null
        val path = IntArray(frames)
        var s = end
        for (t in frames - 1 downTo 0) {
            path[t] = s
            s -= back[t][s]
        }
        if (path[0] > 1) return null

        val first = IntArray(letters) { -1 }
        val last = IntArray(letters) { -1 }
        val conf = DoubleArray(letters)
        for (t in 0 until frames) {
            val st = path[t]
            if (st % 2 == 1) {
                val k = st / 2
                if (first[k] < 0) first[k] = t
                last[k] = t
                conf[k] = max(conf[k], exp(logProbs[(t0 + t) * classes + ext[st]].toDouble()))
            }
        }
        if (first.any { it < 0 }) return null
        return Alignment(first, last, conf)
    }

    /** Groups the aligned letters into words ([wordLengths] = letters of each word). */
    fun wordTimings(al: Alignment, wordLengths: IntArray, frameMs: Double, offsetMs: Double): List<WordTiming> {
        val out = ArrayList<WordTiming>(wordLengths.size)
        var k = 0
        for (n in wordLengths) {
            val a = k
            val b = k + n
            val start = offsetMs + al.first[a] * frameMs
            val end = offsetMs + (al.last[b - 1] + 1) * frameMs
            var c = 0.0
            for (i in a until b) c += al.conf[i]
            out += WordTiming(pyRound(start), pyRound(end), c / n)
            k = b
        }
        return out
    }

    const val ENERGY_HOP_MS = 10

    /** Voice energy every [hopMs] (dB), to find where each word starts. */
    fun energyDb(samples: FloatArray, sampleRate: Int = 16_000, hopMs: Int = ENERGY_HOP_MS): DoubleArray {
        val hop = max(1, sampleRate * hopMs / 1000)
        val win = hop * 2
        if (samples.size < win) return doubleArrayOf(-120.0)
        val n = 1 + (samples.size - win) / hop
        return DoubleArray(n) { i ->
            var sum = 0.0
            val base = i * hop
            for (j in 0 until win) {
                val v = samples[base + j].toDouble()
                sum += v * v
            }
            val rms = sqrt(sum / win + 1e-12)
            20.0 * log10(rms + 1e-9)
        }
    }

    /**
     * Moves the start of a word to where the voice really starts, if there is a clear rise
     * close by (within 120 ms before / 80 ms after); otherwise leaves it as it was.
     */
    fun refineStart(
        startMs: Int, energy: DoubleArray, earliestMs: Int, hopMs: Int = ENERGY_HOP_MS,
        beforeMs: Int = 120, afterMs: Int = 80, minRiseDb: Double = 9.0,
    ): Int {
        val n = energy.size
        val i0 = startMs / hopMs
        val lo = maxOf(0, floorDiv(startMs - beforeMs, hopMs), ceil(earliestMs.toDouble() / hopMs).toInt())
        val hi = min(n - 1, floorDiv(startMs + afterMs, hopMs))
        if (hi <= lo || i0 >= n) return startMs
        val floorLo = max(0, lo - 150 / hopMs)
        var floor = Double.MAX_VALUE
        for (i in floorLo..lo) floor = min(floor, energy[i])
        var peak = -Double.MAX_VALUE
        for (i in i0 until min(n, i0 + 200 / hopMs)) peak = max(peak, energy[i])
        if (peak - floor < minRiseDb) return startMs
        val half = floor + (peak - floor) / 2
        for (i in lo..hi) {
            if (energy[i] >= half && (i == 0 || energy[i - 1] < half)) return i * hopMs
        }
        return startMs
    }

    /**
     * If the AI put the start of a word where the voice is still silent, moves it to where the
     * voice really starts (within the word). Only when the start is clearly silent: its first
     * 30 ms are under 40 % (in dB) between the silence and the word's peak, with at least 15 dB
     * between them. If the voice already sounds there, nothing changes (Kalena Letras' skip_silence).
     */
    fun skipSilence(
        startMs: Int, endMs: Int, energy: DoubleArray, hopMs: Int = ENERGY_HOP_MS,
        minRiseDb: Double = 15.0, minShiftMs: Int = 60, minWordMs: Int = 60,
    ): Int {
        val i0 = startMs / hopMs
        val i1 = min(energy.size, endMs / hopMs)
        if (i1 - i0 < 4) return startMs
        var peak = -Double.MAX_VALUE
        var floor = Double.MAX_VALUE
        for (i in i0 until i1) {
            peak = max(peak, energy[i])
            floor = min(floor, energy[i])
        }
        if (peak - floor < minRiseDb) return startMs
        val threshold = floor + 0.4 * (peak - floor)
        if ((energy[i0] + energy[i0 + 1] + energy[i0 + 2]) / 3 >= threshold) return startMs
        for (i in i0 until i1 - 1) {
            if (energy[i] >= threshold && energy[i + 1] >= threshold) {
                val new = i * hopMs
                if (new - startMs < minShiftMs) return startMs
                return min(new, max(startMs, endMs - minWordMs))
            }
        }
        return startMs
    }

    /** Python's int(x) for the window arithmetic (towards zero for these positive values, floor otherwise). */
    private fun floorDiv(a: Int, b: Int): Int = Math.floorDiv(a, b).let { if (a < 0) (a.toDouble() / b).toInt() else it }

    /** Python's round() (half to even), as Kalena Letras rounds times. */
    fun pyRound(x: Double): Int {
        val r = Math.rint(x)
        return r.roundToInt()
    }
}
