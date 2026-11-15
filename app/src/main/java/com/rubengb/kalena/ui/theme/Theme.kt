package com.rubengb.kalena.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import com.rubengb.kalena.data.settings.ThemeMode

/** Sonora's own palette on top of Material 3. */
@Immutable
data class SonoraColors(
    val isDark: Boolean,
    val accent: Color,
    val accentSecondary: Color,
    /** Third palette colour, used in gradients and animated backgrounds. */
    val accentTertiary: Color,
    val background: Color,
    val backgroundElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    /** Base tint of translucent "glass" surfaces (alpha applied by intensity). */
    val glassTint: Color,
    val glassBorder: Color,
    val divider: Color,
    val danger: Color,
    val hiRes: Color,
)

val DarkSonoraColors = SonoraColors(
    isDark = true,
    accent = Color(0xFFFF4F7B),
    accentSecondary = Color(0xFFFF9A62),
    accentTertiary = Color(0xFFB04DFF),
    background = Color(0xFF0B0B10),
    backgroundElevated = Color(0xFF15151C),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFB4B4BE),
    textTertiary = Color(0xFF7D7D88),
    glassTint = Color.White,
    glassBorder = Color.White,
    divider = Color(0x1FFFFFFF),
    danger = Color(0xFFFF6B6B),
    hiRes = Color(0xFFF2C94C),
)

/** Pure black for OLED screens. */
val BlackSonoraColors = DarkSonoraColors.copy(
    background = Color(0xFF000000),
    backgroundElevated = Color(0xFF0E0E12),
    divider = Color(0x17FFFFFF),
)

val LightSonoraColors = SonoraColors(
    isDark = false,
    accent = Color(0xFFE0245E),
    accentSecondary = Color(0xFFF26B38),
    accentTertiary = Color(0xFF8B3DDB),
    background = Color(0xFFF6F5F8),
    backgroundElevated = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF111116),
    textSecondary = Color(0xFF55555F),
    textTertiary = Color(0xFF85858F),
    glassTint = Color.White,
    glassBorder = Color.Black,
    divider = Color(0x1A000000),
    danger = Color(0xFFD32F2F),
    hiRes = Color(0xFFB8860B),
)

@Immutable
data class VisualPrefs(
    val glassIntensity: Float = 0.6f,
    val dynamicBackground: Boolean = true,
    /** Animated covers move (Ajustes → Diseño → Portadas animadas). */
    val animatedCovers: Boolean = true,
    val reduceMotion: Boolean = false,
    /** Favourites shown (Ajustes → Reproducción → Favoritos); off, every heart and section is hidden. */
    val favorites: Boolean = true,
    /** Where playlists show their name (on the cover, under it or both). */
    val playlistNames: com.rubengb.kalena.data.settings.PlaylistNameStyle = com.rubengb.kalena.data.settings.PlaylistNameStyle.COVER_AND_BELOW,
    /** The Galaxy style: names of albums keep ZunekiKalena; in Inmersivo only the screens' titles have it (Rubén, 19-oct). */
    val galaxy: Boolean = false,
    /** Style Material (3.0.0): Material 3 Expressive with the playing cover's colours (Móvil and Tablet). */
    val material: Boolean = false,
    /** Material's design to choose from («Fondo (prueba)», 14-nov). */
    val look: com.rubengb.kalena.data.settings.MaterialLook = com.rubengb.kalena.data.settings.MaterialLook.PLAIN,
) {
    /** The cover's colour across the top of Inicio (A, C), and see-through pieces over it. */
    val vivid: Boolean get() = look == com.rubengb.kalena.data.settings.MaterialLook.COLOR || look == com.rubengb.kalena.data.settings.MaterialLook.MIX
    /** The player's own background: the cover's colour (A) or the cover blurred (B, C). */
    val playerColour: Boolean get() = look == com.rubengb.kalena.data.settings.MaterialLook.COLOR || look == com.rubengb.kalena.data.settings.MaterialLook.IMAGE || look == com.rubengb.kalena.data.settings.MaterialLook.MIX
    val playerImage: Boolean get() = look == com.rubengb.kalena.data.settings.MaterialLook.IMAGE || look == com.rubengb.kalena.data.settings.MaterialLook.MIX
    /** Material 3 Expressive's three (15-nov). */
    val shapes: Boolean get() = look == com.rubengb.kalena.data.settings.MaterialLook.SHAPES
    val tonal: Boolean get() = look == com.rubengb.kalena.data.settings.MaterialLook.TONAL
    val editorial: Boolean get() = look == com.rubengb.kalena.data.settings.MaterialLook.EDITORIAL
    /** What plays, big, at the top of Inicio (B, C). */
    val homeFeatured: Boolean get() = look == com.rubengb.kalena.data.settings.MaterialLook.IMAGE || look == com.rubengb.kalena.data.settings.MaterialLook.MIX
}


