package com.rubengb.kalena.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * «Galaxia» (Jorge's note of 14-oct, after Samsung Music; measures from his canvas «Kalena ·
 * Sonando con fondo oscuro»): an almost black background with three big, very soft glows of the
 * cover's colours ([glows], see [ArtworkColors.glows]). In the player they drift and grow very
 * slowly, each in its own long cycle (13, 17 and 21 s) so no pattern shows ([motion]; still with
 * «Reducir movimiento»); on the album, artist and playlist pages they stay still and fade out
 * just before the buttons ([fadeEnd], from the top), black below. Cheap: three gradients, redrawn
 * a few times a second, and nothing at all while Kalena is not on screen.
 */
@Composable
fun GalaxyBackdrop(
    glows: List<Color>,
    layout: GalaxyLayout,
    motion: Boolean,
    modifier: Modifier = Modifier,
    /** Pages: where the glows have faded out (from the top of this backdrop); null in the player. */
    fadeEnd: Dp? = null,
    /** The player's aurora over the whole screen, no black at the top (Jorge, 29-dic: «fondo completo de aurora»). */
    full: Boolean = false,
) {
    // «Neutro y acento»: only the graphite, no aurora worked out under it.
    if (galaxyColorsNow == com.rubengb.kalena.data.settings.GalaxyColors.NEUTRO) {
        Spacer(modifier.fillMaxSize().drawWithContent { drawRect(GalaxyGraphite) })
        return
    }
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(motion) {
        if (!motion) return@LaunchedEffect
        var last = 0L
        // Its own clock from where it was (review, 8-dic): the frame time counts from when the
        // device started, and as a Float a day of it moves in steps of ~8 ms (stutter at 120 Hz).
        val base = time
        val begin = withFrameMillis { it }
        while (true) {
            withFrameMillis { frame ->
                val now = base + (frame - begin) + 1
                // The player's aurora every frame (Jorge, 8-dic: «va a trompicones» at 30 a second
                // on his 120 Hz tablet); the pages' still-slower glows, a few times a second.
                if (layout.player || now - last >= GALAXY_FRAME_MS) {
                    time = now
                    last = now
                }
            }
        }
    }
    val first = glows.firstOrNull() ?: GalaxyNeutral[0]
    val fullAurora = remember(full, first) { if (full) pageAurora(first, dark = true) else null }
    // Galaxy's colours (Jorge, 2-ene): «Neutro y acento» graphite, «Sobrio» much dimmer, «Un solo tono» a little.
    val calm = when (galaxyColorsNow) {
        com.rubengb.kalena.data.settings.GalaxyColors.NEUTRO -> 1f
        com.rubengb.kalena.data.settings.GalaxyColors.SOBRIO -> 0.58f
        com.rubengb.kalena.data.settings.GalaxyColors.TONO -> 0.25f
        null -> 0f
    }
    Spacer(
        modifier
            .fillMaxSize()
            .then(if (fadeEnd != null) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier)
            .drawWithContent {
                val page = fullAurora
                if (page != null) {
                    // The whole screen in the colour's tones, no black anywhere (Jorge, 29-dic).
                    drawRect(page.ground)
                    drawAurora(page.tones, (if (motion) time else 0L) * GALAXY_PLAYER_AURORA_PACE, 1f, 1f, PLAYER_AURORA_STRENGTH, alive = true)
                } else if (fadeEnd == null) drawRect(GalaxyBlack)
                if (page == null) {
                    if (layout.player) {
                        // The opening's aurora (Jorge, 10-nov), in the cover's tones and slower.
                        val tones = playerTones(glows.firstOrNull() ?: GalaxyNeutral[0])
                        drawAurora(tones, (if (motion) time else 0L) * GALAXY_PLAYER_AURORA_PACE, 1f, 1f, PLAYER_AURORA_STRENGTH, alive = true)
                    } else {
                        layout.glows.forEachIndexed { i, glow ->
                            drawGlow(glow, glows.getOrElse(i) { GalaxyNeutral[i % GalaxyNeutral.size] }, layout, if (motion) time else 0L)
                        }
                    }
                }
                if (layout.player && page == null) {
                    // Black at the top, behind the cover; the colour comes in from the middle down.
                    drawRect(
                        Brush.verticalGradient(
                            0f to GalaxyBlack,
                            PLAYER_BLACK_TO to GalaxyBlack,
                            PLAYER_COLOUR_FROM to GalaxyBlack.copy(alpha = 0f),
                            1f to GalaxyBlack.copy(alpha = 0f),
                        ),
                    )
                }
                if (calm > 0f) drawRect(GalaxyGraphite.copy(alpha = calm))
                if (fadeEnd != null) {
                    // Black (the page) from the buttons down, after a short fade.
                    val end = fadeEnd.toPx()
                    val start = (end - GALAXY_FADE.toPx()).coerceAtLeast(0f)
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = start, endY = end),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    )
}

/**
 * Where the glows go, as in Jorge's canvas: the player on a phone (and the side panel), on a
 * tablet, and the pages (phone, tablet). The player's ([player]) are Samsung Music's (Jorge's note
 * of 16-oct, G5): black at the top, then one big continuous patch of the cover's main colour and
 * two close tones, growing stronger downwards and moving visibly but calmly (cycles of seconds).
 */
enum class GalaxyLayout(val width: Float, val height: Float, val scaleHeight: Boolean, val glows: List<GlowSpec>, val player: Boolean = false) {
    PHONE(
        390f, 844f, scaleHeight = true,
        listOf(
            GlowSpec(-150f, 470f, 560f, 0.85f, GlowPath.D),
            GlowSpec(60f, 560f, 600f, 0.8f, GlowPath.E),
            GlowSpec(-40f, 680f, 520f, 0.7f, GlowPath.F),
        ),
        player = true,
    ),
    TABLET(
        1194f, 746f, scaleHeight = true,
        listOf(
            GlowSpec(-200f, 330f, 820f, 0.85f, GlowPath.D),
            GlowSpec(380f, 360f, 900f, 0.8f, GlowPath.E),
            GlowSpec(700f, 420f, 720f, 0.7f, GlowPath.F),
        ),
        player = true,
    ),
    PAGE(
        390f, 844f, scaleHeight = false,
        listOf(
            GlowSpec(-120f, -30f, 380f, 0.55f, GlowPath.A),
            GlowSpec(130f, 140f, 400f, 0.5f, GlowPath.B),
            GlowSpec(20f, 320f, 340f, 0.4f, GlowPath.C),
        ),
    ),
    /** Pages on a tablet: the same glows spread across the width, not blown up with it. */
    PAGE_WIDE(
        1194f, 746f, scaleHeight = false,
        listOf(
            GlowSpec(-140f, -60f, 520f, 0.55f, GlowPath.A),
            GlowSpec(700f, -20f, 560f, 0.5f, GlowPath.B),
            GlowSpec(300f, 140f, 460f, 0.4f, GlowPath.C),
        ),
    ),
}

/** The player's aurora: as strong as its three glows were (0.7–0.85). */
private const val PLAYER_AURORA_STRENGTH = 1.35f

/** One glow in the canvas's pixels: its square's top left corner and size, and how strong it is. */
data class GlowSpec(val left: Float, val top: Float, val size: Float, val opacity: Float, val path: GlowPath)

/** How a glow moves and grows (canvas pixels and scale): from where it starts, through the middle, to the end and back. */
enum class GlowPath(val periodMs: Int, val start: Triple<Float, Float, Float>, val middle: Triple<Float, Float, Float>, val end: Triple<Float, Float, Float>) {
    A(13_000, Triple(0f, 0f, 1f), Triple(60f, -50f, 1.15f), Triple(-30f, 30f, 0.95f)),
    B(17_000, Triple(0f, 0f, 1f), Triple(-70f, 40f, 0.9f), Triple(40f, -60f, 1.1f)),
    C(21_000, Triple(0f, 0f, 1.05f), Triple(50f, 50f, 0.92f), Triple(-50f, -20f, 1.12f)),
    // The player's (G5): a few seconds each, and never in step.
    D(4_600, Triple(0f, 0f, 1f), Triple(70f, -40f, 1.12f), Triple(-40f, 30f, 0.94f)),
    E(5_900, Triple(0f, 0f, 1f), Triple(-80f, 30f, 0.9f), Triple(50f, -50f, 1.1f)),
    F(7_300, Triple(0f, 0f, 1.04f), Triple(60f, 40f, 0.93f), Triple(-60f, -30f, 1.12f)),
}

/**
 * A whole-page aurora's colours (Jorge, 29-dic: «que no tenga zonas negras, y la aurora que tenga varios tonos
 * del mismo color»): its ground, the colour itself deep (dark) or pale (light), never black or white, and five
 * tones of that one colour (lighter, deeper, more and less vivid; the hue barely moves), one per glow.
 */
internal class PageAurora(val ground: Color, val tones: List<Color>)

internal fun pageAurora(main: Color, dark: Boolean): PageAurora {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(main.toArgb(), hsv)
    val neutral = hsv[1] < 0.12f
    val base = if (neutral) hsv[1] else hsv[1].coerceIn(0.5f, 0.85f)
    fun c(hueShift: Float, sat: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf((hsv[0] + hueShift + 360f) % 360f, (base * sat).coerceIn(0f, 1f), v.coerceIn(0f, 1f))))
    return if (dark) PageAurora(
        ground = c(0f, 1.05f, 0.24f),
        // (Never brighter than the player's tones, 0.65: white text stays readable on a yellow or cyan cover.)
        tones = listOf(c(0f, 1f, 0.62f), c(6f, 0.8f, 0.65f), c(-5f, 1.15f, 0.48f), c(3f, 0.6f, 0.56f), c(-8f, 1.1f, 0.36f)),
    ) else PageAurora(
        ground = c(0f, 0.22f, 0.97f),
        // (Soft: dark and grey text stays readable on a blue or purple cover.)
        tones = listOf(c(0f, 0.45f, 0.97f), c(6f, 0.3f, 1f), c(-5f, 0.5f, 0.92f), c(3f, 0.2f, 1f), c(-8f, 0.38f, 0.95f)),
    )
}

