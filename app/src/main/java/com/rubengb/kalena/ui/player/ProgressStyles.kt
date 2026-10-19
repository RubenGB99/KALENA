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
    /** Galaxy (Jorge's note of 16-oct, G3): its own bar with waves, in this colour of the cover. */
    galaxy: Color? = null,
) {
    val reduceMotion = Sonora.visual.reduceMotion
    val grow by animateFloatAsState(if (dragging) 1f else 0f, KalenaMotion.change(KalenaMotion.SHORT), label = "trackGrow")
    val waves = galaxy != null || style == ProgressStyle.WAVE
    val waveTarget = when {
        galaxy != null -> if (playing || dragging) 1f else 0f
        style == ProgressStyle.WAVE && playing && !dragging -> 1f
        else -> 0f
    }
    val waveAmp by animateFloatAsState(waveTarget, KalenaMotion.change(KalenaMotion.LONG), label = "waveAmp")
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(waves, playing, reduceMotion) {
        if (!waves || !playing || reduceMotion) return@LaunchedEffect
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
        if (galaxy != null) {
            drawGalaxyWaves(f, galaxy, grow, waveAmp, phase.floatValue)
            return@Canvas
        }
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
 * (Rubén, 15-oct): a few faint, ever wider copies of it (cheap, the same on every Android).
 */
private fun DrawScope.drawGlow(w: Float, y: Float, h: Float, color: Color, grow: Float) {
    val glow = CLASSIC_GLOW.dp.toPx()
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

/** The classic bar: its thickness, thin and while dragging, and its glow (dp, from the video). */
private const val CLASSIC_THIN = 5f
private const val CLASSIC_THICK = 12f
private const val CLASSIC_GLOW = 4f
private const val GLOW_STEPS = 8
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

/**
 * Galaxy's bar, as One UI's media notification (Jorge's notes of 16-oct, G3, and 19-oct, G1): the
 * played part a thick line of the cover's [color] with two or three marked crests of different
 * heights in lighter tones of that same colour, travelling and changing shape all the time ([amp]
 * 0 = flat, [phase] 0..1); a solid dot of the colour with a soft glow (no ring); and the rest a
 * see-through grey line as thick as the played one. Not the music's real rhythm: an animation
 * that looks like it.
 */
private fun DrawScope.drawGalaxyWaves(f: Float, color: Color, grow: Float, amp: Float, phase: Float) {
    val bar = (5f + grow).dp.toPx()
    val dot = (8f + 2f * grow).dp.toPx()
    val inset = dot
    val w = size.width - inset * 2
    val x = inset + w * f
    val mid = size.height / 2 + 3.dp.toPx()
    // The rest: grey, see-through, as thick as the played part.
    if (x < size.width - inset) {
        drawLine(Color.White.copy(alpha = 0.28f), Offset(x, mid), Offset(size.width - inset, mid), bar, StrokeCap.Round)
    }
    val top = mid - bar / 2
    val height = 16.dp.toPx() * amp
    val span = x - inset
    if (height > 0.5f && span > dot) {
        val step = 1.5f.dp.toPx()
        for (layer in GALAXY_LAYERS) {
            // Each layer breathes: its crests grow and shrink as they travel.
            val breath = 0.7f + 0.3f * sin(2 * PI * (phase * layer.breaths + layer.shift)).toFloat()
            val path = Path()
            path.moveTo(inset, top)
            var px = inset
            while (px < x) {
                px = (px + step).coerceAtMost(x)
                val t = (px - inset) / span
                // Soft at both ends: from the start, and into the dot.
                val envelope = (t / 0.08f).coerceAtMost(1f) * ((1f - t) / 0.14f).coerceIn(0f, 1f)
                val wave = sin(2 * PI * (t * layer.crests - phase * layer.speed + layer.shift)).toFloat()
                // Peaks, not hills: only the top of each swing, sharpened.
                val crest = Math.pow(wave.coerceAtLeast(0f).toDouble(), 2.2).toFloat()
                path.lineTo(px, top - height * layer.height * breath * envelope * crest)
            }
            path.lineTo(x, top)
            path.close()
            drawPath(path, androidx.compose.ui.graphics.lerp(color, Color.White, layer.light).copy(alpha = layer.alpha))
        }
    }
    drawLine(color, Offset(inset, mid), Offset(x, mid), bar, StrokeCap.Round)
    // The dot: a soft glow and the colour, solid.
    drawCircle(
        androidx.compose.ui.graphics.Brush.radialGradient(
            0f to color.copy(alpha = 0.5f),
            1f to color.copy(alpha = 0f),
            center = Offset(x, mid),
            radius = dot * 2.2f,
        ),
        radius = dot * 2.2f,
        center = Offset(x, mid),
    )
    drawCircle(color, radius = dot, center = Offset(x, mid))
}

/**
 * One layer of Galaxy's crests: how many across the played part, how fast they travel and how
 * often they breathe (whole turns per [phase] round, so the loop never jumps), how high, and how
 * much lighter than the bar.
 */
private class WaveLayer(val crests: Float, val speed: Int, val breaths: Int, val shift: Float, val height: Float, val light: Float, val alpha: Float)

private val GALAXY_LAYERS = listOf(
    WaveLayer(crests = 1.4f, speed = 1, breaths = 1, shift = 0f, height = 1f, light = 0.45f, alpha = 0.75f),
    WaveLayer(crests = 1.9f, speed = -2, breaths = 2, shift = 0.37f, height = 0.72f, light = 0.3f, alpha = 0.85f),
    WaveLayer(crests = 1.6f, speed = 2, breaths = 1, shift = 0.71f, height = 0.5f, light = 0.15f, alpha = 0.95f),
)

