package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.LibraryTab
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.LyricLine
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.data.SearchResults
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.ui.Cover
import com.rubengb.kalena.desktop.ui.DragOrder
import com.rubengb.kalena.desktop.ui.ListScrollbar
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.desktop.ui.barHit
import com.rubengb.kalena.desktop.ui.dragToOrder
import com.rubengb.kalena.desktop.ui.failureText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.abs

// ------------------------------------------------------------------------------- La cola

/** The queue: a double click plays one, dragging places it, Supr or the ✕ takes it out. */
@Composable
internal fun PcQueue(app: AppState) {
    val state = LocalStill.current
    val now = state.current ?: return Empty("No hay nada en la cola", "Haz doble clic en una canción para empezar.")
    val upcoming = remember(state.queue, state.index) { state.upcoming }
    val keys = remember(upcoming) { rowKeys(upcoming) }
    val index = remember(keys) { keys.withIndex().associate { (i, k) -> k to i } }
    val drag = remember { DragOrder(keys) }
    LaunchedEffect(keys) { drag.reset(keys) }
    // (The drag keeps the first lambda it was given: this one always says the queue of now.)
    val drop by androidx.compose.runtime.rememberUpdatedState { l: List<String> ->
        val k = movedKey(keys, l)
        val from = k?.let { index[it] }
        if (k != null && from != null) app.player?.move(state.index + 1 + from, state.index + 1 + l.indexOf(k)) ?: Unit
    }
    val list = rememberLazyListState()
    val remote = app.player?.controlling == true
    var place by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    DragScroll(drag, list) { place }
    Box(Modifier.fillMaxSize().onGloballyPositioned { place = it.boundsInRoot() }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
            item(key = "now") {
                Label("Sonando")
                QueueRow(app, Radio.shown(now, state.liveTitle), true, {}, null, Modifier)
                Label("A continuación" + (state.context?.title?.let { " · $it" } ?: ""))
                if (upcoming.isEmpty()) T("No hay más canciones.", 13, c = S.onSurfaceVariant, m = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            }
            items(drag.items, key = { it }, contentType = { "song" }) { k ->
                val i = index[k] ?: return@items
                val s = upcoming.getOrNull(i) ?: return@items
                val at = state.index + 1 + i
                DisposableEffect(k) { onDispose { drag.bounds.remove(k); if (drag.dragging == k) drag.cancel() } }
                QueueRow(app, s, false, { app.player?.skipTo(at) }, if (remote) null else ({ app.player?.remove(setOf(at)) }),
                    placed(app, drag.dragging == k).dragToOrder(drag, k, !remote) { drop(it) })
            }
        }
        ListScrollbar(rememberScrollbarAdapter(list))
    }
}

/** The key dragged between two orders of the same list: the one that, taken out of both, leaves them the same. */
internal fun <K> movedKey(before: List<K>, after: List<K>): K? {
    val i = before.indices.firstOrNull { it < after.size && before[it] != after[it] } ?: return null
    // Either the one that was here went down, or one from below came up here.
    return if (before - setOf(before[i]) == after - setOf(before[i])) before[i] else after[i]
}

@Composable
private fun Label(t: String) = T(t, 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp))

@Composable
private fun QueueRow(app: AppState, s: Song, on: Boolean, onPlay: () -> Unit, onRemove: (() -> Unit)?, m: Modifier) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Row(m.fillMaxWidth().height(48.dp).rowBack(hover, false).hoverable(source).rightClick { if (!Radio.isRadio(s.id)) app.pc.menu = MenuAt(it, listOf(s), null) }.doubleClick(onPlay).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(app.images, s.art, 128, Modifier.size(36.dp), RoundedCornerShape(6.dp)); Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) { T(s.title, 13, FontWeight.SemiBold, if (on) S.primary else S.onSurface); T(s.artistLine, 12, c = S.onSurfaceVariant) }
        when {
            on -> I(Icons.Rounded.GraphicEq, 16, S.primary)
            hover && onRemove != null -> Tool(Icons.Rounded.Close, "Quitar de la cola", 14, 26.dp, onClick = onRemove)
            onRemove != null -> Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { I(Icons.Rounded.DragIndicator, 16, S.onSurfaceVariant.copy(alpha = 0.45f)) }
        }
    }
}

@Composable
private fun Modifier.doubleClick(onClick: () -> Unit): Modifier {
    val click by androidx.compose.runtime.rememberUpdatedState(onClick)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            var before = 0L
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull() ?: continue
                if (e.type != PointerEventType.Press || c.isConsumed || !e.buttons.isPrimaryPressed) continue
                if (c.uptimeMillis - before < 400) { before = 0L; click() } else before = c.uptimeMillis
            }
        }
    }
}

