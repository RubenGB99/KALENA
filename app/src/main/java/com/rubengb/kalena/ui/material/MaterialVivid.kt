package com.rubengb.kalena.ui.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef

/**
 * Rubén, 16-nov: «un Material moderno, más diferente al actual… con más color y que sea bonito».
 * The new Material's colour beyond the scheme: an aura of the cover's colours at the top of a
 * screen (three soft lights, as the light of a stage, no blur: the same on every phone and no
 * cost while scrolling) and cards tinted with their own cover's colour.
 */
@Composable
fun MaterialAura(modifier: Modifier = Modifier, height: Dp = 520.dp, strength: Float = 1f, colours: List<Color>? = null) {
    // «Negro (AMOLED)»: the background stays black, no light of the cover behind (Rubén, 14-dic).
    if (LocalMaterialBlack.current) return
    val scheme = MaterialTheme.colorScheme
    // The page's light follows the song that plays. The scheme moves in 12 steps (cheap for the
    // whole app); this big light, read on its own, glides between them instead (Jorge, 17-nov:
    // «el color de fondo cambia de golpe con cada canción»).
    @Composable fun glide(c: Color): Color = androidx.compose.animation.animateColorAsState(c, androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.LinearEasing), label = "aura").value
    val own = listOf(glide(scheme.primary), glide(scheme.tertiary), glide(scheme.secondary))
    val lights = colours ?: own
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
fun rememberCardTint(art: ArtworkRef?, localPath: String? = null, amount: Float = 0.62f, vivid: Boolean = false): Color {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val known = com.rubengb.kalena.ui.theme.rememberKnownArtworkColors(art, localPath)
    // Its own colour (a pale lilac cover still gives its lilac: [pickTone] weighs colour over sheer amount),
    // faded to from the container once it is known (never from a default colour).
    // Light theme (3.3.0): a pale wash of the colour instead (its texts go dark: [onCard]).
    val light = LocalMaterialDark.current.not()
    // 3.6.90: its own colour ([ArtworkColors.tone], plentiful and with colour, the same as its page
    // and the app's scheme), not the most vivid one, which could be a small detail (a red title).
    // [vivid]: the most vivid colour, as before (Coche, which is not touched).
    val target = known?.let { stageTone(if (vivid) it.vibrant else it.tone, if (light) 0.80f else 0.42f).copy(alpha = if (light) amount * 0.45f else amount).compositeOver(base) } ?: base
    return androidx.compose.animation.animateColorAsState(target, androidx.compose.animation.core.tween(400), label = "cardTint").value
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

/**
 * The three lights of a cover for [MaterialAura]: its most vivid colour, the one that stands for
 * it and its dominant one, each made strong ([stageTone]). Null while they are not known (the
 * aura then takes the scheme's, which are the same cover's once it plays).
 */
@Composable
fun rememberCoverLights(art: ArtworkRef?, localPath: String? = null): List<Color>? {
    val known = com.rubengb.kalena.ui.theme.rememberKnownArtworkColors(art, localPath)
    // While a new cover's are read, the last ones stay (no fall back to anything in between).
    var last by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<Color>?>(null) }
    // 3.6.90: led by its own colour (the same as its card and its page), then its dominant one.
    val target = known?.let { listOf(stageTone(it.tone, 0.62f), stageTone(it.tone, 0.50f), stageTone(it.dominant, 0.42f)) } ?: last
    androidx.compose.runtime.SideEffect { if (target != null && target != last) last = target }
    if (target == null) return null
    val spec = androidx.compose.animation.core.tween<Color>(600)
    return listOf(
        androidx.compose.animation.animateColorAsState(target[0], spec, label = "light0").value,
        androidx.compose.animation.animateColorAsState(target[1], spec, label = "light1").value,
        androidx.compose.animation.animateColorAsState(target[2], spec, label = "light2").value,
    )
}

/**
 * The page behind a cover (the player, an album): its colour from the top, deep, into the page's
 * own colour, with [MaterialAura]'s lights over it.
 */
@Composable
fun MaterialCoverStage(lights: List<Color>?, modifier: Modifier = Modifier, height: Dp = 820.dp) {
    if (LocalMaterialBlack.current) return
    // The cover's own colours fade in over the stand-in (what plays) when they are read after the
    // page opened, never at a stroke; known from the start, they are there from the first frame
    // (final review, 17-nov).
    val shown by androidx.compose.animation.core.animateFloatAsState(if (lights != null) 1f else 0f, androidx.compose.animation.core.tween(450), label = "stage")
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().height(height)) {
        if (lights == null || shown < 1f) StageLayer(null, height)
        if (lights != null) StageLayer(lights, height, Modifier.graphicsLayer { alpha = shown })
    }
}

@Composable
private fun StageLayer(lights: List<Color>?, height: Dp, modifier: Modifier = Modifier) {
    val surface = MaterialTheme.colorScheme.surface
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().height(height)) {
        val top = lights?.get(1)?.let { deepTone(it).copy(alpha = 0.9f).compositeOver(surface) } ?: MaterialTheme.colorScheme.surfaceContainerHigh
        Canvas(Modifier.fillMaxWidth().height(height)) { drawRect(Brush.verticalGradient(0f to top, 0.65f to top.copy(alpha = 0.35f).compositeOver(surface), 1f to surface)) }
        MaterialAura(height = height, strength = 1.2f, colours = lights)
    }
}
