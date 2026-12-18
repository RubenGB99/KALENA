package com.rubengb.kalena.ui.material

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.rememberListReorder
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import kotlinx.coroutines.launch

/**
 * The queue in style Material: the bottom sheet ([MaterialSheet]) with the prototype's pieces.
 *
 * 3.3.0 (Jorge, 18-nov: «la única diferencia entre Galaxy y Material sea el aspecto»): it does what
 * Galaxy's queue does ([com.rubengb.kalena.ui.player.QueuePanel]), in Material's look. On top,
 * Aleatorio, Repetir and «Reproducción automática» as three tonal toggles; «Historial» (what
 * already played, with «Borrar»), just above where it opens; the song sounding; «A continuación»
 * with where it plays from («De …») and «Vaciar» (asks first); and «Reproducción automática»
 * (similar songs the player adds). A tap plays a song, a long press opens its options, a swipe
 * to the left takes it out (also its ✕), and its ☰ moves it; «Subir», «Bajar» and «Quitar de la
 * cola» for a screen reader.
 */
@Composable
fun MaterialQueueSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    /** Shown in place, not as a sheet (the tablet's whole screen, «Cola» beside «Letra»: 3.3.5). */
    inline: Modifier? = null,
    /** In place, its «Cola» title too (the phone's sheet has it; beside «Letra» the tab says it). */
    inlineTitle: Boolean = false,
) {
    val container = LocalAppContainer.current
    val player = container.player
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    // 3.0.1 (Rubén, 3-nov: «no se pueden mover canciones en la cola, solo eliminar»): each song to
    // come has a handle (☰) that picks it up at once; the others make room as it passes and the
    // player takes the new order when it is let go. The list shown follows the finger until then.
    var dragged by remember { mutableStateOf<List<QueueEntry>?>(null) }
    var draggedKey by remember { mutableStateOf<Any?>(null) }
    val queue = dragged ?: state.queue
    val currentPos = queue.indexOfFirst { it.index == state.currentIndex }
    val history = if (currentPos > 0) queue.subList(0, currentPos) else emptyList()
    val current = queue.getOrNull(currentPos)
    val upcoming = if (currentPos >= 0) queue.drop(currentPos + 1) else queue
    val next = upcoming.filter { it.context?.isAutoplay != true }
    val auto = upcoming.filter { it.context?.isAutoplay == true }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Opens at the song sounding; «Historial» is just above, scrolling up (as Galaxy's).
    LaunchedEffect(state.currentIndex) {
        if (history.isNotEmpty()) listState.scrollToItem(history.size + 1)
    }
    val reorder = rememberListReorder(
        listState,
        onMove = { from, to ->
            draggedKey = from
            val list = (dragged ?: state.queue).toMutableList()
            val f = list.indexOfFirst { queueKey(it) == from }
            val t = list.indexOfFirst { queueKey(it) == to }
            if (f >= 0 && t >= 0) { list.add(t, list.removeAt(f)); dragged = list }
        },
        onEnd = {
            val moved = dragged
            val k = draggedKey
            draggedKey = null
            val song = moved?.firstOrNull { queueKey(it) == k }
            // It goes where the song in its new place was before the drag.
            val place = song?.let { state.queue.getOrNull(moved.indexOf(it)) }
            if (song == null || place == null || place.index == song.index) dragged = null
            else {
                player.move(song.index, place.index)
                scope.launch { kotlinx.coroutines.delay(2_000); if (dragged === moved) dragged = null }
            }
        },
        // A song moves only among the ones still to play.
        canMoveOver = { key -> upcoming.any { queueKey(it) == key } },
    )
    LaunchedEffect(state.queue) { if (reorder.dragging == null) dragged = null }

    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    if (confirmClear) {
        MaterialDialog(
            icon = "delete",
            title = "Vaciar la cola",
            text = "Se quitarán las canciones que quedan por sonar y el historial; solo se queda la que suena.",
            confirm = "Vaciar",
            danger = true,
            onConfirm = { player.clearUpcoming() },
            onDismiss = { confirmClear = false },
        )
    }

    val body: @Composable androidx.compose.foundation.layout.ColumnScope.(() -> Unit) -> Unit = { close ->
        if (inline == null || inlineTitle) Text("Cola", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, modifier = Modifier.padding(bottom = 12.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeToggle("shuffle", "Aleatorio", on = state.shuffle) { player.setShuffle(!state.shuffle) }
            ModeToggle(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) "repeat_one" else "repeat",
                when (state.repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Repetir la canción"
                    Player.REPEAT_MODE_ALL -> "Repetir todo"
                    else -> "Repetir"
                },
                on = state.repeatMode != Player.REPEAT_MODE_OFF,
            ) { player.cycleRepeat() }
            ModeToggle("all_inclusive", "Reproducción automática", on = settings.continueWithInstantMix) {
                scope.launch { container.settings.update { it.copy(continueWithInstantMix = !it.continueWithInstantMix) } }
            }
        }
        LazyColumn(Modifier.fillMaxWidth().then(if (inline != null) Modifier.weight(1f) else Modifier.heightIn(max = 460.dp)), state = listState) {
            if (history.isNotEmpty()) {
                item(key = "h:title") { QueueHeading("Historial", action = "Borrar", onAction = { player.clearPlayed() }) }
                items(history, key = ::queueKey) { e ->
                    QueueRow(
                        e.song, past = true,
                        onClick = { player.skipTo(e.index) },
                        onMore = { sheetSong = e.song },
                        onRemove = { player.removeAt(e.index) },
                    )
                }
            }
            if (current != null) {
                item(key = queueKey(current)) {
                    QueueRow(current.song, current = true, onClick = close, onMore = { sheetSong = current.song }, onRemove = null)
                }
            }
            item(key = "n:title") {
                QueueHeading(
                    "A continuación",
                    subtitle = state.currentContext?.title?.takeUnless { state.currentContext.isAutoplay }?.let { "De $it" },
                    action = if (upcoming.isNotEmpty()) "Vaciar" else null,
                    onAction = { confirmClear = true },
                )
            }
            if (upcoming.isEmpty()) {
                item(key = "n:empty") {
                    // 3.8.5 (Rubén, 17-dic, the review): a picture and a word, not a loose line.
                    MaterialPaneEmpty("queue_music", "No hay más canciones en la cola", "Añade canciones desde su menú ⋮.", Modifier.fillMaxWidth())
                }
            }
            items(next, key = ::queueKey) { e -> Movable(e, upcoming, reorder, onMore = { sheetSong = e.song }) }
            if (auto.isNotEmpty()) {
                item(key = "a:title") { QueueHeading("Reproducción automática", subtitle = "Canciones parecidas de tu biblioteca") }
                items(auto, key = ::queueKey) { e -> Movable(e, upcoming, reorder, onMore = { sheetSong = e.song }) }
            }
        }
    }
    if (inline != null) androidx.compose.foundation.layout.Column(inline) { body {} } else MaterialSheet(onDismiss) { close -> body(close) }
}

private fun queueKey(e: QueueEntry): String = "q:${e.index}_${e.song.id}"

/** A song still to play: its ☰ moves it among the others; «Subir» and «Bajar» for a screen reader. */
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.Movable(
    e: QueueEntry,
    upcoming: List<QueueEntry>,
    reorder: com.rubengb.kalena.ui.components.ListReorder,
    onMore: () -> Unit,
) {
    val player = LocalAppContainer.current.player
    val scheme = MaterialTheme.colorScheme
    val key = queueKey(e)
    val pos = upcoming.indexOf(e)
    val above = upcoming.getOrNull(pos - 1)
    val below = upcoming.getOrNull(pos + 1)
    // Jorge's video of 9-nov (3.0.8): the row held is not animated (the finger's offset already
    // makes up for its new place); the others slide, without fades (their keys change with their
    // place, a fade made them blink).
    val held = reorder.dragging == key
    Box(
        Modifier.animateItem(
            fadeInSpec = null,
            fadeOutSpec = null,
            placementSpec = if (held) null else com.rubengb.kalena.ui.theme.Expressive.spatial(androidx.compose.ui.unit.IntOffset(1, 1)),
        ).draggedRow(reorder, key)
            // Jorge, 9-nov: a background on the song held, so the others do not show through it.
            .then(if (held) Modifier.clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerHighest) else Modifier),
    ) {
        QueueRow(
            e.song,
            onClick = { player.skipTo(e.index) },
            onMore = onMore,
            onRemove = { player.removeAt(e.index) },
            handle = Modifier.reorderHandle(reorder, key, immediate = true),
            actions = listOfNotNull(
                above?.let { a -> CustomAccessibilityAction("Subir") { player.move(e.index, a.index); true } },
                below?.let { b -> CustomAccessibilityAction("Bajar") { player.move(e.index, b.index); true } },
            ),
        )
    }
}

