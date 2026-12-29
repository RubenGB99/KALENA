package com.rubengb.kalena.desktop.ui

import androidx.compose.material3.ColorScheme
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
 * Galaxy, dark with glows of the cover's colour and the titles in Kalena's own letters; Material
 * (Inmersivo until 12-nov, Jorge: «el estilo inmersivo pasa a ser Material»), the phone's Material:
 * every colour from the cover that plays ([scheme]), Bricolage Grotesque and Expressive's shapes.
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
    /** Material: the colours of the cover that plays (null in Galaxy). */
    val scheme: ColorScheme? = null,
) {
    /** Titles of screens and albums: Kalena's letters in Galaxy, Bricolage Grotesque in Material. */
    val display: FontFamily get() = if (galaxy) KalenaFont else Bricolage
    /** The round play button: see-through in Galaxy, primary in Material. */
    val playBackground: Color get() = if (galaxy) Color.White.copy(alpha = 0.16f) else scheme?.primary ?: Color.White
    val playIcon: Color get() = if (galaxy) Color.White else scheme?.onPrimary ?: Color(0xFF111111)
    val sideButton: Color get() = if (galaxy) Color.White.copy(alpha = 0.12f) else scheme?.secondaryContainer ?: Color.Transparent

    /**
     * The colour things take: in Galaxy, Windows' own accent colour (Jorge's Windows list 2, G1:
     * Kalena speaks Windows 11 there, so what stands out follows the system, not the cover);
     * Material's primary in Material.
     */
    fun accent(@Suppress("UNUSED_PARAMETER") cover: Color?): Color = if (galaxy) Fluent.accent else scheme?.primary ?: Color.White

    /** The selected tab, the song playing…: Windows' accent in Galaxy, primary in Material. */
    val highlight: Color get() = if (galaxy) Fluent.accent else scheme?.primary ?: Color.White

    /** Material's look with [s]'s colours (the window, its panels and its text). */
    fun withScheme(s: ColorScheme) = copy(
        background = s.surface, chrome = s.surfaceContainer, panel = s.surfaceContainerHigh,
        text = s.onSurface, textSecondary = s.onSurfaceVariant, divider = s.outlineVariant.copy(alpha = 0.5f), scheme = s,
    )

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

/**
 * Kalena's theme. Material takes its colours from [art], the cover that plays (read through
 * [images]), and reports the window's bar colour to [onChrome] (Windows paints its title bar).
 */
@Composable
fun KalenaTheme(look: Look, images: com.rubengb.kalena.desktop.data.Images? = null, art: com.rubengb.kalena.desktop.data.Art? = null,
                onChrome: (Color) -> Unit = {}, content: @Composable () -> Unit) {
    Fluent.override = if (look.galaxy) null else Bricolage
    if (look.galaxy) Fluent.material = null
    if (!look.galaxy) {
        val scheme = rememberCoverScheme(images, art)
        Fluent.material = scheme.primary
        val material = look.withScheme(scheme)
        androidx.compose.runtime.LaunchedEffect(material.chrome) { onChrome(material.chrome) }
        MaterialTheme(colorScheme = scheme, typography = MaterialTypography, shapes = MaterialShapes) {
            CompositionLocalProvider(LocalLook provides material, content = content)
        }
        return
    }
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
