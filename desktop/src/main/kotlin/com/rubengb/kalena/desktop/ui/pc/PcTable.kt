package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.ui.Cover
import com.rubengb.kalena.desktop.ui.DragOrder
import com.rubengb.kalena.desktop.ui.KeyScroll
import com.rubengb.kalena.desktop.ui.ListScrollbar
import com.rubengb.kalena.desktop.ui.dragToOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The columns of a list of songs; the click on a head orders by it, the next one the other way round. */
enum class Col(val label: String, val downFirst: Boolean = false) {
    TITLE("Título"), ARTIST("Artista"), ALBUM("Álbum"), ADDED("Añadida", true), PLAYS("Reproducciones", true), LENGTH("Duración")
}

data class Order(val col: Col, val down: Boolean) {
    override fun toString() = col.name + if (down) "-" else "+"

    companion object {
        fun of(s: String): Order? = Col.entries.firstOrNull { it.name == s.dropLast(1) }?.let { Order(it, s.endsWith("-")) }
    }
}

private val es: Locale = Locale.forLanguageTag("es-ES")

/** [songs] in [order] (null: as they come), as a person orders names: capitals and accents not apart. */
internal fun ordered(songs: List<Song>, order: Order?): List<Song> {
    if (order == null) return songs
    val collator = Collator.getInstance(es).apply { strength = Collator.PRIMARY }
    fun by(text: (Song) -> String): Comparator<Song> {
        // Each name's key once: comparing keys is much faster than names in a list of thousands.
        val keys = HashMap<String, java.text.CollationKey>()
        fun k(s: Song) = text(s).let { t -> keys.getOrPut(t) { collator.getCollationKey(t) } }
        return Comparator { a, b -> k(a).compareTo(k(b)) }
    }
    val byAlbum = compareBy<Song>({ it.disc ?: 0 }, { it.track ?: 0 })
    val c: Comparator<Song> = when (order.col) {
        Col.TITLE -> by { it.title }
        Col.ARTIST -> by { it.artistLine }.thenComparing(by { it.album.orEmpty() }).then(byAlbum)
        Col.ALBUM -> by { it.album.orEmpty() }.then(byAlbum)
        Col.ADDED -> compareBy { it.added.orEmpty() }
        Col.PLAYS -> compareBy { it.plays }
        Col.LENGTH -> compareBy { it.durationMs }
    }
    // The other way round only what the column says: an album goes on from its first song to its last.
    return when {
        !order.down -> songs.sortedWith(c)
        order.col == Col.ARTIST -> songs.sortedWith(by { it.artistLine }.reversed().thenComparing(by { it.album.orEmpty() }).then(byAlbum))
        order.col == Col.ALBUM -> songs.sortedWith(by { it.album.orEmpty() }.reversed().then(byAlbum))
        else -> songs.sortedWith(c.reversed())
    }
}

internal fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(es)

/** The songs that have every word of [words] in the title, the artists or the album. */
internal fun filtered(songs: List<Song>, words: String): List<Song> = matching(songs, words) { "${it.title} ${it.artistLine} ${it.album.orEmpty()}" }

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", es)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", es)

