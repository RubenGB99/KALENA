package com.rubengb.kalena.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.components.PlayingIndicator
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.rememberListReorder
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import com.rubengb.kalena.ui.theme.ImmersiveShapes
import com.rubengb.kalena.ui.theme.KalenaShapes
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The play queue, in the order it plays (shuffled too). Rubén's note of 19-oct, point 6 (Apple
 * Music as a guide, in Kalena's look): on top, shuffle, repeat and «Reproducción automática» as
 * three round buttons; then what already played («Historial», above, with «Borrar»), and «A
 * continuación» with where it plays from. Each song moves by its handle ☰ (also while shuffling:
 * then only the shuffled order changes) and goes away swiped to the left. A tap plays it; a long
 * press opens its options. [showCurrent]: the song playing as a row too (the tablet's side panel,
 * with no header above the queue).
 */
@Composable
fun QueuePanel(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    showCurrent: Boolean = false,
    /** Inmersivo: from the panel's edge to the pills, covers and headings (so they sit 32 dp from the screen's). */
    sideInset: androidx.compose.ui.unit.Dp = 20.dp,
) {
    val container = LocalAppContainer.current
    val connection = container.player
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val actions = remember(connection) {
        object : QueueActions {
            override fun move(from: Int, to: Int) = connection.move(from, to)
            override fun skipTo(index: Int) = connection.skipTo(index)
            override fun removeAt(index: Int) = connection.removeAt(index)
            override fun clearPlayed() = connection.clearPlayed()
            override fun clearUpcoming() = connection.clearUpcoming()
            override fun setShuffle(on: Boolean) = connection.setShuffle(on)
            override fun cycleRepeat() = connection.cycleRepeat()
            override fun setContinuous(on: Boolean) = connection.setContinuous(on)
        }
    }
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    QueueList(state, actions, settings.continueWithInstantMix, settings.immersiveMode, { sheetSong = it }, modifier, contentPadding, showCurrent, sideInset)
}

/** What the queue asks of the player (the real one in the app; a stand-in when testing). */
internal interface QueueActions {
    fun move(from: Int, to: Int)
    fun skipTo(index: Int)
    fun removeAt(index: Int)
    fun clearPlayed()
    fun clearUpcoming()
    fun setShuffle(on: Boolean)
    fun cycleRepeat()
    fun setContinuous(on: Boolean)
}

