package com.rubengb.kalena.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import com.rubengb.kalena.ui.theme.Sonora
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/*
 * Animations of the playback controls and the favourite button. They are short (≈ 0.3 s), use
 * the same soft easing as the rest of Kalena and only move the icon itself:
 *  - previous / next: the arrow slides into the bar and a new one grows in behind it;
 *  - play / pause: the new symbol grows in from the left while the old one leaves to the right;
 *  - favourite: the heart pops (fills in) or settles back (empties);
 *  - shuffle / repeat: a small pop, and repeat turns half a circle.
 * Pressed buttons also shrink slightly and spring back.
 */

/** Shrinks a little while pressed and springs back on release. */
@Composable
fun Modifier.pressScale(interactionSource: InteractionSource, pressedScale: Float = 0.88f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = Sonora.visual.reduceMotion
    val scale by animateFloatAsState(
        if (pressed && !reduceMotion) pressedScale else 1f,
        spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "pressScale",
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * "Next" / "previous" icon (arrow + bar) drawn so the arrow can move: every time [trigger]
 * changes, the arrow slides into the bar and disappears while a new one grows in from behind.
 */
@Composable
fun SkipIcon(
    next: Boolean,
    trigger: Int,
    tint: Color,
    modifier: Modifier = Modifier,
    /**
     * Galaxy (Jorge's notes of 16-oct, G7, and 20-oct, G1, as One UI's widget): the bar swallows
     * the arrow (cut off where it meets it, never seen beyond) while a new small one grows in
     * from the other side, in [durationMs].
     */
    swallow: Boolean = false,
    durationMs: Int = 340,
) {
    val progress = remember { Animatable(1f) }
    val reduceMotion = Sonora.visual.reduceMotion
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
    }
    // Drawn opaque and faded as a whole (one offscreen layer): where shapes overlap, a
    // translucent tint would add up into brighter spots.
    val solid = tint.copy(alpha = 1f)
    Canvas(modifier.graphicsLayer { alpha = tint.alpha; compositingStrategy = CompositingStrategy.Offscreen }) {
        val u = size.minDimension / 24f
        val mirror = !next
        withTransform({ if (mirror) scale(-1f, 1f, pivot = center) }) {
            val a = progress.value
            // Bar (fixed).
            drawRoundRect(solid, topLeft = Offset(16f * u, 6f * u), size = Size(2f * u, 12f * u), cornerRadius = CornerRadius(u, u))
            if (swallow) {
                if (a >= 1f) {
                    drawArrow(solid, u, 0f, 1f, 1f)
                } else {
                    // Leaving: whole and solid into the bar, cut off at its edge; gone by 70 %.
                    val out = (a / 0.7f).coerceAtMost(1f)
                    clipRect(right = 16f * u) { drawArrow(solid, u, dx = 10f * out, scale = 1f, alpha = 1f) }
                    // Arriving: small and solid from the left, growing into place.
                    val inn = ((a - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    drawArrow(solid, u, dx = -6f * (1f - inn), scale = 0.3f + 0.7f * inn, alpha = (inn * 3f).coerceAtMost(1f))
                }
                return@withTransform
            }
            // Arrows never cross the bar: whatever passes it is clipped away.
            clipRect(right = 15.4f * u) {
                if (a >= 1f) {
                    drawArrow(solid, u, 0f, 1f, 1f)
                } else {
                    // Leaving: slides right into the bar, shrinking towards its tip.
                    drawArrow(solid, u, dx = 3.6f * a, scale = 1f - a, alpha = 1f - a, pivotAtTip = true)
                    // Arriving: grows in from the left.
                    drawArrow(solid, u, dx = -5f * (1f - a), scale = a, alpha = a)
                }
            }
        }
    }
}

/** Rounded arrow of the skip icon (24-unit grid), moved by [dx] units and scaled. */
private fun DrawScope.drawArrow(
    color: Color,
    u: Float,
    dx: Float,
    scale: Float,
    alpha: Float,
    pivotAtTip: Boolean = false,
) {
    if (scale <= 0.01f || alpha <= 0.01f) return
    val path = Path().apply {
        moveTo(7.2f * u, 7.8f * u)
        lineTo(7.2f * u, 16.2f * u)
        lineTo(13.2f * u, 12f * u)
        close()
    }
    val pivot = if (pivotAtTip) Offset(13.2f * u, 12f * u) else Offset(9.6f * u, 12f * u)
    // Fill and outline overlap at the edges: drawn opaque in a layer that is faded as a whole.
    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = alpha }) }
    translate(left = dx * u) {
        scale(scale, scale, pivot = pivot) {
            drawPath(path, color, style = Fill)
            drawPath(path, color, style = Stroke(width = 1.6f * u, join = StrokeJoin.Round))
        }
    }
    drawIntoCanvas { it.restore() }
}

