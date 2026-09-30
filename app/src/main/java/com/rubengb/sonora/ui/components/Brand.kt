package com.rubengb.sonora.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.sonora.ui.theme.Sonora

/** App mark: rounded tile in the current palette with a ring and five sound bars. */
@Composable
fun SonoraLogo(size: Dp = 30.dp, modifier: Modifier = Modifier) {
    val c = Sonora.colors
    Canvas(modifier.size(size).clip(RoundedCornerShape(size * 0.28f))) {
        drawRoundRect(
            brush = Brush.linearGradient(listOf(c.accentTertiary, c.accent, c.accentSecondary), Offset.Zero, Offset(this.size.width, this.size.height)),
            cornerRadius = CornerRadius(this.size.width * 0.28f),
        )
        val w = this.size.width
        val center = Offset(w / 2, w / 2)
        drawCircle(Color.White, radius = w * 0.30f, center = center, style = Stroke(width = w * 0.035f))
        val heights = listOf(0.10f, 0.22f, 0.30f, 0.18f, 0.08f)
        val step = w * 0.068f
        heights.forEachIndexed { i, h ->
            val x = center.x + (i - 2) * step
            drawLine(
                Color.White,
                start = Offset(x, center.y - w * h / 2),
                end = Offset(x, center.y + w * h / 2),
                strokeWidth = w * 0.042f,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Logo + "SONORA" in capitals. */
@Composable
fun SonoraWordmark(modifier: Modifier = Modifier, large: Boolean = false) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Sonora"; heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 14.dp else 10.dp),
    ) {
        SonoraLogo(size = if (large) 52.dp else 30.dp)
        Text(
            "SONORA",
            style = (if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge).copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = if (large) 6.sp else 3.5.sp,
            ),
            color = Sonora.colors.textPrimary,
        )
    }
}
