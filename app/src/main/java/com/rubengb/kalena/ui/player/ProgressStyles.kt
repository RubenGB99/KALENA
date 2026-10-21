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
    /** Galaxy (Jorge's notes of 16-oct, G3, and 20-oct, G2): its own bar with waves, in these colours of the cover (the bar's first). */
    galaxy: List<Color>? = null,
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
 * Galaxy's bar, as One UI's lock screen (Jorge's notes of 16-oct, G3, 19-oct, G1, 20-oct, G2, and
 * 21-oct, G1): the played part a line of the cover's vivid colour ([colors] first) with four
 * see-through waves in lighter tones of that same colour on top, low (at most about
 * [CREST_OF_BAR] times the bar's thickness) and smooth, born at the start and always travelling
 * forward into the dot, mixing where they cross ([amp] 0 = flat, [phase] 0..1); a solid dot of the bar's colour with a thin white ring and a glow of its colour;
 * and the rest a see-through grey line as thick as the played one. Not the music's real rhythm:
 * an animation that looks like it.
 */
private fun DrawScope.drawGalaxyWaves(f: Float, colors: List<Color>, grow: Float, amp: Float, phase: Float) {
    val color = colors.first()
    val bar = (4f + grow).dp.toPx()
    val dot = (7f + 2f * grow).dp.toPx()
    val inset = dot
    val w = size.width - inset * 2
    val x = inset + w * f
    val mid = size.height / 2 + 3.dp.toPx()
    // The rest: grey, see-through, as thick as the played part.
    if (x < size.width - inset) {
        drawLine(Color.White.copy(alpha = 0.28f), Offset(x, mid), Offset(size.width - inset, mid), bar, StrokeCap.Round)
    }
    val top = mid - bar / 2
    val height = bar * CREST_OF_BAR * amp
    val span = x - inset
    if (height > 0.5f && span > dot) {
        val step = 1.5f.dp.toPx()
        GALAXY_LAYERS.forEach { layer ->
            val path = Path()
            path.moveTo(inset, mid)
            var px = inset
            while (px < x) {
                px = (px + step).coerceAtMost(x)
                val t = (px - inset) / span
                // Soft at both ends: from the start, and into the dot.
                val envelope = smooth((t / 0.08f).coerceAtMost(1f)) * smooth(((1f - t) / 0.12f).coerceIn(0f, 1f))
                val wave = sin(2 * PI * (t * layer.crests - phase * layer.speed + layer.shift)).toFloat()
                // Rounded swells that flow into each other: no corner between two crests.
                val swell = (1f + wave) / 2f
                path.lineTo(px, top - height * layer.height * envelope * swell * swell)
            }
            path.lineTo(x, mid)
            path.close()
            // Tones of the bar's own colour, each a little lighter, up to almost white (21-oct, G1).
            drawPath(path, androidx.compose.ui.graphics.lerp(color, Color.White, layer.light).copy(alpha = layer.alpha))
        }
    }
    drawLine(color, Offset(inset, mid), Offset(x, mid), bar, StrokeCap.Round)
    // The dot: a glow of its colour, then the colour, solid, with a thin white ring.
    drawCircle(
        androidx.compose.ui.graphics.Brush.radialGradient(
            0f to color.copy(alpha = 0.55f),
            1f to color.copy(alpha = 0f),
            center = Offset(x, mid),
            radius = dot * 2.4f,
        ),
        radius = dot * 2.4f,
        center = Offset(x, mid),
    )
    drawCircle(color, radius = dot, center = Offset(x, mid))
    drawCircle(Color.White, radius = dot - 0.75.dp.toPx(), center = Offset(x, mid), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
}

/** Highest crest of Galaxy's waves, in bar thicknesses (G2: «como mucho 2 o 3 veces»). */
internal const val CREST_OF_BAR = 2.5f

/** 0..1 eased at both ends, so the waves rise from the bar without a kink. */
private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

/**
 * One layer of Galaxy's waves (Jorge's note of 21-oct, G1, as One UI's lock screen): how many
 * crests across the played part and how fast they travel, always forward, towards the dot (whole
 * turns per [phase] round, so the loop never jumps; layers at slightly different speeds cross),
 * how high, how much lighter than the bar ([light], towards white) and how see-through. They are
 * born at the start of the bar and fade into the dot; none goes back or bobs in place.
 */
private class WaveLayer(val crests: Float, val speed: Int, val shift: Float, val height: Float, val light: Float, val alpha: Float)

private val GALAXY_LAYERS = listOf(
    WaveLayer(crests = 1.3f, speed = 1, shift = 0f, height = 1f, light = 0.25f, alpha = 0.55f),
    WaveLayer(crests = 1.8f, speed = 2, shift = 0.37f, height = 0.85f, light = 0.45f, alpha = 0.5f),
    WaveLayer(crests = 1.5f, speed = 1, shift = 0.71f, height = 0.7f, light = 0.65f, alpha = 0.5f),
    WaveLayer(crests = 2.3f, speed = 2, shift = 0.18f, height = 0.55f, light = 0.85f, alpha = 0.55f),
)

