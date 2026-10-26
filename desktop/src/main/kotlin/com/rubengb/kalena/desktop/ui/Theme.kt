package com.rubengb.kalena.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

/**
 * The two looks of Kalena, as on the phone (Jorge's design «Kalena para Windows», 23-oct):
 * Galaxy, dark with glows of the cover's colour and the titles in Kalena's own letters; Inmersivo,
 * the cover blurred behind and white buttons.
 */
@Immutable
data class Look(
    val galaxy: Boolean,
    val background: Color,
    val chrome: Color,
    val panel: Color,
    val text: Color = Color.White,
    val textSecondary: Color = Color.White.copy(alpha = 0.65f),
    val divider: Color = Color.White.copy(alpha = 0.06f),
    val reduceMotion: Boolean = false,
) {
    /** Titles of screens and albums: Kalena's letters in Galaxy, the system's in Inmersivo. */
    val display: FontFamily get() = if (galaxy) KalenaFont else FontFamily.Default
    /** The round play button: see-through in Galaxy, white in Inmersivo. */
    val playBackground: Color get() = if (galaxy) Color.White.copy(alpha = 0.16f) else Color.White
    val playIcon: Color get() = if (galaxy) Color.White else Color(0xFF111111)
    val sideButton: Color get() = if (galaxy) Color.White.copy(alpha = 0.12f) else Color.Transparent

    /**
     * The colour things take: in Galaxy, Windows' own accent colour (Jorge's Windows list 2, G1:
     * Kalena speaks Windows 11 there, so what stands out follows the system, not the cover);
     * white in Inmersivo.
     */
    fun accent(@Suppress("UNUSED_PARAMETER") cover: Color?): Color = if (galaxy) Fluent.accent else Color.White

    /** The selected tab, the song playing…: Windows' accent in Galaxy, white in Inmersivo. */
    val highlight: Color get() = if (galaxy) Fluent.accent else Color.White

    companion object {
        val DefaultAccent = Color(0xFFE8492A)

        fun of(galaxy: Boolean, reduceMotion: Boolean = false) = if (galaxy) {
            // Windows list 2, G2: Windows 11's dark (its title bar the same grey as the glass).
            Look(true, Color(0xFF202020), Color(0xFF1F1F1F), Color(0xFF2B2B2B), reduceMotion = reduceMotion)
        } else {
            Look(false, Color(0xFF0E0E10), Color(0xFF0A0A0C), Color(0xFF3A1A14), reduceMotion = reduceMotion)
        }

        /** A colour bright and saturated enough to stand for the cover on dark (as the phone's bar). */
        fun vivid(c: Color): Color {
            val max = maxOf(c.red, c.green, c.blue)
            val min = minOf(c.red, c.green, c.blue)
            if (max - min < 0.08f) return DefaultAccent
            val k = 0.9f / max
            val r = (c.red * k).coerceAtMost(1f)
            val g = (c.green * k).coerceAtMost(1f)
            val b = (c.blue * k).coerceAtMost(1f)
            // More saturation: away from the grey of the same brightness.
            val grey = (r + g + b) / 3f
            fun s(v: Float) = (grey + (v - grey) * 1.25f).coerceIn(0f, 1f)
            return Color(s(r), s(g), s(b))
        }

        /** A lighter tone of [c], still coloured (the waves of the bar). */
        fun lighter(c: Color, amount: Float): Color =
            Color(c.red + (1f - c.red) * amount, c.green + (1f - c.green) * amount, c.blue + (1f - c.blue) * amount)
    }
}

val LocalLook = staticCompositionLocalOf { Look.of(true) }

/** What plays now, read once at the top of the window and shared with every screen. */
val LocalPlayerState = androidx.compose.runtime.compositionLocalOf { com.rubengb.kalena.desktop.player.PlayerState() }

/** Kalena's own letters (ZunekiKalena), the same as the phone's. */
val KalenaFont = FontFamily(
    Font("kalena/zuneki_kalena_regular.ttf", FontWeight.Bold),
    Font("kalena/zuneki_kalena_regular.ttf", FontWeight.SemiBold),
    Font("kalena/zuneki_kalena_regular.ttf", FontWeight.Normal),
    Font("kalena/zuneki_kalena_light.ttf", FontWeight.Light),
)

@Composable
fun KalenaTheme(look: Look, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color.White,
            onPrimary = Color(0xFF111111),
            background = look.background,
            surface = look.panel,
            onSurface = Color.White,
            onBackground = Color.White,
            surfaceVariant = Color(0xFF1C1D22),
        ),
    ) {
        CompositionLocalProvider(LocalLook provides look, content = content)
    }
}