// ------------------------------------------------------------------------------- La letra

/** The lyrics going with the song; a click on a line goes to it. Moved with the wheel, they wait a moment before following again. */
@Composable
internal fun PcLyrics(app: AppState, size: Int, bright: Color = S.onSurface, side: Dp = 18.dp, middle: Boolean = false) {
    val state = LocalPlayerState.current
    val song = state.current ?: return Empty("La letra de lo que suene sale aquí")
    if (Radio.isRadio(song.id)) return Empty("La radio en directo no tiene letra")
    val lines by produceState<List<LyricLine>?>(app.pc.page("lyrics:${song.id}"), song.id) {
        value = app.pc.page("lyrics:${song.id}")
        if (value == null) value = runCatching { app.jellyfin.lyrics(song.id) }.getOrElse { if (it is CancellationException) throw it; emptyList() }.also { if (it.isNotEmpty()) app.pc.keep("lyrics:${song.id}", it) }
    }
    val l = lines ?: return Waiting()
    if (l.isEmpty()) return Empty("Esta canción no tiene letra")
    val synced = l.any { it.startMs != null }
    val on = if (synced) l.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= state.positionMs + 250 } else -1
    val list = remember(song.id) { androidx.compose.foundation.lazy.LazyListState() }
    var tall by remember { mutableIntStateOf(0) }
    var handAt by remember { mutableStateOf(0L) }
    val calm = app.look.reduceMotion
    LaunchedEffect(on, tall, song.id) {
        if (on < 0 || tall == 0 || System.currentTimeMillis() - handAt < 4_000) return@LaunchedEffect
        val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == on }
        val aim = (tall * if (middle) 0.38f else 0.3f).toInt()
        if (row == null || calm) list.scrollToItem(on, -aim + (row?.size ?: 0) / 2)
        else list.glide(row.offset + row.size / 2f - aim)
    }
    Box(Modifier.fillMaxSize().onSizeChanged { tall = it.height }.pointerInput(Unit) { awaitPointerEventScope { while (true) if (awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).type == PointerEventType.Scroll) handAt = System.currentTimeMillis() } }) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val foot = with(density) { (tall * 0.6f).toDp() }
        // Its lines come in and go out softly at the top and the foot.
        LazyColumn(Modifier.fillMaxSize().soft(if (middle) 0.12f else 0.05f), list, PaddingValues(top = if (middle) foot * 0.55f else 14.dp, bottom = if (synced) foot else 20.dp)) {
            itemsIndexed(l) { i, line ->
                val source = remember { MutableInteractionSource() }
                val hover by source.collectIsHoveredAsState()
                val light by androidx.compose.animation.core.animateFloatAsState(if (!synced || i == on) 1f else if (hover) 0.75f else if (i < on) 0.28f else 0.42f, androidx.compose.animation.core.tween(if (calm) 0 else 220), label = "line")
                T(line.text.ifBlank { "♪" }, size, if (size > 24) FontWeight.ExtraBold else FontWeight.Bold, bright.copy(alpha = light),
                    Modifier.fillMaxWidth().then(if (synced && line.startMs != null) Modifier.hoverable(source).tap("Ir a esta línea", source = source) { handAt = 0; app.player?.seek(line.startMs) } else Modifier)
                        .padding(horizontal = side, vertical = (size * 0.42f).dp), lines = 8)
            }
        }
        if (!synced) ListScrollbar(rememberScrollbarAdapter(list))
    }
}

private fun Modifier.soft(edge: Float) = graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen).drawWithContent {
    drawContent()
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, edge to Color.Black, 1f - edge to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
}

private suspend fun androidx.compose.foundation.lazy.LazyListState.glide(px: Float) {
    if (abs(px) < 1f) return
    var done = 0f
    scroll {
        androidx.compose.animation.core.animate(0f, px, animationSpec = androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> scrollBy(v - done); done = v }
    }
}

// ------------------------------------------------------------------- El reproductor entero