/** [QueuePanel] without the app around it: the player through [player], a song's options through [onOptions]. */
@Composable
internal fun QueueList(
    state: PlayerUiState,
    player: QueueActions,
    continuous: Boolean,
    immersiveMode: Boolean,
    onOptions: (Song) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    showCurrent: Boolean = false,
    sideInset: androidx.compose.ui.unit.Dp = 20.dp,
) {
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        ConfirmDialog(
            title = "Vaciar la cola",
            message = "Se quitarán todas las canciones que quedan por sonar.",
            confirmLabel = "Vaciar",
            onConfirm = { player.clearUpcoming() },
            onDismiss = { confirmClear = false },
        )
    }

    // While a song is dragged the list is moved here; the player gets one move on letting go.
    var dragged by remember { mutableStateOf<List<QueueEntry>?>(null) }
    var draggedKey by remember { mutableStateOf<Any?>(null) }
    val queue = dragged ?: state.queue
    val reform = LocalReform.current
    val currentPos = queue.indexOfFirst { it.index == state.currentIndex }
    val history = if (currentPos > 0) queue.subList(0, currentPos) else emptyList()
    val current = queue.getOrNull(currentPos)
    val upcoming = if (currentPos >= 0) queue.drop(currentPos + 1) else queue
    val next = upcoming.filter { it.context?.isAutoplay != true }
    val auto = upcoming.filter { it.context?.isAutoplay == true }

    val listState = rememberLazyListState()
    // Opens at «A continuación»; «Historial» is just above, scrolling up.
    LaunchedEffect(state.currentIndex) {
        if (history.isNotEmpty()) listState.scrollToItem(history.size + 1)
    }
    val reorder = rememberListReorder(
        listState,
        onMove = { from, to ->
            draggedKey = from
            val list = (dragged ?: state.queue).toMutableList()
            val f = list.indexOfFirst { rowKey(it) == from }
            val t = list.indexOfFirst { rowKey(it) == to }
            if (f >= 0 && t >= 0) {
                list.add(t, list.removeAt(f))
                dragged = list
            }
        },
        onEnd = {
            val moved = dragged
            val key = draggedKey
            draggedKey = null
            // The song dragged goes where the one in its new place was before the drag.
            val song = moved?.firstOrNull { rowKey(it) == key }
            val place = song?.let { state.queue.getOrNull(moved.indexOf(it)) }
            if (song == null || place == null || place.index == song.index) dragged = null
            else {
                player.move(song.index, place.index)
                // If the player does not take it (the queue does not change), the list shows it as it is.
                scope.launch {
                    kotlinx.coroutines.delay(MOVE_WAIT_MS)
                    if (dragged === moved) dragged = null
                }
            }
        },
        canMoveOver = { key -> upcoming.any { rowKey(it) == key } },
    )
    reorder.calm = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    // The queue the player has now replaces the moved one, once no song is held.
    LaunchedEffect(state.queue) { if (reorder.dragging == null) dragged = null }

    // Inmersivo (reform of 27-oct, §7): as Music's queue, measured (ImmersiveShapes).
    val inset = if (reform) sideInset else 20.dp
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (reform) ImmersiveShapes.QUEUE_PILL_GAP else 10.dp),
        ) {
            ModeButton(
                Icons.Rounded.Shuffle,
                "Aleatorio",
                on = state.shuffle,
            ) { player.setShuffle(!state.shuffle) }
            ModeButton(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                when (state.repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Repetir la canción"
                    Player.REPEAT_MODE_ALL -> "Repetir todo"
                    else -> "Repetir"
                },
                on = state.repeatMode != Player.REPEAT_MODE_OFF,
            ) { player.cycleRepeat() }
            ModeButton(
                Icons.Rounded.AllInclusive,
                "Reproducción automática",
                on = continuous,
            ) { player.setContinuous(!continuous) }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            if (history.isNotEmpty()) {
                item(key = "h:title") {
                    SectionTitle("Historial", inset = inset, action = "Borrar", onAction = { player.clearPlayed() })
                }
                items(history, key = ::rowKey) { entry ->
                    QueueRow(entry, past = true, inset = inset, onClick = { player.skipTo(entry.index) }, onMore = { onOptions(entry.song) }, onRemove = { player.removeAt(entry.index) })
                }
            }
            if (showCurrent && current != null && reform) {
                // Inmersivo, Tablet a pantalla completa (Rubén's reform, 26-oct): a big see-through
                // «Sonando» card on top, «A continuación» under it.
                item(key = rowKey(current)) { NowPlayingCard(current, state.isPlaying, onMore = { onOptions(current.song) }) }
            } else if (showCurrent && current != null) {
                item(key = "c:title") { SectionTitle("Sonando", inset = inset) }
                item(key = rowKey(current)) {
                    QueueRow(current, playing = true, inset = inset, isPlaying = state.isPlaying, immersive = immersiveMode, onClick = {}, onMore = { onOptions(current.song) }, onRemove = null)
                }
            }
            item(key = "n:title") {
                val from = state.currentContext?.title?.takeUnless { state.currentContext.isAutoplay }
                SectionTitle(
                    "A continuación",
                    inset = inset,
                    // Inmersivo: on the same line, «A continuación · De «…»» (reform, §7).
                    subtitle = from?.let { if (reform) "De «$it»" else "De $it" },
                    action = if (next.isNotEmpty() || auto.isNotEmpty()) "Vaciar" else null,
                    onAction = { confirmClear = true },
                )
            }
            if (next.isEmpty() && auto.isEmpty()) {
                item(key = "n:empty") {
                    Text(
                        "No hay más canciones en la cola.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = inset, vertical = 8.dp),
                    )
                }
            }
            items(next, key = ::rowKey) { entry ->
                MovableRow(entry, reorder, upcoming, player::move, inset = inset, onClick = { player.skipTo(entry.index) }, onMore = { onOptions(entry.song) }, onRemove = { player.removeAt(entry.index) }, modifier = if (reform) stepAside(reorder, entry, next) else Modifier)
            }
            if (auto.isNotEmpty()) {
                item(key = "a:title") {
                    if (reform) {
                        // As Music's «∞ AutoPlay · Similar music will keep playing».
                        SectionTitle("Reproducción automática", inset = inset, icon = Icons.Rounded.AllInclusive, note = "Seguirá sonando música parecida de tu biblioteca")
                    } else {
                        SectionTitle("Reproducción automática", subtitle = "Canciones parecidas de tu biblioteca")
                    }
                }
                items(auto, key = ::rowKey) { entry ->
                    MovableRow(entry, reorder, upcoming, player::move, inset = inset, autoplay = reform, onClick = { player.skipTo(entry.index) }, onMore = { onOptions(entry.song) }, onRemove = { player.removeAt(entry.index) }, modifier = if (reform) stepAside(reorder, entry, auto) else Modifier)
                }
            }
        }
    }
}

