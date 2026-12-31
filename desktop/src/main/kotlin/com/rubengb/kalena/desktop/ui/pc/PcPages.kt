package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.SettingsSection
import com.rubengb.kalena.desktop.data.Album
import com.rubengb.kalena.desktop.data.HomeSection
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Artist
import com.rubengb.kalena.desktop.data.Images
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.lengthText
import com.rubengb.kalena.desktop.ui.Cover
import com.rubengb.kalena.desktop.ui.KeyScroll
import com.rubengb.kalena.desktop.ui.ListScrollbar
import com.rubengb.kalena.desktop.ui.StationLogo
import com.rubengb.kalena.desktop.ui.ZoomedPicture
import com.rubengb.kalena.desktop.ui.failureText
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val SIDE = 24.dp

/** What a page reads: what it showed last at once, then what Jellyfin says now. [again] reads it again. */
private class Read<T : Any>(val value: T?, val problem: String?, val again: () -> Unit, val set: (T) -> Unit)

@Composable
private fun <T : Any> read(app: AppState, key: String, failed: String, changes: Int = 0, from: suspend () -> T): Read<T> {
    var value by remember(key) { mutableStateOf(app.pc.page<T>(key)) }
    var problem by remember(key) { mutableStateOf<String?>(null) }
    var times by remember(key) { mutableStateOf(0) }
    // Changed by hand while it was being read: what comes is older than what is on screen.
    var edits by remember(key) { mutableStateOf(0) }
    LaunchedEffect(key, times, changes) {
        problem = null
        val before = edits
        try {
            val v = from()
            if (edits != before) return@LaunchedEffect
            app.pc.keep(key, v)
            value = v
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (value == null) problem = failureText(e, failed)
        }
    }
    return Read(value, problem, { times++ }) { v -> edits++; app.pc.keep(key, v); value = v }
}

/** The page while there is nothing to show yet: waiting, or why it cannot be. */
@Composable
private fun <T : Any> Read<T>.orWait(): T? {
    if (value == null) { if (problem != null) Empty(problem, button = "Reintentar", onClick = again) else Waiting() }
    return value
}

/** The right button, where the pointer is in the window. */
@Composable
internal fun Modifier.rightClick(onClick: (Offset) -> Unit): Modifier {
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val click by rememberUpdatedState(onClick)
    return onGloballyPositioned { place = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) place?.takeIf { it.isAttached }?.let { click(it.localToWindow(e.changes.first().position)) }
            }
        }
    }
}

// --------------------------------------------------------------------------------- Inicio

@Composable
internal fun PcHome(app: AppState) {
    val pc = app.pc
    LaunchedEffect(Unit) { pc.loadHome() }
    val h = pc.home ?: run { if (pc.homeProblem != null) Empty(pc.homeProblem!!, button = "Reintentar") { pc.loadHome() } else Waiting(); return }
    val hidden = app.prefs.homeHidden
    fun shows(s: HomeSection) = s.name !in hidden
    val scroll = rememberScrollState()
    KeyScroll(app, scroll, { 0 }, { scroll.viewportSize }) { scroll.animateScrollTo(if (it == 0) 0 else scroll.maxValue) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth - SIDE * 2
        val cards = (w / 160.dp).toInt().coerceIn(3, 8)
        val cols = if (w >= 760.dp) 4 else 3
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = SIDE, vertical = 20.dp)) {
            if (shows(HomeSection.QUICK)) h.quick.take(cols * 2).chunked(cols).forEach { r ->
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.forEach { q -> Quick(app, q, Modifier.weight(1f)) }
                    repeat(cols - r.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (shows(HomeSection.MADE)) MixShelf(app, HomeSection.MADE, h.mixes, cards)
            if (h.albums.isNotEmpty() && shows(HomeSection.NEW)) Shelf(HomeSection.NEW, h.albums, cards, "Ver todo", { app.open(Route.Library(com.rubengb.kalena.desktop.LibraryTab.ALBUMS)) }) { a, m -> AlbumCard(app, a, m) }
            if (shows(HomeSection.ESSENTIALS)) MixShelf(app, HomeSection.ESSENTIALS, h.essentials, cards)
            if (shows(HomeSection.RADIOS)) MixShelf(app, HomeSection.RADIOS, h.radios, cards)
            if (shows(HomeSection.WEEK)) SongColumns(app, HomeSection.WEEK, h.week, w >= 640.dp)
            if (shows(HomeSection.FORGOTTEN)) SongColumns(app, HomeSection.FORGOTTEN, h.forgotten, w >= 640.dp)
            h.thisDay?.takeIf { shows(HomeSection.THIS_DAY) }?.let { d -> Title(HomeSection.THIS_DAY.title, "Lo que escuchabas este día en ${d.year}"); DayCard(app, d) }
            val lists = playlists(app)
            if (lists.isNotEmpty() && shows(HomeSection.PLAYLISTS)) Shelf(HomeSection.PLAYLISTS, lists, cards) { p, m ->
                CoverCard(app, p.art ?: app.playlistArt[p.id], p.name, p.songCount?.let(::countText), m, onPlay = { pc.play(p) }) { app.open(Route.Playlist(p.id, p.name)) }
            }
            val stations = app.stations
            if (stations.isNotEmpty() && shows(HomeSection.STATIONS)) Shelf(HomeSection.STATIONS, stations, cards) { st, m -> StationCard(app, st, stations.indexOf(st), m) }
            if (h.quick.isEmpty() && h.mixes.isEmpty() && h.albums.isEmpty()) Empty("Tu biblioteca está vacía", "Añade música a tu servidor Jellyfin y aparecerá aquí.")
        }
        ListScrollbar(rememberScrollbarAdapter(scroll))
    }
}