/** What plays over the whole window (F11): the cover and its controls, the lyrics beside. */
@Composable
internal fun PcFull(app: AppState) {
    val state = LocalStill.current
    var kept by remember { mutableStateOf<Song?>(null) }
    state.current?.let { kept = Radio.shown(it, state.liveTitle) }
    val song = kept ?: return
    val radio = Radio.isRadio(song.id)
    val p = app.pc.full
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (p.value * 1.6f).coerceAtMost(1f) }.background(Color.Black)) { Glow(app.images, song.art, 1f, null); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.52f))) }
        val small = maxWidth < 1180.dp
        val side = if (small) 48.dp else 96.dp
        val cover = minOf(maxHeight - 340.dp, (maxWidth - side * 2) * 0.42f, 560.dp).coerceAtLeast(200.dp)
        Row(Modifier.fillMaxSize().padding(start = side, end = side - 18.dp, top = 56.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (radio) 0.dp else 70.dp, Alignment.CenterHorizontally)) {
            Column(Modifier.width(cover)) {
                // It grows from the player's own cover, and goes back to it.
                var mine by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                Box(Modifier.fillMaxWidth().aspectRatio(1f).onGloballyPositioned { mine = it.boundsInWindow() }.graphicsLayer {
                    val from = app.pc.coverAt; val to = mine
                    if (p.value < 1f && from != null && to != null && to.width > 0f) {
                        val f = 1f - p.value
                        val k = 1f + (from.width / to.width - 1f) * f
                        scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        translationX = (from.left - to.left) * f; translationY = (from.top - to.top) * f
                    }
                    shadowElevation = 30.dp.toPx() * p.value; shape = RoundedCornerShape(24.dp + 66.dp * (1f - p.value)); clip = false
                }) { SoftCover(app, song.art, 1200, Modifier.fillMaxSize(), RoundedCornerShape(24.dp + 66.dp * (1f - p.value)), "Portada de ${song.album ?: song.title}", small = 192) }
                Column(Modifier.graphicsLayer { alpha = ((p.value - 0.86f) / 0.14f).coerceIn(0f, 1f) }) {
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(song.title, 28, FontWeight.ExtraBold, Color.White, lines = 2)
                        T(listOfNotNull(song.artistLine, song.album.takeIf { !radio }).joinToString(" · "), 15, c = Color.White.copy(alpha = 0.75f))
                    }
                    if (!radio) { val fav = app.pc.isFavourite(song); Tool(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (fav) "Quitar de favoritas" else "Añadir a favoritas", 22, 38.dp, on = fav, tint = if (fav) null else Color.White) { app.pc.favourite(listOf(song)) } }
                }
                Spacer(Modifier.height(12.dp))
                TimeRow(app, radio, S.primary, Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.75f), edges = true)
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { Transport(app, state, radio, 1.35f, Color.White.copy(alpha = 0.7f), Color.White) }
                }
            }
            if (!radio) Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = ((p.value - 0.86f) / 0.14f).coerceIn(0f, 1f) }) { PcLyrics(app, if (small) 26 else 34, Color.White, 0.dp, middle = true) }
        }
        Row(Modifier.align(Alignment.TopStart).graphicsLayer { alpha = ((p.value - 0.86f) / 0.14f).coerceIn(0f, 1f) }.padding(start = 14.dp, top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Tool(Icons.Rounded.CloseFullscreen, "Volver a Kalena (Esc)", 18, tint = Color.White, above = false, modifier = Modifier.barHit("full")) { app.fullPlayer = false }
        }
    }
}

/** The small player, always on top of other programs: Material's. */
@Composable
fun PcMini(app: AppState, onExit: () -> Unit) = WithStill { MiniInside(app, onExit) }

@Composable
private fun MiniInside(app: AppState, onExit: () -> Unit) {
    val state = LocalStill.current
    val shape = RoundedCornerShape(14.dp)
    val song = state.current?.let { Radio.shown(it, state.liveTitle) }
    val radio = Radio.isRadio(state.current?.id)
    Box(Modifier.fillMaxSize().clip(shape).background(S.surfaceContainer).border(1.dp, Color.White.copy(alpha = 0.1f), shape)) {
        if (song == null) T("Nada sonando", 13, c = S.onSurfaceVariant, m = Modifier.align(Alignment.Center))
        else Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftCover(app, song.art, 256, Modifier.fillMaxHeight().aspectRatio(1f), RoundedCornerShape(10.dp), "Portada de ${song.album ?: song.title}"); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Column(Modifier.padding(end = 62.dp)) { T(song.title, 15, FontWeight.Bold); T(song.artistLine, 12, c = S.onSurfaceVariant) }
                Spacer(Modifier.height(8.dp)); TimeRow(app, radio); Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Transport(app, state, radio, 0.86f) }
            }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
            val top = app.prefs.miniOnTop
            Tool(Icons.Rounded.PushPin, if (top) "Siempre encima: activado" else "Siempre encima: desactivado", 14, 28.dp, on = top, above = false) { app.updatePrefs { it.copy(miniOnTop = !top) } }
            Tool(Icons.Rounded.OpenInFull, "Volver a Kalena", 14, 28.dp, above = false, onClick = onExit)
        }
    }
}