/**
 * The player's three tones (G5): the cover's main glow colour, more saturated than the pages'
 * (never shouting, and dark enough for white text), and two close to it.
 */
internal fun playerTones(main: Color): List<Color> {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(main.toArgb(), hsv)
    val neutral = hsv[1] < 0.12f
    fun tone(hueShift: Float, value: Float): Color {
        val h = (hsv[0] + hueShift + 360f) % 360f
        val sat = if (neutral) hsv[1] else (hsv[1] * 1.35f).coerceIn(0.45f, 0.82f)
        val v = (maxOf(hsv[2], 0.45f) * value).coerceIn(0.3f, 0.72f)
        return Color(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)))
    }
    return listOf(tone(0f, 1f), tone(14f, 0.9f), tone(-12f, 1.08f))
}

private fun DrawScope.drawGlow(spec: GlowSpec, colour: Color, layout: GalaxyLayout, timeMs: Long) {
    val sx = size.width / layout.width
    val sy = if (layout.scaleHeight) size.height / layout.height else sx
    val (dx, dy, scale) = glowAt(spec.path, timeMs)
    val radius = spec.size * sx * scale / 2f
    val centre = Offset((spec.left + spec.size / 2f + dx) * sx, (spec.top + spec.size / 2f + dy) * sy)
    val a = spec.opacity
    drawCircle(
        Brush.radialGradient(
            0f to colour.copy(alpha = a),
            0.35f to colour.copy(alpha = a * 0.75f),
            0.68f to colour.copy(alpha = a * 0.22f),
            1f to colour.copy(alpha = 0f),
            center = centre,
            radius = radius * GLOW_REACH,
        ),
        radius = radius * GLOW_REACH,
        center = centre,
    )
}

