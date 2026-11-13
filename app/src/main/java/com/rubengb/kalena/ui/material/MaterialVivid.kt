package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberArtworkColors

/**
 * «Más color (prueba)» (Rubén, 14-nov, 00:27: «me gusta Material pero siento que está soso
 * respecto a algunas apps de música actuales»; 00:30: in the app itself, not a mock-up, «la app
 * oficial no sigue al artefacto»). The first layer: the playing cover's own colour, deep enough
 * for white text on it, across the top of Inicio and the player, passing to a new cover's as the
 * song changes (the colours animate, see [rememberArtworkColors]). Off, nothing changes.
 */
object MaterialVivid {
    /**
     * The cover's colour as a background: its hue, saturation kept between 35 and 80 % (a grey
     * cover stays grey), and dark (value 0.42 at most), so white text keeps its contrast.
     */
    fun deep(c: ArtworkColors): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.dominant.toArgb(), hsv)
        val grey = hsv[1] < 0.12f
        hsv[1] = if (grey) hsv[1] else hsv[1].coerceIn(0.35f, 0.80f)
        hsv[2] = minOf(hsv[2], 0.42f).coerceAtLeast(0.18f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
}

/** The playing song's cover colours, or null when «Más color» is off (or nothing plays). */
@Composable
fun rememberVividColors(): ArtworkColors? {
    if (!Sonora.visual.vivid) return null
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val art = state.current?.artwork ?: return null
    return rememberArtworkColors(art)
}

/**
 * Inicio with «Más color»: the playing cover's colour glowing at the top of the page (460 high,
 * deep to transparent), fading as the page scrolls away from it ([list]). Nothing when it is off.
 */
@Composable
fun MaterialVividGlow(list: LazyListState) {
    val c = rememberVividColors() ?: return
    val deep = MaterialVivid.deep(c)
    Box(
        Modifier.fillMaxWidth().height(460.dp).graphicsLayer {
            val first = list.firstVisibleItemIndex
            val off = list.firstVisibleItemScrollOffset
            alpha = if (first > 0) 0f else (1f - off / 600f).coerceIn(0f, 1f)
        }.background(Brush.verticalGradient(0f to deep, 0.55f to deep.copy(alpha = 0.45f), 1f to Color.Transparent)),
    )
}