// ---------------------------------------------------------------------- Encima de la ventana

/** What opens over the window: the search, a menu, «Información», «Nueva playlist». */
@Composable
internal fun BoxScope.PcOver(app: AppState) {
    val pc = app.pc
    Over(app, Unit.takeIf { pc.searching }) { Dim(0.55f, { pc.searching = false }) { Palette(app) } }
    Over(app, pc.info) { s -> Dim(0.5f, { pc.info = null }) { Info(app, s) } }
    Over(app, pc.newPlaylist) { l -> Dim(0.5f, { pc.newPlaylist = null }) { NewPlaylist(app, l) } }
    Over(app, Unit.takeIf { pc.keysShown }) { Dim(0.5f, { pc.keysShown = false }) { Keys(app) } }
    Over(app, pc.menu) { androidx.compose.runtime.key(it) { SongsMenu(app, it) } }
    Over(app, pc.columnsAt) { (at, without) ->
        Box(Modifier.fillMaxSize().swallow { pc.columnsAt = null }) {
            Beside(at, {
                Column(Modifier.grow(app, androidx.compose.ui.graphics.TransformOrigin(0f, 0f)).menu(210.dp)) {
                    T("Columnas", 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.padding(start = 9.dp, top = 6.dp, bottom = 4.dp))
                    Col.entries.filter { it != Col.TITLE && it != Col.LENGTH && it !in without }.forEach { c -> ColumnRow(app, c) }
                }
            }) {}
        }
    }
    Carried(app)
}

/** The window dark behind [content]; a press outside closes it. */
@Composable
private fun Dim(dark: Float, onClose: () -> Unit, content: @Composable BoxScope.() -> Unit) =
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dark)).swallow(onClose), content = content)

/** Every press that nothing inside took: [onPress]. Nothing under it hears the mouse. */
@Composable
private fun Modifier.swallow(onPress: () -> Unit): Modifier {
    val press by androidx.compose.runtime.rememberUpdatedState(onPress)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.type == PointerEventType.Press && e.changes.none { it.isConsumed }) press()
                e.changes.forEach { it.consume() }
            }
        }
    }
}

private val sheet = RoundedCornerShape(16.dp)

@Composable
private fun Modifier.sheet(app: AppState, w: Dp) = grow(app).width(w).shadow(30.dp, sheet).clip(sheet).background(S.surfaceContainerHigh).border(1.dp, Color.White.copy(alpha = 0.09f), sheet).swallow {}

// ------------------------------------------------------------------------------- Ctrl + K

/** One line of the search: what it is, and what Intro and Ctrl + Intro do with it. */
internal class Hit(val key: String, val title: String, val sub: String, val art: Art?, val round: Boolean = false, val icon: ImageVector? = null, val enter: String = "abrir", val ctrl: String? = null, val onCtrl: () -> Unit = {}, val onEnter: () -> Unit)

/** The lines of a search, by groups: the best one first, and then a few of each kind. */
internal fun hits(app: AppState, words: String, r: SearchResults): List<Pair<String, List<Hit>>> {
    val pc = app.pc
    val songs = r.songs.take(5).mapIndexed { i, s -> Hit("s${s.id}", s.title, s.artistLine, s.art, enter = "reproducir", ctrl = "añadir a la cola", onCtrl = { pc.queue(listOf(s)) }) { app.player?.play(r.songs, i, PlayContext(PlayContext.Kind.SEARCH, "Búsqueda")) } }
    val artists = r.artists.take(3).map { a -> Hit("a${a.id}", a.name, "Artista", a.art, true, ctrl = "reproducir", onCtrl = { pc.playArtist(a) }) { app.open(Route.Artist(a.id, a.name)) } }
    val albums = r.albums.take(4).map { a -> Hit("d${a.id}", a.title, listOfNotNull(a.artist, a.year?.toString()).joinToString(" · "), a.art, ctrl = "reproducir", onCtrl = { pc.playAlbum(a.id, a.title) }) { app.open(Route.Album(a.id)) } }
    val lists = r.playlists.take(3).map { p -> Hit("p${p.id}", p.name, p.songCount?.let(::countText) ?: "Playlist", p.art, ctrl = "reproducir", onCtrl = { pc.play(p) }) { app.open(Route.Playlist(p.id, p.name)) } }
    val all = artists + albums + songs + lists
    val w = plain(words).trim()
    val best = all.firstOrNull { plain(it.title) == w } ?: all.firstOrNull { plain(it.title).startsWith(w) } ?: all.firstOrNull()
    return listOf("Mejor resultado" to listOfNotNull(best), "Canciones" to songs - setOfNotNull(best), "Artistas" to artists - setOfNotNull(best), "Álbumes" to albums - setOfNotNull(best), "Playlists" to lists - setOfNotNull(best)).filter { it.second.isNotEmpty() }
}