@Composable
private fun Quick(app: AppState, q: Pick, m: Modifier) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Row(
        m.height(48.dp).clip(RoundedCornerShape(10.dp)).background(if (hover) S.surfaceContainerHighest else S.surfaceContainerHigh).hoverable(source)
            .tap(q.title, source = source) { app.open(when (q) { is Pick.OfPlaylist -> Route.Playlist(q.p.id, q.p.name); is Pick.OfAlbum -> Route.Album(q.id) }) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(app.images, q.art, 128, Modifier.padding(start = 6.dp).size(36.dp).flies(app, (q as? Pick.OfAlbum)?.let { "album:${it.id}" }, q.art, 7.dp), RoundedCornerShape(7.dp))
        T(q.title, 13, FontWeight.SemiBold, m = Modifier.weight(1f).padding(horizontal = 12.dp))
        if (hover) PlayDot("Reproducir ${q.title}", Icons.Rounded.PlayArrow, 30.dp, Modifier.padding(end = 9.dp)) { when (q) { is Pick.OfPlaylist -> app.pc.play(q.p); is Pick.OfAlbum -> app.pc.playAlbum(q.id, q.title) } }
    }
}

@Composable
private fun Title(t: String, text: String? = null, end: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
    Column(Modifier.weight(1f)) { T(t, 21, FontWeight.ExtraBold); if (text != null) T(text, 12, c = S.onSurfaceVariant) }
    end()
}

/** A row of [n] cards; what does not fit comes with the arrows at its title. */
@Composable
private fun <T> Shelf(of: HomeSection, items: List<T>, n: Int, more: String? = null, onMore: () -> Unit = {}, card: @Composable (T, Modifier) -> Unit) = Shelf(of.title, of.text, items, n, more, onMore, card)

