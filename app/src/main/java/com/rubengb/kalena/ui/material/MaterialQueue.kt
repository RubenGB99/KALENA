package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer

/**
 * The queue in style Material. The prototype has no queue of its own, so it is built from its
 * pieces: the bottom sheet ([MaterialSheet]), a heading in headline-s, the song sounding in a
 * secondary-container row and what comes next as the prototype's song rows (cover 48 with 8
 * corners, body-l and body-m), each with a ✕ to take it out. Tapping one plays it.
 */
@Composable
fun MaterialQueueSheet(state: PlayerUiState, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val scheme = MaterialTheme.colorScheme
    MaterialSheet(onDismiss) { close ->
        Text("A continuación", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, modifier = Modifier.padding(bottom = 12.dp))
        state.current?.let { now ->
            QueueRow(now, current = true, onClick = close, onRemove = null)
        }
        val next = state.upcoming
        if (next.isEmpty()) {
            Text("No hay más canciones en la cola.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(top = 4.dp)) {
                items(next, key = { "q" + it.index + it.song.id }) { e ->
                    QueueRow(e.song, current = false, onClick = { container.player.skipTo(e.index) }, onRemove = { container.player.removeAt(e.index) })
                }
            }
        }
    }
}

@Composable
private fun QueueRow(song: Song, current: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .then(if (current) Modifier.background(scheme.secondaryContainer) else Modifier)
            .clickable(role = Role.Button, onClickLabel = if (current) "Volver al reproductor" else "Reproducir", onClick = onClick)
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = if (onRemove != null) 0.dp else 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, color = if (current) scheme.onSecondaryContainer else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = if (current) scheme.onSecondaryContainer else scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (current) MSym("graphic_eq", size = 24.dp, tint = scheme.onSecondaryContainer)
        if (onRemove != null) IconButton48("close", "Quitar de la cola", onClick = onRemove)
    }
}
