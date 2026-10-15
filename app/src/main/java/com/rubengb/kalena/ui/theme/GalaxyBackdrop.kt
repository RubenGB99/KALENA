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
import androidx.compose.ui.graphics.graphicsLayer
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
) {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(motion) {
        if (!motion) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                if (now - last >= GALAXY_FRAME_MS) {
                    time = now
                    last = now
                }
            }
        }
    }
    Spacer(
        modifier
            .fillMaxSize()
            .then(if (fadeEnd != null) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier)
            .drawWithContent {
                if (fadeEnd == null) drawRect(GalaxyBlack)
                layout.glows.forEachIndexed { i, glow ->
                    drawGlow(glow, glows.getOrElse(i) { GalaxyNeutral[i % GalaxyNeutral.size] }, layout, if (motion) time else 0L)
                }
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

/** Where the glows go, as in Jorge's canvas: the player on a phone (and the side panel), on a tablet, and the pages (phone, tablet). */
enum class GalaxyLayout(val width: Float, val height: Float, val scaleHeight: Boolean, val glows: List<GlowSpec>) {
    PHONE(
        390f, 844f, scaleHeight = true,
        listOf(
            GlowSpec(-110f, 400f, 380f, 0.6f, GlowPath.A),
            GlowSpec(120f, 540f, 400f, 0.55f, GlowPath.B),
            GlowSpec(40f, 690f, 340f, 0.45f, GlowPath.C),
        ),
    ),
    TABLET(
        1194f, 746f, scaleHeight = true,
        listOf(
            GlowSpec(-140f, 380f, 560f, 0.55f, GlowPath.A),
            GlowSpec(714f, 300f, 640f, 0.5f, GlowPath.B),
            GlowSpec(480f, -160f, 520f, 0.35f, GlowPath.C),
        ),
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

/** One glow in the canvas's pixels: its square's top left corner and size, and how strong it is. */
data class GlowSpec(val left: Float, val top: Float, val size: Float, val opacity: Float, val path: GlowPath)

/** How a glow moves and grows (canvas pixels and scale): from where it starts, through the middle, to the end and back. */
enum class GlowPath(val periodMs: Int, val start: Triple<Float, Float, Float>, val middle: Triple<Float, Float, Float>, val end: Triple<Float, Float, Float>) {
    A(13_000, Triple(0f, 0f, 1f), Triple(60f, -50f, 1.15f), Triple(-30f, 30f, 0.95f)),
    B(17_000, Triple(0f, 0f, 1f), Triple(-70f, 40f, 0.9f), Triple(40f, -60f, 1.1f)),
    C(21_000, Triple(0f, 0f, 1.05f), Triple(50f, 50f, 0.92f), Triple(-50f, -20f, 1.12f)),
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

/** Galaxia's background: almost black. */
val GalaxyBlack = Color(0xFF0B0C0F)

private val EASE = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
/** The glows' soft edge goes a little beyond their square (the canvas blurs them 30 px). */
private const val GLOW_REACH = 1.15f
/** A few redraws a second are enough for movements this slow. */
private const val GALAXY_FRAME_MS = 66L
private val GALAXY_FADE = 60.dp
