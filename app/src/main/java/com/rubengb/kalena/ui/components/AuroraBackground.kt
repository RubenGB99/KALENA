package com.rubengb.kalena.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.rubengb.kalena.ui.theme.Sonora
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Animated "aurora" background: large soft colour fields of the current palette drifting slowly
 * over the base colour. Drawn with radial gradients on a Canvas (no blur needed), so it looks
 * the same on every Android version and costs very little. Static when motion is reduced.
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    colors: List<Color>? = null,
    intensity: Float = 1f,
    /** The colour under the aurora; the theme's background by default (a card that is always dark passes its own). */
    base: Color? = null,
) {
    val theme = Sonora.colors
    val ground = base ?: theme.background
    val dark = base?.let { it.luminance() < 0.5f } ?: theme.isDark
    val reduceMotion = Sonora.visual.reduceMotion
    val palette = colors ?: listOf(theme.accent, theme.accentTertiary, theme.accentSecondary, lerp(theme.accent, theme.accentTertiary, 0.5f))
    val t = if (reduceMotion) 0.18f else auroraPhase()
    val alpha = (if (dark) 0.62f else 0.42f) * intensity
    Canvas(modifier) {
        drawRect(ground)
        val w = size.width
        val h = size.height
        val big = max(w, h)
        val a = 2 * PI * t
        // Each blob follows its own slow Lissajous path.
        val blobs = listOf(
            Triple(Offset(w * (0.20f + 0.18f * cos(a).toFloat()), h * (0.18f + 0.10f * sin(2 * a).toFloat())), big * 0.62f, 0),
            Triple(Offset(w * (0.85f + 0.12f * sin(a + 1.3).toFloat()), h * (0.30f + 0.16f * cos(a + 0.4).toFloat())), big * 0.55f, 1),
            Triple(Offset(w * (0.70f + 0.20f * cos(2 * a + 2.1).toFloat()), h * (0.85f + 0.08f * sin(a + 2.4).toFloat())), big * 0.60f, 2),
            Triple(Offset(w * (0.15f + 0.14f * sin(a + 3.9).toFloat()), h * (0.75f + 0.14f * cos(2 * a + 0.8).toFloat())), big * 0.50f, 3),
        )
        blobs.forEach { (center, radius, i) ->
            val c = palette[i % palette.size]
            drawCircle(
                brush = Brush.radialGradient(
                    0f to c.copy(alpha = alpha),
                    0.45f to c.copy(alpha = alpha * 0.45f),
                    1f to Color.Transparent,
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
        // Gentle vignette keeps text readable on top.
        drawRect(
            Brush.verticalGradient(
                listOf(ground.copy(alpha = 0.10f), ground.copy(alpha = 0.35f), ground.copy(alpha = 0.70f)),
            )
        )
    }
}

@Composable
private fun auroraPhase(): Float {
    val transition = rememberInfiniteTransition(label = "aurora")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart),
        label = "auroraPhase",
    )
    return t
}
