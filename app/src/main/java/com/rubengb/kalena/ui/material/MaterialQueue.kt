package com.rubengb.kalena.ui.material

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.player.AUTO_TITLE
import com.rubengb.kalena.ui.player.QueueLine
import com.rubengb.kalena.ui.player.rememberQueueOrder
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.roundToInt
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
    move: (from: Int, to: Int) -> Unit = LocalQueueMove.current ?: LocalAppContainer.current.player::move,
) {
    val container = LocalAppContainer.current
    val player = container.player
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    // Each song to come has a handle (☰) that picks it up at once; the others make room as it passes
    // and the player takes the new order when it is let go (3.16.5: [rememberQueueOrder], shared with Galaxy).
    val order = rememberQueueOrder(state, move = move)
    val (history, current, upcoming) = Triple(order.history, order.current, order.upcoming)
    val reorder = order.reorder
    // The queue of another device (Kalena Connect) is seen from here, not changed.
    val own = !player.isRemote
    val removeAt = LocalQueueRemove.current ?: player::removeAt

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
        Box(Modifier.fillMaxWidth().then(if (inline != null) Modifier.weight(1f) else Modifier.heightIn(max = 460.dp))) { QueueSwipes(order.list) { LazyColumn(Modifier.fillMaxWidth(), state = order.list) {
            if (history.isNotEmpty()) {
                item(key = "h:title") { QueueHeading("Historial", action = if (own) "Borrar" else null, onAction = { player.clearPlayed() }) }
                items(history, key = { it.key }) { e ->
                    QueueRow(
                        e.song, past = true,
                        onClick = { order.follow(); player.skipTo(e.index) },
                        onMore = { sheetSong = e.song },
                        onRemove = if (own) ({ order.take(e.key, removeAt) }) else null,
                    )
                }
            }
            if (current != null) {
                item(key = current.key) {
                    QueueRow(current.song, current = true, onClick = close, onMore = { sheetSong = current.song }, onRemove = null)
                }
            }
            item(key = "n:title") {
                QueueHeading(
                    "A continuación",
                    subtitle = state.currentContext?.title?.takeUnless { state.currentContext.isAutoplay }?.let { "De $it" },
                    action = if (own && upcoming.isNotEmpty()) "Vaciar" else null,
                    onAction = { confirmClear = true },
                )
            }
            if (upcoming.isEmpty()) {
                item(key = "n:empty") {
                    // 3.8.5 (Rubén, 17-dic, the review): a picture and a word, not a loose line.
                    MaterialPaneEmpty("queue_music", "No hay más canciones en la cola", "Añade canciones desde su menú ⋮.", Modifier.fillMaxWidth())
                }
            }
            items(order.rows, key = { it?.key ?: AUTO_TITLE }) { e ->
                if (e == null) QueueHeading("Reproducción automática", subtitle = "Canciones parecidas de tu biblioteca", modifier = if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                else Movable(e, order, reorder, own, move, order.follow, onMore = { sheetSong = e.song })
            }
        } }
        }
    }
    if (inline != null) androidx.compose.foundation.layout.Column(inline) { body {} } else MaterialSheet(onDismiss) { close -> body(close) }
}

