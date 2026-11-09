package com.rubengb.kalena.data.recognition

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * Shazam's audio signature of a clip, computed on the phone as SongRec and shazamio (MIT) do it
 * (Jorge's list of 8-nov: «como hace SongRec»): 16 kHz mono samples, a 2048-point FFT every 128
 * samples with a Hanning window, the spectra spread in time and frequency, and the peaks that stand
 * out kept by frequency band; then written in Shazam's binary format. Only this fingerprint leaves
 * the phone, never the recording.
 */
internal class ShazamSignatureGenerator {
    private val samples = FloatArray(WINDOW)
    private var samplesPos = 0
    private val fft = Ring(256) { FloatArray(BINS) }
    private val spread = Ring(256) { FloatArray(BINS) }
    private val bands = Array(4) { ArrayList<Peak>() }
    var numberSamples = 0
        private set

    private val re = DoubleArray(WINDOW)
    private val im = DoubleArray(WINDOW)

    /** Feeds 16 kHz mono samples (as 16-bit values); only whole blocks of 128 are used. */
    fun feed(pcm: ShortArray) {
        var at = 0
        while (at + BLOCK <= pcm.size) {
            numberSamples += BLOCK
            doFft(pcm, at)
            doPeakSpreading()
            if (spread.written >= 46) doPeakRecognition()
            at += BLOCK
        }
    }

    val peakCount: Int get() = bands.sumOf { it.size }

    private fun doFft(pcm: ShortArray, at: Int) {
        for (i in 0 until BLOCK) samples[samplesPos + i] = pcm[at + i].toFloat()
        samplesPos = (samplesPos + BLOCK) % WINDOW
        for (i in 0 until WINDOW) {
            re[i] = samples[(samplesPos + i) % WINDOW] * HANNING[i]
            im[i] = 0.0
        }
        Fft.transform(re, im)
        val out = fft.next()
        for (i in 0 until BINS) out[i] = max(((re[i] * re[i] + im[i] * im[i]) / (1 shl 17)).toFloat(), 1e-10f)
        fft.commit()
    }

    private fun doPeakSpreading() {
        val origin = fft.ago(1)
        val last = origin.copyOf()
        for (p in 0 until BINS) {
            if (p < BINS - 2) last[p] = max(last[p], max(last[p + 1], last[p + 2]))
            var m = last[p]
            for (former in FORMER) {
                val f = spread.at(former)
                m = max(m, f[p])
                f[p] = m
            }
        }
        val slot = spread.next()
        System.arraycopy(last, 0, slot, 0, BINS)
        spread.commit()
    }

    private fun doPeakRecognition() {
        val f46 = fft.at(-46)
        val s49 = spread.at(-49)
        for (bin in 10 until 1015) {
            val v = f46[bin]
            if (v < 1f / 64f || v < s49[bin - 1]) continue
            var near = 0f
            for (o in NEIGHBOURS) near = max(near, s49[bin + o])
            if (v <= near) continue
            var other = near
            for (o in OTHERS) other = max(other, spread.at(o)[bin - 1])
            if (v <= other) continue
            val fftNumber = spread.written - 46
            fun mag(x: Float) = ln(max(1f / 64f, x).toDouble()) * 1477.3 + 6144
            val m = mag(v)
            val before = mag(f46[bin - 1])
            val after = mag(f46[bin + 1])
            val variation1 = m * 2 - before - after
            if (variation1 <= 0) continue
            val variation2 = (after - before) * 32 / variation1
            val corrected = bin * 64 + variation2
            val hz = corrected * (16000.0 / 2 / 1024 / 64)
            val band = when {
                hz <= 250 -> continue
                hz < 520 -> 0
                hz < 1450 -> 1
                hz < 3500 -> 2
                hz <= 5500 -> 3
                else -> continue
            }
            bands[band] += Peak(fftNumber, m.toInt(), corrected.toInt())
        }
    }

    /** Shazam's binary signature. */
    fun encode(): ByteArray {
        val contents = ByteArrayOutputStream()
        bands.forEachIndexed { band, peaks ->
            if (peaks.isEmpty()) return@forEachIndexed
            val buf = ByteArrayOutputStream()
            var pass = 0
            for (p in peaks) {
                if (p.fftPass - pass >= 255) {
                    buf.write(0xff)
                    buf.le32(p.fftPass)
                    pass = p.fftPass
                }
                buf.write(p.fftPass - pass)
                buf.le16(p.magnitude)
                buf.le16(p.bin)
                pass = p.fftPass
            }
            val bytes = buf.toByteArray()
            contents.le32(0x60030040 + band)
            contents.le32(bytes.size)
            contents.write(bytes)
            repeat((4 - bytes.size % 4) % 4) { contents.write(0) }
        }
        val body = contents.toByteArray()
        val out = ByteArrayOutputStream()
        out.le32(0xcafe2580.toInt())
        out.le32(0) // crc32, below
        out.le32(body.size + 8)
        out.le32(0x94119c00.toInt())
        repeat(3) { out.le32(0) }
        out.le32(3 shl 27) // 16 000 Hz
        repeat(2) { out.le32(0) }
        out.le32((numberSamples + 16000 * 0.24).toInt())
        out.le32((15 shl 19) + 0x40000)
        out.le32(0x40000000)
        out.le32(body.size + 8)
        out.write(body)
        val all = out.toByteArray()
        val crc = CRC32().apply { update(all, 8, all.size - 8) }.value.toInt()
        for (i in 0 until 4) all[4 + i] = (crc ushr (8 * i)).toByte()
        return all
    }

    /** How long the clip is, as Shazam wants it. */
    val sampleMs: Long get() = numberSamples * 1000L / 16000

    private data class Peak(val fftPass: Int, val magnitude: Int, val bin: Int)

    private class Ring(size: Int, init: () -> FloatArray) {
        private val items = Array(size) { init() }
        private var pos = 0
        var written = 0
            private set
        fun next(): FloatArray = items[pos]
        fun commit() { pos = (pos + 1) % items.size; written++ }
        /** The item [offset] from the next one to be written (negative: the past). */
        fun at(offset: Int): FloatArray = items[Math.floorMod(pos + offset, items.size)]
        fun ago(n: Int): FloatArray = at(-n)
    }

    private fun ByteArrayOutputStream.le32(v: Int) { for (i in 0 until 4) write(v ushr (8 * i) and 0xff) }
    private fun ByteArrayOutputStream.le16(v: Int) { write(v and 0xff); write(v ushr 8 and 0xff) }

    companion object {
        const val WINDOW = 2048
        const val BINS = 1025
        const val BLOCK = 128
        private val FORMER = intArrayOf(-1, -3, -6)
        private val NEIGHBOURS = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)
        private val OTHERS = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)
        /** numpy's hanning(2050)[1:-1]. */
        private val HANNING = DoubleArray(WINDOW) { i -> 0.5 - 0.5 * cos(2 * PI * (i + 1) / 2049) }
    }
}

