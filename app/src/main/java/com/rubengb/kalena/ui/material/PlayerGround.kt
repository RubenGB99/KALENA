package com.rubengb.kalena.ui.material

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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

/** The cover's hue is in the scheme already (its first palette's), so the ground moves to a new song's with all the rest. */
private fun ColorScheme.hue(): Hct = Hct.fromInt(inversePrimary.toArgb())

/** A grey cover's is grey; a loud one's is held back: it is a ground, not a colour to look at. */
private const val MOST_CHROMA = 32.0
/** Paper takes less: the same amount of colour is loud on it. */
private const val MOST_CHROMA_LIGHT = 20.0
private fun ColorScheme.dark() = surface.luminance() < 0.5f
private fun ColorScheme.chroma(h: Hct) = minOf(h.chroma, if (dark()) MOST_CHROMA else MOST_CHROMA_LIGHT)

internal fun ColorScheme.playerGround(): PlayerGround {
    val h = hue(); val c = chroma(h)
    fun t(tone: Double, k: Double = 1.0) = Color(Hct.from(h.hue, c * k, tone).toInt())
    return if (dark()) PlayerGround(t(29.0), t(20.0, 0.9), t(10.0, 0.6)) else PlayerGround(t(84.0), t(90.0, 0.8), t(96.0, 0.4))
}

/** The player's scheme: the same, with its greys (buttons, cards, lines, second texts) in the ground's hue. */
internal fun ColorScheme.onPlayerGround(): ColorScheme {
    val h = hue(); val c = chroma(h)
    fun t(tone: Double, k: Double) = Color(Hct.from(h.hue, c * k, tone).toInt())
    return if (dark()) copy(
        surface = t(20.0, 0.9), background = t(20.0, 0.9), surfaceContainerLowest = t(10.0, 0.7), surfaceContainerLow = t(15.0, 0.8), surfaceContainer = t(25.0, 0.8),
        surfaceContainerHigh = t(29.0, 0.8), surfaceContainerHighest = t(33.0, 0.8), surfaceVariant = t(31.0, 0.8), secondaryContainer = t(34.0, 0.8),
        onSurface = t(97.0, 0.1), onSurfaceVariant = t(82.0, 0.35), onSecondaryContainer = t(96.0, 0.2), outline = t(74.0, 0.35), outlineVariant = t(38.0, 0.7),
    ) else copy(
        surface = t(90.0, 0.8), background = t(90.0, 0.8), surfaceContainerLowest = t(98.0, 0.3), surfaceContainerLow = t(94.0, 0.5), surfaceContainer = t(88.0, 0.8),
        surfaceContainerHigh = t(84.0, 0.8), surfaceContainerHighest = t(80.0, 0.8), surfaceVariant = t(82.0, 0.8), secondaryContainer = t(80.0, 0.8),
        onSurface = t(8.0, 0.4), onSurfaceVariant = t(28.0, 0.6), onSecondaryContainer = t(10.0, 0.6), outline = t(34.0, 0.6), outlineVariant = t(74.0, 0.8),
    )
}
