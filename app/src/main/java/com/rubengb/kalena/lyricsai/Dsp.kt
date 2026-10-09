package com.rubengb.kalena.lyricsai

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Signal processing for «Sincronizar palabras con IA»: the same as torch.stft / torch.istft. */
object Dsp {
    /** torch.hann_window(n) (periodic). */
    fun hann(n: Int): DoubleArray = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / n) }

    /** scipy.signal.windows.hamming(n) (symmetric). */
    fun hamming(n: Int): DoubleArray = DoubleArray(n) { 0.54 - 0.46 * cos(2 * PI * it / (n - 1)) }

    /** In-place radix-2 complex FFT ([re], [im] of a power-of-two size); [inverse] without the 1/n. */
    class Fft(val n: Int) {
        private val cosT = DoubleArray(n / 2) { cos(2 * PI * it / n) }
        private val sinT = DoubleArray(n / 2) { sin(2 * PI * it / n) }
        private val rev = IntArray(n).also { r ->
            val bits = Integer.numberOfTrailingZeros(n)
            for (i in 0 until n) r[i] = Integer.reverse(i) ushr (32 - bits)
        }

        init {
            require(n > 1 && n and (n - 1) == 0) { "FFT size must be a power of two" }
        }

        fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
            for (i in 0 until n) {
                val j = rev[i]
                if (j > i) {
                    var t = re[i]; re[i] = re[j]; re[j] = t
                    t = im[i]; im[i] = im[j]; im[j] = t
                }
            }
            var size = 2
            while (size <= n) {
                val half = size / 2
                val step = n / size
                var start = 0
                while (start < n) {
                    var k = 0
                    for (j in start until start + half) {
                        val wr = cosT[k]
                        val wi = if (inverse) sinT[k] else -sinT[k]
                        val l = j + half
                        val tr = re[l] * wr - im[l] * wi
                        val ti = re[l] * wi + im[l] * wr
                        re[l] = re[j] - tr
                        im[l] = im[j] - ti
                        re[j] += tr
                        im[j] += ti
                        k += step
                    }
                    start += size
                }
                size *= 2
            }
        }
    }

    /**
     * torch.stft(center=True, pad_mode="reflect", onesided) of [x] (from [offset], [length] samples):
     * [frames] × [bins] in [re]/[im] (frame-major).
     */
    class Stft(val nFft: Int, val hop: Int, val window: DoubleArray) {
        val bins = nFft / 2 + 1
        private val fft = Fft(nFft)
        private val re = DoubleArray(nFft)
        private val im = DoubleArray(nFft)

        fun frames(length: Int): Int = 1 + length / hop

        fun forward(x: FloatArray, offset: Int, length: Int, outRe: DoubleArray, outIm: DoubleArray) {
            val pad = nFft / 2
            val count = frames(length)
            for (t in 0 until count) {
                for (n in 0 until nFft) {
                    // Index in the reflect-padded signal.
                    var i = t * hop + n - pad
                    if (i < 0) i = -i
                    if (i >= length) i = 2 * (length - 1) - i
                    re[n] = x[offset + i] * window[n]
                    im[n] = 0.0
                }
                fft.transform(re, im, inverse = false)
                val base = t * bins
                for (f in 0 until bins) {
                    outRe[base + f] = re[f]
                    outIm[base + f] = im[f]
                }
            }
        }

        /**
         * torch.istft(center=True) without `length`: hop·(frames-1) samples, added (times
         * [weights], from [weightOffset]) into [out] from [outOffset].
         */
        fun inverseAdd(
            specRe: DoubleArray, specIm: DoubleArray, count: Int, out: FloatArray, outOffset: Int,
            weights: DoubleArray, outLength: Int,
        ) {
            val total = nFft + hop * (count - 1)
            val y = DoubleArray(total)
            val env = DoubleArray(total)
            val scale = 1.0 / nFft
            for (t in 0 until count) {
                val base = t * bins
                for (f in 0 until bins) {
                    re[f] = specRe[base + f]
                    im[f] = specIm[base + f]
                }
                // Hermitian half (irfft ignores the imaginary part of DC and Nyquist).
                im[0] = 0.0
                im[nFft / 2] = 0.0
                for (f in bins until nFft) {
                    re[f] = re[nFft - f]
                    im[f] = -im[nFft - f]
                }
                fft.transform(re, im, inverse = true)
                val s = t * hop
                for (n in 0 until nFft) {
                    y[s + n] += re[n] * scale * window[n]
                    env[s + n] += window[n] * window[n]
                }
            }
            val pad = nFft / 2
            val n = min(outLength, hop * (count - 1))
            for (i in 0 until n) {
                val e = env[pad + i]
                val v = if (e > 1e-11) y[pad + i] / e else y[pad + i]
                out[outOffset + i] += (v * weights[i]).toFloat()
            }
        }
    }

    /** Peak normalization like audio-separator: scaled down to [maxPeak] only if it goes above it. */
    fun normalize(channels: Array<FloatArray>, maxPeak: Float = 0.9f) {
        var peak = 0f
        for (c in channels) for (v in c) peak = max(peak, abs(v))
        if (peak > maxPeak) {
            val k = maxPeak / peak
            for (c in channels) for (i in c.indices) c[i] *= k
        }
    }

    /** Average of the channels. */
    fun mono(channels: Array<FloatArray>): FloatArray {
        val n = channels[0].size
        val out = FloatArray(n)
        for (c in channels) for (i in 0 until n) out[i] += c[i]
        val k = 1f / channels.size
        for (i in 0 until n) out[i] *= k
        return out
    }

    /**
     * Band-limited resampling (windowed sinc, Kaiser window): good enough that the alignment
     * model hears the same as with ffmpeg.
     */
    fun resample(x: FloatArray, from: Int, to: Int): FloatArray {
        if (from == to) return x.copyOf()
        val ratio = to.toDouble() / from
        val outLen = (x.size * ratio).toLong().toInt()
        val cutoff = min(1.0, ratio) * 0.95
        val halfWidth = (HALF_TAPS / cutoff).toInt()
        // The filter, sampled finely once (sinc × Kaiser), read with linear interpolation.
        val perSample = TABLE_STEPS
        val table = DoubleArray(halfWidth * perSample + 2)
        val i0Beta = besselI0(KAISER_BETA)
        for (i in table.indices) {
            val d = i.toDouble() / perSample
            val r = d / halfWidth
            table[i] = if (r >= 1.0) 0.0 else {
                val arg = PI * d * cutoff
                val sinc = if (arg < 1e-9) 1.0 else sin(arg) / arg
                sinc * besselI0(KAISER_BETA * sqrt(1 - r * r)) / i0Beta
            }
        }
        val out = FloatArray(outLen)
        for (j in 0 until outLen) {
            val pos = j / ratio
            val center = pos.toInt()
            var acc = 0.0
            var norm = 0.0
            val lo = max(0, center - halfWidth + 1)
            val hi = min(x.size - 1, center + halfWidth)
            for (k in lo..hi) {
                val p = abs(pos - k) * perSample
                val i = p.toInt()
                if (i + 1 >= table.size) continue
                val h = table[i] + (table[i + 1] - table[i]) * (p - i)
                acc += x[k] * h
                norm += h
            }
            out[j] = if (norm != 0.0) (acc / norm).toFloat() else 0f
        }
        return out
    }

    private const val TABLE_STEPS = 256
    private const val HALF_TAPS = 24.0
    private const val KAISER_BETA = 8.0

    private fun besselI0(x: Double): Double {
        var sum = 1.0
        var term = 1.0
        val q = x * x / 4
        var k = 1
        while (k < 50) {
            term *= q / (k.toDouble() * k)
            sum += term
            if (term < sum * 1e-12) break
            k++
        }
        return sum
    }
}
