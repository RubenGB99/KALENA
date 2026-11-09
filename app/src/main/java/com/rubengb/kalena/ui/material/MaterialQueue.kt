package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.reorderHandle
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.launch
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // 3.0.1 (Rubén, 3-nov: «no se pueden mover canciones en la cola, solo eliminar»): each song to
    // come has a handle (☰) that picks it up at once; the others make room as it passes and the
    // player takes the new order when it is let go. The list shown follows the finger until then.
    var dragged by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<com.rubengb.kalena.player.QueueEntry>?>(null) }
    var draggedKey by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Any?>(null) }
    val next = dragged ?: state.upcoming
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    fun key(e: com.rubengb.kalena.player.QueueEntry): Any = "q" + e.index + e.song.id
    val reorder = com.rubengb.kalena.ui.components.rememberListReorder(
        listState,
        onMove = { from, to ->
            draggedKey = from
            val list = (dragged ?: state.upcoming).toMutableList()
            val f = list.indexOfFirst { key(it) == from }
            val t = list.indexOfFirst { key(it) == to }
            if (f >= 0 && t >= 0) { list.add(t, list.removeAt(f)); dragged = list }
        },
        onEnd = {
            val moved = dragged
            val k = draggedKey
            draggedKey = null
            val song = moved?.firstOrNull { key(it) == k }
            // It goes where the song in its new place was before the drag.
            val place = song?.let { state.upcoming.getOrNull(moved.indexOf(it)) }
            if (song == null || place == null || place.index == song.index) dragged = null
            else {
                container.player.move(song.index, place.index)
                scope.launch { kotlinx.coroutines.delay(600); if (dragged === moved) dragged = null }
            }
        },
    )
    androidx.compose.runtime.LaunchedEffect(state.queue) { if (reorder.dragging == null) dragged = null }
    MaterialSheet(onDismiss) { close ->
        Text("A continuación", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, modifier = Modifier.padding(bottom = 12.dp))
        state.current?.let { now ->
            QueueRow(now, current = true, onClick = close, onRemove = null, handle = null)
        }
        if (next.isEmpty()) {
            Text("No hay más canciones en la cola.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp).padding(top = 4.dp), state = listState) {
                items(next, key = { key(it) }) { e ->
                    // Jorge's video of 9-nov (3.0.8): the row held jumped onto the others at each
                    // swap: its own placement animation added to the finger's offset (which already
                    // makes up for the new place). The row held is not animated; the others slide,
                    // without fades (their keys change with their place, a fade made them blink).
                    val held = reorder.dragging == key(e)
                    Box(
                        Modifier.animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = if (held) null else androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 500f, visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1)),
                        ).draggedRow(reorder, key(e))
                            // Jorge, 9-nov: a background on the song held, so the others do not show
                            // through it as it passes over them.
                            .then(if (held) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(scheme.surfaceContainerHighest) else Modifier),
                    ) {
                        QueueRow(
                            e.song, current = false,
                            onClick = { container.player.skipTo(e.index) },
                            onRemove = { container.player.removeAt(e.index) },
                            handle = Modifier.reorderHandle(reorder, key(e), immediate = true),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(song: Song, current: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)?, handle: Modifier?) {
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
        if (handle != null) Box(handle.size(40.dp).semantics { contentDescription = "Mover ${song.title}" }, contentAlignment = Alignment.Center) {
            MSym("drag_handle", tint = scheme.onSurfaceVariant)
        }
    }
}
