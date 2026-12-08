package com.rubengb.kalena.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Kalena's aurora, one drawing for the opening (StartIntro) and Galaxy's player (Jorge, 10-nov,
 * option 3): five soft glows of [tones] over the whole screen, each on its own path ([clock] in
 * ms; the player passes a slower clock, so they move visibly but calmly). Mixed as the player's
 * glows always were, one over the other with a soft edge, not added up as light. [bloom] 0..1
 * grows them in, [alpha] fades them, [strength] how strong they are.
 */
internal fun DrawScope.drawAurora(tones: List<Color>, clock: Float, bloom: Float, alpha: Float, strength: Float, alive: Boolean = false) {
    if (alpha <= 0f || bloom <= 0f || tones.isEmpty()) return
    // A little calmer everywhere (Jorge, 11-nov): the opening, the player and Radio.
    val s = clock / 1000f * AURORA_CALM
    val reach = size.minDimension
    // Wide places (the tablet's «Ahora suena», a landscape screen): the glows stretch sideways into
    // long soft bands and grow a little, instead of round dots that looked like fireflies (Jorge, 11-nov).
    val stretch = (size.width / size.height).coerceIn(1f, 3.2f)
    val grow = if (stretch > 1.2f) 1.25f else 1f
    AURORA.forEachIndexed { i, g ->
        // Each path with a slower second turn on top (Jorge, 8-dic: «les falta dinamismo pero sin
        // volverse locas»): it never retraces the same ellipse, and each glow breathes a little.
        // (Only Galaxy's player, [alive]: the opening and Radio stay as they were.)
        val k = if (alive) 0.18f else 0f
        val x = size.width * (g.x + g.ax * ((1f - k) * cos(s * g.speed * 2.2f + g.phase) + k * cos(s * g.speed * 0.9f + g.phase * 2.3f)))
        val y = size.height * (g.y + g.ay * ((1f - k) * sin(s * g.speed * 1.7f + g.phase * 1.3f) + k * sin(s * g.speed * 0.7f + g.phase * 0.6f)))
        val breath = if (alive) 1f + AURORA_BREATH * sin(s * g.speed * 1.1f + g.phase * 1.7f) else 1f
        val r = reach * g.radius * (0.5f + 0.5f * bloom) * grow * breath
        val c = tones[i % tones.size]
        val a = (g.opacity * strength * bloom).coerceAtMost(1f)
        scale(scaleX = stretch, scaleY = 1f, pivot = Offset(x, y)) { drawCircle(
            Brush.radialGradient(
                0f to c.copy(alpha = a),
                0.35f to c.copy(alpha = a * 0.75f),
                0.68f to c.copy(alpha = a * 0.22f),
                1f to c.copy(alpha = 0f),
                center = Offset(x, y),
                radius = r,
            ),
            radius = r,
            center = Offset(x, y),
            alpha = alpha,
        ) }
    }
}

/** How much slower the player's aurora goes than the opening's (Jorge, 10-nov: «que se note que se mueven pero no tan rápido»; Radio's too). */
internal const val PLAYER_AURORA_PACE = 0.3f

/** Galaxy's player since 8-dic (Jorge, «falta dinamismo»): a little faster than Radio's. */
internal const val GALAXY_PLAYER_AURORA_PACE = 0.38f

/** How much each glow grows and shrinks as it goes (Jorge, 8-dic: a bit more alive). */
private const val AURORA_BREATH = 0.09f

/** Every aurora's speed (1: as it was until 11-nov). */
private const val AURORA_CALM = 0.8f

/** One glow of the aurora: where its path is centred and how wide it goes (fractions of the screen), how fast, its size and strength. */
private class AuroraGlow(val x: Float, val y: Float, val ax: Float, val ay: Float, val speed: Float, val phase: Float, val radius: Float, val opacity: Float)

// Jorge's list of 8-nov: «que la aurora se mueva por la pantalla» — the glows travel across the whole
// screen (their paths reach from edge to edge).
private val AURORA = listOf(
    AuroraGlow(0.50f, 0.40f, 0.42f, 0.38f, 1.6f, 0.0f, 0.80f, 0.60f),
    AuroraGlow(0.50f, 0.55f, 0.40f, 0.42f, 1.3f, 2.1f, 0.72f, 0.50f),
    AuroraGlow(0.50f, 0.60f, 0.44f, 0.36f, 1.9f, 4.2f, 0.76f, 0.55f),
    AuroraGlow(0.50f, 0.35f, 0.40f, 0.30f, 2.2f, 1.0f, 0.55f, 0.40f),
    AuroraGlow(0.50f, 0.70f, 0.42f, 0.26f, 1.5f, 3.3f, 0.66f, 0.50f),
)
