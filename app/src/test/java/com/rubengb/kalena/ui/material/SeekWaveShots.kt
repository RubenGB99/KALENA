package com.rubengb.kalena.ui.material

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The player's seek bar (Rubén's video of 11-nov, 16:44: «con dientes de sierra, no se ve como la
 * oficial de Material 3»). Drawn at the phone's and the tablet's size, before and now: Material's
 * 4 dp thick at any width, in the middle of its box, and ending round before the thumb (it was cut
 * square).
 */
class SeekWaveShots : MaterialShots() {
    private val bg = Color(0xFF1C1B16)
    private val primary = Color(0xFFE8C66B)
    private val rest = Color(0xFF4A4636)

    private fun render(widthPx: Int, density: Float, draw: DrawScope.() -> Unit): android.graphics.Bitmap {
        val h = (32 * density).toInt()
        val img = ImageBitmap(widthPx, h)
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(img), Size(widthPx.toFloat(), h.toFloat())) {
            drawRect(bg)
            draw()
        }
        return img.asAndroidBitmap()
    }

    /** How much of [primary] each pixel is (0 … 1) on the background. */
    private fun cover(c: Int): Float {
        val g = (c shr 8) and 0xFF
        val g0 = 0x1B; val g1 = 0xC6
        return ((g - g0).toFloat() / (g1 - g0)).coerceIn(0f, 1f)
    }

    /** For the columns of the played wave: its middle (px) and its thickness (px). */
    private fun profile(b: android.graphics.Bitmap, from: Int, to: Int): Pair<FloatArray, FloatArray> {
        val mids = FloatArray(to - from); val thick = FloatArray(to - from)
        for (x in from until to) {
            var sum = 0f; var weighted = 0f
            for (y in 0 until b.height) { val c = cover(b.getPixel(x, y)); sum += c; weighted += c * y }
            mids[x - from] = if (sum > 0f) weighted / sum else Float.NaN
            thick[x - from] = sum
        }
        return mids to thick
    }

    /** As it was until 3.1.7 (the prototype's units scaled to the width; 2-unit pieces; a clip before the thumb). */
    private fun DrawScope.before(frac: Float, amp: Float, tMs: Long) {
        val k = size.width / 382f
        val x = max(2f, frac * 382f)
        val path = Path().apply {
            moveTo(2f * k, 16f * k)
            var px = 4f
            while (px <= 382f) {
                val y = 16f + amp * min(1f, (px - 2f) / 14f) * sin(px / 6.5f - tMs / 220f)
                lineTo(px * k, y * k)
                px += 2f
            }
        }
        val stroke = 4f * k
        clipRect(0f, 0f, max(0f, (x - 6f) * k), size.height) { drawPath(path, primary, style = Stroke(width = stroke, cap = StrokeCap.Round)) }
        val restFrom = min(382f, x + 6f) * k
        if (restFrom < size.width) drawLine(rest, Offset(restFrom, 16f * k), Offset(382f * k, 16f * k), strokeWidth = stroke, cap = StrokeCap.Round)
        drawRoundRect(primary, topLeft = Offset((x - 2f) * k, 4f * k), size = Size(4f * k, 24f * k), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * k))
    }

    private fun check(name: String, widthDp: Int, density: Float) {
        val w = (widthDp * density).toInt()
        val old = render(w, density) { before(0.45f, 3.2f, 700) }
        val now = render(w, density) { drawSeekWave(0.45f, 1f, 0.3f, primary, rest) }
        File(out, "seekwave_${name}_before.png").outputStream().use { old.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        File(out, "seekwave_${name}_now.png").outputStream().use { now.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        // The played wave, away from its ends.
        val from = (12 * density).toInt(); val to = (w * 0.45f - 20 * density).toInt()
        val (oldMids, oldThick) = profile(old, from, to)
        val (mids, thick) = profile(now, from, to)
        val thickNow = thick.filter { it > 0f }.average(); val thickOld = oldThick.filter { it > 0f }.average()
        val midNow = mids.filter { !it.isNaN() }.average(); val midOld = oldMids.filter { !it.isNaN() }.average()
        val h = old.height
        // How the played line ends before the gap: rounded (its last columns thinner and thinner)
        // or cut square (as thick to the last one).
        fun endTaper(b: android.graphics.Bitmap): Float {
            val (_, t) = profile(b, 0, (w * 0.45f).toInt())
            // The gap before the thumb: the first empty column after the middle of the line.
            val gapAt = (t.size / 2 until t.size).first { t[it] < 0.05f }
            val last = gapAt - 1
            return t[last] / t[last - (6 * density).toInt()]
        }
        val report = ("$name: thickness before %.1f dp, now %.1f dp; middle before %.0f %%, now %.0f %% of the bar's height; " +
            "last column of the played line before %.0f %%, now %.0f %% of its thickness").format(
            thickOld / density, thickNow / density, 100 * midOld / h, 100 * midNow / h, 100 * endTaper(old), 100 * endTaper(now))
        File(out, "seekwave_$name.txt").writeText(report)
        println(report)
        // Material's 4 dp thick at any width (a wave's slope adds a little).
        assertTrue(report, thickNow / density in 3.8..4.6)
        // In the middle of its box.
        assertTrue(report, abs(midNow / h - 0.5) < 0.03)
        // Ending round, not cut.
        assertTrue(report, endTaper(now) < 0.6f)
    }

    @Test fun phone() = check("phone", 352, 3f)

    @Test fun tablet() = check("tablet", 760, 2f)
}