val LocalSonoraColors = staticCompositionLocalOf { DarkSonoraColors }
val LocalVisualPrefs = compositionLocalOf { VisualPrefs() }

object Sonora {
    val colors: SonoraColors
        @Composable get() = LocalSonoraColors.current
    val visual: VisualPrefs
        @Composable get() = LocalVisualPrefs.current

}

/**
 * @param accents palette colours (1–3) chosen in Settings; null keeps the default palette.
 */
@Composable
fun SonoraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    visual: VisualPrefs = VisualPrefs(),
    accents: List<Color>? = null,
    fontFamily: FontFamily = FontFamily.Default,
    /**
     * Style Material: the cover's Material scheme (see ui.material.rememberCoverColorScheme). It
     * replaces the theme, the palette and the typeface: always dark, Kalena's own colours mapped
     * from its roles, so every screen takes the cover's colours.
     */
    materialScheme: androidx.compose.material3.ColorScheme? = null,
    /** Style Material's typeface (Ajustes → Diseño); Google Sans Flex by default. */
    materialFamily: FontFamily = com.rubengb.kalena.ui.material.GoogleSansFlex,
    content: @Composable () -> Unit,
) {
    if (materialScheme != null) {
        val m = materialScheme
        val colors = DarkSonoraColors.copy(
            accent = m.primary,
            accentSecondary = m.tertiary,
            accentTertiary = m.secondary,
            background = m.surface,
            backgroundElevated = m.surfaceContainer,
            textPrimary = m.onSurface,
            textSecondary = m.onSurfaceVariant,
            textTertiary = m.outline,
            divider = m.outlineVariant.copy(alpha = 0.6f),
            danger = m.error,
        )
        val typography = remember(materialFamily) { com.rubengb.kalena.ui.material.materialTypography(materialFamily) }
        CompositionLocalProvider(
            LocalSonoraColors provides colors,
            LocalVisualPrefs provides visual,
            com.rubengb.kalena.ui.material.LocalMaterialFamily provides materialFamily,
        ) {
            MaterialTheme(
                colorScheme = m,
                typography = typography,
                shapes = com.rubengb.kalena.ui.material.MaterialShapes,
            ) {
                @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
                CompositionLocalProvider(
                    androidx.compose.foundation.LocalIndication provides com.rubengb.kalena.ui.components.KalenaPress(visual.reduceMotion),
                    androidx.compose.material3.LocalRippleConfiguration provides null,
                    content = content,
                )
            }
        }
        return
    }
    val dark = when (themeMode) {
        ThemeMode.DARK, ThemeMode.BLACK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val base = when {
        themeMode == ThemeMode.BLACK -> BlackSonoraColors
        dark -> DarkSonoraColors
        else -> LightSonoraColors
    }
    val colors = if (accents.isNullOrEmpty()) base else {
        val a = accents.map { readableAccent(it, dark) }
        base.copy(
            accent = a[0],
            accentSecondary = a.getOrElse(1) { lerp(a[0], Color.White, 0.25f) },
            accentTertiary = a.getOrElse(2) { a.getOrElse(1) { lerp(a[0], Color.Black, 0.25f) } },
        )
    }
    val typography = remember(fontFamily) { sonoraTypography(fontFamily) }
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = Color.White,
            secondary = colors.accentSecondary,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.background,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.backgroundElevated,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.backgroundElevated,
            // Dialogs: the frosted surface, identical in Oscuro and Negro.
            surfaceContainerHigh = frostedSurface(colors),
            surfaceContainerHighest = if (themeMode == ThemeMode.BLACK) Color(0xFF1A1A20) else Color(0xFF24242E),
            outline = colors.textTertiary,
            outlineVariant = colors.divider,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = Color.White,
            secondary = colors.accentSecondary,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.background,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.backgroundElevated,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.backgroundElevated,
            surfaceContainerHigh = frostedSurface(colors),
            outline = colors.textTertiary,
            outlineVariant = colors.divider,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(
        LocalSonoraColors provides colors,
        LocalVisualPrefs provides visual,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = KalenaShapes.material) {
            // Pressing anything sinks it a little instead of Android's grey square (Rubén, 13-oct):
            // Kalena's own feedback for every tap, and Material's ripple off in its components.
            @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
            CompositionLocalProvider(
                androidx.compose.foundation.LocalIndication provides com.rubengb.kalena.ui.components.KalenaPress(visual.reduceMotion),
                androidx.compose.material3.LocalRippleConfiguration provides null,
                content = content,
            )
        }
    }
}

/** Keeps accents legible: very light accents are darkened on the light theme and vice versa. */
fun readableAccent(color: Color, dark: Boolean): Color {
    val l = color.luminance()
    return when {
        !dark && l > 0.45f -> lerp(color, Color.Black, ((l - 0.45f) * 1.2f).coerceIn(0.15f, 0.55f))
        dark && l < 0.08f -> lerp(color, Color.White, 0.35f)
        else -> color
    }
}
