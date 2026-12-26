package com.rubengb.kalena.ui.player

import androidx.compose.material.icons.automirrored.rounded.QueueMusic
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
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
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
    move: (from: Int, to: Int) -> Unit = LocalAppContainer.current.player::move,
) {
    val container = LocalAppContainer.current
    val player = container.player
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    if (confirmClear) {
        ConfirmDialog(
            title = "Vaciar la cola",
            message = "Se quitarán las canciones que quedan por sonar y el historial; solo se queda la que suena.",
            confirmLabel = "Vaciar",
            onConfirm = { player.clearUpcoming() },
            onDismiss = { confirmClear = false },
        )
    }

    // Moving a song: the same as Material's (3.16.5, [rememberQueueOrder]).
    val order = rememberQueueOrder(state, move)
    val reform = LocalReform.current
    val reorder = order.reorder
    val history = order.history
    val current = order.current
    val upcoming = order.upcoming
    val next = order.next
    val auto = order.auto
    // The queue of another device (Kalena Connect) is seen from here, not changed.
    val own = !player.isRemote

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                on = settings.continueWithInstantMix,
            ) { scope.launch { container.settings.update { it.copy(continueWithInstantMix = !it.continueWithInstantMix) } } }
        }
        LazyColumn(
            state = order.list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            if (history.isNotEmpty()) {
                item(key = "h:title") {
                    SectionTitle("Historial", action = "Borrar", onAction = { player.clearPlayed() })
                }
                items(history, key = { it.key }) { entry ->
                    QueueRow(entry.entry, past = true, onClick = { order.follow(); player.skipTo(entry.index) }, onMore = { sheetSong = entry.song }, onRemove = if (own) ({ player.removeAt(entry.index) }) else null)
                }
            }
            if (showCurrent && current != null && reform) {
                // Inmersivo, Tablet a pantalla completa (Rubén's reform, 26-oct): a big see-through
                // «Sonando» card on top, «A continuación» under it.
                item(key = current.key) { NowPlayingCard(current.entry, state.isPlaying, onMore = { sheetSong = current.song }) }
            } else if (showCurrent && current != null) {
                item(key = "c:title") { SectionTitle("Sonando") }
                item(key = current.key) {
                    QueueRow(current.entry, playing = true, isPlaying = state.isPlaying, immersive = settings.immersiveMode, onClick = {}, onMore = { sheetSong = current.song }, onRemove = null)
                }
            }
            item(key = "n:title") {
                SectionTitle(
                    "A continuación",
                    subtitle = state.currentContext?.title?.takeUnless { state.currentContext.isAutoplay }?.let { "De $it" },
                    action = if (next.isNotEmpty() || auto.isNotEmpty()) "Vaciar" else null,
                    onAction = { confirmClear = true },
                )
            }
            if (next.isEmpty() && auto.isEmpty()) {
                item(key = "n:empty") {
                    // Galaxy (Jorge, 21-dic): the empty queue as Material's, a picture, a title and what to do.
                    if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) com.rubengb.kalena.ui.components.MessageState(
                        androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic,
                        "No hay más canciones en la cola", "Añade canciones desde su menú ⋮.", null, null,
                        Modifier.fillMaxWidth(), onGlass = true,
                    ) else Text(
                        "No hay más canciones en la cola.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }
            items(order.rows, key = { it?.key ?: AUTO_TITLE }) { entry ->
                if (entry == null) SectionTitle("Reproducción automática", subtitle = "Canciones parecidas de tu biblioteca")
                else MovableRow(entry, reorder, upcoming, move, onClick = { order.follow(); player.skipTo(entry.index) }, onMore = { sheetSong = entry.song }, onRemove = if (own) ({ player.removeAt(entry.index) }) else null, modifier = if (reform) stepAside(reorder, entry, upcoming) else Modifier)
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
    entry: QueueLine,
    rows: List<QueueLine>,
): Modifier {
    if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) return Modifier
    val held = rows.indexOfFirst { it.key == reorder.dragging }
    val gap = if (held < 0) 0 else kotlin.math.abs(rows.indexOf(entry) - held).coerceAtMost(6)
    return Modifier.animateItem(
        // No fades: a row's key carries its place in the queue, so after a move or a removal every
        // row below gets a new key, and a fade made all of them blink.
        fadeInSpec = null,
        fadeOutSpec = null,
        // (The one in the hand is placed by the finger.)
        placementSpec = if (reorder.isLifted(entry.key)) null else androidx.compose.animation.core.spring(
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

/** One of the three round buttons over the queue: light when on, as the lyrics' translate button. */
@Composable
private fun RowScope.ModeButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .weight(1f)
            .height(36.dp)
            .clip(CircleShape)
            .background(if (on) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.14f))
            .clickable(role = Role.Switch, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = if (on) "Activado" else "Desactivado"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) Color.Black else Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** A song still to play: its handle ☰ moves it; «Subir» and «Bajar» for a screen reader. */
@Composable
private fun MovableRow(
    entry: QueueLine,
    reorder: com.rubengb.kalena.ui.components.ListReorder,
    /** The songs still to play, in order (a song moves only among them). */
    upcoming: List<QueueLine>,
    move: (Int, Int) -> Unit,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val key = entry.key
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
    // The others step back a little while one is moved, so it stands out.
    // (Inmersivo: they step aside instead, see stepAside.)
    val others by androidx.compose.animation.core.animateFloatAsState(
        if (reorder.dragging != null && !lifted && !reform) 0.55f else 1f,
        animationSpec = if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) androidx.compose.animation.core.snap()
        else androidx.compose.animation.core.tween(220),
        label = "others",
    )
    QueueRow(
        entry.entry,
        lift = lift,
        lighter = reform,
        modifier = modifier
            .zIndex(if (lift > 0f) 1f else 0f)
            .draggedRow(reorder, key, shadow = 0f)
            .graphicsLayer {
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
        actions = if (onRemove == null) emptyList() else listOfNotNull(
            above?.let { a -> CustomAccessibilityAction("Subir") { move(entry.index, a.index); true } },
            below?.let { b -> CustomAccessibilityAction("Bajar") { move(entry.index, b.index); true } },
        ),
        handle = {
            if (onRemove != null) Icon(
                Icons.Rounded.DragHandle,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(48.dp).reorderHandle(reorder, key, immediate = true).padding(12.dp),
            )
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
private fun QueueRow(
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
) {
    var width by remember { mutableIntStateOf(0) }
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
        androidx.compose.runtime.snapshotFlow { runCatching { abs(dismiss.requireOffset()) }.getOrDefault(0f) < 1f }
            .collect { home -> if (home) removed = false }
    }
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
        val alpha = if (past) 0.5f else 1f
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
                .combinedClickable(onClick = onClick, onLongClick = onMore, onLongClickLabel = "Más opciones")
                .padding(start = 20.dp, end = 4.dp, top = if (playing && immersive) 10.dp else 6.dp, bottom = if (playing && immersive) 10.dp else 6.dp)
                .semantics(mergeDescendants = true) {
                    customActions = listOfNotNull(
                        onRemove?.let { r -> CustomAccessibilityAction("Quitar de la cola") { r(); true } },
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
                Artwork(entry.song.artwork, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = KalenaShapes.art)
            }
            Spacer(Modifier.width(if (playing && immersive) 14.dp else 12.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.song.title, style = if (playing && immersive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.song.artistLine, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f * alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (playing) PlayingIndicator(isPlaying, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp))
            else handle()
        }
    }
}

/**
 * A soft glow of [color] around a card with [card] rounded corners, reaching [reach] out from its
 * edge and fading away; nothing is drawn inside the card, so a see-through card stays clean.
 */
private fun Modifier.outerGlow(color: Color, strength: Float, card: androidx.compose.ui.unit.Dp, reach: androidx.compose.ui.unit.Dp): Modifier = drawBehind {
    if (strength <= 0f || color.alpha == 0f) return@drawBehind
    val out = reach.toPx()
    val step = out / GLOW_RINGS
    for (i in 1..GLOW_RINGS) {
        val d = (i - 0.5f) * step
        val fade = 1f - (i - 1f) / GLOW_RINGS
        drawRoundRect(
            color = color.copy(alpha = 0.28f * strength * fade * fade),
            topLeft = androidx.compose.ui.geometry.Offset(-d, -d),
            size = androidx.compose.ui.geometry.Size(size.width + 2 * d, size.height + 2 * d),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(card.toPx() + d),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = step + 0.5f),
        )
    }
}

private const val GLOW_RINGS = 12
