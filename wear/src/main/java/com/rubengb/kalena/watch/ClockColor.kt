package com.rubengb.kalena.watch

import kotlin.math.abs
import kotlin.math.pow

/**
 * The colour of the time over the cover (1.2.0, Jorge's note): a light tone with the cover's own
 * colour, which never hides. When it does not stand out enough against what is right behind it
 * (the top middle of the cover), it gets lighter or darker, keeping its hue, until it reads.
 */
object ClockColor {
    /** Lightness of the tone when nothing is in the way. */
    private const val LIGHTNESS = 0.82f
    /** Contrast the time needs against what is behind it (large text with its own shadow). */
    const val MIN_CONTRAST = 3.5

    /**
     * Over a light background (1.3.0, Jorge's note 3: an almost white cover gave a maroon that
     * read, but only just; in full sun it would not), a tone dark enough to have a margin.
     */
    const val MIN_CONTRAST_ON_LIGHT = 6.0

    /** From this luminance (WCAG) up, what is behind the time counts as light. */
    const val LIGHT_BEHIND = 0.45

    /**
     * [pixels] (ARGB) of the cover, small ([width] × [height]), as it is shown (cropped to the
     * screen). Returns the colour (ARGB) and whether it is lighter than what is behind it.
     */
    fun of(pixels: IntArray, width: Int, height: Int): Pair<Int, Boolean> {
        val (hue, saturation) = dominantHue(pixels)
        val behind = luminanceBehind(pixels, width, height)
        val needed = if (behind >= LIGHT_BEHIND) MIN_CONTRAST_ON_LIGHT else MIN_CONTRAST
        var best = hsl(hue, saturation, LIGHTNESS)
        var bestScore = Double.MAX_VALUE
        var bestContrast = 0.0
        // The lightness closest to the light tone that reads; if none does, the one that reads best.
        var l = 0.04f
        while (l <= 0.99f) {
            val c = hsl(hue, saturation, l)
            val contrast = contrast(luminance(c), behind)
            val score = if (contrast >= needed) abs(l - LIGHTNESS).toDouble() else 10.0 + (needed - contrast)
            if (score < bestScore) {
                bestScore = score
                best = c
                bestContrast = contrast
            }
            l += 0.01f
        }
        return best to (luminance(best) >= behind)
    }

    /**
     * The cover's own lively colour (Jorge's list of 24-oct, G1: the Galaxy ring took a teal with a
     * purple cover when the phone's colour had not arrived): its most present hue, mid lightness,
     * so the ring can go from a dark to a light tone of it. Null for a grey cover.
     */
    fun vivid(pixels: IntArray): Int? {
        val (hue, saturation) = dominantHue(pixels)
        if (saturation <= 0f) return null
        return hsl(hue, (saturation + 0.15f).coerceAtMost(0.9f), 0.55f)
    }

    /** The cover's most present lively hue and how saturated it is (grey covers: almost white). */
    private fun dominantHue(pixels: IntArray): Pair<Float, Float> {
        val bins = 24
        val weight = DoubleArray(bins)
        val sat = DoubleArray(bins)
        for (p in pixels) {
            val hsl = toHsl(p)
            // Lively colours count most; near black, near white and greys hardly count.
            val w = hsl[1] * (1f - abs(hsl[2] - 0.5f) * 2f).coerceAtLeast(0f)
            if (w <= 0f) continue
            val b = ((hsl[0] / 360f) * bins).toInt().coerceIn(0, bins - 1)
            weight[b] += w.toDouble()
            sat[b] += (hsl[1] * w).toDouble()
        }
        val top = weight.indices.maxByOrNull { weight[it] } ?: return 0f to 0f
        if (weight[top] < pixels.size * 0.02) return 0f to 0f
        val hue = (top + 0.5f) * 360f / bins
        val s = (sat[top] / weight[top]).toFloat().coerceIn(0.35f, 0.75f)
        return hue to s
    }

    /** How light what is behind the time is: the top middle of the cover. */
    private fun luminanceBehind(pixels: IntArray, width: Int, height: Int): Double {
        var sum = 0.0
        var n = 0
        for (y in (height * 0.04).toInt()..(height * 0.22).toInt().coerceAtMost(height - 1)) {
            for (x in (width * 0.28).toInt()..(width * 0.72).toInt().coerceAtMost(width - 1)) {
                sum += luminance(pixels[y * width + x])
                n++
            }
        }
        return if (n == 0) 0.0 else sum / n
    }

    fun contrast(a: Double, b: Double): Double = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)

    /** Relative luminance (WCAG) of an ARGB colour. */
    fun luminance(argb: Int): Double {
        fun channel(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel((argb shr 16) and 0xFF) + 0.7152 * channel((argb shr 8) and 0xFF) + 0.0722 * channel(argb and 0xFF)
    }

    private fun toHsl(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        val d = max - min
        if (d == 0f) return floatArrayOf(0f, 0f, l)
        val s = d / (1f - abs(2f * l - 1f))
        val h = when (max) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return floatArrayOf(h, s.coerceIn(0f, 1f), l)
    }

    fun hsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r, g, b) = when ((h / 60f).toInt().coerceIn(0, 5)) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun v(f: Float) = ((f + m) * 255f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (v(r) shl 16) or (v(g) shl 8) or v(b)
    }
}
