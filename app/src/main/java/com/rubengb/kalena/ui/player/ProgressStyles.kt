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
import androidx.compose.ui.graphics.toArgb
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
    /** Inmersivo (Rubén's reform, 26-oct): its one bar, «punta difuminada», in this colour (the cover's, or white). */
    fadedTip: Color? = null,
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
                if (last != 0L) phase.floatValue = (phase.floatValue + (now - last) / 1e9f * (if (galaxy != null) GALAXY_WAVE_SPEED else WAVE_SPEED)) % 1f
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
        if (fadedTip != null) {
            drawFadedTip(f, fadedTip, grow)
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
/** Galaxy's: slow, its crests are as wide as half the bar (22-oct, G7). */
private const val GALAXY_WAVE_SPEED = 0.18f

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

/**
 * Inmersivo's bar, «punta difuminada» (Rubén's reform, 26-oct): the played part a gradient of
 * [color] that starts almost see-through and grows stronger towards its tip, which ends almost
 * white and luminous; the rest see-through white. As thin and thick as the classic one.
 */
private fun DrawScope.drawFadedTip(f: Float, color: Color, grow: Float) {
    val h = (CLASSIC_THIN + (CLASSIC_THICK - CLASSIC_THIN) * grow).dp.toPx()
    val y = (size.height - h) / 2
    drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2, h / 2))
    val w = maxOf(size.width * f, h)
    if (f <= 0f) return
    val tip = androidx.compose.ui.graphics.lerp(color, Color.White, 0.85f)
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.horizontalGradient(
            0f to color.copy(alpha = 0.08f),
            0.75f to color.copy(alpha = 0.85f),
            1f to tip,
            startX = 0f,
            endX = w,
        ),
        Offset(0f, y),
        Size(w, h),
        CornerRadius(h / 2, h / 2),
    )
    // The luminous tip: a soft glow of near white and the colour around the end.
    val c = Offset(w - h / 2, y + h / 2)
    val r = h * 2.2f
    drawCircle(
        androidx.compose.ui.graphics.Brush.radialGradient(
            0f to tip.copy(alpha = 0.7f),
            0.45f to color.copy(alpha = 0.35f),
            1f to color.copy(alpha = 0f),
            center = c,
            radius = r,
        ),
        radius = r,
        center = c,
    )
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
 * Galaxy's bar, as One UI's lock screen (Jorge's notes of 16-oct, G3, 19-oct, G1, 20-oct, G2,
 * 21-oct, G1, and 22-oct, G7): the played part a line of the cover's most vivid colour ([colors]
 * first) with see-through waves on top in light but saturated tones of it (pinks over magenta),
 * one or two wide crests across the whole bar travelling slowly forward into the dot; their width
 * is the bar's, not the played part's, so when little has played only a soft hump shows. Each
 * layer is a soft fill, no edge line. A solid dot of the bar's colour with a marked white ring and
 * a glow of its colour; the rest a see-through grey line as thick as the played one. Not the
 * music's real rhythm: an animation that looks like it ([amp] 0 = flat, [phase] 0..1).
 */
private fun DrawScope.drawGalaxyWaves(f: Float, colors: List<Color>, grow: Float, amp: Float, phase: Float) {
    val color = colors.first()
    val bar = (5f + grow).dp.toPx()
    val dot = (8.5f + 2f * grow).dp.toPx()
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
    if (height > 0.5f && span > dot && w > 0f) {
        val step = 1.5f.dp.toPx()
        val rise = WAVE_RISE.dp.toPx()
        val into = WAVE_INTO_DOT.dp.toPx()
        val hsv = com.rubengb.kalena.ui.theme.hsvOf(color.toArgb())
        GALAXY_LAYERS.forEach { layer ->
            val path = Path()
            path.moveTo(inset, mid)
            var px = inset
            while (px < x) {
                px = (px + step).coerceAtMost(x)
                val d = px - inset
                // Soft at both ends, over fixed lengths: from the start, and into the dot.
                val envelope = smooth((d / rise).coerceAtMost(1f)) * smooth(((x - px) / into).coerceIn(0f, 1f))
                val wave = sin(2 * PI * (d / w * layer.crests - phase * layer.speed + layer.shift)).toFloat()
                // Rounded swells that flow into each other: no corner between two crests.
                val swell = (1f + wave) / 2f
                path.lineTo(px, top - height * layer.height * envelope * swell * swell)
            }
            path.lineTo(x, mid)
            path.close()
            // Lighter tones of the bar's own colour, from light to almost white (Jorge's list of
            // 24-oct, G4: «cian claro hasta casi blanco si la barra es cian»), always brighter than
            // the bar so they never read as a dull grey over the dark background.
            val tone = Color(com.rubengb.kalena.ui.theme.rgbOf(hsv[0], (hsv[1] * layer.saturation).coerceIn(0f, 1f), 1f))
            drawPath(
                path,
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to tone.copy(alpha = layer.alpha * 0.85f),
                    1f to tone.copy(alpha = layer.alpha),
                    startY = top - height * layer.height,
                    endY = mid,
                ),
            )
        }
    }
    drawLine(color, Offset(inset, mid), Offset(x, mid), bar, StrokeCap.Round)
    // The dot: a glow of its colour, then the colour, solid, with a marked white ring.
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
    val ring = 2.5.dp.toPx()
    drawCircle(Color.White, radius = dot - ring / 2, center = Offset(x, mid), style = androidx.compose.ui.graphics.drawscope.Stroke(ring))
}

/**
 * Galaxy's waves rise from the bar's start over this length and sink into the dot over this one
 * (dp). G4 of 24-oct: a longer, softer rise, so the first crest grows out of the bar from zero
 * with no corner.
 */
private const val WAVE_RISE = 44f
private const val WAVE_INTO_DOT = 36f

/**
 * Highest crest of Galaxy's waves, in bar thicknesses (G2: «como mucho 2 o 3 veces»; 26-oct, G4:
 * One UI's, measured on Jorge's video with the same song, rise about twice the bar).
 */
internal const val CREST_OF_BAR = 2f

/** 0..1 eased at both ends (smootherstep: flat start and end), so the waves rise from the bar without a kink. */
private fun smooth(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

/**
 * One layer of Galaxy's waves (Jorge's notes of 21-oct, G1, and 22-oct, G7): how many crests across
 * the whole bar (one or two, wide) and how fast they travel, always forward, towards the dot
 * (whole turns per [phase] round, so the loop never jumps; layers at different speeds cross), how
 * high, how much of the bar's saturation it keeps ([saturation]: light but still coloured) and how
 * see-through. They are born at the start of the bar and fade into the dot.
 */
private class WaveLayer(val crests: Float, val speed: Int, val shift: Float, val height: Float, val saturation: Float, val alpha: Float)

// G4 of 26-oct (Jorge's video of One UI's player with the same song, measured): lower crests and
// more of them (4-5 along the bar instead of 2 wide humps), and lively tones of the bar's colour
// from light to almost white (24-oct's had too little saturation and looked grey). Three
// see-through layers crossing each other; with more crests each turn of [phase] covers less of
// the bar, so they turn faster to keep about the same forward speed as before.
private val GALAXY_LAYERS = listOf(
    WaveLayer(crests = 4.5f, speed = 3, shift = 0f, height = 1f, saturation = 0.9f, alpha = 0.55f),
    WaveLayer(crests = 3.6f, speed = 3, shift = 0.45f, height = 0.8f, saturation = 0.65f, alpha = 0.5f),
    WaveLayer(crests = 5.2f, speed = 4, shift = 0.75f, height = 0.65f, saturation = 0.4f, alpha = 0.48f),
)
