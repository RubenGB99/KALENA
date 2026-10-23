package com.rubengb.kalena.watch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/*
 * The icons of Inmersivo's controls, drawn for Kalena (Rubén, 24-oct: «hazlos bien»): one style
 * for all, as Spotify's on the watch: outlines 5 px thick (of a 480 px screen) with round ends
 * and corners, nothing cut or overlapping. Sizes and places are in those 480 px ([u] each).
 */

private const val LINE = 5f

/**
 * Where the music sounds, as Spotify's: the device (about 49 × 71) and, apart at its top left,
 * a small speaker with its waves for the volume ([level]: 0 muted, 1 low, 2 high). [box] is
 * the square it is drawn in, 96 px.
 */
@Composable
fun OutputGlyph(output: Output, level: Int, u: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(u * 96f)) {
        val k = size.width / 96f
        // The device, its centre a little right and down of the box's (Spotify: 119, 364 vs 110, 352).
        device(output, Offset(57f * k, 58f * k), k)
        // The volume, wholly to the left of and above the device (never on it).
        volume(Offset(19f * k, 16f * k), level, k * 0.85f)
    }
}

/**
 * «Cola y opciones», drawn for Kalena in the same style (Rubén, 24-oct): what plays now (a small
 * play triangle and its line) above the songs that follow (two lines). 58 × 50 px.
 */
@Composable
fun QueueGlyph(u: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(u * 58f, u * 50f)) {
        val k = size.width / 58f
        val half = LINE * k / 2
        // Now playing: a filled triangle with round corners (kept inside the icon) and a shorter line.
        val tri = Path().apply { moveTo(4f * k, 2.5f * k); lineTo(20f * k, 11f * k); lineTo(4f * k, 19.5f * k); close() }
        drawPath(tri, Color.White)
        drawPath(tri, Color.White, style = Stroke(3f * k, join = StrokeJoin.Round))
        drawLine(Color.White, Offset(28f * k, 11f * k), Offset(58f * k - half, 11f * k), LINE * k, StrokeCap.Round)
        // What follows.
        for (y in listOf(29f, 45f)) drawLine(Color.White, Offset(half + 1f * k, y * k), Offset(58f * k - half, y * k), LINE * k, StrokeCap.Round)
    }
}

