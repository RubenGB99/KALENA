package com.rubengb.kalena.data.artwork

import android.graphics.Bitmap

/**
 * Whether two pictures are the same cover (Rubén, 13-nov, 10:41: «en la portada de Short 'n Sweet
 * (Deluxe) me pone la portada animada de Short 'n Sweet la normal […] tienes que poner algún filtro
 * para no tener 2 portadas en 1 misma canción»).
 *
 * Their colours on a 16 × 16 grid (each cell the mean of its pixels), the mean difference per
 * channel (0–255). Measured on real covers, Apple Music's at 128 px against Deezer's at 160 (as the
 * app asks them), 13-nov:
 * - the same cover: 0.4 to 1.1 (Short n' Sweet, 1989 (Taylor's Version), Midnights, SOUR, Dawn FM
 *   (Alternate World), Happier Than Ever); editions keeping the cover, 2.0 (Midnights / its 3am
 *   Edition) and 2.3 (Dawn FM / its Alternate World): those may move with the other's;
 * - another cover: 40.6 (1989 / 1989 (Taylor's Version)), 58.7 (Short n' Sweet / its Deluxe),
 *   73.5 (Midnights / The Til Dawn Edition).
 * [SAME_AT_MOST] sits in the gap, far from both.
 */
object CoverMatch {
    const val SAME_AT_MOST = 15f
    private const val GRID = 16

    /** The mean difference of [a] and [b]'s colours (0: the same picture; 255: opposite). */
    fun difference(a: Bitmap, b: Bitmap): Float {
        val pa = grid(a); val pb = grid(b)
        var sum = 0L
        for (i in pa.indices) {
            val x = pa[i]; val y = pb[i]
            sum += kotlin.math.abs(((x shr 16) and 0xFF) - ((y shr 16) and 0xFF))
            sum += kotlin.math.abs(((x shr 8) and 0xFF) - ((y shr 8) and 0xFF))
            sum += kotlin.math.abs((x and 0xFF) - (y and 0xFF))
        }
        return sum / (pa.size * 3f)
    }

    fun same(a: Bitmap, b: Bitmap): Boolean = difference(a, b) <= SAME_AT_MOST

    /**
     * Each cell the mean of all its pixels (as the measurement did), not a few of them: scaled down
     * by Android at once, a 128-pixel picture is sampled at a few points, and the same cover at two
     * sizes would differ by chance.
     */
    private fun grid(b: Bitmap): IntArray {
        val soft = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
        val w = soft.width; val h = soft.height
        val px = IntArray(w * h)
        soft.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(GRID * GRID)
        for (gy in 0 until GRID) for (gx in 0 until GRID) {
            val x0 = gx * w / GRID; val x1 = maxOf(x0 + 1, (gx + 1) * w / GRID)
            val y0 = gy * h / GRID; val y1 = maxOf(y0 + 1, (gy + 1) * h / GRID)
            var r = 0L; var g = 0L; var bl = 0L; var n = 0
            for (y in y0 until y1) for (x in x0 until x1) {
                val c = px[y * w + x]
                r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; bl += c and 0xFF; n++
            }
            out[gy * GRID + gx] = ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (bl / n).toInt()
        }
        return out
    }
}