/** Where the glow is at [timeMs] (offset in canvas pixels and scale): there and back, ease-in-out each half. */
internal fun glowAt(path: GlowPath, timeMs: Long): Triple<Float, Float, Float> {
    if (timeMs == 0L) return path.start
    val cycle = (timeMs % (path.periodMs * 2L)).toFloat() / path.periodMs
    val t = if (cycle <= 1f) cycle else 2f - cycle
    val (from, to, f) = if (t < 0.5f) Triple(path.start, path.middle, t / 0.5f) else Triple(path.middle, path.end, (t - 0.5f) / 0.5f)
    val e = EASE.transform(f)
    fun mix(a: Float, b: Float) = a + (b - a) * e
    return Triple(mix(from.first, to.first), mix(from.second, to.second), mix(from.third, to.third))
}

/** The player: black down to this share of the height, colour fully in from this one (G5). */
private const val PLAYER_BLACK_TO = 0.38f
private const val PLAYER_COLOUR_FROM = 0.62f

/** Galaxia's background: almost black. */
val GalaxyBlack = Color(0xFF0B0C0F)

private val EASE = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
/** The glows' soft edge goes a little beyond their square (the canvas blurs them 30 px). */
private const val GLOW_REACH = 1.15f
/** A few redraws a second are enough for movements this slow. */
private const val GALAXY_FRAME_MS = 66L
private val GALAXY_FADE = 60.dp