@Composable
private fun <T> Shelf(title: String, text: String?, items: List<T>, n: Int, more: String? = null, onMore: () -> Unit = {}, card: @Composable (T, Modifier) -> Unit) {
    val parts = (items.size + n - 1) / n
    var at by rememberSaveable(title) { mutableStateOf(0) }
    val part = at.coerceIn(0, (parts - 1).coerceAtLeast(0))
    Title(title, text) {
        if (more != null) LinkText(more, 12, w = FontWeight.SemiBold, onClick = onMore)
        if (parts > 1) {
            Spacer(Modifier.width(10.dp))
            Tool(Icons.Rounded.ChevronLeft, "Anteriores de $title", 20, 30.dp, enabled = part > 0) { at = part - 1 }
            Tool(Icons.Rounded.ChevronRight, "Siguientes de $title", 20, 30.dp, enabled = part < parts - 1) { at = part + 1 }
        }
    }
    val calm = com.rubengb.kalena.desktop.ui.LocalLook.current.reduceMotion
    androidx.compose.animation.AnimatedContent(part, transitionSpec = {
        val to = if (targetState > initialState) 1 else -1
        (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(if (calm) 0 else 260)) { it * to } togetherWith androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(if (calm) 0 else 260)) { -it * to })
    }, label = "shelf") { p ->
        // The last part is as full as the others.
        val from = (p * n).coerceAtMost((items.size - n).coerceAtLeast(0))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val l = items.drop(from).take(n)
            l.forEach { card(it, Modifier.weight(1f)) }
            repeat(n - l.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun MixShelf(app: AppState, of: HomeSection, mixes: List<Mix>, n: Int) {
    if (mixes.isNotEmpty()) Shelf(of, mixes, n) { m, mod ->
        val name = if (m.round) "${m.text} de ${m.title}" else m.title
        val play = { app.pc.play(name, PlayContext.Kind.LIBRARY) { m.songs() } }
        CoverCard(app, m.art, m.title, m.text, mod, if (m.round) CircleShape else RoundedCornerShape(12.dp), onPlay = play, titles = 2, onClick = play)
    }
}

/** Songs in rows, in two columns if they fit. */
@Composable
private fun SongColumns(app: AppState, of: HomeSection, songs: List<Song>, two: Boolean) {
    if (songs.isEmpty()) return
    Title(of.title, of.text)
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        songs.chunked(if (two) (songs.size + 1) / 2 else songs.size).forEach { c -> Column(Modifier.weight(1f)) { c.forEach { s -> SmallSong(app, s, dayText(s.lastPlayed)) { app.player?.play(songs, songs.indexOf(s), PlayContext(PlayContext.Kind.LIBRARY, of.title)) } } } }
        if (two && songs.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun DayCard(app: AppState, d: com.rubengb.kalena.desktop.data.ThisDay) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Row(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (hover) S.surfaceContainerHighest else S.surfaceContainerHigh).hoverable(source)
            .rightClick { at -> app.pc.menuOf(at, d.album.title) { app.jellyfin.albumSongs(d.album.id) } }.tap(d.album.title, source = source) { app.open(Route.Album(d.album.id)) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(app.images, d.album.art, 400, Modifier.size(92.dp).flies(app, "album:${d.album.id}", d.album.art, 10.dp, what = d.album), RoundedCornerShape(10.dp)); Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { T("${d.year}", 12, FontWeight.Bold, S.primary); T(d.album.title, 18, FontWeight.ExtraBold, lines = 2); T(d.album.artist, 13, c = S.onSurfaceVariant) }
        if (hover) PlayDot("Reproducir ${d.album.title}", Icons.Rounded.PlayArrow, 40.dp, Modifier.padding(horizontal = 8.dp)) { app.pc.playAlbum(d.album.id, d.album.title) }
    }
}

@Composable
private fun StationCard(app: AppState, s: com.rubengb.kalena.desktop.data.RadioStation, i: Int, m: Modifier) {
    val state = LocalStill.current
    val on = state.current?.id == Radio.PREFIX + s.uuid
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val go = { if (on) { app.player?.togglePause(); Unit } else app.playRadio(i) }
    Column(m.hoverable(source).tap("Escuchar ${s.name}", source = source, onClick = go)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            StationLogo(app, s, Modifier.fillMaxSize())
            if (hover) PlayDot(if (on && state.playing) "Parar ${s.name}" else "Escuchar ${s.name}", if (on && state.playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, 38.dp, Modifier.align(Alignment.BottomEnd).padding(8.dp), go)
        }
        Spacer(Modifier.height(7.dp)); T(s.name, 13, FontWeight.SemiBold, if (on) S.primary else S.onSurface)
    }
}

@Composable
private fun CoverCard(app: AppState, art: Art?, title: String, sub: String?, m: Modifier = Modifier, shape: Shape = RoundedCornerShape(12.dp), onPlay: (() -> Unit)?, onRight: ((Offset) -> Unit)? = null, titles: Int = 1, flies: String? = null, what: Any? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Column(m.hoverable(source).then(if (onRight != null) Modifier.rightClick(onRight) else Modifier).tap(title, source = source, onClick = onClick)) {
        Box {
            Cover(app.images, art, 400, Modifier.fillMaxWidth().aspectRatio(1f).flies(app, flies, art, 12.dp, shape == CircleShape, what = what), shape)
            if (hover && onPlay != null) PlayDot("Reproducir $title", Icons.Rounded.PlayArrow, 40.dp, Modifier.align(Alignment.BottomEnd).padding(8.dp), onPlay)
        }
        Spacer(Modifier.height(8.dp)); T(title, 13, FontWeight.SemiBold, lines = titles)
        if (sub != null) T(sub, 12, c = S.onSurfaceVariant, lines = if (sub.length > 60 || onRight != null) 1 else 2)
    }
}

@Composable
private fun AlbumCard(app: AppState, a: Album, m: Modifier = Modifier, text: String = a.artist) = CoverCard(app, a.art, a.title, text, m, flies = "album:${a.id}", what = a, onPlay = { app.pc.playAlbum(a.id, a.title) },
    onRight = { at -> app.pc.menuOf(at, a.title) { app.jellyfin.albumSongs(a.id) } }) { app.open(Route.Album(a.id)) }

@Composable
private fun SmallSong(app: AppState, s: Song, right: String, onPlay: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val on = LocalStill.current.current?.id == s.id
    // (A double click, as in the lists, is one play: not the song started twice.)
    var before by remember { mutableStateOf(0L) }
    val once = { val now = System.currentTimeMillis(); if (now - before > 400) onPlay(); before = now }
    Row(Modifier.fillMaxWidth().height(44.dp).rowBack(hover, false).hoverable(source).rightClick { app.pc.menu = MenuAt(it, listOf(s), null) }.tap("Reproducir ${s.title}", source = source, onClick = once).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(app.images, s.art, 128, Modifier.size(34.dp), RoundedCornerShape(6.dp)); Spacer(Modifier.width(12.dp))
        T(s.title, 13, FontWeight.SemiBold, if (on) S.primary else S.onSurface, Modifier.weight(1f)); Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(0.8f)) { Artists(app, s, 12) }
        T(right, 12, c = S.onSurfaceVariant, m = Modifier.width(46.dp), align = androidx.compose.ui.text.style.TextAlign.End)
    }
}

// ------------------------------------------------------------------- Canciones y favoritas

@Composable
internal fun PcSongs(app: AppState) {
    LaunchedEffect(Unit) { app.pc.loadSongs() }
    SongsPage(app, "Canciones", app.pc.songs, app.pc.songsLoading, app.pc.songsProblem)
}

@Composable
internal fun PcFavourites(app: AppState) {
    val r = read(app, "favourites", "No se han podido cargar las favoritas.") {
        val all = ArrayList<Song>()
        while (true) { val part = app.jellyfin.songsPart(all.size, 500, favorites = true); val had = all.size; all += part.filter { s -> all.none { it.id == s.id } }; if (part.size < 500 || all.size == had) break }
        all.toList()
    }
    val list = r.orWait() ?: return
    if (list.isEmpty()) return Empty("Todavía no tienes canciones favoritas", "Márcalas con el corazón de cada canción o con Ctrl D.")
    // One taken out of favourites here goes from the list at once.
    val shown = list.filter { app.pc.isFavourite(it) }
    SongsPage(app, "Favoritas", remember(shown) { shown }, false)
}

@Composable
private fun SongsPage(app: AppState, title: String, songs: List<Song>?, loading: Boolean, problem: String? = null) {
    var filter by rememberSaveable { mutableStateOf("") }
    val order = Order.of(app.prefs.songsOrder) ?: Order(Col.ADDED, true)
    val list = songs ?: return if (problem != null) Empty(problem, button = "Reintentar") { app.pc.loadSongs() } else Waiting()
    if (list.isEmpty() && !loading) return Empty("No hay canciones en tu biblioteca", "Añade música a tu servidor Jellyfin y aparecerá aquí.")
    val context = PlayContext(PlayContext.Kind.LIBRARY, title)
    BoxWithConstraints { val tight = maxWidth < 700.dp; Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
        val found = remember(list, filter) { filtered(list, filter) }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T(title, 28, FontWeight.ExtraBold); Spacer(Modifier.width(12.dp))
            T(if (loading) "Cargando… ${countText(list.size)}" else if (filter.isNotBlank()) "${countText(found.size)} de ${"%,d".format(java.util.Locale.forLanguageTag("es-ES"), list.size)}" else countText(list.size), 12, c = S.onSurfaceVariant, m = Modifier.padding(top = 9.dp).weight(1f))
            FilterField(filter, "Filtrar esta lista", Icons.Rounded.FilterList, app.pc.filterAsked, Modifier.width(if (tight) 150.dp else 180.dp), { app.pc.writing = it }) { filter = it }
            Spacer(Modifier.width(8.dp)); Btn(Icons.Rounded.PlayArrow, "Reproducir", true, found.isNotEmpty()) { app.player?.play(ordered(found, order), 0, context) }
            Spacer(Modifier.width(6.dp)); if (tight) Tool(Icons.Rounded.Shuffle, "Aleatorio", enabled = found.isNotEmpty()) { app.player?.play(found, -1, context, shuffle = true) }
            else Btn(Icons.Rounded.Shuffle, "Aleatorio", enabled = found.isNotEmpty()) { app.player?.play(found, -1, context, shuffle = true) }
        }
        PcTable(app, list, context, filter = filter, order = order, onOrder = { o -> app.updatePrefs { it.copy(songsOrder = (o ?: order).toString()) } }, own = false)
    } }
}

// --------------------------------------------------------------------------------- Álbumes

private enum class AlbumOrder(val label: String) { NEW("Recientes"), TITLE("Título"), ARTIST("Artista"), YEAR("Año") }

