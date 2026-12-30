package com.rubengb.kalena.ui.material

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import com.rubengb.kalena.domain.model.ArtworkRef

/**
 * A card's own colour, from its cover: the cover's tone made deep (white reads on it, see
 * [deepTone]) and laid at [amount] over the scheme's container, so a page of cards is a page of
 * colours and still one scheme. While the cover's colour is not known, the container itself:
 * never a flash of a default colour.
 */
@Composable
fun rememberCardTint(art: ArtworkRef?, localPath: String? = null, amount: Float = 0.62f, vivid: Boolean = false): Color {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    // 3.9.0: cards of one calm grey (the covers are the colour); Coche ([vivid]) keeps its own.
    if (!vivid) return base
    val known = com.rubengb.kalena.ui.theme.rememberKnownArtworkColors(art, localPath)
    // Its own colour (a pale lilac cover still gives its lilac: [pickTone] weighs colour over sheer amount),
    // faded to from the container once it is known (never from a default colour).
    // Light theme (3.3.0): a pale wash of the colour instead (its texts go dark: [onCard]).
    val light = LocalMaterialDark.current.not()
    // 3.6.90: its own colour ([ArtworkColors.tone], plentiful and with colour, the same as its page
    // and the app's scheme), not the most vivid one, which could be a small detail (a red title).
    // [vivid]: the most vivid colour, as before (Coche, which is not touched).
    val target = known?.let { stageTone(if (vivid) it.vibrant else it.tone, if (light) 0.80f else 0.42f).copy(alpha = if (light) amount * 0.45f else amount).compositeOver(base) } ?: base
    return androidx.compose.animation.animateColorAsState(target, com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "cardTint").value
}

/**
 * The text on a card of [rememberCardTint] (or any coloured box): white on a dark one, the theme's
 * own dark text on a light one (Material's light theme, 3.3.0). [variant]: the second line.
 */
@Composable
fun onCard(tint: Color, variant: Boolean = false): Color {
    val dark = tint.luminance() < 0.45f
    val c = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    return if (variant) c.copy(alpha = if (dark) 0.76f else 0.72f) else c
}

/** A colour of a cover made strong for a background: its own hue, saturated, at [value] (white reads on it). */
internal fun stageTone(c: Color, value: Float = 0.52f): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
    hsv[1] = if (hsv[1] < 0.12f) hsv[1] else (hsv[1] * 1.15f).coerceIn(0.35f, 0.85f)
    hsv[2] = value
    return Color(android.graphics.Color.HSVToColor(hsv))
}
