package com.rubengb.sonora.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * "Liquid glass" surface: a translucent tint, a soft vertical sheen and a hairline gradient
 * border. It is drawn with plain gradients (no real-time blur), so it costs almost nothing;
 * the blurred look comes from the artwork backdrops placed underneath.
 */
@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(20.dp),
    strength: Float = 1f,
    borderWidth: Dp = 1.dp,
): Modifier {
    val colors = Sonora.colors
    val intensity = (Sonora.visual.glassIntensity * strength).coerceIn(0f, 1f)
    val base = if (colors.isDark) 0.05f + 0.09f * intensity else 0.55f + 0.3f * intensity
    val tint = if (colors.isDark) colors.glassTint.copy(alpha = base) else Color.White.copy(alpha = base)
    val sheen = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (colors.isDark) 0.06f * intensity else 0.25f * intensity),
            Color.Transparent,
        )
    )
    val border = Brush.verticalGradient(
        listOf(
            colors.glassBorder.copy(alpha = if (colors.isDark) 0.22f * intensity + 0.04f else 0.10f),
            colors.glassBorder.copy(alpha = if (colors.isDark) 0.04f else 0.04f),
        )
    )
    return this
        .clip(shape)
        .background(tint, shape)
        .background(sheen, shape)
        .border(borderWidth, border, shape)
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strength: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.glass(shape, strength), content = content)
}