@Composable
internal fun PcAlbums(app: AppState) {
    val all = read(app, "albums", "No se han podido cargar los álbumes.") { app.jellyfin.newAlbums(20_000) }.orWait() ?: return
    if (all.isEmpty()) return Empty("No hay álbumes en tu biblioteca")
    var filter by rememberSaveable { mutableStateOf("") }
    var by by rememberSaveable { mutableStateOf(AlbumOrder.NEW) }
    val shown = remember(all, filter, by) {
        val c = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("es-ES")).apply { strength = java.text.Collator.PRIMARY }
        val l = matching(all, filter) { "${it.title} ${it.artist}" }
        when (by) {
            AlbumOrder.NEW -> l
            AlbumOrder.TITLE -> l.sortedWith(compareBy(c) { it.title })
            AlbumOrder.ARTIST -> l.sortedWith(compareBy<Album, String>(c) { it.artist }.thenByDescending { it.year ?: 0 })
            AlbumOrder.YEAR -> l.sortedWith(compareByDescending<Album> { it.year ?: 0 }.thenBy(c) { it.title })
        }
    }
    val grid = rememberLazyGridState()
    KeyScroll(app, grid)
    // Another order starts from the top.
    var was by rememberSaveable { mutableStateOf(by) }
    LaunchedEffect(by) { if (was != by) { was = by; grid.scrollToItem(0) } }
    Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = SIDE, end = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Álbumes", 28, FontWeight.ExtraBold); Spacer(Modifier.width(12.dp)); T("${shown.size}", 12, c = S.onSurfaceVariant, m = Modifier.padding(top = 9.dp).weight(1f))
            Choices(AlbumOrder.entries.map { it.label }, by.ordinal) { by = AlbumOrder.entries[it] }
            Spacer(Modifier.width(10.dp)); FilterField(filter, "Filtrar álbumes", Icons.Rounded.FilterList, app.pc.filterAsked, Modifier.width(180.dp), { app.pc.writing = it }) { filter = it }
        }
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), grid, PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                items(shown, key = { it.id }) { a -> AlbumCard(app, a) }
            }
            ListScrollbar(rememberScrollbarAdapter(grid))
        }
    }
}

/** One of a few, all in sight. */
@Composable
internal fun Choices(options: List<String>, on: Int, onPick: (Int) -> Unit) = Row(Modifier.height(30.dp).clip(RoundedCornerShape(8.dp)).background(S.surfaceContainerHigh).padding(3.dp)) {
    options.forEachIndexed { i, t ->
        val source = remember { MutableInteractionSource() }
        val hover by source.collectIsHoveredAsState()
        Box(Modifier.fillMaxHeight().rowBack(hover, i == on, 6.dp).hoverable(source).tap(t, source = source) { onPick(i) }.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
            T(t, 12, FontWeight.SemiBold, if (i == on) S.onPrimaryContainer else S.onSurfaceVariant)
        }
    }
}

// -------------------------------------------------------------------------------- Artistas

/** Every artist, with their photo. */
@Composable
internal fun PcArtists(app: AppState) {
    val all = read(app, "artists", "No se han podido cargar los artistas.") { app.pc.readArtists() }.orWait() ?: return
    if (all.isEmpty()) return Empty("No hay artistas en tu biblioteca")
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = remember(all, filter) { matching(all, filter) { it.name } }
    val grid = rememberLazyGridState()
    KeyScroll(app, grid)
    Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = SIDE, end = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Artistas", 28, FontWeight.ExtraBold); Spacer(Modifier.width(12.dp)); T("${shown.size}", 12, c = S.onSurfaceVariant, m = Modifier.padding(top = 9.dp).weight(1f))
            FilterField(filter, "Filtrar artistas", Icons.Rounded.FilterList, app.pc.filterAsked, Modifier.width(200.dp), { app.pc.writing = it }) { filter = it }
        }
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), grid, PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                items(shown, key = { it.id }) { a -> ArtistCard(app, a) }
            }
            ListScrollbar(rememberScrollbarAdapter(grid))
        }
    }
}

