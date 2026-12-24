package com.rubengb.kalena.ui.material

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath

/**
 * Identificar in Material (Jorge, 17-nov: «al identificador hay que darle una vuelta, sobre todo a
 * las animaciones… todo»). Material 3 Expressive's own language instead of the other styles' green
 * arcs: at rest a round button; when it starts listening it becomes a 12-lobe cookie that turns
 * slowly and swells with what the microphone hears, and rings of its own shape leave it, fading,
 * one every [RING_MS]; working out the song, it turns faster and the rings stop; found, the result
 * grows out of where it was (IdentifyScreen's Main). Everything on springs, in the scheme's colours
 * (those of what plays). With «Reducir movimiento» it changes shape and colour but does not move.
 */
@Composable
fun MaterialIdentifyOrb(
    listening: Boolean,
    working: Boolean,
    level: Float,
    canStart: Boolean,
    reduceMotion: Boolean,
    orbSize: Dp,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconActive: androidx.compose.ui.graphics.vector.ImageVector,
    onTap: () -> Unit,
    onPlace: (androidx.compose.ui.geometry.Rect) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val active = listening || working
    val morph = remember { Morph(ExpressiveShapes.circle, ExpressiveShapes.cookie12) }
    // Round → cookie and back: Expressive's spatial spring (a little bounce).
    val shapeK by animateFloatAsState(if (active) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.spatial(), label = "idShape")
    // What the microphone hears, smoothed so the button swells and settles instead of shaking.
    val heard by animateFloatAsState(if (listening && !reduceMotion) level.coerceIn(0f, 1f) else 0f, spring(dampingRatio = 0.7f, stiffness = 320f), label = "idLevel")
    val colour by androidx.compose.animation.animateColorAsState(if (active) scheme.primaryContainer else scheme.surfaceContainerHighest, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "idColour")
    val iconColour by androidx.compose.animation.animateColorAsState(if (active) scheme.onPrimaryContainer else scheme.onSurface, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "idIcon")
    // One clock, read only while drawing (no recomposition on every frame); the speed changes
    // without the shape jumping back to its start (independent review).
    val angleState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val ringState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val speed by rememberUpdatedState(if (working) 360f / TURN_FAST_MS else 360f / TURN_MS)
    if (active && !reduceMotion) androidx.compose.runtime.LaunchedEffect(Unit) {
        var last = 0L
        while (true) androidx.compose.runtime.withFrameNanos { t ->
            if (last != 0L) {
                val ms = (t - last) / 1_000_000f
                angleState.floatValue = (angleState.floatValue + ms * speed) % 360f
                ringState.floatValue = (ringState.floatValue + ms / (RING_MS * RINGS)) % 1f
            }
            last = t
        }
    }
    // The rings come in and go softly as listening starts and ends.
    val ringsOn by animateFloatAsState(if (listening && !reduceMotion) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "idRingsOn")
    val primary = scheme.primary

    val ringPath = remember(morph) { morph.toPath(1f, android.graphics.Path()).asComposePath() }
    Box(Modifier.size(orbSize * 1.9f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val side = orbSize.toPx()
            val c = center
            // A soft light of the scheme behind it, stronger while it listens.
            val glow = side * (0.95f + 0.25f * heard)
            drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = 0.10f + 0.18f * shapeK), Color.Transparent), c, glow), glow)
            // Rings of the button's own shape leaving it (only while it listens).
            if (ringsOn > 0f) {
                val path = ringPath
                val rings = ringState.floatValue
                val angle = angleState.floatValue
                for (i in 0 until RINGS) {
                    val p = (rings + i.toFloat() / RINGS) % 1f
                    val s = side * (1f + 0.85f * p)
                    val a = (1f - p) * (p / 0.1f).coerceAtMost(1f) * 0.55f * ringsOn
                    translate(c.x - s / 2f, c.y - s / 2f) {
                        rotate(angle * 0.5f, pivot = Offset(s / 2f, s / 2f)) {
                            scale(s, s, pivot = Offset.Zero) {
                                drawPath(path, primary.copy(alpha = a), style = Stroke(width = 2.dp.toPx() / s))
                            }
                        }
                    }
                }
            }
        }
        // The button itself: its shape drawn (it morphs and turns), the icon still on it.
        val press = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(orbSize)
                .onGloballyPositioned { onPlace(it.wholeInWindow()) }
                .graphicsLayer { val s = 1f + 0.10f * heard; scaleX = s; scaleY = s }
                .clip(CircleShape)
                .clickable(interactionSource = press, indication = null, enabled = canStart, role = Role.Button, onClickLabel = "Identificar canción", onClick = onTap)
                .semantics { contentDescription = "Empezar a identificar" },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val path = morph.toPath(shapeK.coerceIn(0f, 1f), android.graphics.Path()).asComposePath()
                rotate(if (reduceMotion) 0f else angleState.floatValue, pivot = center) {
                    scale(size.width, size.height, pivot = Offset.Zero) { drawPath(path, colour) }
                }
            }
            Icon(
                if (active) iconActive else icon,
                contentDescription = null,
                tint = iconColour,
                modifier = Modifier.size(orbSize * 0.6f),
            )
        }
    }
}

/** One turn of the cookie while it listens, and while it works the song out. */
private const val TURN_MS = 9_000
private const val TURN_FAST_MS = 2_400
/** A ring leaves every so often; so many on screen at once. */
private const val RING_MS = 700
private const val RINGS = 3
