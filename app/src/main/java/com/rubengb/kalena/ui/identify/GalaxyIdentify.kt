package com.rubengb.kalena.ui.identify

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.GalaxyNeutral
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.playerTones
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Identificar in the Galaxy style (Jorge, 4-dic): the Galaxia background — almost black with
 * three big, very soft glows — instead of the green waves. At rest the glows stand still and
 * dim; listening, they light up, drift slowly behind the button and grow and shine with what the
 * microphone hears; when the song is found they take its cover's colours while the result comes
 * in. With «Reducir movimiento» they never move or grow: they only light up and change colour.
 *
 * The glows are drawn over the whole screen ([GalaxyIdentifyGlows]), centred where the button
 * (or the result) is ([GlowAnchor]), so on a tablet they are never cut at the edge of a column.
 */
@Stable
class GlowAnchor {
    /** The button's bounds on screen (root coordinates). */
    var button by mutableStateOf<Rect?>(null)
    /** The result's bounds on screen, while a song is shown. */
    var result by mutableStateOf<Rect?>(null)
}

/** What the glows are doing. */
enum class GlowMood { REST, LISTENING, WORKING, FOUND }

@Composable
fun GalaxyIdentifyGlows(
    mood: GlowMood,
    /** How loud the microphone hears (0–1), while listening. */
    level: Float,
    /** The found song's cover colours (three), or null while not known. */
    found: List<Color>?,
    /**
     * Where the glows are centred, in this backdrop's own pixels; nothing is drawn while null.
     * Read only while drawing (it changes on every frame of a scroll): the screen is repainted, not
     * composed again.
     */
    centre: () -> Offset?,
    /** The button's radius (px): the glows' size goes with it. Nothing is drawn while 0. */
    radius: () -> Float,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = Sonora.colors.accent
    val lit = mood != GlowMood.REST
    // Colours: the accent's tones (lit) or the neutral ones (at rest); the cover's once known.
    val own = remember(accent) { playerTones(accent) }
    val target = when {
        mood == GlowMood.FOUND && found != null -> found
        lit -> own
        else -> GalaxyNeutral
    }
    val c0 by animateColorAsState(target[0], tween(GalaxyGlows.COLOUR_MS), label = "idGlow0")
    val c1 by animateColorAsState(target[1], tween(GalaxyGlows.COLOUR_MS), label = "idGlow1")
    val c2 by animateColorAsState(target[2], tween(GalaxyGlows.COLOUR_MS), label = "idGlow2")
    val strength by animateFloatAsState(
        when (mood) {
            GlowMood.REST -> GalaxyGlows.REST
            GlowMood.WORKING -> GalaxyGlows.WORKING
            else -> GalaxyGlows.LIT
        },
        tween(if (lit) GalaxyGlows.LIGHT_UP_MS else GalaxyGlows.DIM_MS, easing = FastOutSlowInEasing),
        label = "idGlowStrength",
    )
    // The microphone's level comes in steps: smoothed so the glows breathe, never jump.
    val heard by animateFloatAsState(
        if (mood == GlowMood.LISTENING && !reduceMotion) level.coerceIn(0f, 1f) else 0f,
        tween(GalaxyGlows.LEVEL_MS),
        label = "idGlowLevel",
    )
    // Moving while lit; stopping, they glide back to where they rest.
    // Jorge, 8-dic («muy simple»): they drift calmly also at rest, and more while lit.
    val moving = !reduceMotion
    val drift by animateFloatAsState(if (!moving) 0f else if (lit) 1f else GalaxyGlows.REST_DRIFT, tween(GalaxyGlows.DRIFT_IN_MS, easing = FastOutSlowInEasing), label = "idGlowDrift")
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val start = time
        val begin = withFrameMillis { it }
        while (true) {
            // Every frame (Jorge, 8-dic: stepping at 30 a second showed on his 120 Hz tablet).
            withFrameMillis { now -> time = start + (now - begin) }
        }
    }
    Spacer(
        modifier
            .fillMaxSize()
            .drawBehind {
                val c = centre() ?: return@drawBehind
                val radius = radius()
                // (A gradient of radius 0 throws.)
                if (radius <= 0f) return@drawBehind
                val colours = listOf(c0, c1, c2, androidx.compose.ui.graphics.lerp(c0, c2, 0.5f), androidx.compose.ui.graphics.lerp(c1, c0, 0.5f))
                GalaxyGlows.SPECS.forEach { spec ->
                    val t = time.toFloat()
                    val a = 2f * PI.toFloat() * t / spec.periodMs + spec.phase
                    // A slower second turn on top, so the path is never the same ellipse, and a
                    // soft breathing of each glow (Jorge, 8-dic: more alive, «sin volverse locas»).
                    val b = 2f * PI.toFloat() * t / (spec.periodMs * 2.7f) + spec.phase * 1.9f
                    // Round the button (an orbit, not a sway in place), with a slower wobble on top.
                    val dx = spec.amp * radius * (0.8f * cos(a) + 0.2f * sin(b)) * drift
                    val dy = spec.amp * radius * 0.75f * (0.8f * sin(a) + 0.2f * cos(b * 1.3f)) * drift
                    val breath = 1f + GalaxyGlows.BREATH * drift * sin(2f * PI.toFloat() * t / (spec.periodMs * 1.6f) + spec.phase)
                    val grow = (1f + GalaxyGlows.GROWTH * spec.listens * heard) * breath
                    val r = spec.size * radius * grow * GalaxyGlows.REACH
                    val centreI = Offset(c.x + spec.x * radius + dx, c.y + spec.y * radius + dy)
                    val alpha = (spec.opacity * (strength + GalaxyGlows.SHINE * spec.listens * heard)).coerceIn(0f, 1f)
                    val colour = colours[spec.tone]
                    drawCircle(
                        Brush.radialGradient(
                            0f to colour.copy(alpha = alpha),
                            0.35f to colour.copy(alpha = alpha * 0.75f),
                            0.68f to colour.copy(alpha = alpha * 0.22f),
                            1f to colour.copy(alpha = 0f),
                            center = centreI,
                            radius = r,
                        ),
                        radius = r,
                        center = centreI,
                    )
                }
            },
    )
}