/** An in-place radix-2 FFT (the length a power of two). */
internal object Fft {
    fun transform(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until len / 2) {
                    val a = i + k; val b = a + len / 2
                    val xr = re[b] * cr - im[b] * ci
                    val xi = re[b] * ci + im[b] * cr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/** 16-bit mono PCM at [fromHz] to 16 kHz, through a windowed-sinc low-pass (no aliasing). */
internal fun resampleTo16k(pcm: ShortArray, fromHz: Int): ShortArray {
    if (fromHz == 16000) return pcm
    val ratio = fromHz / 16000.0
    val outLen = (pcm.size / ratio).toInt()
    val cutoff = minOf(1.0, 16000.0 / fromHz) * 0.9
    val half = 16
    val out = ShortArray(outLen)
    for (n in 0 until outLen) {
        val t = n * ratio
        val centre = t.toInt()
        var acc = 0.0
        var norm = 0.0
        for (k in -half..half) {
            val idx = centre + k
            if (idx < 0 || idx >= pcm.size) continue
            val x = (idx - t)
            val s = if (x == 0.0) cutoff else sin(PI * cutoff * x) / (PI * x)
            val w = 0.5 + 0.5 * cos(PI * x / (half + 1))
            val c = s * w
            acc += pcm[idx] * c
            norm += c
        }
        val v = if (norm != 0.0) acc / norm else 0.0
        out[n] = v.coerceIn(-32768.0, 32767.0).toInt().toShort()
    }
    return out
}
