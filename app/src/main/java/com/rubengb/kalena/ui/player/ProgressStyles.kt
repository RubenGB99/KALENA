package com.rubengb.kalena.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.settings.ProgressStyle
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.Sonora
import kotlin.math.PI
import kotlin.math.sin

/**
 * The track of the progress bar in the chosen [style]. Only the look changes: position, seeking
 * and accessibility stay in [SeekBar]. [dragging] makes the track react to the finger; [playing]
 * lets the "Onda" style undulate (flat while paused, static with «Reducir movimiento»).
 */
@Composable
fun ProgressTrack(
    style: ProgressStyle,
    fraction: Float,
    color: Color,
    dragging: Boolean,
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = Sonora.visual.reduceMotion
    val grow by animateFloatAsState(if (dragging) 1f else 0f, KalenaMotion.change(KalenaMotion.SHORT), label = "trackGrow")
    val waveTarget = if (style == ProgressStyle.WAVE && playing && !dragging) 1f else 0f
    val waveAmp by animateFloatAsState(waveTarget, KalenaMotion.change(), label = "waveAmp")
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(style, playing, reduceMotion) {
        if (style != ProgressStyle.WAVE || !playing || reduceMotion) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) phase.floatValue = (phase.floatValue + (now - last) / 1e9f * WAVE_SPEED) % 1f
                last = now
            }
        }
    }
    Canvas(modifier) {
        val f = fraction.coerceIn(0f, 1f)
        when (style) {
            ProgressStyle.CLASSIC -> drawClassic(f, color, grow)
            ProgressStyle.CAPSULE -> drawCapsule(f, color, grow)
            ProgressStyle.KNOB -> drawKnob(f, color, grow)
            ProgressStyle.WAVE -> drawWave(f, color, grow, waveAmp, phase.floatValue)
        }
    }
}

/** Waves per second travelling along the played part. */
private const val WAVE_SPEED = 0.6f

/**
 * Thin track that thickens while dragging (Rubén's video of 15-oct): no dot, the played part white
 * with a soft glow around it; [grow] goes from the thin bar (0) to the thick one (1).
 */
private fun DrawScope.drawClassic(f: Float, color: Color, grow: Float) {
    val h = (CLASSIC_THIN + (CLASSIC_THICK - CLASSIC_THIN) * grow).dp.toPx()
    val y = (size.height - h) / 2
    drawRoundRect(color.copy(alpha = 0.25f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2, h / 2))
    val w = size.width * f
    if (w <= 0f) return
    drawGlow(w, y, h, color, grow)
    drawRoundRect(color, Offset(0f, y), Size(maxOf(w, h), h), CornerRadius(h / 2, h / 2))
}

/**
 * The halo around the played part ([w] wide, [h] tall, from [y]) of «Clásica» and «Cápsula»
 * (Rubén, 15-oct): a few faint, ever wider copies of it (cheap, the same on every Android), as far
 * out as Apple Music's (measured on Rubén's video: about 7 dp, 10 dp while dragging).
 */
private fun DrawScope.drawGlow(w: Float, y: Float, h: Float, color: Color, grow: Float) {
    val glow = (CLASSIC_GLOW + CLASSIC_GLOW_GROW * grow).dp.toPx()
    for (i in GLOW_STEPS downTo 1) {
        val g = glow * i / GLOW_STEPS
        val gh = h + g * 2
        drawRoundRect(
            color.copy(alpha = GLOW_ALPHA / GLOW_STEPS),
            Offset(-g, y - g),
            Size(w + g * 2, gh),
            CornerRadius(gh / 2, gh / 2),
        )
    }
}

/** The classic bar: its thickness, thin and while dragging, and how far its glow reaches (dp, from the video). */
private const val CLASSIC_THIN = 5f
private const val CLASSIC_THICK = 12f
private const val CLASSIC_GLOW = 7f
private const val CLASSIC_GLOW_GROW = 3f
private const val GLOW_STEPS = 14
/** The glow right at the played part's edge (Apple's: about a quarter of white), fading out linearly. */
private const val GLOW_ALPHA = 0.3f

/** Thick rounded capsule (One UI media slider); the fill is itself a capsule that never vanishes, with the halo. */
private fun DrawScope.drawCapsule(f: Float, color: Color, grow: Float) {
    val h = (9f + 3f * grow).dp.toPx()
    val y = (size.height - h) / 2
    val r = CornerRadius(h / 2, h / 2)
    drawRoundRect(color.copy(alpha = 0.2f), Offset(0f, y), Size(size.width, h), r)
    val fill = h + (size.width - h) * f
    drawGlow(fill, y, h, color, grow)
    drawRoundRect(color, Offset(0f, y), Size(fill, h), r)
}

/** Thin track with a round knob always marking the position (grows while dragging). */
private fun DrawScope.drawKnob(f: Float, color: Color, grow: Float) {
    val h = 4.dp.toPx()
    val y = (size.height - h) / 2
    val inset = 7.dp.toPx()
    val w = size.width - inset * 2
    val x = inset + w * f
    drawRoundRect(color.copy(alpha = 0.25f), Offset(inset, y), Size(w, h), CornerRadius(h, h))
    drawRoundRect(color, Offset(inset, y), Size(x - inset, h), CornerRadius(h, h))
    val knob = (6f + 2f * grow).dp.toPx()
    val c = Offset(x, size.height / 2)
    drawCircle(Color.Black.copy(alpha = 0.16f), radius = knob + 1.5f.dp.toPx(), center = c)
    drawCircle(color, radius = knob, center = c)
}

/** Played part as a gentle wave (flat while paused or dragging), rest as a flat line. */
private fun DrawScope.drawWave(f: Float, color: Color, grow: Float, amp: Float, phase: Float) {
    val stroke = (4f + grow).dp.toPx()
    val mid = size.height / 2
    val inset = stroke / 2
    val w = size.width - inset * 2
    val x = inset + w * f
    if (x < size.width - inset) {
        drawLine(color.copy(alpha = 0.25f), Offset(x, mid), Offset(size.width - inset, mid), stroke, StrokeCap.Round)
    }
    val a = 3.dp.toPx() * amp
    val length = 26.dp.toPx()
    if (a < 0.25f) {
        drawLine(color, Offset(inset, mid), Offset(x, mid), stroke, StrokeCap.Round)
    } else {
        val path = Path()
        val step = 2.dp.toPx()
        var px = inset
        path.moveTo(px, mid + a * sin(2 * PI * (px / length - phase)).toFloat())
        while (px < x) {
            px = (px + step).coerceAtMost(x)
            path.lineTo(px, mid + a * sin(2 * PI * (px / length - phase)).toFloat())
        }
        drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
    }
    // Upright rounded marker at the current position.
    val mw = 4.dp.toPx()
    val mh = (14f + 4f * grow).dp.toPx()
    drawRoundRect(color, Offset(x - mw / 2, mid - mh / 2), Size(mw, mh), CornerRadius(mw / 2, mw / 2))
}