/** One of the three toggles over the queue: secondary-container when on, as the library's chips. */
@Composable
private fun RowScope.ModeToggle(icon: String, label: String, on: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(if (on) scheme.secondaryContainer else scheme.surfaceContainerHighest)
            .clickable(role = Role.Switch, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = if (on) "Activado" else "Desactivado"
            },
        contentAlignment = Alignment.Center,
    ) {
        MSym(icon, size = 20.dp, fill = on, tint = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
    }
}

@Composable
private fun QueueHeading(title: String, subtitle: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (action != null) TextButton(action, scheme.primary, compact = true, onClick = onAction)
    }
}

/**
 * A song of the queue (the prototype's song row: cover 48 with 8 corners, body-l and body-m).
 * [current]: the one sounding, in secondary-container, with its bars (it cannot be removed);
 * [past]: already played, fainter. Swiped to the left it leaves the queue (an error-container band
 * with a bin says so).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QueueRow(
    song: Song,
    current: Boolean = false,
    past: Boolean = false,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onRemove: (() -> Unit)?,
    handle: Modifier? = null,
    actions: List<CustomAccessibilityAction> = emptyList(),
) {
    val scheme = MaterialTheme.colorScheme
    // 3.8.0: Material 1.5.0 asks confirmValueChange again on every frame while the row goes back
    // (one swipe queued a song dozens of times, Rubén's video of 17-dic): removed once per swipe.
    var removed by remember { androidx.compose.runtime.mutableStateOf(false) }
    lateinit var dismiss: androidx.compose.material3.SwipeToDismissBoxState
    dismiss = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart && !removed) { removed = true; onRemove?.invoke() }
            false
        },
        positionalThreshold = { it * 0.4f },
    )
    androidx.compose.runtime.LaunchedEffect(dismiss) {
        androidx.compose.runtime.snapshotFlow { runCatching { kotlin.math.abs(dismiss.requireOffset()) }.getOrDefault(0f) < 1f }
            .collect { home -> if (home) removed = false }
    }
    SwipeToDismissBox(
        state = dismiss,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = onRemove != null,
        backgroundContent = {
            val shown = runCatching { kotlin.math.abs(dismiss.requireOffset()) }.getOrDefault(0f) > 1f
            if (shown) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(scheme.errorContainer).padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) { MSym("delete", tint = scheme.onErrorContainer) }
            }
        },
    ) {
        val alpha = if (past) 0.6f else 1f
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (current) scheme.secondaryContainer else scheme.surfaceContainerLow)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = if (current) "Volver al reproductor" else "Reproducir",
                    onClick = onClick,
                    onLongClick = onMore,
                    onLongClickLabel = "Más opciones",
                )
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = if (onRemove != null || handle != null) 0.dp else 8.dp)
                .semantics(mergeDescendants = true) {
                    customActions = listOfNotNull(
                        onRemove?.let { r -> CustomAccessibilityAction("Quitar de la cola") { r(); true } },
                    ) + actions
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(48.dp).then(if (past) Modifier.graphicsAlpha(alpha) else Modifier), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.bodyLarge, color = (if (current) scheme.onSecondaryContainer else scheme.onSurface).copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = (if (current) scheme.onSecondaryContainer else scheme.onSurfaceVariant).copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (current) MSym("graphic_eq", size = 24.dp, tint = scheme.onSecondaryContainer)
            if (onRemove != null) IconButton48("close", "Quitar de la cola", onClick = onRemove)
            if (handle != null) Box(handle.size(40.dp).semantics { contentDescription = "Mover ${song.title}" }, contentAlignment = Alignment.Center) {
                MSym("drag_handle", tint = scheme.onSurfaceVariant)
            }
        }
    }
}

private fun Modifier.graphicsAlpha(a: Float): Modifier = this.graphicsLayer { alpha = a }