private fun places(app: AppState): List<Pair<String, List<Hit>>> {
    fun go(t: String, i: ImageVector, r: Route) = Hit("r$t", t, "", null, icon = i) { app.open(r) }
    val order = app.playlistOrder
    val last = app.pc.playlists.orEmpty().sortedByDescending { order.lastPlayed[it.id] ?: 0L }.take(4)
    return listOf(
        "Ir a" to listOf(go("Canciones", Icons.Rounded.MusicNote, Route.Library(LibraryTab.SONGS)), go("Álbumes", Icons.Rounded.Album, Route.Library(LibraryTab.ALBUMS)), go("Artistas", Icons.Rounded.Person, Route.Library(LibraryTab.ARTISTS)), go("Favoritas", Icons.Rounded.Favorite, Route.Favorites)),
        "Tus playlists" to last.map { p -> Hit("p${p.id}", p.name, p.songCount?.let(::countText).orEmpty(), p.art, ctrl = "reproducir", onCtrl = { app.pc.play(p) }) { app.open(Route.Playlist(p.id, p.name)) } },
    ).filter { it.second.isNotEmpty() }
}

/** Ctrl + K: the search over whatever is on screen, moved with the arrows. */
@Composable
private fun BoxScope.Palette(app: AppState) {
    var words by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(SearchResults()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var at by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(words) {
        val w = words.trim()
        if (w.isEmpty()) { found = SearchResults(); asked = ""; problem = null; return@LaunchedEffect }
        delay(180)
        try { found = app.jellyfin.search(w); problem = null } catch (e: CancellationException) { throw e } catch (e: Exception) { problem = failureText(e, "No se ha podido buscar."); found = SearchResults() }
        asked = w
        at = 0
    }
    val groups = remember(found, asked, app.pc.playlists) { if (asked.isEmpty()) places(app) else hits(app, asked, found) }
    val flat = groups.flatMap { it.second }
    val here = at.coerceIn(0, (flat.size - 1).coerceAtLeast(0))
    fun enter(h: Hit, ctrl: Boolean) { if (ctrl && h.ctrl != null) h.onCtrl() else h.onEnter(); app.pc.searching = false }
    val list = rememberLazyListState()
    // The line chosen always in sight (the groups' names count as lines too).
    LaunchedEffect(here, groups) {
        var n = 0; var line = 0
        for ((_, l) in groups) { line++; if (here < n + l.size) { line += here - n; break }; n += l.size; line += l.size }
        val v = list.layoutInfo.visibleItemsInfo
        if (v.isNotEmpty() && (line <= v.first().index || line >= v.last().index)) list.animateScrollToItem(if (here == 0) 0 else (line - 4).coerceAtLeast(0))
    }
    Column(
        Modifier.align(Alignment.TopCenter).padding(top = 84.dp, bottom = 24.dp).sheet(app, 640.dp).onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
                Key.Escape -> app.pc.searching = false
                Key.DirectionDown -> if (flat.isNotEmpty()) at = (here + 1) % flat.size
                Key.DirectionUp -> if (flat.isNotEmpty()) at = (here - 1 + flat.size) % flat.size
                Key.Enter, Key.NumPadEnter -> flat.getOrNull(here)?.takeIf { words.trim() == asked }?.let { enter(it, e.isCtrlPressed) }
                Key.K -> if (e.isCtrlPressed) app.pc.searching = false else return@onPreviewKeyEvent false
                else -> return@onPreviewKeyEvent false
            }
            true
        },
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            I(Icons.Rounded.Search, 20, S.onSurface); Spacer(Modifier.width(13.dp))
            Box(Modifier.weight(1f)) {
                if (words.isEmpty()) T("Buscar canciones, álbumes, artistas o playlists", 17, FontWeight.Medium, S.onSurfaceVariant)
                BasicTextField(words, { words = it }, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Buscar en tu música" }, singleLine = true, textStyle = pcStyle(17, FontWeight.Medium, S.onSurface), cursorBrush = SolidColor(S.primary))
            }
            KeyCap("Esc")
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(S.outlineVariant))
        val none = problem ?: if (asked.isNotEmpty() && found.isEmpty) "No hay nada con «$asked»." else null
        if (none != null) T(none, 13, c = S.onSurfaceVariant, m = Modifier.padding(horizontal = 18.dp, vertical = 18.dp), lines = 2)
        else LazyColumn(Modifier.weight(1f, fill = false), list, PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
            groups.forEach { (g, l) ->
                item(key = "g$g") { T(g, 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.padding(start = 10.dp, top = 9.dp, bottom = 4.dp)) }
                items(l, key = { "$g${it.key}" }) { h ->
                    val on = flat.getOrNull(here) === h
                    val source = remember { MutableInteractionSource() }
                    val hover by source.collectIsHoveredAsState()
                    Row(Modifier.fillMaxWidth().height(44.dp).rowBack(hover, on, 9.dp).hoverable(source).tap(h.title, source = source) { enter(h, false) }.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val c = if (on) S.onPrimaryContainer else S.onSurface
                        if (h.icon != null) Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { I(h.icon, 19, if (on) c else S.onSurfaceVariant) }
                        else Cover(app.images, h.art, 128, Modifier.size(32.dp), if (h.round) CircleShape else RoundedCornerShape(6.dp))
                        Spacer(Modifier.width(12.dp)); T(h.title, 14, FontWeight.SemiBold, c, Modifier.weight(1f, fill = false)); Spacer(Modifier.width(10.dp))
                        T(h.sub, 12, c = if (on) c.copy(alpha = 0.75f) else S.onSurfaceVariant, m = Modifier.weight(0.7f, fill = false))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(S.surfaceContainer).padding(horizontal = 18.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun hint(k: String, t: String) { KeyCap(k); T(t, 12, c = S.onSurfaceVariant); Spacer(Modifier.width(10.dp)) }
            hint("↑ ↓", "moverse")
            flat.getOrNull(here)?.let { h -> hint("Intro", h.enter); h.ctrl?.let { hint("Ctrl Intro", it) } }
        }
    }
}

// --------------------------------------------------------------------------- Botón derecho

private class Line(val icon: ImageVector, val label: String, val key: String = "", val sub: Boolean = false, val onClick: () -> Unit)

/** The right button's menu over one song or several, with the keys that do the same. */
@Composable
private fun SongsMenu(app: AppState, m: MenuAt) {
    val pc = app.pc
    val songs = m.songs
    val one = songs.singleOrNull()
    var lists by remember(m) { mutableStateOf(false) }
    fun done(what: () -> Unit) { pc.menu = null; what() }
    val keys = m.table != null
    val fav = songs.all(pc::isFavourite)
    val groups = listOfNotNull(
        listOf(
            Line(Icons.Rounded.PlayArrow, if (songs.size > 1) "Reproducir ${songs.size} canciones" else "Reproducir", if (keys) "Intro" else "") { done { if (m.table != null) m.table.playChosen() else app.player?.play(songs, 0, PlayContext(PlayContext.Kind.LIBRARY, one?.title ?: "Selección")) } },
            Line(Icons.AutoMirrored.Rounded.PlaylistPlay, "Reproducir a continuación") { done { pc.playNext(songs) } },
            Line(Icons.AutoMirrored.Rounded.QueueMusic, "Añadir a la cola", if (keys) "Ctrl Q" else "") { done { pc.queue(songs) } },
        ),
        listOfNotNull(
            Line(Icons.AutoMirrored.Rounded.PlaylistAdd, "Añadir a una playlist", sub = true) { lists = !lists },
            Line(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (fav) "Quitar de favoritas" else "Añadir a favoritas", if (keys) "Ctrl D" else "") { done { pc.favourite(songs) } },
            m.table?.remove?.let { r -> Line(Icons.Rounded.Delete, m.table.removeLabel, "Supr") { done { r(songs) } } },
        ),
        if (one == null) null else listOfNotNull(
            one.albumId?.let { Line(Icons.Rounded.Album, "Ir al álbum") { done { pc.openAlbum(one) } } },
            if (one.artists.isNotEmpty()) Line(Icons.Rounded.Person, "Ir al artista") { done { pc.openArtist(one) } } else null,
            Line(Icons.Rounded.Info, "Información", if (keys) "Alt Intro" else "") { done { pc.info = one } },
        ),
    )
    Box(Modifier.fillMaxSize().swallow { pc.menu = null }) {
        Beside(m.at, {
            Column(Modifier.grow(app, androidx.compose.ui.graphics.TransformOrigin(0f, 0f)).menu(268.dp)) {
                groups.forEachIndexed { i, g ->
                    if (i > 0) Box(Modifier.padding(vertical = 5.dp, horizontal = 8.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    g.forEach { l -> MenuRow(l, l.sub && lists) { if (it) lists = l.sub } }
                }
            }
        }) {
            if (lists) Column(Modifier.grow(app, androidx.compose.ui.graphics.TransformOrigin(0f, 0.3f)).menu(230.dp)) {
                MenuRow(Line(Icons.Rounded.Add, "Nueva playlist…") { done { pc.newPlaylist = songs } })
                Box(Modifier.padding(vertical = 5.dp, horizontal = 8.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                val all = playlists(app)
                val state = rememberLazyListState()
                Box {
                    LazyColumn(Modifier.heightIn(max = 300.dp), state) {
                        items(all, key = { it.id }) { p ->
                            val source = remember { MutableInteractionSource() }
                            val hover by source.collectIsHoveredAsState()
                            Row(Modifier.fillMaxWidth().height(34.dp).menuBack(hover).hoverable(source).tap(p.name, source = source) { done { pc.addTo(p, songs) } }.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(app.images, p.art, 96, Modifier.size(22.dp), RoundedCornerShape(4.dp)); Spacer(Modifier.width(10.dp)); T(p.name, 13)
                            }
                        }
                    }
                    Box(Modifier.matchParentSize()) { ListScrollbar(rememberScrollbarAdapter(state)) }
                }
            }
        }
    }
}

@Composable
private fun Modifier.menuBack(on: Boolean) = clip(RoundedCornerShape(7.dp)).background(if (on) Color.White.copy(alpha = 0.09f) else Color.Transparent)

@Composable
private fun Modifier.menu(w: Dp): Modifier {
    val s = RoundedCornerShape(12.dp)
    return width(w).shadow(18.dp, s).clip(s).background(S.surfaceContainerHighest).border(1.dp, Color.White.copy(alpha = 0.08f), s).swallow {}.padding(6.dp)
}

@Composable
private fun MenuRow(l: Line, open: Boolean = false, onHover: (Boolean) -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    LaunchedEffect(hover) { onHover(hover) }
    Row(Modifier.fillMaxWidth().height(32.dp).menuBack(hover || open).hoverable(source).tap(l.label, source = source, onClick = l.onClick).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        I(l.icon, 16); Spacer(Modifier.width(11.dp)); T(l.label, 13, m = Modifier.weight(1f))
        if (l.sub) I(Icons.AutoMirrored.Rounded.KeyboardArrowRight, 16) else if (l.key.isNotEmpty()) T(l.key, 11, c = S.onSurfaceVariant)
    }
}

/** A column on or off, in the heads' menu and in Ajustes. */
@Composable
private fun ColumnRow(app: AppState, c: Col) {
    val on = c.name !in app.prefs.hiddenColumns
    MenuRow(Line(if (on) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, c.label) { app.updatePrefs { it.copy(hiddenColumns = if (on) it.hiddenColumns + c.name else it.hiddenColumns - c.name) } })
}

/** A menu at [at] (the window's pixels) and its second one beside it, both always inside the window. */
@Composable
private fun Beside(at: Offset, first: @Composable () -> Unit, second: @Composable () -> Unit) = Layout(contents = listOf(first, second)) { (a, b), c ->
    val free = c.copy(minWidth = 0, minHeight = 0)
    val edge = 8.dp.roundToPx()
    val top = 46.dp.roundToPx()
    val p = a.map { it.measure(free) }.firstOrNull()
    val q = b.map { it.measure(free) }.firstOrNull()
    layout(c.maxWidth, c.maxHeight) {
        if (p == null) return@layout
        val x = at.x.toInt().coerceIn(edge, (c.maxWidth - p.width - edge).coerceAtLeast(edge))
        val y = at.y.toInt().coerceIn(top, (c.maxHeight - p.height - edge).coerceAtLeast(top))
        p.place(x, y)
        if (q != null) {
            val right = x + p.width + 4
            q.place(if (right + q.width + edge <= c.maxWidth) right else x - q.width - 4, (y + 100.dp.roundToPx()).coerceIn(top, (c.maxHeight - q.height - edge).coerceAtLeast(top)))
        }
    }
}

// ---------------------------------------------------------------------------- Ventanitas

@Composable
private fun BoxScope.Info(app: AppState, s: Song) = Column(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 12.dp, top = 54.dp, bottom = 12.dp).sheet(app, 460.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(22.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cover(app.images, s.art, 256, Modifier.size(84.dp), RoundedCornerShape(10.dp)); Spacer(Modifier.width(16.dp))
        Column { T(s.title, 20, FontWeight.ExtraBold, lines = 2); T(s.artistLine, 13, c = S.onSurfaceVariant, lines = 2) }
    }
    Spacer(Modifier.height(14.dp))
    listOf(
        "Álbum" to s.album, "Año" to s.year?.toString(), "Pista" to s.track?.let { t -> if ((s.disc ?: 1) > 1) "$t (disco ${s.disc})" else "$t" }, "Duración" to clock(s.durationMs),
        "Añadida" to dayText(s.added).ifBlank { null }, "Veces escuchada" to "${s.plays}", "Última vez" to dayText(s.lastPlayed).ifBlank { null },
    ).forEach { (k, v) ->
        if (!v.isNullOrBlank()) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) { T(k, 13, c = S.onSurfaceVariant, m = Modifier.width(130.dp)); T(v, 13, m = Modifier.weight(1f), lines = 2) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.End) { Btn(null, "Cerrar", true) { app.pc.info = null } }
}

/** F1: every key of this window. */
@Composable
private fun BoxScope.Keys(app: AppState) = Column(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 12.dp, top = 54.dp, bottom = 12.dp).sheet(app, 720.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(24.dp)) {
    T("Atajos de teclado", 20, FontWeight.ExtraBold)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        KEYS.forEach { side -> Column(Modifier.weight(1f)) { side.forEach { (t, l) ->
            T(t, 13, FontWeight.Bold, S.primary, Modifier.padding(top = 8.dp, bottom = 4.dp))
            l.forEach { (k, what) -> Row(Modifier.fillMaxWidth().height(27.dp), verticalAlignment = Alignment.CenterVertically) { T(what, 13, m = Modifier.weight(1f)); KeyCap(k) } }
        } } }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.End) { Btn(null, "Cerrar", true) { app.pc.keysShown = false } }
}

private val KEYS = listOf(
    listOf(
        "Reproductor" to listOf("Espacio" to "Reproducir o pausar", "Ctrl →" to "Siguiente", "Ctrl ←" to "Anterior", "Ctrl ↑  Ctrl ↓" to "Volumen", "F11" to "Pantalla completa", "Ctrl L" to "Letra", "Ctrl J" to "Cola"),
        "Moverse" to listOf("Ctrl K" to "Buscar", "Ctrl F" to "Filtrar la lista", "Alt ←" to "Atrás", "Alt →" to "Adelante", "F1" to "Esta lista"),
    ),
    listOf(
        "En una lista" to listOf("↑  ↓" to "Elegir otra canción", "Mayús ↑  Mayús ↓" to "Elegir varias seguidas", "Ctrl clic" to "Añadir o quitar una", "Mayús clic" to "Elegir hasta ahí", "Ctrl A" to "Elegir todas", "Esc" to "No elegir ninguna"),
        "Con lo elegido" to listOf("Intro" to "Reproducir", "Ctrl Q" to "Añadir a la cola", "Ctrl D" to "Favoritas", "Supr" to "Quitar de la playlist", "Alt Intro" to "Información"),
    ),
)

@Composable
private fun BoxScope.NewPlaylist(app: AppState, songs: List<Song>) {
    var name by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun create() { val n = name.trim(); if (n.isEmpty()) return; app.pc.newPlaylist = null; app.pc.create(n, songs) }
    Column(Modifier.align(Alignment.Center).sheet(app, 400.dp).padding(22.dp).onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Enter, Key.NumPadEnter -> { create(); true }; Key.Escape -> { app.pc.newPlaylist = null; true }; else -> false }
    }) {
        T("Nueva playlist", 20, FontWeight.ExtraBold)
        if (songs.isNotEmpty()) T(if (songs.size == 1) "Con «${songs[0].title}»" else "Con ${countText(songs.size)}", 13, c = S.onSurfaceVariant)
        Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(9.dp)).background(S.surfaceContainer).border(1.dp, S.primary, RoundedCornerShape(9.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (name.isEmpty()) T("Nombre", 14, c = S.onSurfaceVariant)
            BasicTextField(name, { name = it }, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Nombre de la playlist" }, singleLine = true, textStyle = pcStyle(14, c = S.onSurface), cursorBrush = SolidColor(S.primary))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) { Btn(null, "Cancelar") { app.pc.newPlaylist = null }; Btn(null, "Crear", true, name.isNotBlank()) { create() } }
    }
}