@Composable
private fun ArtistCard(app: AppState, a: Artist) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Column(Modifier.hoverable(source).tap(a.name, source = source) { app.open(Route.Artist(a.id, a.name)) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Cover(app.images, a.art, 400, Modifier.fillMaxWidth().aspectRatio(1f).flies(app, "artist:${a.id}", a.art, 0.dp, round = true, what = a), CircleShape)
            if (hover) PlayDot("Reproducir ${a.name}", Icons.Rounded.PlayArrow, 40.dp, Modifier.align(Alignment.BottomEnd).padding(8.dp)) { app.pc.playArtist(a) }
        }
        Spacer(Modifier.height(9.dp)); T(a.name, 13, FontWeight.SemiBold, lines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

private class ArtistData(val albums: List<Album>, val songs: List<Song>)

/** An artist's page (Rubén, 31-dic, the look he chose): the band with Apple Music's video and logo, what is heard most of them beside the last they brought out, their albums, their singles, and all their songs. */
@Composable
internal fun PcArtist(app: AppState, a: Route.Artist) {
    val r = read(app, "artist:${a.id}", "No se ha podido cargar el artista.") { ArtistData(app.jellyfin.artistAlbums(a.id), app.jellyfin.artistSongs(a.id, 1_000)) }
    val d = r.value
    if (d == null && r.problem != null) { r.orWait(); return }
    val known = app.pc.flights.hints["artist:${a.id}"] as? Artist ?: app.pc.page<List<Artist>>("artists")?.firstOrNull { it.id == a.id }
    val photo by produceState(known?.art, a.id) { if (value == null) value = try { app.jellyfin.artistArt(a.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
    // Apple Music's picture, logo and video, by the phone's rules; the name waits for the logo a moment, not to be changed for it.
    val apple = app.prefs.applePictures
    var look by remember(a.id, apple) { mutableStateOf(if (apple) app.looks.peek(a.id) else null) }
    var named by remember(a.id) { mutableStateOf(!apple || look != null) }
    LaunchedEffect(a.id) { kotlinx.coroutines.delay(1_100); named = true }
    LaunchedEffect(d, apple) {
        if (d == null || !apple) return@LaunchedEffect
        val late = readLook(app, a.id, a.name, d.albums.map { it.title }, d.songs.take(20).map { it.title })
        look = app.looks.peek(a.id); named = true
        if (late != null) { late.join(); look = app.looks.peek(a.id) }
    }
    var order by remember { mutableStateOf<Order?>(null) }
    val songs = d?.songs.orEmpty()
    val context = PlayContext(PlayContext.Kind.ARTIST, a.name)
    val state = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val top = remember(songs) { songs.filter { it.plays > 0 }.ifEmpty { songs }.take(5) }
    val (albums, small) = remember(d) { d?.albums.orEmpty().partition { kindOf(it.title) == "Álbum" } }
    val come by animateFloatAsState(if (d != null) 1f else 0f, androidx.compose.animation.core.tween(if (app.look.reduceMotion) 0 else 180), label = "come")
    PcTable(
        app, songs, context, order = order, onOrder = { order = it }, without = setOf(Col.ADDED), state = state, side = SIDE, headItems = 2,
        head = {
            item(key = "band") {
                ArtistHero(app, a.id, look, photo ?: look?.photo?.let { art(it, 1200) }, a.name, if (d == null) "" else listOfNotNull(albumsText(d.albums.size), songs.sumOf { it.plays }.takeIf { it > 0 }?.let { "${"%,d".format(java.util.Locale.forLanguageTag("es-ES"), it)} reproducciones" }).joinToString(" · "), named, S.surfaceContainerLow) {
                    Btn(Icons.Rounded.PlayArrow, "Reproducir", true, songs.isNotEmpty()) { app.player?.play(songs, 0, context) }
                    Spacer(Modifier.width(6.dp)); Btn(Icons.Rounded.Shuffle, "Aleatorio", enabled = songs.isNotEmpty()) { app.player?.play(songs, -1, context, shuffle = true) }
                    Spacer(Modifier.width(6.dp)); Btn(Icons.Rounded.Radio, "Radio", enabled = songs.isNotEmpty()) {
                        app.pc.play("Radio de ${a.name}", PlayContext.Kind.ARTIST) { val s = songs.take(10).random(); (listOf(s) + app.jellyfin.instantMix(s.id)).distinctBy { it.id } }
                    }
                }
            }
            item(key = "works") {
                BoxWithConstraints(Modifier.fillMaxWidth().graphicsLayer { alpha = come }.padding(horizontal = SIDE)) {
                    val n = ((maxWidth + 16.dp) / 176.dp).toInt().coerceIn(3, 8)
                    val beside = maxWidth >= 720.dp
                    Column {
                        val last = d?.albums?.maxByOrNull { it.year ?: 0 }
                        val heard = @Composable { m: Modifier ->
                            if (top.isNotEmpty()) Column(m) {
                                Title("Más escuchadas") { if (songs.size > top.size) LinkText("Ver todas", 12, w = FontWeight.SemiBold) { scope.launch { if (app.look.reduceMotion) state.scrollToItem(2) else state.animateScrollToItem(2) } } }
                                top.forEachIndexed { i, s -> TopSong(app, i + 1, s) { app.player?.play(songs, songs.indexOf(s), context) } }
                            }
                        }
                        val newest = @Composable { m: Modifier -> if (last != null) Column(m) { Title("Lo último"); LastOne(app, last) } }
                        if (beside) Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) { heard(Modifier.weight(1.7f)); newest(Modifier.weight(1f)) } else { newest(Modifier); heard(Modifier) }
                        if (albums.isNotEmpty()) Shelf("Álbumes", null, albums, n) { al, m -> AlbumCard(app, al, m, al.year?.toString().orEmpty()) }
                        if (small.isNotEmpty()) Shelf("Singles y EP", null, small, n) { al, m -> AlbumCard(app, al, m, al.year?.toString().orEmpty()) }
                        if (songs.isNotEmpty()) Title("Todas las canciones")
                    }
                }
            }
        },
    )
}

private fun albumsText(n: Int) = if (n == 1) "1 álbum" else "$n álbumes"

@Composable
private fun TopSong(app: AppState, n: Int, s: Song, onPlay: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val still = LocalStill.current
    val on = still.current?.id == s.id
    var before by remember { mutableStateOf(0L) }
    val once = { val now = System.currentTimeMillis(); if (now - before > 400) onPlay(); before = now }
    Row(Modifier.fillMaxWidth().height(50.dp).rowBack(hover, false).hoverable(source).rightClick { app.pc.menu = MenuAt(it, listOf(s), null) }.tap("Reproducir ${s.title}", source = source, onClick = once).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(26.dp)) { if (on && still.playing) I(Icons.Rounded.GraphicEq, 15, S.primary) else if (hover) I(Icons.Rounded.PlayArrow, 17, S.onSurface) else T("$n", 12, c = S.onSurfaceVariant) }
        Cover(app.images, s.art, 128, Modifier.size(38.dp), RoundedCornerShape(7.dp)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { T(s.title, 13, FontWeight.SemiBold, if (on) S.primary else S.onSurface); LinkText(s.album.orEmpty(), 12, onClick = if (s.albumId != null) ({ app.pc.openAlbum(s) }) else null) }
        if (app.pc.isFavourite(s)) { I(Icons.Rounded.Favorite, 14, S.primary); Spacer(Modifier.width(14.dp)) }
        T(if (s.plays > 0) "${s.plays}" else "", 12, c = S.onSurfaceVariant, m = Modifier.width(46.dp), align = androidx.compose.ui.text.style.TextAlign.End); Spacer(Modifier.width(16.dp))
        T("%d:%02d".format(s.durationMs / 60_000, s.durationMs / 1_000 % 60), 12, c = S.onSurfaceVariant)
    }
}

/** The last album or single they brought out. */
@Composable
private fun LastOne(app: AppState, a: Album) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (hover) S.surfaceContainerHighest else S.surfaceContainerHigh).hoverable(source)
            .rightClick { at -> app.pc.menuOf(at, a.title) { app.jellyfin.albumSongs(a.id) } }.tap(a.title, source = source) { app.open(Route.Album(a.id)) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(app.images, a.art, 400, Modifier.size(132.dp).flies(app, "album:${a.id}", a.art, 12.dp, what = a), RoundedCornerShape(12.dp)); Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            T(listOfNotNull(kindOf(a.title), a.year?.toString()).joinToString(" · "), 12, FontWeight.Bold, S.primary); T(a.title, 18, FontWeight.ExtraBold, lines = 3)
            if ((a.songCount ?: 0) > 0) T(countText(a.songCount!!), 12, c = S.onSurfaceVariant); Spacer(Modifier.height(10.dp))
            PlayDot("Reproducir ${a.title}", Icons.Rounded.PlayArrow, 38.dp) { app.pc.playAlbum(a.id, a.title) }
        }
    }
}

// ------------------------------------------------------------------------ Álbum y playlist

private class AlbumData(val album: Album, val songs: List<Song>)

@Composable
internal fun PcAlbum(app: AppState, id: String) {
    val r = read(app, "album:$id", "No se ha podido cargar el álbum.") { AlbumData(app.jellyfin.album(id), app.jellyfin.albumSongs(id)) }
    val d = r.value
    if (d == null && r.problem != null) { r.orWait(); return }
    // Opened from its card, its cover and its name are there from the first moment; its songs come in when they are read.
    val a = d?.album ?: app.pc.flights.hints["album:$id"] as? Album ?: return Waiting()
    val songs = d?.songs.orEmpty()
    var order by remember { mutableStateOf<Order?>(null) }
    val context = PlayContext(PlayContext.Kind.ALBUM, a.title)
    val discs = songs.mapNotNull { it.disc }.distinct().size > 1
    LaunchedEffect(d) { if (d != null) app.pc.askFiles(d.songs) }
    val more by produceState<List<Album>>(emptyList(), id, a.artistId) {
        value = if (a.artistId == null) emptyList() else try { app.jellyfin.artistAlbums(a.artistId).filter { it.id != id } } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
    }
    val come by animateFloatAsState(if (d != null) 1f else 0f, androidx.compose.animation.core.tween(if (app.look.reduceMotion) 0 else 180), label = "come")
    val play = { app.player?.play(songs, 0, context); Unit }; val shuffle = { app.player?.play(songs, -1, context, shuffle = true); Unit }
    val artist = @Composable { size: Int, c: Color -> LinkText(a.artist, size, c, FontWeight.SemiBold) { val s = songs.firstOrNull(); if (a.artistId != null) app.open(Route.Artist(a.artistId, a.artist)) else if (s != null) app.pc.openArtist(s) } }
    val about = listOfNotNull(kindOf(a.title), a.year?.toString(), if (d != null) countText(songs.size) else null, if (d != null) lengthText(songs.sumOf { it.durationMs }) else null).joinToString(" · ")
    val heart = @Composable { val fav = app.pc.isFavourite(a); Tool(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (fav) "Quitar el álbum de favoritos" else "Añadir el álbum a favoritos", 19, on = fav) { app.pc.favouriteAlbum(a) } }
    // (The panel opening can change one look for the other: the list stays where it was.)
    val state = rememberLazyListState()
    val table = @Composable { head: Boolean ->
        PcTable(
            app, songs, context, state = state, order = order, onOrder = { order = it }, covers = false, side = if (head) SIDE else 22.dp, headItems = 1, modifier = Modifier.graphicsLayer { alpha = if (head) 1f else come },
            // Who sings each one, only if they are not all of the same.
            without = setOf(Col.ALBUM, Col.ADDED) + (if (songs.all { it.artistLine.equals(a.artist, ignoreCase = true) }) setOf(Col.ARTIST) else emptySet()),
            // With several discs, which one goes before the song's number.
            numbers = { s, i -> (s.track ?: (i + 1)).let { n -> if (discs) "${s.disc ?: 1}.$n" else "$n" } },
            head = {
                item(key = "head") {
                    if (!head) Spacer(Modifier.height(10.dp))
                    else Header(app, a.art, a.title, moves = true, flies = "album:$id", onPlay = play, onShuffle = shuffle, onMenu = { app.pc.menu = MenuAt(it, songs, null) }, some = songs.isNotEmpty(),
                        under = { artist(14, S.onSurface); T("  ·  $about", 13, c = S.onSurfaceVariant) }, extra = heart, end = { AlbumQualityTags(app, songs) })
                }
            },
            foot = {
                if (a.overview != null) item(key = "about") {
                    Column(Modifier.padding(start = SIDE, end = SIDE, top = 26.dp)) { T("Información", 18, FontWeight.ExtraBold); Spacer(Modifier.height(6.dp)); T(a.overview, 13, c = S.onSurfaceVariant, m = Modifier.widthIn(max = 760.dp), lines = 40) }
                }
                if (more.isNotEmpty() && d != null) item(key = "more") {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = if (head) SIDE else 22.dp)) {
                        val n = ((maxWidth + 16.dp) / 166.dp).toInt().coerceIn(2, 8)
                        Column { Shelf("Más de ${a.artist}", null, more, n) { al, m -> AlbumCard(app, al, m, al.year?.toString().orEmpty()) } }
                    }
                }
            },
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Little room (a narrow window, or the panel open in a small one): the album at the head of its songs.
        if (maxWidth < 780.dp) table(true)
        else {
            val side = (maxWidth * 0.3f).coerceIn(270.dp, 350.dp); val high = maxHeight
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(side).fillMaxHeight()) {
                    Glow(app.images, a.art, 0.8f, S.surfaceContainerLow)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp)) {
                        val cover = minOf(side - 52.dp, (high - 300.dp).coerceAtLeast(140.dp)); val shape = RoundedCornerShape(20.dp)
                        Box(Modifier.size(cover).flies(app, "album:$id", a.art, 20.dp, stage = true).tap("Ver la portada en grande", a.art != null) { app.zoomed = ZoomedPicture(a.art, "Portada de ${a.title}") }) {
                            SoftCover(app, a.art, 800, Modifier.fillMaxSize(), shape, "Portada de ${a.title}", small = 400); MovingCover(app, a.art, Modifier.fillMaxSize(), shape)
                        }
                        Spacer(Modifier.height(20.dp))
                        T(a.title, if (a.title.length > 40) 20 else if (a.title.length > 18) 25 else 30, FontWeight.ExtraBold, lines = 4); Spacer(Modifier.height(2.dp)); artist(16, S.primary)
                        Spacer(Modifier.height(5.dp)); T(about, 13, c = S.onSurfaceVariant, lines = 2); Spacer(Modifier.height(18.dp))
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Btn(Icons.Rounded.PlayArrow, "Reproducir", true, songs.isNotEmpty(), play); Btn(Icons.Rounded.Shuffle, "Aleatorio", enabled = songs.isNotEmpty(), onClick = shuffle)
                        }
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            heart()
                            var at by remember { mutableStateOf(Offset.Zero) }
                            Tool(Icons.Rounded.MoreHoriz, "Más", 20, enabled = songs.isNotEmpty(), modifier = Modifier.onGloballyPositioned { if (it.isAttached) at = it.localToWindow(Offset(0f, it.size.height.toFloat())) }) { app.pc.menu = MenuAt(at, songs, null) }
                            Spacer(Modifier.width(10.dp)); AlbumQualityTags(app, songs)
                        }
                    }
                }
                Box(Modifier.weight(1f)) { table(false) }
            }
        }
    }
}

