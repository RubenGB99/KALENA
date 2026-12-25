package com.rubengb.kalena.ui.material

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct

/**
 * The player's ground in its cover's colour (Rubén, 25-dic: «con su color»; the cover itself whole and
 * sharp, with nothing over it): deep at the top and going out towards the foot. Only the player: the
 * rest of the app keeps Kalena's greys (21-dic: «me cansa tanto color por todos lados»).
 */
internal class PlayerGround(val top: Color, val middle: Color, val foot: Color) {
    val brush = Brush.verticalGradient(0f to top, 0.55f to middle, 1f to foot)
}

/**
 * The tones of a role: in the dark theme and in the light one, each with how much of the cover's colour
 * it takes. The hue is in the scheme already (its first palette's), so the ground moves to a new song's
 * with all the rest; and between the two themes it goes from one to the other little by little too.
 */
private class Tones(scheme: ColorScheme) {
    private val h = Hct.fromInt(scheme.inversePrimary.toArgb())
    // Calm greys are its surface (0E0E0E … F7F7F7): how far it is from the dark one to the light one.
    private val light = ((scheme.surface.red - DARK) / (LIGHT - DARK)).coerceIn(0f, 1f)
    fun of(dark: Double, k: Double, paper: Double, j: Double): Color {
        // A grey cover's is grey; a loud one's is held back: it is a ground, not a colour to look at.
        fun d() = Color(Hct.from(h.hue, minOf(h.chroma, 32.0) * k, dark).toInt())
        // (Paper takes less: the same amount of colour is loud on it.)
        fun l() = Color(Hct.from(h.hue, minOf(h.chroma, 20.0) * j, paper).toInt())
        return if (light <= 0f) d() else if (light >= 1f) l() else lerp(d(), l(), light)
    }
    private companion object { const val DARK = 0x0E / 255f; const val LIGHT = 0xF7 / 255f }
}

internal fun ColorScheme.playerGround(): PlayerGround = with(Tones(this)) {
    PlayerGround(top = of(29.0, 1.0, 84.0, 1.0), middle = of(20.0, 0.9, 90.0, 0.8), foot = of(10.0, 0.6, 96.0, 0.4))
}

/** The player's scheme: the same, with its greys (buttons, cards, lines, second texts) in the ground's hue. */
internal fun ColorScheme.onPlayerGround(): ColorScheme = with(Tones(this)) {
    copy(
        surface = of(20.0, 0.9, 90.0, 0.8), background = of(20.0, 0.9, 90.0, 0.8),
        surfaceContainerLowest = of(10.0, 0.7, 98.0, 0.3), surfaceContainerLow = of(15.0, 0.8, 94.0, 0.5), surfaceContainer = of(25.0, 0.8, 88.0, 0.8),
        surfaceContainerHigh = of(29.0, 0.8, 84.0, 0.8), surfaceContainerHighest = of(33.0, 0.8, 80.0, 0.8), surfaceVariant = of(31.0, 0.8, 82.0, 0.8),
        secondaryContainer = of(34.0, 0.8, 80.0, 0.8), onSecondaryContainer = of(96.0, 0.2, 10.0, 0.6),
        onSurface = of(97.0, 0.1, 8.0, 0.4), onSurfaceVariant = of(82.0, 0.35, 28.0, 0.6), outline = of(74.0, 0.35, 34.0, 0.6), outlineVariant = of(38.0, 0.7, 74.0, 0.8),
    )
}
