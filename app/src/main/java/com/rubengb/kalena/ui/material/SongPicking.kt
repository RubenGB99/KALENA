package com.rubengb.kalena.ui.material

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** PROPUESTA (29-dic): elegir varias canciones. Tres aspectos, para enseñárselos a Rubén. */
object SongPicking {
    var on by mutableStateOf(false)
    var ids by mutableStateOf<Set<String>>(emptySet())
    var look by mutableIntStateOf(1)
    fun toggle(id: String) { ids = if (id in ids) ids - id else ids + id }
}

internal val pickActions = listOf("playlist_add" to "Playlist", "queue_music" to "Cola", "playlist_play" to "Después", "download" to "Descargar", "playlist_remove" to "Quitar")

@Composable
private fun count() = SongPicking.ids.size.let { if (it == 1) "1 canción" else "$it canciones" }

/** La marca de cada canción: 1, sobre su portada; 2 y 3, un círculo. */
@Composable
internal fun PickMark(picked: Boolean) {
    val s = MaterialTheme.colorScheme
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(if (picked) s.primary else Color.Transparent)
            .then(if (picked) Modifier else Modifier.border(2.dp, s.outline, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (picked) MSym("check", size = 18.dp, weight = 700, tint = s.onPrimary) }
}

@Composable
internal fun PickBottom(modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 16.dp), contentAlignment = Alignment.BottomCenter) {
        when (SongPicking.look) {
            1 -> Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().barCard(RoundedCornerShape(28.dp)).padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton48("close", "Dejar de seleccionar") { SongPicking.on = false }
                    Text(count(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onSurface, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    Text("Todas", style = MaterialTheme.typography.labelLarge, color = s.primary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) {}.padding(horizontal = 16.dp, vertical = 12.dp))
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    pickActions.forEach { (icon, label) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) {}.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MSym(icon, size = 26.dp, tint = s.onSurface)
                            Text(label, style = MaterialTheme.typography.labelMedium, color = s.onSurfaceVariant, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            2 -> Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().height(68.dp).barCard(RoundedCornerShape(BarCard.corner)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(BarCard.coverCorner)).background(s.primary), contentAlignment = Alignment.Center) {
                        Text("${SongPicking.ids.size}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(800)), color = s.onPrimary)
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text("Seleccionadas", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onSurface)
                        Text("Seleccionar todas", style = MaterialTheme.typography.bodyMedium, color = s.primary)
                    }
                    IconButton48("close", "Dejar de seleccionar") { SongPicking.on = false }
                }
                Row(Modifier.fillMaxWidth().height(64.dp).barCard(RoundedCornerShape(BarCard.corner)).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    pickActions.forEachIndexed { i, (icon, _) ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(BarCard.pieceW, BarCard.pieceH).clip(RoundedCornerShape(BarCard.pieceCorner)).background(if (i == 0) s.primary else Color.Transparent), contentAlignment = Alignment.Center) {
                                MSym(icon, size = 26.dp, tint = if (i == 0) s.onPrimary else s.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            else -> Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MaterialButton("Añadir a playlist", "playlist_add", filled = true, onClick = {}, modifier = Modifier.weight(1f), height = 64.dp)
                Row(Modifier.height(64.dp).barCard(CircleShape).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton48("queue_music", "Añadir a la cola") {}
                    IconButton48("download", "Descargar") {}
                    IconButton48("more_vert", "Más opciones") {}
                }
            }
        }
    }
}

/** 3: la cuenta, arriba. */
@Composable
internal fun PickTop(inset: androidx.compose.ui.unit.Dp) {
    val s = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(s.surfaceContainerHigh).padding(top = inset + 4.dp, bottom = 4.dp, start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton48("close", "Dejar de seleccionar", tint = s.onSurface) { SongPicking.on = false }
        Text("${SongPicking.ids.size} seleccionadas", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(700)), color = s.onSurface, modifier = Modifier.weight(1f).padding(start = 8.dp))
        Text("Todas", style = MaterialTheme.typography.labelLarge, color = s.primary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) {}.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}