@Composable
internal fun PcPlaylist(app: AppState, id: String, name: String) {
    val r = read(app, "playlist:$id", "No se ha podido cargar la playlist.", app.pc.changes[id] ?: 0) { app.jellyfin.playlistSongs(id) }
    val list = r.orWait() ?: return
    var order by remember { mutableStateOf<Order?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    val context = PlayContext(PlayContext.Kind.PLAYLIST, name)
    val art = app.pc.playlists?.firstOrNull { it.id == id }?.art ?: app.playlistArt[id] ?: list.firstOrNull { it.art != null }?.art
    // Jellyfin says each song's place in the playlist when it lets change it.
    val mine = list.isNotEmpty() && list.all { it.entryId != null }
    PcTable(
        app, list, context, filter = filter, order = order, onOrder = { order = it }, without = setOf(Col.ADDED), side = SIDE, headItems = 1,
        onPlay = { app.markPlaylistPlayed(id) },
        remove = if (!mine) null else { gone ->
            val out = gone.mapNotNull { it.entryId }.toSet()
            r.set(list.filterNot { it.entryId in out })
            app.scope.launch {
                val ok = runCatching { app.jellyfin.removeFromPlaylist(id, out.toList()) }.onFailure { if (it is CancellationException) throw it }.isSuccess
                app.say(if (!ok) (if (out.size == 1) "Jellyfin no ha dejado quitarla de esta playlist." else "Jellyfin no ha dejado quitarlas de esta playlist.") else if (out.size == 1) "Quitada de «$name»" else "${out.size} canciones quitadas de «$name»")
                if (ok) app.pc.loadPlaylists() else r.again()
            }
        },
        onMove = if (!mine) null else { l ->
            r.set(l)
            app.scope.launch {
                val ok = runCatching { app.reorderPlaylist(id, l.mapNotNull { it.entryId }) }.getOrDefault(false)
                if (!ok) { app.say("Jellyfin no ha dejado cambiar el orden de esta playlist."); r.again() }
            }
        },
        head = {
            item(key = "head") {
                Header(app, art, name, onPlay = { app.markPlaylistPlayed(id); app.player?.play(list, 0, context) }, onShuffle = { app.markPlaylistPlayed(id); app.player?.play(list, -1, context, shuffle = true) },
                    onMenu = { app.pc.menu = MenuAt(it, list, null) }, some = list.isNotEmpty(),
                    under = { T("Playlist · ${countText(list.size)} · ${lengthText(list.sumOf { it.durationMs })}", 13, c = S.onSurfaceVariant) },
                    end = { FilterField(filter, "Filtrar esta playlist", Icons.Rounded.FilterList, app.pc.filterAsked, Modifier.width(190.dp), { app.pc.writing = it }) { filter = it } })
            }
            if (list.isEmpty()) item(key = "empty") { T("Esta playlist está vacía. Con el botón derecho sobre una canción puedes añadirla aquí.", 13, c = S.onSurfaceVariant, m = Modifier.padding(horizontal = SIDE, vertical = 12.dp), lines = 2) }
        },
    )
}

/** «Single», «EP» or «Álbum», by its title, as the phone's. */
internal fun kindOf(title: String): String {
    val t = title.lowercase()
    return if (listOf(" - single", "(single)", "[single]").any(t::endsWith)) "Single" else if (listOf(" - ep", " ep", "(ep)", "[ep]").any(t::endsWith)) "EP" else "Álbum"
}

/** An album's or a playlist's head: its cover, its name, what it is and its buttons, the cover's own light behind. */
@Composable
private fun Header(
    app: AppState, art: Art?, title: String, onPlay: () -> Unit, onShuffle: () -> Unit, onMenu: (Offset) -> Unit, some: Boolean,
    under: @Composable () -> Unit, extra: @Composable () -> Unit = {}, end: @Composable () -> Unit = {}, moves: Boolean = false, flies: String? = null,
) = Box(Modifier.fillMaxWidth().height(204.dp)) {
    Glow(app.images, art, 0.5f, S.surfaceContainerLow)
    Row(Modifier.fillMaxSize().padding(horizontal = SIDE), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.flies(app, flies, art, 14.dp, stage = true).tap("Ver la portada en grande", art != null) { app.zoomed = ZoomedPicture(art, "Portada de $title") }) { Cover(app.images, art, 400, Modifier.size(152.dp), RoundedCornerShape(14.dp), "Portada de $title"); if (moves) MovingCover(app, art, Modifier.size(152.dp), RoundedCornerShape(14.dp)) }
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            // A long name goes smaller rather than being cut.
            T(title, if (title.length > 44) 22 else if (title.length > 24) 28 else 38, FontWeight.ExtraBold, lines = 2); Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { under() }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Btn(Icons.Rounded.PlayArrow, "Reproducir", true, some, onPlay); Spacer(Modifier.width(6.dp)); Btn(Icons.Rounded.Shuffle, "Aleatorio", enabled = some, onClick = onShuffle)
                Spacer(Modifier.width(8.dp)); extra()
                var at by remember { mutableStateOf(Offset.Zero) }
                Tool(Icons.Rounded.MoreHoriz, "Más", 20, enabled = some, modifier = Modifier.onGloballyPositioned { if (it.isAttached) at = it.localToWindow(Offset(0f, it.size.height.toFloat())) }) { onMenu(at) }
                Spacer(Modifier.weight(1f)); end()
            }
        }
    }
}

