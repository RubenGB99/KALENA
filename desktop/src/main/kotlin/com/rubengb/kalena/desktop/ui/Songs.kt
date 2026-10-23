package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock

/**
 * One song in a list: the cover (or the track number in an album), title and artist, length and
 * the «⋮» menu. The one playing shows the bars in the accent colour. A click plays it.
 */
@Composable
fun SongRow(
    app: AppState,
    song: Song,
    onPlay: () -> Unit,
    accent: Color,
    number: Int? = null,
    subtitle: String = song.artistLine + (song.album?.let { " · $it" } ?: ""),
    height: Int = 64,
) {
    val look = LocalLook.current
    val playing = LocalPlayerState.current.current?.id == song.id
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Column {
        Row(
            Modifier.fillMaxWidth().height(height.dp)
                .background(if (hovered) Color.White.copy(alpha = 0.04f) else Color.Transparent)
                .hoverable(hover)
                .clickable(onClickLabel = "Reproducir ${song.title}", onClick = onPlay)
                .pointerHoverIcon(PointerIcon.Hand),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (number != null) {
                Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                    if (playing) Icon(Icons.Rounded.GraphicEq, "Sonando", tint = accent, modifier = Modifier.size(16.dp))
                    else Text(number.toString(), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            } else {
                Cover(app.images, song.art, 96, Modifier.size(46.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(song.title, color = if (playing && look.galaxy) accent else Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = look.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(clock(song.durationMs), color = look.textSecondary, fontSize = 13.sp, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
            SongMenu(app, song)
        }
        HorizontalDivider(color = look.divider, thickness = 1.dp)
    }
}

/** «⋮»: play next, add to the queue, go to the album or the artist, favourite. */
@Composable
fun SongMenu(app: AppState, song: Song) {
    var open by remember { mutableStateOf(false) }
    var favorite by remember(song.id) { mutableStateOf(song.favorite) }
    Box {
        RoundButton(Icons.Rounded.MoreVert, "Opciones de ${song.title}", { open = true }, size = 40.dp, iconSize = 18.dp, background = Color.Transparent, tint = Color.White.copy(alpha = 0.8f))
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Reproducir a continuación") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
                onClick = { open = false; app.player?.playNext(listOf(song)); app.say("Sonará a continuación") },
            )
            DropdownMenuItem(
                text = { Text("Añadir a la cola") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                onClick = { open = false; app.player?.addToQueue(listOf(song)); app.say("Añadida a la cola") },
            )
            song.albumId?.let { id ->
                DropdownMenuItem(text = { Text("Ir al álbum") }, leadingIcon = { Icon(Icons.Rounded.Album, null) }, onClick = { open = false; app.go(Route.Album(id)) })
            }
            DropdownMenuItem(
                text = { Text(if (favorite) "Quitar de favoritos" else "Añadir a favoritos") },
                leadingIcon = { Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
                onClick = { open = false; app.favorite(song.id, !favorite) { favorite = it } },
            )
        }
    }
}

/** A title over a section («Álbumes», «Canciones populares»). */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White, fontSize = 20.sp, fontFamily = LocalLook.current.display, modifier = modifier.padding(top = 24.dp, bottom = 8.dp))
}