/**
 * Play / pause symbol that morphs on every change (from a tap or from anywhere else): the new
 * symbol grows in from the left while the previous one slides out to the right and fades.
 */
@Composable
fun PlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    durationMs: Int = 360,
    /**
     * Inmersivo's full player (Rubén's reform, 26-oct): the old symbol shrinks turning about 90°
     * while the new one grows turning into place with a small bounce (≈ 350 ms). Off elsewhere
     * (the mini-player keeps its own).
     */
    spin: Boolean = false,
) {
    if (spin) {
        SpinningPlayPause(isPlaying, tint, modifier)
        return
    }
    var from by remember { mutableStateOf(isPlaying) }
    var to by remember { mutableStateOf(isPlaying) }
    val progress = remember { Animatable(1f) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(isPlaying) {
        if (isPlaying == to) return@LaunchedEffect
        from = to
        to = isPlaying
        if (reduceMotion) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
    }
    fun iconFor(playing: Boolean) = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    Box(modifier) {
        if (progress.value < 1f) {
            Icon(
                iconFor(from),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val t = progress.value
                    translationX = size.width * 0.3f * t
                    scaleX = 1f - 0.5f * t
                    scaleY = 1f - 0.5f * t
                    alpha = (1f - t * 1.4f).coerceIn(0f, 1f)
                },
            )
        }
        Icon(
            iconFor(to),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val t = progress.value
                translationX = -size.width * 0.38f * (1f - t)
                val s = 0.2f + 0.8f * t
                scaleX = s
                scaleY = s
                alpha = t.coerceIn(0f, 1f)
            },
        )
    }
}

@Composable
private fun SpinningPlayPause(isPlaying: Boolean, tint: Color, modifier: Modifier) {
    var from by remember { mutableStateOf(isPlaying) }
    var to by remember { mutableStateOf(isPlaying) }
    val out = remember { Animatable(1f) }
    val inn = remember { Animatable(1f) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(isPlaying) {
        if (isPlaying == to) return@LaunchedEffect
        from = to
        to = isPlaying
        if (reduceMotion) return@LaunchedEffect
        out.snapTo(0f)
        inn.snapTo(0f)
        launch { out.animateTo(1f, tween(170, easing = FastOutSlowInEasing)) }
        // The new one grows a little past its size and settles: the small bounce.
        inn.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
    }
    fun iconFor(playing: Boolean) = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    Box(modifier) {
        if (out.value < 1f) {
            Icon(
                iconFor(from),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val t = out.value
                    rotationZ = 90f * t
                    scaleX = 1f - t
                    scaleY = 1f - t
                    alpha = 1f - t
                },
            )
        }
        Icon(
            iconFor(to),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val t = inn.value
                rotationZ = -90f * (1f - t)
                scaleX = t.coerceAtLeast(0f)
                scaleY = t.coerceAtLeast(0f)
                alpha = (t * 2f).coerceIn(0f, 1f)
            },
        )
    }
}