/**
 * Galaxy's button: round and frosted like the style's pills, the note in white (in the accent
 * while busy). No waves and no glow of its own: the glows behind do that. It never changes size
 * (the screen around it stays put); with the microphone it swells a hair, only while listening.
 */
@Composable
fun GalaxyIdentifyButton(
    active: Boolean,
    canStart: Boolean,
    level: Float,
    orbSize: Dp,
    anchor: GlowAnchor?,
    onTap: () -> Unit,
) {
    val colors = Sonora.colors
    val reduceMotion = Sonora.visual.reduceMotion
    val swell by animateFloatAsState(if (active && !reduceMotion) level.coerceIn(0f, 1f) else 0f, tween(GalaxyGlows.LEVEL_MS), label = "idButtonSwell")
    val size = orbSize * GalaxyGlows.BUTTON
    // The new look (option A, Jorge 31-dic): over the aurora, a stronger glass and, while it listens, waves
    // leaving it (three rings growing and fading out); with «Reducir movimiento» three still rings.
    val waves = Sonora.visual.galaxyNew
    val buttonSize = size
    val wave = if (waves && active && !reduceMotion) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "idWaves")
        t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "idWave")
    } else null
    Box(
        Modifier.size(orbSize * 1.7f).then(
            if (!waves || !active) Modifier else Modifier.drawBehind {
                val r = buttonSize.toPx() / 2f
                val c = androidx.compose.ui.geometry.Offset(this.size.width / 2f, this.size.height / 2f)
                for (k in 0 until 3) {
                    val p = wave?.value?.let { (it + k / 3f) % 1f } ?: (k + 1) / 3.5f
                    val radius = r * (1.08f + 0.36f * p)
                    drawCircle(Color.White.copy(alpha = 0.38f * (1f - p)), radius = radius, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                }
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .onGloballyPositioned { anchor?.button = it.unclippedBounds() }
                .graphicsLayer {
                    val s = 1f + GalaxyGlows.BUTTON_SWELL * swell
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (waves) (if (active) 0.18f else 0.13f) else if (active) 0.12f else 0.08f))
                .border(1.dp, Color.White.copy(alpha = if (waves) 0.24f else if (active) 0.22f else 0.12f), CircleShape)
                .clickable(enabled = canStart, role = Role.Button, onClickLabel = "Identificar canción", onClick = onTap)
                .semantics { contentDescription = "Empezar a identificar" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (active) IdentifyIconFilled else IdentifyIcon,
                contentDescription = null,
                tint = if (active) colors.accent else colors.textPrimary.copy(alpha = 0.9f),
                // The note as in Kalena's button (77 % of the icon), a bit over half the circle.
                modifier = Modifier.size(size * 0.62f),
            )
        }
    }
}

