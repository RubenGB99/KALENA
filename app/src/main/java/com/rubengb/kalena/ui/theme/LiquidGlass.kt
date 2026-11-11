package com.rubengb.kalena.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * The content behind floating chrome (mini-player, tab bar…). Screens are drawn into it with
 * `Modifier.hazeSource(state)`, and [liquidGlass] surfaces blur what lies underneath them.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** The full player's own background (Galaxy), for the frosted controls and lyrics bar over it (Jorge, 10-nov). */
val LocalPlayerHaze = staticCompositionLocalOf<HazeState?> { null }

/**
 * Frosted glass ("cristal esmerilado") for floating chrome (tab bars, mini-player, player panel):
 *  - a real blur of the content behind it (Android 12L+; older versions get a denser tint),
 *  - a controlled tint, the same for the Oscuro and Negro themes; in Claro it is white with a
 *    hint of the accent, so it follows the palette and text stays legible,
 *  - a fine grain, a hairline border (lighter at the top) and a very discreet top highlight,
 *  - a soft shadow for depth.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    state: HazeState? = LocalHazeState.current,
    elevation: Dp = 0.dp,
    blurRadius: Dp = 28.dp,
    tint: Color? = null,
): Modifier {
    val colors = Sonora.colors
    val dark = colors.isDark
    // Galaxy: One UI's frosted glass (Jorge, 11-nov): a much softer blur, a light grey veil that
    // lets the colours behind show through, no grain and no edge line.
    val oneUi = Sonora.visual.galaxy
    val base = tint ?: if (oneUi) (if (dark) ONE_UI_GLASS_DARK else Color.White) else frostedBase(colors)
    val tintAlpha = if (oneUi) (if (dark) 0.40f else 0.50f) else if (dark) 0.52f else 0.62f
    val solidAlpha = if (dark) 0.90f else 0.94f
    // Without a blur (no source, or an older Android), the solid frosted colour as always.
    val solid = tint ?: frostedBase(colors)
    val shadowed = if (elevation > 0.dp) {
        Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.40f), spotColor = Color.Black.copy(alpha = 0.40f))
    } else Modifier
    val backdrop = if (state != null) {
        // Haze 2: the same values as before (radius, tint, noise, backdrop and fallback).
        val background = if (dark) FrostedDarkBackdrop else colors.background
        Modifier.hazeBlur(
            HazeInput.Sources(state),
            style = HazeBlurStyle {
                // Fixed per light/dark (not the theme background), so Oscuro and Negro look the same.
                backgroundColor(background)
                colorEffects(listOf(HazeColorEffect.tint(base.copy(alpha = tintAlpha))))
                blurRadius(if (oneUi) maxOf(blurRadius, ONE_UI_BLUR) else blurRadius)
                noiseFactor(if (oneUi) 0f else 0.05f)
                fallbackColorEffect(HazeColorEffect.tint(solid.copy(alpha = solidAlpha)))
            },
        )
    } else {
        Modifier.background(solid.copy(alpha = solidAlpha))
    }
    return this
        .then(shadowed)
        .clip(shape)
        .then(backdrop)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val highlight = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) 0.06f else 0.22f),
                0.45f to Color.White.copy(alpha = 0f),
            )
            val border = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) 0.18f else 0.75f),
                1f to (if (dark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.06f)),
            )
            val borderWidth = 1.dp.toPx()
            onDrawWithContent {
                drawOutline(outline, highlight)
                drawContent()
                if (!oneUi) drawOutline(outline, border, style = Stroke(width = borderWidth))
            }
        }
}

/** Neutral blurred-behind colour for dark themes (Oscuro and Negro share it). */
val FrostedDarkBackdrop = Color(0xFF0B0B10)

/** One UI's glass in dark (Galaxy): a mid grey veil, so what is behind shows its colours. */
private val ONE_UI_GLASS_DARK = Color(0xFF66666C)
private val ONE_UI_BLUR = 48.dp

/**
 * Tint of frosted surfaces: one dark tone for Oscuro and Negro; in Claro, white with a touch of
 * the accent of the chosen palette.
 */
fun frostedBase(colors: SonoraColors): Color =
    if (colors.isDark) Color(0xFF17171E) else lerpColor(Color.White, colors.accent, 0.05f)

/** Surface of dialogs and bottom sheets: the frosted tone, almost opaque so text stays crisp. */
fun frostedSurface(colors: SonoraColors): Color =
    if (colors.isDark) Color(0xF2191920) else lerpColor(Color.White, colors.accent, 0.04f).copy(alpha = 0.96f)

private fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
