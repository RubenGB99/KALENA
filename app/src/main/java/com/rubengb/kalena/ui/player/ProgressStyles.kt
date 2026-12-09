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
import kotlin.math.pow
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
    // Galaxy (Jorge's review of 2.46.0, point 12): how high the crests are now, following the
    // music's loudness (AudioLevelMeter) when Kalena's own sound is playing; 1 otherwise.
    val beat = remember { mutableFloatStateOf(1f) }
    LaunchedEffect(waves, playing, reduceMotion) {
        if (!waves || !playing || reduceMotion) {
            beat.floatValue = 1f
            return@LaunchedEffect
        }
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val meter = com.rubengb.kalena.player.audio.AudioLevelMeter
                val live = galaxy != null && meter.fresh
                val level = if (live) meter.level else 0.5f
                if (galaxy != null) {
                    val target = if (live) GALAXY_BEAT_LOW + (GALAXY_BEAT_HIGH - GALAXY_BEAT_LOW) * level else 1f
                    beat.floatValue += (target - beat.floatValue) * 0.25f
                }
                val speed = if (galaxy != null) GALAXY_WAVE_SPEED * (if (live) 0.8f + 0.6f * level else 1f) else WAVE_SPEED
                if (last != 0L) phase.floatValue = (phase.floatValue + (now - last) / 1e9f * speed) % 1f
                last = now
            }
        }
    }
    Canvas(modifier) {
        val f = fraction.coerceIn(0f, 1f)
        if (galaxy != null) {
            drawGalaxyWaves(f, galaxy, grow, waveAmp * beat.floatValue, phase.floatValue)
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
/**
 * Galaxy's, in turns of [phase] a second. Jorge's review of 2.46.0, point 12: measured at 60 fps on
 * his video, One UI's waves go forward at about 270 px/s and Kalena's went at 90-130; with the
 * wider crests of point 11 this takes them there (a little slower in quiet parts, faster when loud).
 */
// Jorge's list of 8-nov / video of 9-nov: «bajar un poquito la velocidad» (it was 0.27).
// 9-nov: the longer waves travel 1.1 times as far a turn; 0.21 / 1.1 keeps their pace on screen.
private const val GALAXY_WAVE_SPEED = 0.19f
/** How high the crests go with the music: quiet parts, loud parts (1 = [CREST_OF_BAR]). One UI's went 19-28 px. */
private const val GALAXY_BEAT_LOW = 0.75f
private const val GALAXY_BEAT_HIGH = 1.25f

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
    // At the very start the played part is shorter than its own round end: drawn, it was a dot
    // standing still at the left (Rubén, 2-nov: «que no se vea ese punto»). It appears once it has length.
    if (x - inset < stroke) {
        // nothing played yet to draw
    } else if (a < 0.25f) {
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
    // The cover's colour, light and clear as One UI's bar (Jorge's video of 2-nov; ArtworkColors'
    // barTone already makes it so); a grey cover stays grey.
    // Jorge, 9-dic (video of One UI's notification beside Kalena's, «que sea igual»): One UI's played
    // line is deep and vivid (#2E49FD: OKLCH L .50, C .25) under very light waves, so the waves read
    // over it; Kalena's was light (L .70), as light as its waves. The line and dot now go deep and
    // vivid in the cover's hue; a grey cover's stays white.
    val (cover0Light, cover0Chroma, cover0Hue) = com.rubengb.kalena.ui.theme.oklchOf(colors.first().toArgb())
    val color = if (cover0Chroma < GREY_CHROMA) colors.first()
    // (A cover just past grey gets a little colour, not a jump to full colour; out of what a screen
    // can show, the colour loses chroma, not hue: the review of 9-dic, yellows went olive.)
    // Yellows stay lighter (Jorge, 9-dic: a deep yellow reads as mustard): up to L .78 around hue 100.
    else Color(fitOklch(minOf(cover0Light, deepLightness(cover0Hue)), maxOf(cover0Chroma * BAR_DEEP_CHROMA, 0.16f * smooth(((cover0Chroma - GREY_CHROMA) / 0.04f).coerceIn(0f, 1f))).coerceAtMost(0.26f), cover0Hue))
    val bar = (5f + grow).dp.toPx()
    val dot = (8.5f + 2f * grow).dp.toPx()
    val inset = dot
    val w = size.width - inset * 2
    val x = inset + w * f
    val mid = size.height / 2 + 3.dp.toPx()
    // The rest: grey, see-through, as thick as the played part.
    // The rest starts a little after the dot, as One UI's (a gap around it).
    val restFrom = x + dot + DOT_GAP.dp.toPx()
    if (restFrom < size.width - inset) {
        drawLine(Color.White.copy(alpha = REST_ALPHA), Offset(restFrom, mid), Offset(size.width - inset, mid), bar, StrokeCap.Round)
    }
    val top = mid - bar / 2
    val span = x - inset
    // Jorge's video of 9-nov: at the start of a song the few pixels played rose to the full height,
    // a tall flame beside the dot. The crests grow with what has played, whole from [WAVE_FULL_FROM].
    val height = bar * CREST_OF_BAR * amp * smooth((span / WAVE_FULL_FROM.dp.toPx()).coerceIn(0f, 1f))
    if (height > 0.5f && span > dot / 2 && w > 0f) {
        val step = 1.5f.dp.toPx()
        // Jorge's video of 4-nov: with little played (the first 20 s) the fixed rise and sink ate
        // the whole span and the bar stayed flat, where One UI's already waves. They now take at
        // most a third of what has played each.
        // Jorge's screenshots of 9-nov (One UI's panel beside Kalena's, same song): One UI's start
        // long and almost flat; at least the first sixth of what has played rises.
        val rise = maxOf(minOf(WAVE_RISE.dp.toPx(), span * 0.35f), span * 0.17f)
        val into = minOf(WAVE_INTO_DOT.dp.toPx(), span * 0.3f)
        val (barLight, barChroma, barHue) = com.rubengb.kalena.ui.theme.oklchOf(color.toArgb())
        GALAXY_LAYERS.forEach { layer ->
            val path = Path()
            path.moveTo(inset, mid)
            var px = inset
            while (px < x) {
                px = (px + step).coerceAtMost(x)
                val d = px - inset
                // Soft at both ends, over fixed lengths: from the start, and into the dot.
                // One long hill over what has played (point 11, as One UI): almost flat at the start,
                // highest towards the middle, low again before the dot.
                // 9-nov: One UI's is one or two broad hills that stand out, highest a little past the
                // middle, low elsewhere; Kalena's hill hardly showed (0.7 + 0.3) and its crests read
                // as an even row. Now the hill leads, peaking at 57 %.
                val hill = sin(PI * (d / span).coerceIn(0f, 1f).pow(1.25f)).toFloat().coerceAtLeast(0f)
                val envelope = smooth((d / rise).coerceAtMost(1f)) * smooth(((x - px) / into).coerceIn(0f, 1f)) * (0.3f + 0.7f * hill)
                val wave = sin(2 * PI * (d / w * layer.crests - phase * layer.speed + layer.shift)).toFloat()
                // Rounded swells that flow into each other: no corner between two crests. 4-nov (his
                // video beside One UI's card): One UI's are one filled mound with crests on it, about
                // twice the bar; Kalena's sank to nothing between crests (swell²) and looked like
                // small separate bumps half as high. Now the troughs keep [WAVE_MOUND] of the height.
                val swell = (1f + wave) / 2f
                path.lineTo(px, top - height * layer.height * envelope * (WAVE_MOUND + (1f - WAVE_MOUND) * swell))
            }
            path.lineTo(x, mid)
            path.close()
            // Lighter tones of the bar's own colour, from light to almost white (Jorge's list of
            // 24-oct, G4: «cian claro hasta casi blanco si la barra es cian»), always brighter than
            // the bar so they never read as a dull grey over the dark background.
            // Point 11: each layer its own tone of it, as One UI's (the colour, a pinker one, a
            // yellower one), mixing where they cross.
            // Jorge's video of 2-nov: One UI's are lighter tones of the bar's own colour, up to almost
            // white (#58BAFF, #89BBEB, #C8F7FA over a #2EA5FC bar), nearly solid; none drifts to violet.
            // A grey cover's white bar keeps white waves, as before.
            // Relative to the bar's own lightness (4-nov: a vivid bar is a little darker, its waves too).
            // 9-dic: absolute, from a vivid mid tone on the tallest to almost white on the lowest,
            // as One UI's (#7674E6, #BFD9FF, #E7F4FF over its #2E49FD line).
            // Always lighter than the line (a yellow's is lighter than the others').
            val light = if (barChroma < GREY_CHROMA) 0.97f else maxOf(layer.lightness, barLight + 0.07f).coerceAtMost(0.97f)
            val tone = Color(fitOklch(light, barChroma * layer.chroma, (barHue + layer.hue + 360f) % 360f))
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
    // A thin dark edge under the played line, as One UI's (9-dic), so it stands off the background.
    drawLine(Color.Black.copy(alpha = 0.35f), Offset(inset, mid + bar * 0.3f), Offset(x, mid + bar * 0.3f), bar, StrokeCap.Round)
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
    // Solid, with a white ring, as One UI's media card (Jorge's video of 4-nov: «el aro blanco ha
    // desaparecido»; the 2-nov one had been read as no ring).
    drawCircle(Color.White, radius = dot, center = Offset(x, mid))
    drawCircle(color, radius = dot - DOT_RING.dp.toPx(), center = Offset(x, mid))
}

/**
 * Galaxy's waves rise from the bar's start over this length and sink into the dot over this one
 * (dp). G4 of 24-oct: a longer, softer rise, so the first crest grows out of the bar from zero
 * with no corner.
 */
private const val WAVE_RISE = 44f
/** Played length from which Galaxy's crests are their whole height (less: lower, a soft hump). */
private const val WAVE_FULL_FROM = 72f
private const val WAVE_INTO_DOT = 36f

/** How much of the crests' height Galaxy's waves keep between two crests (a mound, as One UI's). */
// 9-nov: a little lower troughs (0.3), so the long crests stand out over the mound as One UI's.
private const val WAVE_MOUND = 0.25f

/**
 * Highest crest of Galaxy's waves, in bar thicknesses (G2: «como mucho 2 o 3 veces»; 26-oct, G4:
 * One UI's, measured on Jorge's video with the same song, rise about twice the bar; 2-nov: his
 * video of One UI's media notification beside Kalena's confirmed it, Kalena's were too low; 4-nov, again).
 */
internal const val CREST_OF_BAR = 2.2f

/** How much the grey rest of the bar shows (One UI's is a clear mid grey, #7C7D82, in Jorge's video of 2-nov). */
private const val REST_ALPHA = 0.42f

/** Below this OKLCH chroma the bar is a grey cover's white. */
private const val GREY_CHROMA = 0.04f

/** The dot's white ring (dp), as One UI's. */
private const val DOT_RING = 2.5f

/** Space between the dot and the grey rest of the bar (dp), as One UI's. */
private const val DOT_GAP = 4f

/**
 * The colour at OKLCH [l], [c], [h], with less chroma if the screen cannot show it (cut channel by
 * channel, its hue would change: a deep yellow turned olive). Same lightness and hue.
 */
private fun fitOklch(l: Float, c: Float, h: Float): Int {
    var chroma = c
    repeat(16) {
        val rgb = com.rubengb.kalena.ui.theme.rgbOfOklch(l, chroma, h)
        val (l2, c2, h2) = com.rubengb.kalena.ui.theme.oklchOf(rgb)
        val hueOff = kotlin.math.abs(((h2 - h + 540f) % 360f) - 180f)
        if (kotlin.math.abs(l2 - l) < 0.02f && kotlin.math.abs(c2 - chroma) < 0.015f && (chroma < 0.03f || hueOff < 6f)) return rgb
        chroma *= 0.88f
    }
    return com.rubengb.kalena.ui.theme.rgbOfOklch(l, chroma, h)
}

/** 0..1 eased at both ends (smootherstep: flat start and end), so the waves rise from the bar without a kink. */
private fun smooth(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

/**
 * One layer of Galaxy's waves (Jorge's notes of 21-oct, G1, and 22-oct, G7): how many crests across
 * the whole bar (one or two, wide) and how fast they travel, always forward, towards the dot
 * (whole turns per [phase] round, so the loop never jumps; layers at different speeds cross), how
 * high, its tone ([lightness] in OKLCH, 0–1, and how much of the bar's [chroma] it keeps: lighter and
 * paler than the bar, still its colour) and how see-through. They are born at the start of the bar and fade into the dot.
 */
private class WaveLayer(val crests: Float, val speed: Int, val shift: Float, val height: Float, val lightness: Float, val chroma: Float, val alpha: Float, val hue: Float = 0f)

// G4 of 26-oct (Jorge's video of One UI's player with the same song, measured): lower crests and
// more of them (4-5 along the bar instead of 2 wide humps), and lively tones of the bar's colour
// from light to almost white (24-oct's had too little saturation and looked grey). Three
// see-through layers crossing each other; with more crests each turn of [phase] covers less of
// the bar, so they turn faster to keep about the same forward speed as before.
// Jorge's review of 2.46.0, point 11 (his captures of One UI's media card, same song, same
// moment): wide waves, about a quarter of the bar each, in three tones: the colour itself, a
// lighter pinker one and a yellower one, almost solid, mixing where they cross.
// 2-nov (Jorge's video, One UI's notification beside Kalena's player): the three tones measured
// there over a #2EA5FC bar (OKLCH L .70 C .163): #58BAFF (L .76, 0.83 of its chroma), #89BBEB
// (L .78, 0.53) and #C8F7FA (L .94, 0.3, a little greener), almost solid; Kalena's pink and
// yellow layers made it look violet.
private val GALAXY_LAYERS = listOf(
    // 9-nov (One UI's beside Kalena's): longer waves, about two thirds of the crests (3.2, 2.6, 3.8),
    // which cross unevenly instead of an even row.
    // 9-dic (Jorge's video, One UI's notification beside Kalena's): measured over One UI's #2E49FD
    // line, its waves are #7674E6 on top (L .61, about 0.7 of the line's chroma, a little towards
    // violet), #BFD9FF (L .88, 0.25) and #E7F4FF (L .96) hugging the line, nearly solid.
    WaveLayer(crests = 2.0f, speed = 2, shift = 0f, height = 1f, lightness = 0.63f, chroma = 0.7f, alpha = 0.9f, hue = 12f),
    WaveLayer(crests = 1.6f, speed = 2, shift = 0.4f, height = 0.85f, lightness = 0.87f, chroma = 0.28f, alpha = 0.9f),
    WaveLayer(crests = 2.5f, speed = 3, shift = 0.7f, height = 0.7f, lightness = 0.95f, chroma = 0.12f, alpha = 0.85f),
)

/** How light Galaxy's played line may be for a cover of OKLCH hue [hue]: [BAR_DEEP_LIGHTNESS], more for yellows. */
private fun deepLightness(hue: Float): Float {
    val off = kotlin.math.abs(((hue - YELLOW_HUE + 540f) % 360f) - 180f)
    return BAR_DEEP_LIGHTNESS + (YELLOW_LIGHTNESS - BAR_DEEP_LIGHTNESS) * smooth((1f - off / 40f).coerceIn(0f, 1f))
}
private const val YELLOW_HUE = 100f
private const val YELLOW_LIGHTNESS = 0.78f

/** Galaxy's played line, deep and vivid as One UI's (9-dic): at most this OKLCH lightness, and its chroma raised by this. */
private const val BAR_DEEP_LIGHTNESS = 0.56f
private const val BAR_DEEP_CHROMA = 1.35f
