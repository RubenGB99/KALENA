package com.rubengb.kalena.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.settings.GalaxyColors
import com.rubengb.kalena.domain.model.ArtworkRef

/**
 * Galaxy's colours in the whole app (Jorge, 2-ene, `docs/bocetos/galaxy-color.html`: «parece que ha vomitado un
 * unicornio… lo digo en general»; Ajustes → Apariencia → Colores de Galaxy):
 * - «Sobrio»: the aurora dimmed; cards dark or glass, one colour card per screen (the [hero] ones); one accent.
 * - «Un solo tono»: the aurora and every colour card from the song that sounds, in lights and darks.
 * - «Neutro y acento»: no aurora, graphite and grey cards; the one accent in icons, buttons and borders.
 */
val GalaxyGraphite = Color(0xFF17181B)
val GalaxyGrey = Color(0xFF1F2024)

/** The cover of the song that sounds (null with nothing). */
@Composable
fun galaxyPlayingArt(): ArtworkRef? {
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    return state.current?.artwork
}

/**
 * Galaxy's one accent: the colour of the song that sounds, bright enough for icons and buttons on dark. [fallback]
 * with nothing sounding.
 */
@Composable
fun galaxyAccent(fallback: Color = Color(0xFFD05A99)): Color {
    val vibrant = rememberArtworkColors(galaxyPlayingArt()).vibrant
    val want = if (galaxyPlayingArt() == null) fallback else brightened(vibrant)
    val c by animateColorAsState(want, tween(600), label = "galaxyAccent")
    return c
}

/** A colour lifted so it reads on dark (icons, a button): saturation at least 0.45, value 0.78..0.95. */
fun brightened(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.45f)
    hsv[2] = hsv[2].coerceIn(0.78f, 0.95f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** The kind of Galaxy colours in force, or null outside Galaxy. */
val galaxyColorsNow: GalaxyColors?
    @Composable get() = if (Sonora.visual.galaxyNew) Sonora.visual.galaxyColors else null

/** The deep and the mid of a colour card of [tone] (white reads on both). */
fun toneCard(tone: Color, depth: Float = 0f): Pair<Color, Color> =
    lerp(tone, Color.Black, 0.55f + depth) to lerp(tone, Color.Black, 0.28f + depth)
