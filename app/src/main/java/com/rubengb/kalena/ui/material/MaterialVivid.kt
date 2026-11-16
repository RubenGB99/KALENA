package com.rubengb.kalena.ui.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.rememberArtworkColors

/**
 * Rubén, 16-nov: «un Material moderno, más diferente al actual… con más color y que sea bonito».
 * The new Material's colour beyond the scheme: an aura of the cover's colours at the top of a
 * screen (three soft lights, as the light of a stage, no blur: the same on every phone and no
 * cost while scrolling) and cards tinted with their own cover's colour.
 */
@Composable
fun MaterialAura(modifier: Modifier = Modifier, height: Dp = 520.dp, strength: Float = 1f, colours: List<Color>? = null) {
    val scheme = MaterialTheme.colorScheme
    val lights = colours ?: listOf(scheme.primary, scheme.tertiary, scheme.secondary)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height
        fun light(c: Color, x: Float, y: Float, r: Float, a: Float) = drawRect(
            Brush.radialGradient(listOf(c.copy(alpha = a * strength), c.copy(alpha = a * strength * 0.45f), Color.Transparent), center = Offset(x, y), radius = r),
        )
        light(lights[0], w * 0.12f, h * 0.02f, maxOf(w, h) * 0.72f, 0.42f)
        light(lights.getOrElse(1) { lights[0] }, w * 0.95f, h * 0.10f, maxOf(w, h) * 0.62f, 0.34f)
        light(lights.getOrElse(2) { lights[0] }, w * 0.50f, h * 0.55f, maxOf(w, h) * 0.55f, 0.16f)
        // Into the page's own colour at the bottom: no edge where the aura ends.
        drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to scheme.surface))
    }
}

/**
 * A card's own colour, from its cover: the cover's tone made deep (white reads on it, see
 * [deepTone]) and laid at [amount] over the scheme's container, so a page of cards is a page of
 * colours and still one scheme. While the cover's colour is not known, the container itself:
 * never a flash of a default colour.
 */
@Composable
fun rememberCardTint(art: ArtworkRef?, localPath: String? = null, amount: Float = 0.62f): Color {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val colours = rememberArtworkColors(art, localPath, fallback = com.rubengb.kalena.ui.theme.ArtworkColors(base, base, base))
    if (colours.tone == base) return base
    return deepTone(colours.tone).copy(alpha = amount).compositeOver(base)
}