/**
 * [art] very soft behind something, darkened into [into]. It is softened once, small, and drawn big: softening
 * the whole window again in every picture was most of the work of the full player (Rubén, 29-dic: smooth).
 */
@Composable
internal fun Glow(images: Images, art: Art?, strength: Float, into: Color?) {
    val b by produceState<ImageBitmap?>(art?.let { images.cached(it, 64) }?.let(Soft::of), art) {
        value = art?.let { images.load(it, 64) }?.let { withContext(Dispatchers.Default) { Soft.of(it) } }
    }
    Box(Modifier.fillMaxSize().clipToBounds()) {
        b?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = strength; scaleX = 1.3f; scaleY = 1.3f; clip = true; shape = RectangleShape }, contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low) }
        if (into != null) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(into.copy(alpha = 0.35f), into))))
    }
}

/** Covers already softened, the last ones: as Compose's blur of 60 over the whole window, in 256 of side. */
private object Soft {
    private const val SIDE = 256
    private val kept = object : LinkedHashMap<ImageBitmap, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ImageBitmap, ImageBitmap>?) = size > 12
    }

    @Synchronized
    fun of(cover: ImageBitmap): ImageBitmap = kept.getOrPut(cover) {
        val out = ImageBitmap(SIDE, SIDE)
        val whole = org.jetbrains.skia.Rect.makeWH(SIDE.toFloat(), SIDE.toFloat())
        val soft = org.jetbrains.skia.ImageFilter.makeBlur(SIDE * 0.027f, SIDE * 0.027f, org.jetbrains.skia.FilterTileMode.CLAMP, null, org.jetbrains.skia.IRect.makeWH(SIDE, SIDE))
        org.jetbrains.skia.Image.makeFromBitmap(cover.asSkiaBitmap()).use { img ->
            val side = minOf(img.width, img.height).toFloat()
            val from = org.jetbrains.skia.Rect.makeXYWH((img.width - side) / 2, (img.height - side) / 2, side, side)
            org.jetbrains.skia.Paint().use { p ->
                p.imageFilter = soft
                org.jetbrains.skia.Canvas(out.asSkiaBitmap()).use { it.drawImageRect(img, from, whole, org.jetbrains.skia.SamplingMode.LINEAR, p, true) }
            }
        }
        soft.close()
        out
    }
}

