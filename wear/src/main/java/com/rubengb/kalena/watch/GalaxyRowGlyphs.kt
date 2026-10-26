package com.rubengb.kalena.watch

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * The bottom row of Galaxy's controls on the watch (Jorge's list of 24-oct, G5), drawn for Kalena
 * as one set: white outlines of the same thickness, round ends and corners, the same size, nothing
 * filled. Drawn on a 24-unit square.
 */
internal enum class GalaxyRowGlyph {
    /** «Dónde suena»: a play triangle with two arcs to its right; always the same, whatever the device. */
    OUTPUT,
    /** Volume: an outlined speaker with two arcs (crossed out when muted). */
    VOLUME,
    VOLUME_OFF,
    /** Queue: three lines and a note, outlined. */
    QUEUE,
}

/** Line thickness, in units of the 24-unit square. */
private const val LINE = 2f

@Composable
internal fun GalaxyRowIcon(glyph: GalaxyRowGlyph, modifier: Modifier, tint: Color = Color.White) {
    Canvas(modifier) {
        val k = size.minDimension / 24f
        val left = (size.width - 24f * k) / 2f
        val top = (size.height - 24f * k) / 2f
        fun p(x: Float, y: Float) = Offset(left + x * k, top + y * k)
        val stroke = Stroke(LINE * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun arc(cx: Float, cy: Float, r: Float, sweep: Float) = drawArc(
            tint, startAngle = -sweep / 2f, sweepAngle = sweep, useCenter = false,
            topLeft = p(cx - r, cy - r), size = Size(2 * r * k, 2 * r * k), style = stroke,
        )
        when (glyph) {
            GalaxyRowGlyph.OUTPUT -> {
                val play = Path().apply {
                    moveTo(p(4f, 6.5f).x, p(4f, 6.5f).y)
                    lineTo(p(4f, 17.5f).x, p(4f, 17.5f).y)
                    lineTo(p(12.5f, 12f).x, p(12.5f, 12f).y)
                    close()
                }
                drawPath(play, tint, style = stroke)
                arc(12f, 12f, 4.6f, 80f)
                arc(12f, 12f, 8.4f, 84f)
            }
            GalaxyRowGlyph.VOLUME, GalaxyRowGlyph.VOLUME_OFF -> {
                val speaker = Path().apply {
                    moveTo(p(3f, 9.5f).x, p(3f, 9.5f).y)
                    lineTo(p(7f, 9.5f).x, p(7f, 9.5f).y)
                    lineTo(p(11.5f, 5.5f).x, p(11.5f, 5.5f).y)
                    lineTo(p(11.5f, 18.5f).x, p(11.5f, 18.5f).y)
                    lineTo(p(7f, 14.5f).x, p(7f, 14.5f).y)
                    lineTo(p(3f, 14.5f).x, p(3f, 14.5f).y)
                    close()
                }
                drawPath(speaker, tint, style = stroke)
                if (glyph == GalaxyRowGlyph.VOLUME) {
                    arc(11.5f, 12f, 4.4f, 84f)
                    arc(11.5f, 12f, 8.2f, 88f)
                } else {
                    drawLine(tint, p(15f, 9.5f), p(20f, 14.5f), LINE * k, StrokeCap.Round)
                    drawLine(tint, p(20f, 9.5f), p(15f, 14.5f), LINE * k, StrokeCap.Round)
                }
            }
            GalaxyRowGlyph.QUEUE -> {
                drawLine(tint, p(3.5f, 6.5f), p(15f, 6.5f), LINE * k, StrokeCap.Round)
                drawLine(tint, p(3.5f, 11.5f), p(15f, 11.5f), LINE * k, StrokeCap.Round)
                drawLine(tint, p(3.5f, 16.5f), p(10f, 16.5f), LINE * k, StrokeCap.Round)
                // The note: an outlined head and its stem with a flag.
                drawCircle(tint, radius = 2.4f * k, center = p(16.6f, 17.4f), style = stroke)
                drawLine(tint, p(19f, 17.4f), p(19f, 8f), LINE * k, StrokeCap.Round)
                drawLine(tint, p(19f, 8f), p(21.5f, 9.2f), LINE * k, StrokeCap.Round)
            }
        }
    }
}