/**
 * Galaxy on a tablet's album, artist and playlist pages (Jorge's note of 16-oct, G6, from his
 * canvas «Tablet · brillo pegado a la portada, sin corte»): one big glow of the cover's [main]
 * colour right behind the cover ([cover], in this backdrop's pixels) and a softer one opening to
 * its right so the empty side is not dull, both placed from where the cover is (so they follow it
 * when the tablet turns), moving 30-40 px and growing a little in slow cycles (16 and 21 s), held
 * still while the page scrolls and with «Reducir movimiento». The colour melts into black from
 * [fadeFrom] to [fadeTo] (pixels from the top): no straight edge over the songs.
 */
@Composable
fun GalaxyCoverGlow(
    main: Color,
    cover: androidx.compose.ui.geometry.Rect?,
    fadeFrom: Float,
    fadeTo: Float,
    motion: Boolean,
    modifier: Modifier = Modifier,
) {
    var time by remember { mutableLongStateOf(0L) }
    // Held still while the page scrolls: seen as the glow itself moving on the screen.
    var lastY by remember { androidx.compose.runtime.mutableFloatStateOf(Float.NaN) }
    var movedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(motion) {
        if (!motion) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                val scrolling = System.currentTimeMillis() - movedAt < SCROLL_STILL_MS
                if (!scrolling && now - last >= GALAXY_FRAME_MS) {
                    time = now
                    last = now
                }
            }
        }
    }
    val tones = playerTones(main)
    Spacer(
        modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val y = it.positionInWindow().y
                if (!lastY.isNaN() && y != lastY) movedAt = System.currentTimeMillis()
                lastY = y
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                val c = cover ?: return@drawWithContent
                val side = c.width
                fun swing(periodMs: Int, from: Triple<Float, Float, Float>, to: Triple<Float, Float, Float>): Triple<Float, Float, Float> {
                    if (time == 0L) return Triple((from.first + to.first) / 2, (from.second + to.second) / 2, (from.third + to.third) / 2)
                    val cycle = (time % (periodMs * 2L)).toFloat() / periodMs
                    val e = EASE.transform(if (cycle <= 1f) cycle else 2f - cycle)
                    return Triple(from.first + (to.first - from.first) * e, from.second + (to.second - from.second) * e, from.third + (to.third - from.third) * e)
                }
                val px = size.width / 984f
                val a = swing(16_000, Triple(-28f, -18f, 0.96f), Triple(30f, 22f, 1.07f))
                val b = swing(21_000, Triple(36f, -14f, 1.04f), Triple(-40f, 20f, 0.94f))
                // Behind the cover: about three covers wide (780 × 720 for a 260 cover).
                drawOvalGlow(
                    tones[0].copy(alpha = 0.58f),
                    Offset(c.center.x + a.first * px, c.center.y + a.second * px),
                    side * 3f * a.third, side * 2.77f * a.third,
                )
                // Opening to the right, softer and wider.
                drawOvalGlow(
                    tones[1].copy(alpha = 0.22f),
                    Offset(c.center.x + side * 1.55f + b.first * px, c.center.y - side * 0.1f + b.second * px),
                    side * 3.85f * b.third, side * 1.77f * b.third,
                )
                drawRect(
                    Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = fadeFrom, endY = fadeTo),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

/** After the page stops scrolling, the glows wait this long before moving again. */
private const val SCROLL_STILL_MS = 300L

/** A soft oval glow ([w] × [h]) of [colour] fading to nothing at its edge. */
private fun DrawScope.drawOvalGlow(colour: Color, centre: Offset, w: Float, h: Float) {
    val r = w / 2f
    scale(scaleX = 1f, scaleY = h / w, pivot = centre) {
        drawCircle(
            Brush.radialGradient(0f to colour, 0.5f to colour.copy(alpha = colour.alpha * 0.45f), 1f to colour.copy(alpha = 0f), center = centre, radius = r),
            radius = r,
            center = centre,
        )
    }
}