/** A song still to play: its ☰ moves it among the others; «Subir» and «Bajar» for a screen reader. */
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.Movable(
    e: QueueLine,
    order: com.rubengb.kalena.ui.player.QueueOrder,
    reorder: com.rubengb.kalena.ui.components.ListReorder,
    own: Boolean,
    move: (Int, Int) -> Unit,
    follow: () -> Unit,
    onMore: () -> Unit,
    plain: Boolean = false,
) {
    val player = LocalAppContainer.current.player
    val removeAt = LocalQueueRemove.current ?: player::removeAt
    val key = e.key
    // (Within its part.)
    val (part, pos) = order.part(e)
    val above = part.getOrNull(pos - 1)
    val below = part.getOrNull(pos + 1)
    // Jorge's video of 9-nov (3.0.8): the row held is not animated (the finger's offset already
    // makes up for its new place); the others slide, without fades.
    val held = reorder.isLifted(key)
    Box(
        Modifier.animateItem(
            fadeInSpec = null,
            fadeOutSpec = null,
            placementSpec = if (held || com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) null else com.rubengb.kalena.ui.theme.Expressive.spatial(androidx.compose.ui.unit.IntOffset(1, 1)),
        ).draggedRow(reorder, key, RoundedCornerShape(16.dp))
            // (Held, [HeldSong] is the one read. Last in the chain: before, it made the list lose the row's place.)
            .then(if (held && reorder.drawnApart) Modifier.clearAndSetSemantics { } else Modifier),
    ) {
        QueueRow(
            e.song,
            // (Drawn over the list by [HeldSong], whose card fades as it lands: this one, unseen till then,
            // lit up again after it. Rubén, 27-dic: «al soltar, hace un parpadeo el recuadro».)
            held = held && !reorder.drawnApart,
            plain = plain,
            onClick = { follow(); player.skipTo(e.index) },
            onMore = onMore,
            onRemove = if (own) ({ order.take(e.key, removeAt) }) else null,
            handle = if (own) Modifier.reorderHandle(reorder, key, immediate = true) else null,
            actions = if (!own) emptyList() else listOfNotNull(
                above?.let { a -> CustomAccessibilityAction("Subir") { move(e.index, a.index); true } },
                below?.let { b -> CustomAccessibilityAction("Bajar") { move(e.index, b.index); true } },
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
            .background(if (on) scheme.chosen else scheme.surfaceContainerHighest)
            .clickable(role = Role.Switch, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = if (on) "Activado" else "Desactivado"
            },
        contentAlignment = Alignment.Center,
    ) {
        MSym(icon, size = 20.dp, fill = on, tint = if (on) scheme.onChosen else scheme.onSurfaceVariant)
    }
}

@Composable
private fun QueueHeading(title: String, subtitle: String? = null, action: String? = null, modifier: Modifier = Modifier, onAction: () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
 * with ⊖ says so).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QueueRow(
    song: Song,
    current: Boolean = false,
    past: Boolean = false,
    /** In the hand: a lighter card over the others. */
    held: Boolean = false,
    /** On the player's own ground: no box of its own. */
    plain: Boolean = false,
    /** None: only its picture, that no touch stops at (it is drawn over the one that answers). */
    onClick: (() -> Unit)?,
    onMore: () -> Unit,
    onRemove: (() -> Unit)?,
    handle: Modifier? = null,
    actions: List<CustomAccessibilityAction> = emptyList(),
) {
    val scheme = MaterialTheme.colorScheme
    SwipeAway(onRemove) {
        val alpha = if (past) 0.6f else 1f
        val ground by androidx.compose.animation.animateColorAsState(if (held) scheme.surfaceContainerHighest else if (plain) scheme.surfaceContainerHighest.copy(alpha = 0f) else scheme.surfaceContainerLow, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "queueRow")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (current) scheme.secondaryContainer else ground)
                .then(if (onClick == null) Modifier else Modifier.combinedClickable(
                    role = Role.Button,
                    onClickLabel = if (current) "Volver al reproductor" else "Reproducir",
                    onClick = onClick,
                    onLongClick = onMore,
                    onLongClickLabel = "Más opciones",
                ))
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = if (handle != null) 0.dp else 8.dp)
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
            if (handle != null) Box(handle.size(40.dp).semantics { contentDescription = "Mover ${song.title}" }, contentAlignment = Alignment.Center) {
                MSym("drag_handle", tint = scheme.onSurfaceVariant)
            }
        }
    }
}