// ----------------------------------------------------------------------------------- Radio

@Composable
internal fun PcRadio(app: AppState) {
    var ready by remember { mutableStateOf(app.stations.isNotEmpty() || app.prefs.radioSeeded) }
    LaunchedEffect(Unit) { runCatching { app.seedStations() }.onFailure { if (it is CancellationException) throw it }; ready = true }
    val stations = app.stations
    if (stations.isEmpty() && !ready) return Waiting()
    val state = LocalStill.current
    val onAir = state.current?.id?.takeIf { Radio.isRadio(it) }
    LaunchedEffect(onAir) { onAir?.removePrefix(Radio.PREFIX)?.let(app::heardRadio) }
    val more = app.kalenaStations.filter { k -> stations.none { it.uuid == k.uuid } }
    val grid = rememberLazyGridState()
    KeyScroll(app, grid)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Adaptive(132.dp), Modifier.fillMaxSize(), grid, PaddingValues(start = SIDE, end = SIDE, top = 14.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Radio", 28, FontWeight.ExtraBold, m = Modifier.weight(1f))
                    Btn(null, "Ordenar y quitar") { app.pc.windowPage = false; app.settingsSection = SettingsSection.RADIO; app.open(Route.Settings); app.settingsSection = SettingsSection.RADIO }
                }
            }
            if (stations.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { T("Añade abajo las emisoras que quieras escuchar.", 13, c = S.onSurfaceVariant) }
            itemsIndexed(stations, key = { _, s -> s.uuid }) { i, s ->
                val on = onAir == Radio.PREFIX + s.uuid
                val source = remember { MutableInteractionSource() }
                val hover by source.collectIsHoveredAsState()
                Column(Modifier.hoverable(source).tap("Escuchar ${s.name}", source = source) { if (on) app.player?.togglePause() else app.playRadio(i) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).then(if (on) Modifier.border(3.dp, S.primary, RoundedCornerShape(17.dp)).padding(5.dp) else Modifier)) {
                        StationLogo(app, s, Modifier.fillMaxSize())
                        if (hover) PlayDot(if (on && state.playing) "Parar ${s.name}" else "Escuchar ${s.name}", if (on && state.playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, 38.dp, Modifier.align(Alignment.BottomEnd).padding(8.dp)) { if (on) app.player?.togglePause() else app.playRadio(i) }
                        else if (on && state.playing) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(CircleShape).background(S.primary).padding(6.dp)) { I(Icons.Rounded.GraphicEq, 16, S.onPrimary) }
                    }
                    Spacer(Modifier.height(7.dp)); T(s.name, 13, FontWeight.SemiBold, if (on) S.primary else S.onSurface)
                    T(if (on) (state.liveTitle?.takeIf { it.isNotBlank() } ?: if (state.playing) "En directo" else "Parada") else "", 12, c = S.onSurfaceVariant)
                }
            }
            if (more.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { T("Más emisoras", 21, FontWeight.ExtraBold, m = Modifier.padding(top = 10.dp)) }
                items(more, key = { "k" + it.uuid }) { s ->
                    Column {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                            StationLogo(app, s, Modifier.fillMaxSize())
                            PlayDot("Añadir ${s.name}", Icons.Rounded.Add, 34.dp, Modifier.align(Alignment.BottomEnd).padding(8.dp)) { app.addStation(s); app.say("«${s.name}» añadida a Radio") }
                        }
                        Spacer(Modifier.height(7.dp)); T(s.name, 13, FontWeight.SemiBold)
                    }
                }
            }
        }
        ListScrollbar(rememberScrollbarAdapter(grid))
    }
}

/** The ones of [all] whose [text] has every word of [words]. */
internal fun <T> matching(all: List<T>, words: String, text: (T) -> String): List<T> {
    val w = plain(words).split(' ').filter { it.isNotBlank() }
    return if (w.isEmpty()) all else all.filter { x -> plain(text(x)).let { t -> w.all { it in t } } }
}
