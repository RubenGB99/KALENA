package com.rubengb.sonora.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.rubengb.sonora.data.settings.ThemeMode

/** Sonora's own palette on top of Material 3. */
@Immutable
data class SonoraColors(
    val isDark: Boolean,
    val accent: Color,
    val accentSecondary: Color,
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

val LightSonoraColors = SonoraColors(
    isDark = false,
    accent = Color(0xFFE0245E),
    accentSecondary = Color(0xFFF26B38),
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
    val reduceMotion: Boolean = false,
)

val LocalSonoraColors = staticCompositionLocalOf { DarkSonoraColors }
val LocalVisualPrefs = compositionLocalOf { VisualPrefs() }

object Sonora {
    val colors: SonoraColors
        @Composable get() = LocalSonoraColors.current
    val visual: VisualPrefs
        @Composable get() = LocalVisualPrefs.current
}

@Composable
fun SonoraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    visual: VisualPrefs = VisualPrefs(),
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = if (dark) DarkSonoraColors else LightSonoraColors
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
            surfaceContainerHigh = Color(0xFF1C1C25),
            surfaceContainerHighest = Color(0xFF24242E),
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
            outline = colors.textTertiary,
            outlineVariant = colors.divider,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(
        LocalSonoraColors provides colors,
        LocalVisualPrefs provides visual,
    ) {
        MaterialTheme(colorScheme = scheme, typography = SonoraTypography, content = content)
    }
}