/** The song in the hand, over the list and whatever is around it (as in Apple Music it goes wherever the finger does). */
@Composable
internal fun HeldSong(order: com.rubengb.kalena.ui.player.QueueOrder, modifier: Modifier = Modifier) {
    val reorder = order.reorder
    if (!reorder.drawnApart) return
    val e = order.upcoming.firstOrNull { it.key == reorder.lifted } ?: return
    Box(modifier.fillMaxWidth().graphicsLayer {
        translationY = reorder.liftedTop()
        // (Only in the hand: as its card fades away, a shadow showed through it as a stain.)
        shadowElevation = if (reorder.dragging != null) 16f else 0f
        shape = RoundedCornerShape(16.dp)
    }) { QueueRow(e.song, held = reorder.dragging != null || reorder.travelling, plain = true, onClick = null, onMore = {}, onRemove = null, handle = Modifier.reorderHandle(reorder, e.key, immediate = true)) }
}

/** Which row of the queue shows its ⊖: one at a time, none while the list moves. */
internal class OpenSwipe(val scope: kotlinx.coroutines.CoroutineScope?) {
    var row by mutableStateOf<Any?>(null)
    /** The row a finger has now: one at a time. */
    var finger: Any? = null
    /** The ones on their way out: if the queue closes before they are gone, they go then. */
    val leaving = LinkedHashMap<Any, () -> Unit>()
    /** Px of the rows closing now, given back under the last one so that the list does not slide down. */
    var closed by androidx.compose.runtime.mutableFloatStateOf(0f)
}
private val LocalOpenSwipe = androidx.compose.runtime.staticCompositionLocalOf { OpenSwipe(null) }

@Composable
private fun QueueSwipes(list: androidx.compose.foundation.lazy.LazyListState, content: @Composable (OpenSwipe) -> Unit) {
    val scope = rememberCoroutineScope()
    val open = remember { OpenSwipe(scope) }
    androidx.compose.runtime.DisposableEffect(open) { onDispose { open.leaving.values.toList().forEach { it() }; open.leaving.clear() } }
    androidx.compose.runtime.LaunchedEffect(list) { androidx.compose.runtime.snapshotFlow { list.isScrollInProgress }.collect { if (it) open.row = null } }
    androidx.compose.runtime.CompositionLocalProvider(LocalOpenSwipe provides open) { content(open) }
}

private val REMOVE_RED = androidx.compose.ui.graphics.Color(0xFFE5394B)

/**
 * Taking a song out by swiping it to the left (3.16.10, as in Rubén's video of Apple Music): a short
 * swipe leaves a red ⊖ in sight, and a touch on it takes the song out; past half the row the red fills
 * it all and letting go is enough. Then its room closes and the ones below come up.
 */
