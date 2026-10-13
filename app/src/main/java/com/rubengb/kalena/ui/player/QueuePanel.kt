package com.rubengb.kalena.ui.player

import androidx.compose.foundation.background
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Shuffle
import com.rubengb.kalena.ui.components.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.components.PlayingIndicator
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.navigation.LocalAppContainer

/**
 * The play queue. Shows items in playback order (respecting shuffle). Reordering changes the
 * underlying order, so it is offered only when shuffle is off (with shuffle on, the order is the
 * shuffle sequence and reordering would be ambiguous).
 */
@Composable
fun QueuePanel(state: PlayerUiState, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val container = LocalAppContainer.current
    val player = container.player
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    if (confirmClear) {
        ConfirmDialog(
            title = "Vaciar la cola",
            message = "Se quitarán todas las canciones de la cola excepto la que está sonando.",
            confirmLabel = "Vaciar",
            onConfirm = { player.clearUpcoming() },
            onDismiss = { confirmClear = false },
        )
    }

    val listState = rememberLazyListState()
    val currentPos = state.queue.indexOfFirst { it.index == state.currentIndex }
    LaunchedEffect(state.currentIndex) {
        if (currentPos > 0) listState.scrollToItem((currentPos).coerceAtLeast(0))
    }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Cola", style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.titleLarge, "Cola"), color = Color.White)
                state.currentContext?.title?.let {
                    Text("Reproduciendo desde: $it", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            FilterChip(
                selected = state.shuffle,
                onClick = { player.setShuffle(!state.shuffle) },
                label = { Text("Aleatorio") },
                leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    labelColor = Color.White.copy(alpha = 0.8f),
                    iconColor = Color.White.copy(alpha = 0.8f),
                    selectedContainerColor = Color.White.copy(alpha = 0.22f),
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = Color.White,
                ),
            )
            IconButton(onClick = { confirmClear = true }, enabled = state.queue.size > 1) {
                Icon(Icons.Rounded.ClearAll, contentDescription = "Vaciar la cola", tint = Color.White)
            }
        }
        if (state.shuffle) {
            Text(
                "Con el modo aleatorio activo la cola muestra el orden aleatorio; desactívalo para reordenar.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            itemsIndexed(state.queue, key = { _, e -> e.index.toString() + "_" + e.song.id }) { pos, entry ->
                val autoplayStart = entry.context?.isAutoplay == true && pos > currentPos &&
                    state.queue.getOrNull(pos - 1)?.context?.isAutoplay != true
                if (autoplayStart || (pos == currentPos + 1 && currentPos >= 0)) {
                    Text(
                        if (autoplayStart) "Reproducción automática" else "A continuación",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                QueueRow(
                    entry = entry,
                    isCurrent = entry.index == state.currentIndex,
                    isPlaying = state.isPlaying,
                    isPast = currentPos >= 0 && pos < currentPos,
                    canReorder = !state.shuffle,
                    canMoveUp = pos > 0,
                    canMoveDown = pos < state.queue.lastIndex,
                    onClick = { player.skipTo(entry.index) },
                    onMore = { sheetSong = entry.song },
                    onRemove = { player.removeAt(entry.index) },
                    onUp = { state.queue.getOrNull(pos - 1)?.let { player.move(entry.index, it.index) } },
                    onDown = { state.queue.getOrNull(pos + 1)?.let { player.move(entry.index, it.index) } },
                )
            }
        }
    }
}

@Composable
private fun QueueRow(
    entry: QueueEntry,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isPast: Boolean,
    canReorder: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onRemove: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    val alpha = if (isPast) 0.45f else 1f
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isCurrent) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onMore, onLongClickLabel = "Más opciones")
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .semantics(mergeDescendants = true) {
                customActions = listOfNotNull(
                    CustomAccessibilityAction("Quitar de la cola") { onRemove(); true },
                    if (canReorder && canMoveUp) CustomAccessibilityAction("Subir") { onUp(); true } else null,
                    if (canReorder && canMoveDown) CustomAccessibilityAction("Bajar") { onDown(); true } else null,
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(entry.song.artwork, contentDescription = null, modifier = Modifier.size(44.dp), size = ArtSize.SMALL, shape = KalenaShapes.art)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.song.title, style = com.rubengb.kalena.ui.theme.nameStyle(MaterialTheme.typography.bodyLarge), color = Color.White.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.song.artistLine, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f * alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isCurrent) {
            PlayingIndicator(isPlaying, color = Color.White, modifier = Modifier.padding(horizontal = 12.dp))
        } else {
            if (canReorder) {
                IconButton(onClick = onUp, enabled = canMoveUp) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Subir ${entry.song.title}", tint = Color.White.copy(alpha = 0.7f))
                }
                IconButton(onClick = onDown, enabled = canMoveDown) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Bajar ${entry.song.title}", tint = Color.White.copy(alpha = 0.7f))
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Close, contentDescription = "Quitar ${entry.song.title} de la cola", tint = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}