/** «Añadir a lista»: «+» in a circle, or (saved) a filled circle of [tone] with a tick. 60 px. */
@Composable
fun SaveGlyph(saved: Boolean, tone: Color, u: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(u * 60f)) {
        val k = size.width / 60f
        val c = Offset(30f * k, 30f * k)
        if (saved) {
            drawCircle(tone, 30f * k, c)
            val tick = Path().apply { moveTo(17f * k, 31f * k); lineTo(26f * k, 40f * k); lineTo(43f * k, 22f * k) }
            drawPath(tick, Color.Black, style = Stroke(5.5f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            val s = Stroke(LINE * k, cap = StrokeCap.Round)
            drawCircle(Color.White, 30f * k - LINE * k / 2, c, style = s)
            drawLine(Color.White, Offset(30f * k, 18f * k), Offset(30f * k, 42f * k), LINE * k, StrokeCap.Round)
            drawLine(Color.White, Offset(18f * k, 30f * k), Offset(42f * k, 30f * k), LINE * k, StrokeCap.Round)
        }
    }
}

private fun DrawScope.outline(rect: Rect, radius: Float, k: Float) = drawRoundRect(
    Color.White, rect.topLeft, rect.size, CornerRadius(radius * k), style = Stroke(LINE * k, join = StrokeJoin.Round),
)

private fun box(cx: Float, cy: Float, w: Float, h: Float, k: Float) =
    Rect(Offset(cx - w * k / 2 + LINE * k / 2, cy - h * k / 2 + LINE * k / 2), Size(w * k - LINE * k, h * k - LINE * k))

private fun DrawScope.pill(cx: Float, cy: Float, w: Float, h: Float, k: Float) =
    drawRoundRect(Color.White, Offset(cx - w * k / 2, cy - h * k / 2), Size(w * k, h * k), CornerRadius(h * k / 2))

/** One device, centred on [c], about 50 × 70 px. */
private fun DrawScope.device(output: Output, c: Offset, k: Float) {
    val x = c.x
    val y = c.y
    when (output) {
        Output.PHONE -> {
            outline(box(x, y, 42f, 70f, k), 10f, k)
            pill(x, y + 25f * k, 12f, 4f, k)
        }
        Output.TABLET -> {
            outline(box(x, y, 54f, 70f, k), 9f, k)
            pill(x, y + 25f * k, 14f, 4f, k)
        }
        Output.WATCH -> {
            // The straps (open where they meet the body), then the body.
            val s = Stroke(LINE * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
            for (dir in listOf(-1f, 1f)) {
                val from = y + dir * 21f * k
                val to = y + dir * 34f * k
                val strap = Path().apply {
                    moveTo(x - 11f * k, from)
                    lineTo(x - 11f * k, to - dir * 4f * k)
                    quadraticTo(x - 11f * k, to, x - 7f * k, to)
                    lineTo(x + 7f * k, to)
                    quadraticTo(x + 11f * k, to, x + 11f * k, to - dir * 4f * k)
                    lineTo(x + 11f * k, from)
                }
                drawPath(strap, Color.White, style = s)
            }
            outline(box(x, y, 46f, 46f, k), 13f, k)
        }
        Output.HEADPHONES -> {
            val band = Path().apply {
                moveTo(x - 24f * k, y + 6f * k)
                cubicTo(x - 24f * k, y - 36f * k, x + 24f * k, y - 36f * k, x + 24f * k, y + 6f * k)
            }
            drawPath(band, Color.White, style = Stroke(LINE * k, cap = StrokeCap.Round))
            drawRoundRect(Color.White, Offset(x - 28f * k, y), Size(14f * k, 28f * k), CornerRadius(6f * k))
            drawRoundRect(Color.White, Offset(x + 14f * k, y), Size(14f * k, 28f * k), CornerRadius(6f * k))
        }
        Output.SPEAKER -> {
            outline(box(x, y, 46f, 66f, k), 10f, k)
            drawCircle(Color.White, 11f * k, Offset(x, y + 9f * k), style = Stroke(LINE * k))
            drawCircle(Color.White, 3.5f * k, Offset(x, y - 18f * k))
        }
        Output.TV -> {
            outline(box(x, y - 6f * k, 68f, 46f, k), 7f, k)
            drawLine(Color.White, Offset(x - 14f * k, y + 26f * k), Offset(x + 14f * k, y + 26f * k), LINE * k, StrokeCap.Round)
        }
        Output.COMPUTER -> {
            outline(box(x, y - 6f * k, 56f, 40f, k), 6f, k)
            drawLine(Color.White, Offset(x - 34f * k, y + 22f * k), Offset(x + 34f * k, y + 22f * k), LINE * k, StrokeCap.Round)
        }
        Output.OTHER -> {
            outline(box(x, y - 4f * k, 64f, 46f, k), 7f, k)
            // The cast waves at its bottom left.
            val s = Stroke(LINE * k, cap = StrokeCap.Round)
            val o = Offset(x - 27f * k, y + 15f * k)
            drawArc(Color.White, 270f, 90f, false, Offset(o.x - 10f * k, o.y - 10f * k), Size(20f * k, 20f * k), style = s)
            drawArc(Color.White, 270f, 90f, false, Offset(o.x - 20f * k, o.y - 20f * k), Size(40f * k, 40f * k), style = s)
        }
    }
}

/** The small speaker of the volume (filled), its centre at [c], with 0 to 2 waves (or a cross when muted). */
private fun DrawScope.volume(c: Offset, level: Int, k: Float) {
    val x = c.x - 6f * k
    val y = c.y
    val cone = Path().apply {
        moveTo(x - 8f * k, y - 5f * k); lineTo(x - 2f * k, y - 5f * k); lineTo(x + 6f * k, y - 12f * k)
        lineTo(x + 6f * k, y + 12f * k); lineTo(x - 2f * k, y + 5f * k); lineTo(x - 8f * k, y + 5f * k); close()
    }
    drawPath(cone, Color.White)
    drawPath(cone, Color.White, style = Stroke(2f * k, join = StrokeJoin.Round))
    val s = Stroke(3.5f * k, cap = StrokeCap.Round)
    if (level <= 0) {
        drawLine(Color.White, Offset(x + 11f * k, y - 6f * k), Offset(x + 22f * k, y + 6f * k), 3.5f * k, StrokeCap.Round)
        drawLine(Color.White, Offset(x + 22f * k, y - 6f * k), Offset(x + 11f * k, y + 6f * k), 3.5f * k, StrokeCap.Round)
        return
    }
    drawArc(Color.White, -45f, 90f, false, Offset(x + 2f * k, y - 8f * k), Size(16f * k, 16f * k), style = s)
    if (level >= 2) drawArc(Color.White, -45f, 90f, false, Offset(x - 3f * k, y - 15f * k), Size(30f * k, 30f * k), style = s)
}

/** The volume's level for [OutputGlyph] from what the phone last said. */
fun volumeLevel(state: com.rubengb.kalena.wearlink.WearState?): Int {
    val max = state?.volumeMax?.takeIf { it > 0 } ?: return 2
    val step = state.volumeStep ?: return 2
    return when {
        step <= 0 -> 0
        step * 2 < max -> 1
        else -> 2
    }
}