/** «Hoy», «Ayer», «26 dic», «4 oct 2025». */
internal fun dayText(iso: String?, today: LocalDate = LocalDate.now()): String {
    val d = iso?.let { runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull() ?: runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return ""
    return when (ChronoUnit.DAYS.between(d, today)) {
        0L -> "Hoy"
        1L -> "Ayer"
        else -> (if (d.year == today.year || ChronoUnit.DAYS.between(d, today) in 0..180) dayMonth else dayMonthYear).format(d).replace(".", "")
    }
}

internal fun countText(n: Int) = if (n == 1) "1 canción" else "${"%,d".format(es, n)} canciones"

/**
 * A list of songs in columns, as a PC's: a click chooses one, Ctrl adds and Mayús takes all in
 * between, double click plays, the right button opens the menu and the heads order it. [own]: the
 * songs have an order of their own (an album, a playlist) to go back to on the third click.
 */
@Composable
internal fun PcTable(
    app: AppState,
    /** The songs in the order they are in, before [filter] and the heads. */
    songs: List<Song>,
    context: PlayContext,
    modifier: Modifier = Modifier,
    filter: String = "",
    order: Order? = null,
    onOrder: (Order?) -> Unit = {},
    own: Boolean = true,
    covers: Boolean = true,
    /** Columns that do not say anything here (the album in an album). */
    without: Set<Col> = emptySet(),
    numbers: (Song, Int) -> String = { _, i -> "${i + 1}" },
    onPlay: () -> Unit = {},
    remove: ((List<Song>) -> Unit)? = null,
    /** The songs can be placed by dragging them (a playlist in its own order). */
    onMove: ((List<Song>) -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    side: androidx.compose.ui.unit.Dp = 20.dp,
    head: LazyListScope.() -> Unit = {},
    headItems: Int = 0,
    foot: LazyListScope.() -> Unit = {},
) {
    val quick = songs.size < 400
    val cache = "shown:${context.kind}:${context.title}"
    val shownNow = if (quick) remember(songs, filter, order) { ordered(filtered(songs, filter), order) } else {
        // Thousands: ordered apart, not to stop the window; the last time's is there at once on coming back.
        val l by produceState(app.pc.page<Shown>(cache)?.takeIf { it.filter == filter && it.order == order && it.from == songs }?.list ?: emptyList(), songs, filter, order) {
            value = withContext(Dispatchers.Default) { ordered(filtered(songs, filter), order) }.also { app.pc.keep(cache, Shown(songs, filter, order, it)) }
        }
        l
    }
    // One and the same list for everything drawn from it this time (rows drawn later do not see the next one).
    val shown = shownNow
    val keys = remember(shown) { rowKeys(shown) }
    val index = remember(keys) { keys.withIndex().associate { (i, k) -> k to i } }
    var marked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var anchor by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf<String?>(null) }
    // What is no longer in the list (filtered, taken out) is not marked either.
    LaunchedEffect(index) { if (marked.any { it !in index }) marked = marked.filterTo(HashSet()) { it in index } }
    val scope = rememberCoroutineScope()
    val headsPx = with(androidx.compose.ui.platform.LocalDensity.current) { 38.dp.toPx() }
    val now by rememberUpdatedState(shown)
    val played by rememberUpdatedState(onPlay)
    val where by rememberUpdatedState(context)
    // Always the list of now. (Kept as «::play», Compose took it for the same as the first one, from when a long
    // list was still empty: «Reproducir» in the menu and Intro did nothing, or played what was there before ordering.)
    fun play(i: Int) { if (i !in now.indices) return; played(); app.player?.play(now, i, where) }
    val nowKeys by rememberUpdatedState(keys)
    val nowIndex by rememberUpdatedState(index)
    val taking by rememberUpdatedState(remove)
    val actions = remember {
        object : TableActions {
            override val chosen: List<Song> get() = marked.mapNotNull { nowIndex[it] }.sorted().map { now[it] }
            override fun selectAll() { marked = nowKeys.toHashSet() }
            override fun clear() { marked = emptySet() }
            override fun playChosen() {
                val at = marked.mapNotNull { nowIndex[it] }.sorted()
                if (at.size == 1) play(at[0]) else if (at.size > 1) app.player?.play(at.map { now[it] }, 0, where)
            }
            override fun move(by: Int, extend: Boolean) {
                val from = last?.let { nowIndex[it] } ?: marked.mapNotNull { nowIndex[it] }.minOrNull() ?: return
                val to = (from + by).coerceIn(0, now.lastIndex)
                pick(to, ctrl = false, shift = extend)
                scope.launch {
                    val info = state.layoutInfo
                    val row = info.visibleItemsInfo.firstOrNull { it.index == to + headItems + 1 }
                    if (row == null || row.offset < headsPx || row.offset + row.size > info.viewportEndOffset) state.animateScrollToItem((to + headItems - 3).coerceAtLeast(0))
                }
            }
            fun pick(i: Int, ctrl: Boolean, shift: Boolean) {
                val k = nowKeys.getOrNull(i) ?: return
                val a = anchor?.let { nowIndex[it] }
                marked = when {
                    shift && a != null -> (minOf(a, i)..maxOf(a, i)).mapTo(HashSet()) { nowKeys[it] }.let { if (ctrl) marked + it else it }
                    ctrl -> if (k in marked) marked - k else marked + k
                    else -> setOf(k)
                }
                if (!shift || a == null) anchor = k
                last = k
            }
            override val remove: ((List<Song>) -> Unit)? get() = taking
        }
    }
    DisposableEffect(actions) {
        app.pc.table = actions
        onDispose { if (app.pc.table === actions) app.pc.table = null }
    }
    KeyScroll(app, state)
    val current = LocalStill.current
    val drag = remember { DragOrder(keys) }
    LaunchedEffect(keys) { drag.reset(keys) }
    // (The drag keeps the first lambda it was given: this one always says the list of now.)
    val drop by rememberUpdatedState { l: List<String> -> onMove?.invoke(l.mapNotNull { index[it] }.map { shown[it] }) ?: Unit }
    var place by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val ordersSeen = remember { java.util.concurrent.atomic.AtomicInteger() }
    val canDrag = onMove != null && filter.isBlank() && order == null
    BoxWithConstraints(modifier.fillMaxSize()) {
        // The columns that fit: the least said go first.
        val hidden = app.prefs.hiddenColumns
        val cols = remember(maxWidth, without, hidden) {
            val w = maxWidth
            Col.entries.filter { c -> c !in without && (c == Col.TITLE || c == Col.LENGTH || c.name !in hidden) && when (c) { Col.ALBUM -> w >= 640.dp; Col.ADDED -> w >= 760.dp; Col.PLAYS -> w >= 540.dp; else -> true } }
        }
        // Ordered or filtered another way: the rows come in again, quickly; only a song placed or taken out moves the others.
        val seen = remember { androidx.compose.animation.core.Animatable(1f) }
        var settled by remember(order, filter) { mutableStateOf(false) }
        LaunchedEffect(order) { if (ordersSeen.get() > 1 && !app.look.reduceMotion) { seen.snapTo(0.25f); launch { seen.animateTo(1f, androidx.compose.animation.core.tween(150)) } } }
        LaunchedEffect(order, filter) {
            repeat(3) { androidx.compose.runtime.withFrameNanos { } }
            settled = true
        }
        val inOrder = if (canDrag) drag.items else keys
        DragScroll(drag, state, headsPx) { place }
        // Another order: the rows go to their places and the list stays where it is, not after its first song.
        remember(order) { if (ordersSeen.getAndIncrement() > 0) state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
        LazyColumn(Modifier.fillMaxSize().onGloballyPositioned { place = it.boundsInRoot() }, state, contentPadding = PaddingValues(bottom = 16.dp)) {
            head()
            stickyHeader(key = "columns") { Heads(app, cols, order, side, without) { c -> onOrder(nextOrder(order, c, own)) } }
            itemsIndexed(inOrder, key = { _, k -> k }, contentType = { _, _ -> "song" }) { _, k ->
                val i = index[k] ?: return@itemsIndexed
                val s = shown[i]
                DisposableEffect(k) { onDispose { drag.bounds.remove(k); if (drag.dragging == k) drag.cancel() } }
                SongLine(
                    app, s, numbers(s, i), cols, covers, k in marked, isCurrent = current.current?.id == s.id, isPlaying = current.playing,
                    onCarry = if (canDrag) null else ({ actions.chosen }),
                    onPick = { ctrl, shift -> actions.pick(i, ctrl, shift) }, onPlay = { play(i) },
                    onMenu = { at ->
                        if (k !in marked) actions.pick(i, ctrl = false, shift = false)
                        app.pc.menu = MenuAt(at, actions.chosen, actions)
                    },
                    modifier = (if (settled && canDrag) placed(app, drag.dragging == k) else Modifier).graphicsLayer { alpha = seen.value }.padding(horizontal = side - 12.dp).dragToOrder(drag, k, canDrag) { drop(it) },
                )
            }
            if (shown.isEmpty() && songs.isNotEmpty() && filter.isNotBlank()) item(key = "none") { T("Nada con «$filter» en esta lista.", 13, c = S.onSurfaceVariant, m = Modifier.padding(start = side, top = 20.dp)) }
            foot()
        }
        ListScrollbar(rememberScrollbarAdapter(state))
    }
}

private class Shown(val from: List<Song>, val filter: String, val order: Order?, val list: List<Song>)

/** A key for each row that is still its own when the list changes: the song, and which of its times if it is there more than once. */
internal fun rowKeys(songs: List<Song>): List<String> {
    val times = HashMap<String, Int>()
    // (A playlist's song queued again goes twice with the same entryId too.)
    return songs.map { s -> (s.entryId ?: s.id).let { k -> val n = times.merge(k, 1, Int::plus)!!; if (n == 1) k else "$k#$n" } }
}

/** Click on a head: that column; again, the other way round; and in a list with [own] order, a third time gives it back. */
internal fun nextOrder(now: Order?, c: Col, own: Boolean): Order? = when {
    now?.col != c -> Order(c, c.downFirst)
    now.down == c.downFirst -> Order(c, !c.downFirst)
    own -> null
    else -> Order(c, c.downFirst)
}

/** Ajustes → Ventana → Listas. */
internal fun rowHeight(app: AppState) = when (app.prefs.rows) { "COMPACT" -> 32.dp; "WIDE" -> 46.dp; else -> 38.dp }

private fun Col.weight() = when (this) { Col.TITLE -> 2.6f; Col.ARTIST -> 1.6f; Col.ALBUM -> 1.7f; Col.ADDED -> 0.95f; Col.PLAYS, Col.LENGTH -> 0f }
/** «Reproducciones» whole, with its arrow. */
private val PLAYS = 128.dp

@Composable
private fun Heads(app: AppState, cols: List<Col>, order: Order?, side: androidx.compose.ui.unit.Dp, without: Set<Col>, onClick: (Col) -> Unit) = Column(Modifier.fillMaxWidth().background(S.surfaceContainerLow).padding(horizontal = side - 12.dp)) {
    Row(Modifier.fillMaxWidth().height(32.dp).rightClick { app.pc.columnsAt = it to without }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        T("#", 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.width(34.dp))
        cols.forEach { c ->
            val end = c == Col.PLAYS || c == Col.LENGTH
            Row(
                (if (c == Col.LENGTH) Modifier.width(74.dp) else (if (c == Col.PLAYS) Modifier.width(PLAYS) else Modifier.weight(c.weight())).padding(end = 14.dp)).fillMaxHeight()
                    .tap("Ordenar por ${c.label.lowercase()}") { onClick(c) }.semantics { contentDescription = "Ordenar por ${c.label.lowercase()}" },
                horizontalArrangement = if (end) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically,
            ) {
                val on = order?.col == c
                if (on && end) I(if (order!!.down) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, 13, S.onSurface, Modifier.padding(end = 4.dp))
                if (c == Col.LENGTH) I(Icons.Rounded.Schedule, 14, if (on) S.onSurface else S.onSurfaceVariant)
                else T(c.label, 12, FontWeight.SemiBold, if (on) S.onSurface else S.onSurfaceVariant)
                if (on && !end) I(if (order!!.down) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, 13, S.onSurface, Modifier.padding(start = 4.dp))
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(S.outlineVariant))
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun SongLine(
    app: AppState, s: Song, number: String, cols: List<Col>, covers: Boolean, on: Boolean, isCurrent: Boolean, isPlaying: Boolean,
    onCarry: (() -> List<Song>)?, onPick: (ctrl: Boolean, shift: Boolean) -> Unit, onPlay: () -> Unit, onMenu: (Offset) -> Unit, modifier: Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val pick by rememberUpdatedState(onPick)
    val play by rememberUpdatedState(onPlay)
    val menu by rememberUpdatedState(onMenu)
    val chosen by rememberUpdatedState(on)
    val carried by rememberUpdatedState(onCarry)
    val focus = LocalFocusManager.current
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Row(
        modifier.fillMaxWidth().height(rowHeight(app)).clip(on, hover).hoverable(source).onGloballyPositioned { place = it }
            .semantics(mergeDescendants = true) { selected = on }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var before = 0L
                    // Pressed and not let go yet: where, and whether letting it go leaves only this one chosen.
                    var from: Offset? = null
                    var alone = false
                    // Carried since it was pressed (Esc on the way leaves them, until the next press).
                    var went = false
                    try { while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull() ?: continue
                        val at = from
                        if (at != null && e.type == PointerEventType.Move && e.buttons.isPrimaryPressed) {
                            // Dragged a little: the chosen songs go with the mouse to a playlist of the menu.
                            val w = place?.takeIf { it.isAttached }?.localToWindow(c.position)
                            if (!went && (c.position - at).getDistance() > viewConfiguration.touchSlop.coerceAtMost(8f)) carried?.takeIf { app.pc.shelves.isNotEmpty() }?.invoke()?.takeIf { it.isNotEmpty() }?.let { app.pc.carry = Carry(it); alone = false; went = true }
                            if (app.pc.carry != null && w != null) { app.pc.carryTo(w); c.consume() }
                            continue
                        }
                        if (at != null && e.type == PointerEventType.Release && !e.buttons.isPrimaryPressed) {
                            from = null
                            if (went) app.pc.leave() else if (alone) pick(false, false)
                            continue
                        }
                        if (e.type != PointerEventType.Press || c.isConsumed || at != null) continue
                        focus.clearFocus()
                        val mods = e.keyboardModifiers
                        if (e.buttons.isSecondaryPressed) {
                            place?.takeIf { it.isAttached }?.let { menu(it.localToWindow(c.position)) }
                        } else if (e.buttons.isPrimaryPressed) {
                            val twice = c.uptimeMillis - before < 400 && !mods.isCtrlPressed && !mods.isShiftPressed
                            before = if (twice) 0L else c.uptimeMillis
                            from = c.position
                            went = false
                            // One of several chosen: they stay until it is let go (they may be about to be dragged).
                            alone = chosen && !mods.isCtrlPressed && !mods.isShiftPressed
                            if (twice) { alone = false; play() } else if (!alone) pick(mods.isCtrlPressed, mods.isShiftPressed)
                        }
                    } } finally { if (from != null) app.pc.carry = null }
                }
            }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val title = if (isCurrent) S.primary else S.onSurface
        Box(Modifier.width(34.dp)) {
            when {
                hover -> Box(Modifier.size(24.dp).tap("Reproducir ${s.title}") { if (isCurrent) app.player?.togglePause() else onPlay() }, contentAlignment = Alignment.CenterStart) {
                    I(if (isCurrent && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 18, S.onSurface)
                }
                isCurrent -> I(Icons.Rounded.GraphicEq, 16, S.primary)
                else -> T(number, 12, c = S.onSurfaceVariant)
            }
        }
        cols.forEach { c ->
            when (c) {
                Col.TITLE -> Cell(c) {
                    if (covers) { Cover(app.images, s.art, 96, Modifier.size(28.dp), RoundedCornerShape(5.dp)); Spacer(Modifier.width(12.dp)) }
                    T(s.title, 13, FontWeight.SemiBold, title, Modifier.weight(1f, fill = false))
                }
                Col.ARTIST -> Cell(c) { Artists(app, s) }
                Col.ALBUM -> Cell(c) { LinkText(s.album.orEmpty(), onClick = if (s.albumId != null) ({ app.pc.openAlbum(s) }) else null) }
                Col.ADDED -> Cell(c) { T(dayText(s.added), 13, c = S.onSurfaceVariant) }
                Col.PLAYS -> Cell(c, Arrangement.End) { T(if (s.plays > 0) "${s.plays}" else "–", 13, c = S.onSurfaceVariant) }
                Col.LENGTH -> Row(Modifier.width(74.dp), Arrangement.End, Alignment.CenterVertically) {
                    val fav = app.pc.isFavourite(s)
                    if (hover || fav) Box(Modifier.size(24.dp).tap(if (fav) "Quitar de favoritas" else "Añadir a favoritas") { app.pc.favourite(listOf(s)) }, contentAlignment = Alignment.Center) {
                        I(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, 15, if (fav) S.primary else S.onSurfaceVariant)
                    }
                    T(clock(s.durationMs), 12, c = S.onSurfaceVariant, m = Modifier.width(48.dp), align = TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun Modifier.clip(on: Boolean, hover: Boolean): Modifier = this.then(
    Modifier.background(if (on) S.primaryContainer.copy(alpha = 0.55f) else if (hover) S.surfaceContainerHigh else Color.Transparent, RoundedCornerShape(8.dp)),
)

/** Every artist of the song, each one with its page. */
@Composable
internal fun Artists(app: AppState, s: Song, size: Int = 13, c: Color = S.onSurfaceVariant) {
    if (s.artists.size <= 1) return LinkText(s.artistLine, size, c, onClick = if (s.artists.isEmpty()) null else ({ app.pc.openArtist(s) }))
    Row {
        s.artists.forEachIndexed { i, a ->
            LinkText(a, size, c) { app.pc.openArtist(s, i) }
            if (i < s.artists.lastIndex) T(", ", size, c = c)
        }
    }
}

@Composable
private fun RowScope.Cell(c: Col, at: Arrangement.Horizontal = Arrangement.Start, content: @Composable RowScope.() -> Unit) =
    Row((if (c == Col.PLAYS) Modifier.width(PLAYS) else Modifier.weight(c.weight())).padding(end = 14.dp), at, Alignment.CenterVertically, content)
