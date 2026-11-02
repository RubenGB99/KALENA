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
import androidx.compose.ui.graphics.drawscope.withTransform

/**
 * The bottom row of Galaxy's controls on the watch (Jorge's list of 24-oct, G5), drawn for Kalena
 * as one set on a 24-unit square: the queue in white outline; volume and «dónde suena» solid, as
 * Jorge's icons of 2-nov.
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
            // Volume and «dónde suena» as Jorge's icons of 2-nov (traced from them): solid, each
            // one filled shape on the 24-unit square.
            GalaxyRowGlyph.OUTPUT -> withTransform({ translate(left, top); scale(k, k, Offset.Zero) }) { drawPath(OUTPUT_PATH, tint) }
            GalaxyRowGlyph.VOLUME -> withTransform({ translate(left, top); scale(k, k, Offset.Zero) }) { drawPath(VOLUME_PATH, tint) }
            GalaxyRowGlyph.VOLUME_OFF -> {
                // Only the speaker of it, and a cross where the waves were.
                withTransform({ translate(left, top); scale(k, k, Offset.Zero); clipRect(right = 14f) }) { drawPath(VOLUME_PATH, tint) }
                drawLine(tint, p(16f, 9.5f), p(21f, 14.5f), LINE * k, StrokeCap.Round)
                drawLine(tint, p(21f, 9.5f), p(16f, 14.5f), LINE * k, StrokeCap.Round)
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

/** Jorge's icons of 2-nov, traced, on the 24-unit square. */
private val VOLUME_PATH = androidx.compose.ui.graphics.vector.PathParser().parsePathString("M16.19 7.34 15.91 7.44 15.63 7.67 15.49 8.18 15.68 8.65 16.38 9.53 16.84 10.46 17.08 11.26 17.12 12.42 16.70 13.86 15.68 15.35 15.49 16.00 15.77 16.52 16.00 16.66 16.42 16.70 16.75 16.61 17.35 16.10 17.96 15.31 18.33 14.61 18.84 13.07 18.94 11.67 18.84 10.93 18.57 9.95 17.96 8.65 17.03 7.58 16.70 7.39zM18.84 3.71 18.47 3.85 18.29 4.04 18.15 4.36 18.19 4.88 18.38 5.20 19.40 6.37 20.24 7.67 20.80 8.79 21.27 10.46 21.41 11.91 21.31 13.44 20.71 15.49 20.33 16.28 19.78 17.17 18.38 18.75 18.19 19.12 18.15 19.59 18.29 19.96 18.57 20.24 19.12 20.33 19.59 20.10 20.71 18.94 21.54 17.77 22.24 16.47 22.71 15.26 23.03 14.00 23.17 13.16 23.22 11.58 23.08 10.32 22.71 8.69 22.24 7.48 21.68 6.41 20.71 5.02 19.78 4.04 19.40 3.81zM12.05 3.20 11.72 3.34 11.16 3.76 6.13 8.09 5.34 8.32 2.50 8.32 2.18 8.41 1.66 8.74 1.01 9.49 0.83 10.04 0.78 13.35 0.87 14.05 1.06 14.47 1.34 14.89 1.80 15.31 2.27 15.54 2.83 15.68 5.25 15.68 6.09 15.86 11.35 20.38 11.95 20.75 12.33 20.80 12.56 20.71 12.79 20.47 12.93 20.01 12.93 3.85 12.79 3.48 12.42 3.20z").toPath()
private val OUTPUT_PATH = androidx.compose.ui.graphics.vector.PathParser().parsePathString("M12.48 7.48 12.12 7.76 11.98 8.04 11.98 8.54 12.25 8.96 13.18 9.51 13.82 10.16 14.24 10.85 14.42 11.63 14.37 12.65 14.05 13.47 13.27 14.40 12.39 14.90 11.98 15.41 11.93 15.78 12.16 16.24 12.44 16.42 12.85 16.47 13.18 16.38 14.10 15.87 14.93 15.13 15.39 14.53 15.99 13.24 16.12 12.46 16.12 11.63 15.99 10.89 15.57 9.79 14.93 8.82 13.91 7.99 13.04 7.53zM2.85 7.07 2.62 7.35 2.62 16.61 2.76 16.84 3.04 16.88 3.36 16.75 10.00 12.28 10.09 12.14 10.09 11.86 9.49 11.31 3.36 7.21zM10.82 2.00 8.75 2.32 7.28 2.83 6.77 3.29 6.68 3.47 6.72 3.94 7.09 4.35 7.28 4.44 7.83 4.44 10.13 3.71 12.53 3.71 13.13 3.80 14.33 4.21 15.76 4.90 16.82 5.69 17.55 6.42 18.47 7.67 18.94 8.50 19.30 9.42 19.72 11.63 19.72 12.46 19.58 13.52 19.26 14.72 18.75 15.82 18.15 16.79 17.37 17.76 15.66 19.14 14.56 19.74 12.67 20.25 10.36 20.29 8.47 19.79 7.60 19.42 7.09 19.56 6.68 20.11 6.68 20.48 6.82 20.76 7.09 21.03 8.06 21.49 10.09 21.95 12.12 22.00 14.28 21.54 15.53 21.08 16.77 20.39 18.47 19.05 19.63 17.67 20.09 16.98 20.59 15.92 21.19 14.03 21.38 11.82 21.10 9.65 20.64 8.18 19.63 6.29 18.15 4.63 17.00 3.71 15.71 2.97 14.65 2.51 13.82 2.28 11.93 2.00z").toPath()
