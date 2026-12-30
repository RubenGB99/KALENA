package com.rubengb.kalena.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.theme.Sonora

/*
 * Galaxy's Inicio as Samsung Health (Jorge, 30-dic: «no lo pondría todo cristal, haría como en Samsung Health, y
 * manteniendo las secciones»): a dark page in a soft gradient of the colour of what plays, one big glass card on
 * top with what plays, and every section on its own card below (dark; the songs and playlists, glass).
 */

/** The page: dark at the top and foot, the colour of what plays, deep and soft, through the middle. Never black. */
@Composable
internal fun OneUiHealthBackdrop(color: Color) {
    val c by animateColorAsState(color, tween(900), label = "healthPage")
    val dark = Sonora.colors.isDark
    val stops = remember(c, dark) { healthStops(c, dark) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to stops[0], 0.4f to stops[1], 0.72f to stops[2], 1f to stops[3])))
}

private fun healthStops(main: Color, dark: Boolean): List<Color> {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(main.toArgb(), hsv)
    val sat = if (hsv[1] < 0.12f) hsv[1] else hsv[1].coerceIn(0.45f, 0.8f)
    fun c(hue: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf((hsv[0] + hue + 360f) % 360f, (sat * s).coerceIn(0f, 1f), v)))
    // Samsung Health's: a night blue at the top, the colour in the middle, a little warmer lower down.
    // (3.19.55: as the approved mock-up, the gradient seen, not almost one flat colour.)
    return if (dark) listOf(c(-30f, 0.85f, 0.19f), c(-12f, 0.85f, 0.29f), c(8f, 0.8f, 0.31f), c(0f, 0.75f, 0.15f))
    else listOf(c(-25f, 0.18f, 0.97f), c(-8f, 0.25f, 0.94f), c(10f, 0.22f, 0.95f), c(0f, 0.15f, 0.97f))
}

/** What plays, as Samsung Health's big card on top: glass, the cover on the right, its controls; a touch opens the player. */
@Composable
internal fun OneUiNowPlaying(
    song: Song, playing: Boolean,
    onOpen: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit,
) {
    val wide = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    val side = if (wide) 24.dp else 12.dp
    val shape = RoundedCornerShape(30.dp)
    val text = Sonora.colors.textPrimary
    val sub = Sonora.colors.textSecondary
    Row(
        Modifier.oneUiAppear().padding(start = side, end = side, top = 4.dp, bottom = 8.dp).fillMaxWidth()
            .oneUiGlass(shape, radius = 30.dp).clip(shape).clickable(onClickLabel = "Abrir el reproductor", onClick = onOpen).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Ahora suena", style = MaterialTheme.typography.labelLarge, color = sub)
            Spacer(Modifier.height(6.dp))
            Text(song.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artistLine, style = MaterialTheme.typography.bodyLarge, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onPrevious) { Icon(Icons.Rounded.SkipPrevious, "Anterior", tint = text) }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(text).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onPlayPause),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pausa" else "Reproducir", tint = Sonora.colors.background, modifier = Modifier.size(28.dp)) }
                IconButton(onClick = onNext) { Icon(Icons.Rounded.SkipNext, "Siguiente", tint = text) }
            }
        }
        Spacer(Modifier.width(14.dp))
        Artwork(song.artwork, contentDescription = null, size = ArtSize.MEDIUM, shape = RoundedCornerShape(22.dp), modifier = Modifier.size(if (wide) 150.dp else 120.dp))
    }
}
