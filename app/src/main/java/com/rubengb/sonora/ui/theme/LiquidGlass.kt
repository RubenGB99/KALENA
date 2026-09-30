package com.rubengb.sonora.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * The content behind floating chrome (mini-player, tab bar…). Screens are drawn into it with
 * `Modifier.haze(state)`, and [liquidGlass] surfaces blur what lies underneath them.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * "Liquid glass" surface for floating chrome:
 *  - a real backdrop blur of the content behind it (Android 12L+; older versions get a denser
 *    frosted tint instead),
 *  - a tint that keeps text legible,
 *  - a vertical sheen and a corner specular highlight (reflection),
 *  - a bright/dark rim with a faint colour fringe along the edge, the way light bends at the
 *    border of a lens (refraction cue).
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    state: HazeState? = LocalHazeState.current,
    elevation: Dp = 0.dp,
    blurRadius: Dp = 28.dp,
    tint: Color? = null,
): Modifier {
    val colors = Sonora.colors
    val dark = colors.isDark
    val intensity = Sonora.visual.glassIntensity.coerceIn(0f, 1f)
    val base = tint ?: if (dark) Color(0xFF14141B) else Color(0xFFF8F8FB)
    // More "glass intensity" → more see-through, but never so clear that text gets lost.
    val tintAlpha = if (dark) 0.62f - 0.22f * intensity else 0.74f - 0.22f * intensity
    val fringe = colors.accent
    val shadowed = if (elevation > 0.dp) {
        Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.55f), spotColor = Color.Black.copy(alpha = 0.55f))
    } else Modifier
    val backdrop = if (state != null) {
        Modifier.hazeChild(
            state,
            style = HazeStyle(
                backgroundColor = colors.background,
                tints = listOf(HazeTint(base.copy(alpha = tintAlpha))),
                blurRadius = blurRadius,
                noiseFactor = 0.035f,
                fallbackTint = HazeTint(base.copy(alpha = if (dark) 0.90f else 0.94f)),
            ),
        )
    } else {
        Modifier.background(base.copy(alpha = if (dark) 0.90f else 0.94f))
    }
    return this
        .then(shadowed)
        .clip(shape)
        .then(backdrop)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val w = size.width
            val h = size.height
            val sheen = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) 0.10f else 0.40f),
                0.55f to Color.White.copy(alpha = 0f),
            )
            val specular = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = if (dark) 0.13f else 0.30f), Color.Transparent),
                center = Offset(w * 0.16f, 0f),
                radius = maxOf(h * 1.1f, 1f),
            )
            val rim = Brush.linearGradient(
                0f to Color.White.copy(alpha = if (dark) 0.62f else 0.95f),
                0.35f to Color.White.copy(alpha = if (dark) 0.10f else 0.35f),
                0.7f to Color.White.copy(alpha = if (dark) 0.06f else 0.20f),
                1f to Color.White.copy(alpha = if (dark) 0.34f else 0.70f),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            )
            val depth = Brush.verticalGradient(
                0.6f to Color.Transparent,
                1f to Color.Black.copy(alpha = if (dark) 0.28f else 0.10f),
            )
            val fringeBrush = Brush.linearGradient(
                listOf(fringe.copy(alpha = 0.0f), fringe.copy(alpha = 0.16f), colors.accentTertiary.copy(alpha = 0.10f), fringe.copy(alpha = 0f)),
                start = Offset(0f, h),
                end = Offset(w, 0f),
            )
            val rimWidth = 1.4.dp.toPx()
            onDrawWithContent {
                drawOutline(outline, sheen)
                drawOutline(outline, specular)
                drawContent()
                drawOutline(outline, fringeBrush, style = Stroke(width = rimWidth * 3.2f))
                drawOutline(outline, depth, style = Stroke(width = rimWidth * 2.2f))
                drawOutline(outline, rim, style = Stroke(width = rimWidth))
            }
        }
}