/**
 * Inmersivo (Rubén's reform, 26-oct): while a song is moved, the others step aside to make room
 * with a small bounce, one after the other (the nearer the moved one, the sooner they settle).
 */
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.stepAside(
    reorder: com.rubengb.kalena.ui.components.ListReorder,
    entry: QueueEntry,
    rows: List<QueueEntry>,
): Modifier {
    if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) return Modifier
    // The row held (or gliding into its place) follows the finger alone: animating its place too
    // made it fall back a row each time it passed one and catch up after (Rubén, 27-oct).
    val key = rowKey(entry)
    if (key == reorder.dragging || key == reorder.settling) return Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
    val held = rows.indexOfFirst { rowKey(it) == reorder.dragging }
    val gap = if (held < 0) 0 else kotlin.math.abs(rows.indexOf(entry) - held).coerceAtMost(6)
    return Modifier.animateItem(
        // No fades: a row's key carries its place in the queue, so after a move or a removal every
        // row below gets a new key, and a fade made all of them blink.
        fadeInSpec = null,
        fadeOutSpec = null,
        placementSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.8f,
            // Staggered: a little softer for each row further from the one held.
            stiffness = 520f - 50f * gap,
            visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1),
        ),
    )
}

/** Inmersivo, Tablet a pantalla completa: the song playing as a big see-through card over the queue. */
@Composable
private fun NowPlayingCard(entry: QueueEntry, isPlaying: Boolean, onMore: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text("Sonando", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.12f))
                .combinedClickable(onClick = {}, onLongClick = onMore, onLongClickLabel = "Más opciones")
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(entry.song.artwork, contentDescription = null, modifier = Modifier.size(88.dp), size = ArtSize.MEDIUM, shape = KalenaShapes.art)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.song.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(entry.song.artistLine, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayingIndicator(isPlaying, color = Color.White, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}

/** How long a move may take to come back from the player before the list shows the queue as it is. */
private const val MOVE_WAIT_MS = 2_000L

private fun rowKey(entry: QueueEntry): String = entry.key

/** One of the three round buttons over the queue: light when on, as the lyrics' translate button. */
@Composable
internal fun RowScope.ModeButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val reform = LocalReform.current
    // Inmersivo: Music's glass pills, the light of being on fading in and out.
    val glass by androidx.compose.animation.animateColorAsState(
        when {
            !reform -> if (on) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.14f)
            on -> Color.White.copy(alpha = ImmersiveShapes.QUEUE_PILL_ON)
            else -> Color.White.copy(alpha = ImmersiveShapes.QUEUE_PILL_OFF)
        },
        androidx.compose.animation.core.tween(if (reform) ImmersiveMotion.OUTPUT_NAME_MS else 0),
        label = "pill",
    )
    val tint by androidx.compose.animation.animateColorAsState(
        when {
            !on -> Color.White
            reform -> Color.Black.copy(alpha = ImmersiveShapes.QUEUE_PILL_ON_ICON)
            else -> Color.Black
        },
        androidx.compose.animation.core.tween(if (reform) ImmersiveMotion.OUTPUT_NAME_MS else 0),
        label = "pillIcon",
    )
    Box(
        Modifier
            .weight(1f)
            .height(if (reform) ImmersiveShapes.QUEUE_PILL_HEIGHT else 36.dp)
            .clip(CircleShape)
            .background(glass)
            .clickable(role = Role.Switch, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = if (on) "Activado" else "Desactivado"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(if (reform) ImmersiveShapes.QUEUE_PILL_ICON else 20.dp))
    }
}