@Composable
private fun SwipeAway(onRemove: (() -> Unit)?, content: @Composable () -> Unit) {
    if (onRemove == null) { content(); return }
    val scope = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val open = LocalOpenSwipe.current
    val me = remember { Any() }
    val x = remember { androidx.compose.animation.core.Animatable(0f) }
    /** Its height, 1 – 0, as it goes. */
    val room = remember { androidx.compose.animation.core.Animatable(1f) }
    var going by remember { mutableStateOf(false) }
    var width by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var height by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val dp = androidx.compose.ui.platform.LocalDensity.current.density
    val button = 72f * dp
    val remove by androidx.compose.runtime.rememberUpdatedState(onRemove)
    val spring = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 500f)
    fun go() {
        if (going) return
        going = true
        open.row = null
        if (open.finger == me) open.finger = null
        open.leaving[me] = { remove() }
        // (In the list's own scope: with the row scrolled out of sight before the end, the song came back.)
        (open.scope ?: scope).launch {
            val tall = height * 1f
            var given = 0f
            try {
                if (!still) {
                    x.animateTo(-width.toFloat(), androidx.compose.animation.core.tween(180))
                    room.animateTo(0f, androidx.compose.animation.core.tween(220)) { val now = tall * (1f - value); open.closed += now - given; given = now }
                }
                if (open.leaving.remove(me) != null) remove()
                kotlinx.coroutines.delay(150)
            } finally { open.closed -= given }
            // (Not taken out after all, the player elsewhere: it comes back.)
            kotlinx.coroutines.delay(1_350)
            x.snapTo(0f); room.snapTo(1f); going = false
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (open.finger == me) open.finger = null } }
    androidx.compose.runtime.LaunchedEffect(open.row) { if (open.row != me && x.value != 0f && !going) x.animateTo(0f, spring) }
    // Past here, letting go takes it out: it says so with a tick, once each time.
    val far by remember { androidx.compose.runtime.derivedStateOf { width > 0 && -x.value > width * 0.5f } }
    androidx.compose.runtime.LaunchedEffect(far) { if (far && !going) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate) }
    val shown by remember { androidx.compose.runtime.derivedStateOf { x.value < -1f } }
    Box(
        Modifier.fillMaxWidth()
            .layout { m, c -> m.measure(c).let { p -> height = p.height; layout(p.width, (p.height * room.value).roundToInt()) { p.place(0, 0) } } }
            .then(if (room.value < 1f) Modifier.clip(RoundedCornerShape(0.dp)) else Modifier)
            .onSizeChanged { width = it.width }
            .draggable(
                androidx.compose.foundation.gestures.rememberDraggableState { d -> if (!going && open.finger == me) scope.launch { x.snapTo((x.value + d).coerceIn(-width.toFloat(), 0f)) } },
                androidx.compose.foundation.gestures.Orientation.Horizontal,
                enabled = !going,
                onDragStarted = { if (open.finger == null && !going) { open.finger = me; open.row = me } },
                onDragStopped = { v ->
                    if (open.finger == me) { open.finger = null; when {
                        // (Thrown back at the last moment: it stays.)
                        far && v < 150f * dp -> go()
                        -x.value > button * 0.5f && v < 300f * dp || v < -450f * dp && -x.value > button * 0.2f -> x.animateTo(-button, spring)
                        else -> { open.row = null; x.animateTo(0f, spring) }
                    } }
                },
            ),
    ) {
        if (shown) Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            Box(
                Modifier.fillMaxSize().padding(vertical = 4.dp)
                    .layout { m, c ->
                        val w = (-x.value - 8.dp.toPx() * (1f - (-x.value / width.coerceAtLeast(1)))).roundToInt().coerceIn(0, c.maxWidth)
                        val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, c.maxHeight))
                        layout(c.maxWidth, c.maxHeight) { p.place(c.maxWidth - w, 0) }
                    }
                    .clip(RoundedCornerShape(50)).background(REMOVE_RED)
                    .clickable(role = Role.Button, onClickLabel = "Quitar de la cola") { go() }
                    .semantics { contentDescription = "Quitar" },
                contentAlignment = if (far) Alignment.CenterStart else Alignment.Center,
            ) { MSym("do_not_disturb_on", fill = true, size = 24.dp, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.padding(horizontal = if (far) 16.dp else 0.dp).graphicsLayer { alpha = (-x.value / (button * 0.7f)).coerceIn(0f, 1f) }) }
        }
        Box(Modifier.graphicsLayer { translationX = x.value }) {
            content()
            // With its ⊖ out, a touch on the song puts it back, it does not play it.
            if (open.row == me) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { open.row = null } })
        }
    }
}

private fun Modifier.graphicsAlpha(a: Float): Modifier = this.graphicsLayer { alpha = a }

/** While [on], touches here are nobody's (what is on its way in or out). */
internal fun Modifier.deaf(on: Boolean): Modifier = if (!on) this else pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() } }
}

/** What moves a song in place of the player (the tests, with no player behind). */
internal val LocalQueueMove = androidx.compose.runtime.staticCompositionLocalOf<((Int, Int) -> Unit)?> { null }