/** Heart that pops when marked as favourite and settles back when unmarked. */
@Composable
fun FavoriteIcon(
    isFavorite: Boolean,
    contentDescription: String?,
    tint: Color,
    activeTint: Color,
    modifier: Modifier = Modifier,
    /**
     * Inmersivo's full player (Rubén's reform, 26-oct): marking it, the heart beats twice
     * (1 → 1.25 → 1 → 1.15 → 1, ≈ 650 ms) and lets go a ring of this colour (the cover's) that
     * grows and fades; unmarking it, nothing special. Null: the usual pop.
     */
    burst: Color? = null,
) {
    if (burst != null) {
        BeatingHeart(isFavorite, contentDescription, tint, activeTint, burst, modifier)
        return
    }
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(isFavorite) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        if (isFavorite) {
            scale.snapTo(0.55f)
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 520f))
        } else {
            scale.snapTo(0.8f)
            scale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 600f))
        }
    }
    Crossfade(targetState = isFavorite, animationSpec = tween(160), label = "favorite", modifier = modifier) { fav ->
        Icon(
            if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = contentDescription,
            tint = if (fav) activeTint else tint,
            modifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
        )
    }
}

@Composable
private fun BeatingHeart(isFavorite: Boolean, contentDescription: String?, tint: Color, activeTint: Color, ring: Color, modifier: Modifier) {
    val beat = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(isFavorite) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion || !isFavorite) {
            beat.snapTo(1f)
            return@LaunchedEffect
        }
        beat.snapTo(0f)
        beat.animateTo(1f, tween(HEART_BEAT_MS, easing = androidx.compose.animation.core.LinearEasing))
    }
    Box(
        modifier.drawBehind {
            val t = beat.value
            if (t < 1f && isFavorite) {
                // The ring: from the heart's size outwards, fading as it goes.
                val r = size.minDimension / 2f * (0.7f + 1.1f * t)
                drawCircle(ring.copy(alpha = 0.85f * (1f - t)), radius = r, style = Stroke(width = size.minDimension * 0.08f * (1f - t * 0.6f)))
            }
        },
    ) {
        Icon(
            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = contentDescription,
            tint = if (isFavorite) activeTint else tint,
            modifier = Modifier.graphicsLayer {
                val k = heartBeat(beat.value)
                scaleX = k
                scaleY = k
            },
        )
    }
}

private const val HEART_BEAT_MS = 650

/** The heart's two beats over 0..1: 1 → 1.25 → 1 → 1.15 → 1, each step eased. */
private fun heartBeat(t: Float): Float {
    val keys = floatArrayOf(1f, 1.25f, 1f, 1.15f, 1f)
    val times = floatArrayOf(0f, 0.2f, 0.45f, 0.65f, 1f)
    return keyframes(t, times, keys)
}

/** [values] at [times] (0..1), eased in and out between them. */
private fun keyframes(t: Float, times: FloatArray, values: FloatArray): Float {
    if (t >= 1f) return values.last()
    var i = 0
    while (i < times.size - 2 && t > times[i + 1]) i++
    val f = ((t - times[i]) / (times[i + 1] - times[i])).coerceIn(0f, 1f)
    val e = f * f * (3f - 2f * f)
    return values[i] + (values[i + 1] - values[i]) * e
}

/**
 * The «gelatina» of shuffle and repeat when switched on (Rubén's reform, 26-oct): the icon
 * stretches and squashes a few times and settles, 1 → 1.3×0.75 → 0.8×1.2 → 1.12×0.9 → 0.96×1.04
 * → 1 in ≈ 600 ms, every time [trigger] changes while [run] is true. Nothing when switched off.
 */