@Composable
internal fun SectionTitle(
    title: String,
    inset: androidx.compose.ui.unit.Dp = 20.dp,
    subtitle: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    /** Inmersivo: an icon before the title, and a line under it (Music's «∞ AutoPlay»). */
    icon: ImageVector? = null,
    note: String? = null,
) {
    val reform = LocalReform.current
    val heading = MaterialTheme.typography.titleMedium.let { if (reform) it.copy(fontSize = ImmersiveShapes.QUEUE_HEADING_SIZE, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else it }
    Row(Modifier.fillMaxWidth().padding(start = inset, end = 8.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (reform) {
                // «A continuación · De «…»» on one line: the heading white, where it plays from fainter.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    icon?.let { Icon(it, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp).padding(end = 4.dp)) }
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            append(title)
                            subtitle?.let {
                                withStyle(androidx.compose.ui.text.SpanStyle(color = Color.White.copy(alpha = ImmersiveShapes.QUEUE_ACTION_ALPHA), fontWeight = androidx.compose.ui.text.font.FontWeight.Normal)) { append(" · $it") }
                            }
                        },
                        style = heading,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                note?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = ImmersiveShapes.QUEUE_ARTIST_SIZE), color = Color.White.copy(alpha = ImmersiveShapes.QUEUE_NOTE_ALPHA), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Text(title, style = heading, color = Color.White)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (action != null) {
            Text(
                action,
                style = if (reform) heading.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal) else MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = if (reform) ImmersiveShapes.QUEUE_ACTION_ALPHA else 0.7f),
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** A song still to play: its handle ☰ moves it; «Subir» and «Bajar» for a screen reader. */
@Composable
private fun MovableRow(
    entry: QueueEntry,
    reorder: com.rubengb.kalena.ui.components.ListReorder,
    /** The songs still to play, in order (a song moves only among them). */
    upcoming: List<QueueEntry>,
    move: (Int, Int) -> Unit,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    inset: androidx.compose.ui.unit.Dp = 20.dp,
    /** Inmersivo: brought by autoplay, so fainter. */
    autoplay: Boolean = false,
) {
    val key = rowKey(entry)
    val reform = LocalReform.current
    val pos = upcoming.indexOf(entry)
    val above = upcoming.getOrNull(pos - 1)
    val below = upcoming.getOrNull(pos + 1)
    // Picked up: a rounded card lifted over the others (Rubén, 20-oct: the bare shadow of the
    // whole-width row looked like a window cut off at its edges).
    val lifted = reorder.dragging == key
    // Lifted and set down softly, without an exaggerated bounce (at once with «Reducir movimiento»).
    val calm = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val lift by androidx.compose.animation.core.animateFloatAsState(
        if (lifted) 1f else 0f,
        animationSpec = if (calm) androidx.compose.animation.core.snap()
        else androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "lift",
    )
    // Let go, it glides into its place from where the finger left it: ListReorder keeps its offset
    // until it is there (reorder.offsetOf), so nothing is lost on the way.
    val settling = reorder.settling == key
    // The others step back a little while one is moved, so it stands out.
    // (Inmersivo: they step aside instead, see stepAside.)
    val others by androidx.compose.animation.core.animateFloatAsState(
        if (reorder.dragging != null && !lifted && !reform) 0.55f else 1f,
        animationSpec = if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) androidx.compose.animation.core.snap()
        else androidx.compose.animation.core.tween(220),
        label = "others",
    )
    QueueRow(
        entry,
        lift = lift,
        lighter = reform,
        inset = inset,
        autoplay = autoplay,
        // Inmersivo: held, the row moves too (as with its handle); held and let go, its options.
        hold = if (reform) Modifier.reorderHandle(reorder, key, onHold = onMore) else null,
        modifier = modifier
            .zIndex(if (lifted || settling || lift > 0f) 1f else 0f)
            .graphicsLayer {
                translationY = reorder.offsetOf(key)
                // Inmersivo: lifted a little more (≈ 1.06) and lighter. No shadow: the row's is as
                // wide as the row, not the card (set in from the edges), and it flashed as lines
                // at the card's edges (Rubén, 26-oct); the glow of its colour stands for it.
                val scale = 1f + (if (reform) 0.06f else 0.04f) * lift
                scaleX = scale
                scaleY = scale
                alpha = others
            },
        onClick = onClick,
        onMore = onMore,
        onRemove = onRemove,
        actions = listOfNotNull(
            above?.let { a -> CustomAccessibilityAction("Subir") { move(entry.index, a.index); true } },
            below?.let { b -> CustomAccessibilityAction("Bajar") { move(entry.index, b.index); true } },
        ),
        handle = {
            if (reform) {
                // Music's handle: three thin lines (measured), in a 48 dp touch area.
                Box(Modifier.size(48.dp).reorderHandle(reorder, key, immediate = true).drawBehind { drawHandle() })
            } else {
                Icon(
                    Icons.Rounded.DragHandle,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.size(48.dp).reorderHandle(reorder, key, immediate = true).padding(12.dp),
                )
            }
        },
    )
}

/** The lifted card's glass, dark like the player behind it. */
private val GlassBase = Color(0xFF26262C)

/**
 * A song of the queue: cover, title and artist; swiped to the left it leaves the queue (a red
 * band with a bin says so). [past]: already played, fainter. [playing]: the one playing, with its
 * bars, which cannot be removed.
 */
@Composable
internal fun QueueRow(
    entry: QueueEntry,
    modifier: Modifier = Modifier,
    past: Boolean = false,
    playing: Boolean = false,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onRemove: (() -> Unit)?,
    actions: List<CustomAccessibilityAction> = emptyList(),
    handle: @Composable () -> Unit = {},
    /** 0–1 while it is picked up to be moved: a rounded glass card glowing with its cover's colour. */
    lift: Float = 0f,
    /** Inmersivo: the song playing without a box, its cover glowing (other styles keep theirs). */
    immersive: Boolean = false,
    /** Inmersivo's reform: the lifted card lighter. */
    lighter: Boolean = false,
    /** Inmersivo: from the panel's edge to the cover. */
    inset: androidx.compose.ui.unit.Dp = 20.dp,
    /** Inmersivo: brought by autoplay, so fainter (Music's 43 %). */
    autoplay: Boolean = false,
    /** Holding the row moves it ([onMore] when let go without moving): no long press of its own. */
    hold: Modifier? = null,
) {
    val reform = LocalReform.current
    var width by remember { mutableIntStateOf(0) }
    val dismiss = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onRemove?.invoke()
            false
        },
        positionalThreshold = { it * 0.4f },
    )
    SwipeToDismissBox(
        state = dismiss,
        modifier = modifier.onSizeChanged { width = it.width },
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = onRemove != null,
        backgroundContent = {
            val shown = runCatching { abs(dismiss.requireOffset()) }.getOrDefault(0f) > 1f
            if (shown) {
                Box(
                    Modifier.fillMaxSize().background(Color(0xFFE5394B)).padding(horizontal = 24.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color.White) }
            }
        },
    ) {
        val alpha = when {
            past -> 0.5f
            autoplay -> ImmersiveShapes.QUEUE_AUTOPLAY_ALPHA
            else -> 1f
        }
        // Inmersivo: the handle's touch area reaches the panel's edge (its lines sit ≈ 36 dp from the screen's).
        val endPad = if (reform) (inset - (48.dp - ImmersiveShapes.HANDLE_WIDTH) / 2).coerceAtLeast(0.dp) else 4.dp
        val vPad = if (reform && !playing) ImmersiveShapes.QUEUE_ROW_PAD else 6.dp
        val card = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
        // The colour of its cover: the lifted card glows with it.
        val tint = if (lift > 0f) com.rubengb.kalena.ui.theme.rememberArtworkColors(entry.song.artwork).vibrant else Color.Transparent
        val boxed = playing && !immersive
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    // The glow of its colour only around the card: a shadow under it showed through
                    // the see-through card as straight bars across it (Rubén, 21-oct).
                    if (lift > 0f) Modifier
                        .padding(horizontal = 10.dp * lift.coerceIn(0f, 1f))
                        .outerGlow(tint, lift.coerceIn(0f, 1f), card = 18.dp, reach = 16.dp)
                        .clip(card)
                        // Almost solid glass under its colour: the rows it passes over no longer
                        // show through it (Rubén, 26-oct).
                        .background(GlassBase.copy(alpha = 0.92f * lift.coerceIn(0f, 1f)))
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(tint.copy(alpha = 0.55f * lift.coerceIn(0f, 1f)), Color.White.copy(alpha = (if (lighter) 0.3f else 0.16f) * lift.coerceIn(0f, 1f))),
                            ),
                        )
                        .border(
                            1.dp,
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.6f * lift.coerceIn(0f, 1f)), Color.White.copy(alpha = 0.08f * lift.coerceIn(0f, 1f))),
                            ),
                            card,
                        )
                    // A touch lights the row with the card's rounded shape, not a box with straight edges.
                    else if (boxed) Modifier else Modifier.clip(card),
                )
                .background(if (boxed) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                .then(hold ?: Modifier)
                .combinedClickable(onClick = onClick, onLongClick = if (hold == null) onMore else null, onLongClickLabel = if (hold == null) "Más opciones" else null)
                .padding(start = inset, end = endPad, top = if (playing && immersive) 10.dp else vPad, bottom = if (playing && immersive) 10.dp else vPad)
                .semantics(mergeDescendants = true) {
                    customActions = listOfNotNull(
                        onRemove?.let { r -> CustomAccessibilityAction("Quitar de la cola") { r(); true } },
                        hold?.let { CustomAccessibilityAction("Más opciones") { onMore(); true } },
                    ) + actions
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (playing && immersive) {
                // The song playing (option B, Rubén 20-oct): no box; its cover a little bigger,
                // lifted by a soft glow of its own colour, and its title a little bigger.
                val glow = com.rubengb.kalena.ui.theme.rememberArtworkColors(entry.song.artwork).vibrant
                Artwork(
                    entry.song.artwork,
                    contentDescription = null,
                    modifier = Modifier
                        .size(58.dp)
                        .shadow(14.dp, KalenaShapes.art, clip = false, ambientColor = glow, spotColor = glow),
                    size = ArtSize.SMALL,
                    shape = KalenaShapes.art,
                )
            } else {
                Artwork(
                    entry.song.artwork,
                    contentDescription = null,
                    modifier = Modifier.size(if (reform) ImmersiveShapes.QUEUE_ART else 48.dp).graphicsLayer { this.alpha = if (autoplay) ImmersiveShapes.QUEUE_AUTOPLAY_ALPHA else 1f },
                    size = ArtSize.SMALL,
                    shape = KalenaShapes.art,
                )
            }
            Spacer(Modifier.width(if (playing && immersive) 14.dp else if (reform) ImmersiveShapes.QUEUE_TEXT_GAP else 12.dp))
            Column(Modifier.weight(1f)) {
                val titleStyle = if (playing && immersive) MaterialTheme.typography.titleMedium
                else if (reform) MaterialTheme.typography.bodyLarge.copy(fontSize = ImmersiveShapes.QUEUE_TITLE_SIZE)
                else MaterialTheme.typography.bodyLarge
                val artistStyle = if (reform && !playing) MaterialTheme.typography.bodySmall.copy(fontSize = ImmersiveShapes.QUEUE_ARTIST_SIZE) else MaterialTheme.typography.bodySmall
                Text(entry.song.title, style = titleStyle, color = Color.White.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.song.artistLine, style = artistStyle, color = Color.White.copy(alpha = (if (reform) ImmersiveShapes.QUEUE_ARTIST_ALPHA else 0.65f) * alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (playing) PlayingIndicator(isPlaying, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp))
            else handle()
        }
    }
}

/**
 * A soft glow of [color] around a card with [card] rounded corners, reaching [reach] out from its
 * edge and fading away; nothing is drawn inside the card, so a see-through card stays clean.
 *
 * One blur, not rings: the 12 rings drawn before left a fine line wherever two met, every 1.3 dp
 * (Rubén, 27-oct: «que no aparezcan líneas» moving a song). Android 9+ blurs while drawing; before,
 * there is no glow (the card keeps its border).
 */
private fun Modifier.outerGlow(color: Color, strength: Float, card: androidx.compose.ui.unit.Dp, reach: androidx.compose.ui.unit.Dp): Modifier = drawWithCache {
    val radius = card.toPx()
    val outline = androidx.compose.ui.graphics.Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(radius)))
    }
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = android.graphics.BlurMaskFilter(reach.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    onDrawBehind {
        if (strength <= 0f || color.alpha == 0f || android.os.Build.VERSION.SDK_INT < 28) return@onDrawBehind
        paint.color = color.copy(alpha = color.alpha * GLOW_ALPHA * strength).toArgb()
        clipPath(outline, androidx.compose.ui.graphics.ClipOp.Difference) {
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radius, radius, paint) }
        }
    }
}

/** The glow's colour at the card's edge is about half this (the blur fades it out from there). */
private const val GLOW_ALPHA = 0.55f

/** Music's handle: three lines, centred in the area drawn (ImmersiveShapes, measured). */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHandle() {
    val w = ImmersiveShapes.HANDLE_WIDTH.toPx()
    val line = ImmersiveShapes.HANDLE_LINE.toPx()
    val gap = ImmersiveShapes.HANDLE_GAP.toPx()
    val left = (size.width - w) / 2
    for (i in -1..1) {
        val y = size.height / 2 + i * gap
        drawLine(
            Color.White.copy(alpha = ImmersiveShapes.HANDLE_ALPHA),
            androidx.compose.ui.geometry.Offset(left, y),
            androidx.compose.ui.geometry.Offset(left + w, y),
            strokeWidth = line,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}