/**
 * Where a piece is on screen, whole: not cut by the scrolling column around it (cut, a button
 * scrolled away measures 0 wide, and the glows lost their size).
 */
fun androidx.compose.ui.layout.LayoutCoordinates.unclippedBounds(): Rect =
    Rect(positionInRoot(), androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))

/** Puts the backdrop's own position into [anchor]'s screen coordinates. */
fun Modifier.glowOrigin(onOrigin: (Offset) -> Unit): Modifier = onGloballyPositioned { onOrigin(it.positionInRoot()) }

internal object GalaxyGlows {
    /** One glow: where it sits and how big it is (in button radii), how strong, its slow drift. */
    data class Spec(
        val x: Float, val y: Float, val size: Float, val opacity: Float,
        val periodMs: Float, val phase: Float, val amp: Float,
        /** How much it answers the microphone (0–1): not all the same, so it never pulses as one. */
        val listens: Float,
        /** Its colour: 0–2 the three tones, 3 and 4 a mix of two of them. */
        val tone: Int,
    )

    // Jorge, 9-dic («se mueve poco», «la veo pobre»): five glows instead of three, each going round
    // the button on its own wide orbit (a negative period turns the other way), so they cross and mix.
    val SPECS = listOf(
        Spec(-0.45f, -0.3f, 2.5f, 0.85f, 5_200f, 0f, 1.05f, 1f, 0),
        Spec(0.5f, 0.15f, 2.2f, 0.8f, -6_300f, 2.1f, 1.15f, 0.7f, 1),
        Spec(0f, 0.55f, 2.0f, 0.75f, 7_400f, 4.2f, 0.95f, 0.45f, 2),
        Spec(0.35f, -0.5f, 1.6f, 0.65f, -4_600f, 1.0f, 1.3f, 0.85f, 3),
        Spec(-0.4f, 0.45f, 1.5f, 0.6f, 8_200f, 3.3f, 1.25f, 0.55f, 4),
    )

    /** Strength at rest, finding the song, and lit (listening or showing it). */
    const val REST = 0.3f
    const val WORKING = 0.62f
    const val LIT = 0.72f
    /** At most this much brighter and bigger with the loudest sound. */
    const val SHINE = 0.28f
    const val GROWTH = 0.32f
    const val LIGHT_UP_MS = 700
    const val DIM_MS = 900
    const val LEVEL_MS = 180
    const val COLOUR_MS = 900
    const val DRIFT_IN_MS = 1_200
    /** How much they drift at rest (lit: 1) and how much each breathes (Jorge, 8-dic). */
    const val REST_DRIFT = 0.75f
    const val BREATH = 0.18f
    /** The soft edge goes a little beyond the glow's size, as Galaxia's. */
    const val REACH = 1.15f
    /** The button's size (part of the space for it) and how much it swells with the microphone. */
    const val BUTTON = 1.18f
    const val BUTTON_SWELL = 0.04f
}