@Composable
fun Modifier.jelly(trigger: Any?, run: Boolean): Modifier {
    val t = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(trigger) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion || !run) {
            t.snapTo(1f)
            return@LaunchedEffect
        }
        t.snapTo(0f)
        t.animateTo(1f, tween(JELLY_MS, easing = androidx.compose.animation.core.LinearEasing))
    }
    return this.graphicsLayer {
        scaleX = keyframes(t.value, JellyTimes, JellyX)
        scaleY = keyframes(t.value, JellyTimes, JellyY)
    }
}

private const val JELLY_MS = 600
private val JellyTimes = floatArrayOf(0f, 0.18f, 0.4f, 0.6f, 0.8f, 1f)
private val JellyX = floatArrayOf(1f, 1.3f, 0.8f, 1.12f, 0.96f, 1f)
private val JellyY = floatArrayOf(1f, 0.75f, 1.2f, 0.9f, 1.04f, 1f)

/**
 * Repeat for Inmersivo's full player (Rubén's reform, 26-oct): the arrows, with a «1» that drops
 * into them with a small bounce when it turns to «repetir una».
 */
@Composable
fun RepeatModeIcon(one: Boolean, tint: Color, contentDescription: String?, modifier: Modifier = Modifier) {
    val drop = remember { Animatable(if (one) 1f else 0f) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(one) {
        if (!one) {
            drop.snapTo(0f)
            return@LaunchedEffect
        }
        if (reduceMotion || drop.value >= 1f) {
            drop.snapTo(1f)
            return@LaunchedEffect
        }
        drop.snapTo(0f)
        drop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
    }
    Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        Icon(androidx.compose.material.icons.Icons.Rounded.Repeat, contentDescription = contentDescription, tint = tint)
        if (one) {
            androidx.compose.material3.Text(
                "1",
                color = tint,
                fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.graphicsLayer {
                    // From above the arrows into their middle.
                    translationY = -size.height * 1.4f * (1f - drop.value)
                    alpha = drop.value.coerceIn(0f, 1f)
                },
            )
        }
    }
}

/**
 * Shuffle symbol drawn as two crossing arrows that actually shuffle when it is switched on or
 * off: the arrow ends swap places (the lines uncross for an instant) and come back crossed,
 * while the arrow heads give a small push forward.
 */
@Composable
fun ShuffleIcon(enabled: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(1f) }
    val reduceMotion = Sonora.visual.reduceMotion
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(enabled) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
    }
    // Opaque strokes faded as a whole: where the arrows cross, a translucent tint would add up.
    val solid = tint.copy(alpha = 1f)
    Canvas(modifier.graphicsLayer { alpha = tint.alpha; compositingStrategy = CompositingStrategy.Offscreen }) {
        val u = size.minDimension / 24f
        val t = progress.value
        // 1 = crossed (resting), -1 = the two arrows straight and parallel (half-way).
        val k = kotlin.math.cos(2f * Math.PI.toFloat() * t)
        val push = kotlin.math.sin(Math.PI.toFloat() * t) * 1.6f
        val stroke = Stroke(width = 2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = StrokeJoin.Round)
        // Arrow 1: from top-left to the right end at (12 + 5k); arrow 2 mirrors it.
        drawShuffleArrow(solid, u, startY = 7f, endY = 12f + 5f * k, push = push, stroke = stroke)
        drawShuffleArrow(solid, u, startY = 17f, endY = 12f - 5f * k, push = push, stroke = stroke)
    }
}

private fun DrawScope.drawShuffleArrow(color: Color, u: Float, startY: Float, endY: Float, push: Float, stroke: Stroke) {
    val endX = 19.5f + push
    val line = Path().apply {
        moveTo(4f * u, startY * u)
        lineTo(7f * u, startY * u)
        cubicTo(11.5f * u, startY * u, 11.5f * u, endY * u, 16f * u, endY * u)
        lineTo(endX * u, endY * u)
    }
    drawPath(line, color, style = stroke)
    val head = Path().apply {
        moveTo((endX - 3f) * u, (endY - 3f) * u)
        lineTo(endX * u, endY * u)
        lineTo((endX - 3f) * u, (endY + 3f) * u)
    }
    drawPath(head, color, style = stroke)
}