/** The same for taking one out. */
internal val LocalQueueRemove = androidx.compose.runtime.staticCompositionLocalOf<((Int) -> Unit)?> { null }

/** Where the small cover goes in [MaterialQueuePane], from its top left corner, and its side. */
internal val QUEUE_COVER_AT = 24.dp
internal val QUEUE_COVER_TOP = 8.dp
internal val QUEUE_COVER = 56.dp

/**
 * The queue inside the player (3.16.5; Rubén, 26-dic, with a video of Apple Music's: «la canción que
 * suena arriba con la portada en pequeño, hace una animación de volar hacia arriba»). On top, always,
 * the song sounding, with the room for the player's own cover, which flies there; under it the name of
 * the part of the queue in sight («Historial», «A continuación», «Reproducción automática»), which
 * stays as the songs go by; and the songs, straight on the player's colour.
 */
@Composable
internal fun MaterialQueuePane(
    state: PlayerUiState,
    song: Song,
    modifier: Modifier,
    /** Aleatorio and Repetir are under it, in the player: not here again. */
    modesBelow: Boolean,
    heart: Boolean,
    /** Kalena's greys, for what opens over it. */
    sheets: androidx.compose.material3.ColorScheme,
    onHeld: (Boolean) -> Unit,
    /** A song in the hand or on its way to its place: it is drawn over everything. */
    onLifted: (Boolean) -> Unit = {},
    /** 0–1 as the cover lands: the song beside it is read then, not behind the cover on its way. */
    arrived: () -> Float = { 1f },
    /** Its height with the controls gone, and whether they are away (or on their way). */
    tallest: androidx.compose.ui.unit.Dp,
    /** Its height with the controls there. */
    resting: androidx.compose.ui.unit.Dp,
    /** Where its list is: a drag there is the list's, never the player closing. */
    onList: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    tall: () -> Boolean,
    move: (from: Int, to: Int) -> Unit = LocalQueueMove.current ?: LocalAppContainer.current.player::move,
) {
    val container = LocalAppContainer.current
    val player = container.player
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val order = rememberQueueOrder(state, free = true, move = move)
    val upcoming = order.upcoming
    val reorder = order.reorder
    val own = !player.isRemote
    val removeAt = LocalQueueRemove.current ?: player::removeAt
    val holding = reorder.carried
    androidx.compose.runtime.LaunchedEffect(holding) { onHeld(holding) }
    val lifted = reorder.lifted != null
    androidx.compose.runtime.LaunchedEffect(lifted) { onLifted(lifted) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onHeld(false); onLifted(false) } }
    MaterialTheme(colorScheme = sheets, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
        if (confirmClear) MaterialDialog(
            icon = "delete",
            title = "Vaciar la cola",
            text = "Se quitarán las canciones que quedan por sonar y el historial; solo se queda la que suena.",
            confirm = "Vaciar",
            danger = true,
            onConfirm = { player.clearUpcoming() },
            onDismiss = { confirmClear = false },
        )
    }
    val history = order.history
    // The rows: the history, the heading between it and what comes (only with a history), and the songs to come.
    // (Only Kalena's own left: the name on top says it, the list does not say it again.)
    val rows = remember(order.rows) { if (order.next.isEmpty()) order.rows.filterNotNull() else order.rows }
    val part by remember(order.rows, history) {
        androidx.compose.runtime.derivedStateOf {
            val i = order.list.firstVisibleItemIndex
            val next = if (history.isEmpty()) 0 else history.size + 1
            when {
                i < history.size -> 0
                order.auto.isNotEmpty() && (i >= next + order.next.size || order.next.isEmpty()) -> 2
                else -> 1
            }
        }
    }
    val autoplay: @Composable () -> Unit = {
        IconButton48("all_inclusive", "Reproducción automática", fill = settings.continueWithInstantMix, checked = settings.continueWithInstantMix, tint = if (settings.continueWithInstantMix) scheme.primary else scheme.onSurfaceVariant) {
            scope.launch { container.settings.update { it.copy(continueWithInstantMix = !it.continueWithInstantMix) } }
        }
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = QUEUE_COVER_AT, end = 12.dp, top = QUEUE_COVER_TOP).heightIn(min = QUEUE_COVER).graphicsLayer { alpha = arrived() }, verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Spacer(Modifier.size(QUEUE_COVER))
            androidx.compose.animation.AnimatedContent(
                song, Modifier.weight(1f).padding(start = 14.dp, end = 4.dp), contentKey = { it.id }, label = "suena",
                transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(if (still) 0 else 200, if (still) 0 else 80)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(if (still) 0 else 80)) },
            ) { s ->
                Column {
                    Text(s.title, if (still) Modifier else Modifier.basicMarquee(iterations = 1), overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onSurface, maxLines = 1)
                    Text(s.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (heart) {
                val fav = com.rubengb.kalena.ui.navigation.rememberIsFavorite(song.id, song.isFavorite)
                val toggle = com.rubengb.kalena.ui.navigation.rememberFavoriteToggler()
                IconButton48("favorite", if (fav) "Quitar de Me gusta" else "Me gusta", fill = fav, checked = fav, tint = if (fav) scheme.primary else scheme.onSurfaceVariant) { toggle(song.id, fav) }
            }
        }
        if (!modesBelow) Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeToggle("shuffle", "Aleatorio", on = state.shuffle) { player.setShuffle(!state.shuffle) }
            ModeToggle(if (state.repeatMode == Player.REPEAT_MODE_ONE) "repeat_one" else "repeat", when (state.repeatMode) { Player.REPEAT_MODE_ONE -> "Repetir la canción"; Player.REPEAT_MODE_ALL -> "Repetir todo"; else -> "Repetir" }, on = state.repeatMode != Player.REPEAT_MODE_OFF) { player.cycleRepeat() }
        }
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(when (part) { 0 -> "Historial"; 2 -> "Reproducción automática"; else -> "A continuación" }, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onSurface)
                val under = when (part) { 0 -> null; 2 -> "Canciones parecidas de tu biblioteca"; else -> state.currentContext?.title?.takeUnless { state.currentContext.isAutoplay }?.let { "De $it" } }
                under?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            autoplay()
            if (own && part == 0) TextButton("Borrar", scheme.primary, compact = true) { player.clearPlayed() }
            else if (own && upcoming.isNotEmpty()) TextButton("Vaciar", scheme.primary, compact = true) { confirmClear = true }
        }
        // Let go low down, its place was behind the controls that come back: written over the bar, and then gone
        // (Rubén's video of 27-dic). The list goes up with them until it is whole in sight.
        val above = remember { androidx.compose.runtime.mutableIntStateOf(0) }
        val dropped = remember { arrayOfNulls<Any>(1) }
        val rest = with(androidx.compose.ui.platform.LocalDensity.current) { resting.toPx() }
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
        androidx.compose.runtime.LaunchedEffect(holding) {
            if (holding) { dropped[0] = reorder.dragging; return@LaunchedEffect }
            val key = dropped[0] ?: return@LaunchedEffect
            dropped[0] = null
            var began = 0L; var last = 0L
            while (began == 0L || last - began < 900_000_000L) {
                if (reorder.dragging != null || order.list.isScrollInProgress) break
                androidx.compose.runtime.withFrameNanos { now ->
                    if (began == 0L) { began = now; last = now }
                    val passed = (now - last) / 1e9f; last = now
                    val info = order.list.layoutInfo
                    val row = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return@withFrameNanos
                    val top = (row.offset - info.viewportStartOffset).toFloat()
                    // (Clear of the edge where the songs fade away, unless it is the last.)
                    val over = top + row.size - (rest - above.intValue - if (row.index < info.totalItemsCount - 1) edge else 0f)
                    val by = if (over > 0f) minOf(over, top.coerceAtLeast(0f)) else top.coerceAtMost(0f)
                    if (by != 0f) order.list.dispatchRawDelta(if (still) by else by * (1f - kotlin.math.exp(-passed * 14f)))
                }
            }
        }
        val fade by androidx.compose.animation.core.animateFloatAsState(if (holding) 0f else 1f, androidx.compose.animation.core.tween(if (still) 0 else 160), label = "borde")
        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { above.intValue = (it.parentLayoutCoordinates?.localPositionOf(it, androidx.compose.ui.geometry.Offset.Zero)?.y ?: 0f).roundToInt(); onList(it) }) {
            // With a history, room under the last song for what comes to stay at the top.
            // (All of it from the moment one is held: growing with the list, a frame late, the songs slid down.)
            val high = (if (holding || tall()) tallest else resting) - (QUEUE_COVER_TOP + QUEUE_COVER + 64.dp) - (if (modesBelow) 0.dp else 56.dp)
            val texts = with(androidx.compose.ui.platform.LocalDensity.current) { 44.sp.toDp() }
            val rowHigh = maxOf(48.dp, texts) + 16.dp
            val filler = when {
                history.isEmpty() -> 0.dp
                upcoming.isEmpty() -> high - 220.dp
                else -> high - rowHigh * upcoming.size - (if (order.auto.isEmpty() || order.next.isEmpty()) 0.dp else 52.dp)
            }
            QueueSwipes(order.list) { swipes -> LazyColumn(
                Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    // The songs fade away under the heading and over the player's bar.
                    val h = 20.dp.toPx()
                    val list = order.list
                    val dim = { on: Boolean -> androidx.compose.ui.graphics.Color.Black.copy(alpha = if (on) 1f - fade else 1f) }
                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - fade * (list.firstVisibleItemScrollOffset / h).coerceIn(0f, 1f)), androidx.compose.ui.graphics.Color.Black), 0f, h), size = size.copy(height = h), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Black, dim(list.canScrollForward)), size.height - 2 * h, size.height), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 2 * h), size = size.copy(height = 2 * h), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                }.padding(horizontal = 16.dp),
                state = order.list,
            ) {
                items(history, key = { it.key }) { e ->
                    QueueRow(e.song, past = true, plain = true, onClick = { order.follow(); player.skipTo(e.index) }, onMore = { sheetSong = e.song }, onRemove = if (own) ({ order.take(e.key, removeAt) }) else null)
                }
                if (history.isNotEmpty()) item(key = "n:title") {
                    if (order.next.isEmpty() && order.auto.isNotEmpty()) QueueHeading("Reproducción automática", subtitle = "Canciones parecidas de tu biblioteca")
                    else QueueHeading("A continuación", subtitle = state.currentContext?.title?.takeUnless { state.currentContext.isAutoplay }?.let { "De $it" })
                }
                if (upcoming.isEmpty()) item(key = "n:empty") {
                    MaterialPaneEmpty("queue_music", "No hay más canciones en la cola", "Añade canciones desde su menú ⋮.", Modifier.fillMaxWidth())
                }
                items(rows, key = { it?.key ?: AUTO_TITLE }) { e ->
                    if (e == null) QueueHeading("Reproducción automática", subtitle = "Canciones parecidas de tu biblioteca", modifier = if (still) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                    else Movable(e, order, reorder, own, move, order.follow, onMore = { sheetSong = e.song }, plain = true)
                }
                if (history.isNotEmpty()) item(key = "z") {
                    androidx.compose.foundation.layout.Spacer(Modifier.fillMaxWidth().layout { m, c -> val h = (filler.toPx() + swipes.closed).roundToInt().coerceAtLeast(0); m.measure(c.copy(minHeight = 0)); layout(c.maxWidth, h) {} })
                }
            } }
            HeldSong(order, Modifier.padding(horizontal = 16.dp))
        }
    }
}