/**
 * Back arrow that comes alive: it slides in from the right when the screen appears and, while
 * pressed, leans to the left (towards where it will take you) with a soft spring.
 */
@Composable
fun BackArrowIcon(
    interactionSource: InteractionSource,
    tint: Color,
    contentDescription: String? = "Atrás",
    modifier: Modifier = Modifier,
) {
    val reduceMotion = Sonora.visual.reduceMotion
    val pressed by interactionSource.collectIsPressedAsState()
    val nudge by animateFloatAsState(
        if (pressed && !reduceMotion) 1f else 0f,
        spring(dampingRatio = 0.5f, stiffness = 600f),
        label = "backNudge",
    )
    val enter = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(380, delayMillis = 120, easing = com.rubengb.kalena.ui.theme.KalenaMotion.Decelerate)) }
    val dir = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
    Icon(
        Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.graphicsLayer {
            val e = enter.value
            translationX = dir * (size.width * 0.45f * (1f - e) - size.width * 0.22f * nudge)
            alpha = e
            scaleX = 1f - 0.08f * nudge
            scaleY = 1f - 0.08f * nudge
        },
    )
}

/** Small "pop" (and optionally half a turn) whenever [key] changes, e.g. shuffle / repeat. */
@Composable
fun Modifier.popOnChange(key: Any?, turn: Boolean = false): Modifier {
    val scale = remember { Animatable(1f) }
    val rotation = remember { Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(key) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        launch {
            scale.snapTo(0.72f)
            scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 520f))
        }
        if (turn) launch {
            rotation.snapTo(-180f)
            rotation.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
        }
    }
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        rotationZ = rotation.value
    }
}

/**
 * An icon that changes by turning (Rubén's reform, 26-oct: the audio output's): the old one shrinks
 * turning, the new one grows turning into place with a small bounce. Instant with «Reducir movimiento».
 */
@Composable
fun SwapIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, modifier: Modifier = Modifier) {
    var from by remember { mutableStateOf(icon) }
    var to by remember { mutableStateOf(icon) }
    val out = remember { Animatable(1f) }
    val inn = remember { Animatable(1f) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(icon) {
        if (icon == to) return@LaunchedEffect
        from = to
        to = icon
        if (reduceMotion) return@LaunchedEffect
        out.snapTo(0f)
        inn.snapTo(0f)
        launch { out.animateTo(1f, tween(170, easing = FastOutSlowInEasing)) }
        inn.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
    }
    Box(modifier) {
        if (out.value < 1f) {
            Icon(from, contentDescription = null, tint = tint, modifier = Modifier.fillMaxSize().graphicsLayer {
                val t = out.value
                rotationZ = 90f * t
                scaleX = 1f - t
                scaleY = 1f - t
                alpha = 1f - t
            })
        }
        Icon(to, contentDescription = null, tint = tint, modifier = Modifier.fillMaxSize().graphicsLayer {
            val t = inn.value
            rotationZ = -90f * (1f - t)
            scaleX = t.coerceAtLeast(0f)
            scaleY = t.coerceAtLeast(0f)
            alpha = (t * 2f).coerceIn(0f, 1f)
        })
    }
}

/**
 * The player's pills coming in when the song changes (Rubén's reform, 26-oct): each rises a little
 * with a light bounce, [order] × 90 ms after the first.
 */
@Composable
fun Modifier.pillEntrance(key: Any?, order: Int): Modifier {
    val t = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(key) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        t.snapTo(0f)
        kotlinx.coroutines.delay(order * 90L)
        t.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 420f))
    }
    return this.graphicsLayer {
        translationY = (1f - t.value) * 8.dp.toPx()
        alpha = t.value.coerceIn(0f, 1f)
    }
}
