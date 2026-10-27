package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.LibraryTab
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Album
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Artist
import com.rubengb.kalena.desktop.data.LibrarySort
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Playlist
import com.rubengb.kalena.desktop.data.SearchResults
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.lengthText
import com.rubengb.kalena.desktop.data.songsText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** A screen's big title (Kalena's letters in Galaxy). */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = LocalLook.current.display, lineHeight = 52.sp, modifier = modifier)
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
}

@Composable
private fun Problem(text: String, onRetry: (() -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(text, color = LocalLook.current.textSecondary, fontSize = 15.sp)
    if (onRetry != null) {
        Spacer(Modifier.height(12.dp))
        PillButton("Reintentar", null, onRetry, primary = false)
    }
}

/** A card of an album, playlist or artist in a grid. */
@Composable
private fun Card(app: AppState, art: Art?, title: String, subtitle: String?, round: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(6.dp)) {
        Cover(app.images, art, 400, Modifier.fillMaxWidth().aspectRatio(1f), shape = if (round) CircleShape else RoundedCornerShape(12.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) Text(subtitle, color = LocalLook.current.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------------- Biblioteca

/** «Biblioteca» (design «Ventana principal»): songs, albums, artists and playlists, with the chips and play / shuffle. */
@Composable
fun LibraryScreen(app: AppState, tab: LibraryTab) {
    val look = LocalLook.current
    var sort by remember { mutableStateOf(LibrarySort.TITLE) }
    var grid by remember { mutableStateOf(true) }
    val songs = remember(tab, sort) { mutableStateListOf<Song>() }
    val albums = remember(tab, sort) { mutableStateListOf<Album>() }
    val artists = remember(tab) { mutableStateListOf<Artist>() }
    val playlists = remember(tab) { mutableStateListOf<Playlist>() }
    var loading by remember(tab, sort) { mutableStateOf(true) }
    var end by remember(tab, sort) { mutableStateOf(false) }
    var problem by remember(tab, sort) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    // Jellyfin's place in the artists' list (the repeated ones are not shown, so it is not the size).
    var artistsRead by remember(tab) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    fun loadMore() {
        if (end) return
        loading = true
        scope.launch {
            try {
                when (tab) {
                    LibraryTab.SONGS -> app.jellyfin.songs(sort, songs.size).also { songs += it; end = it.size < 200 }
                    LibraryTab.ALBUMS -> app.jellyfin.albums(sort, albums.size).also { albums += it; end = it.size < 200 }
                    LibraryTab.ARTISTS -> app.jellyfin.artists(artistsRead).also { more ->
                        artistsRead += more.size
                        val shown = artists.map { it.id }.toSet()
                        artists += more.filter { it.id !in shown }.distinctBy { it.id }
                        end = more.size < 300
                    }
                    LibraryTab.PLAYLISTS -> app.jellyfin.playlists().also { playlists += it; end = true }
                }
            } catch (e: Exception) {
                problem = failureText(e, "No se ha podido cargar.") ?: throw e
            }
            loading = false
        }
    }
    LaunchedEffect(tab, sort, attempt) { loadMore() }

    // Galaxy (Windows list 2, G3/G6): the section's name only in the bar of sections, and the
    // look of each section in «Visualización».
    val view = app.view(tab.name)
    val showGrid = if (look.galaxy) view.mode == "GRID" else grid
    Column(Modifier.fillMaxSize().padding(start = if (look.galaxy) 48.dp else 32.dp, end = if (look.galaxy) 48.dp else 32.dp, top = if (look.galaxy) 16.dp else 24.dp)) {
        if (!look.galaxy) Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("Biblioteca", Modifier.weight(1f))
            RoundButton(Icons.Rounded.Search, "Buscar en la biblioteca", { app.go(Route.Search) }, iconSize = 18.dp, background = Color.White.copy(alpha = 0.08f))
            Spacer(Modifier.width(8.dp))
            if (tab != LibraryTab.SONGS) RoundButton(if (grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView, if (grid) "Cambiar a lista" else "Cambiar a cuadrícula",
                { grid = !grid }, iconSize = 18.dp, background = Color.White.copy(alpha = 0.08f))
        }
        // Galaxy (Windows list 3, point 2): each section shows only its own things; which section
        // is open is in the bar at the top, not repeated here.
        if (!look.galaxy) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
            LibraryTab.entries.forEach { t ->
                Column(Modifier.clickable { app.go(Route.Library(t)) }.pointerHoverIcon(PointerIcon.Hand)) {
                    Text(t.label, color = if (t == tab) Color.White else Color.White.copy(alpha = 0.65f), fontSize = 15.sp,
                        fontWeight = if (t == tab) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(vertical = 10.dp))
                    Box(Modifier.width((t.label.length * 8.6).dp).height(3.dp).background(if (t == tab) look.highlight else Color.Transparent))
                }
            }
        }
        // Galaxy: «Visualización» at the right of the section's own row (with the chips, if it has them).
        if (look.galaxy && tab != LibraryTab.SONGS && tab != LibraryTab.ALBUMS) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { ViewButton(app, tab.name, tab.label, orders = false) }
        }
        if (tab == LibraryTab.SONGS || tab == LibraryTab.ALBUMS) {
            Row(Modifier.fillMaxWidth().padding(top = if (look.galaxy) 0.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("Título", sort == LibrarySort.TITLE) { sort = LibrarySort.TITLE }
                Chip("Favoritos", sort == LibrarySort.FAVORITES) { sort = LibrarySort.FAVORITES }
                Chip("Año", sort == LibrarySort.YEAR) { sort = LibrarySort.YEAR }
                Spacer(Modifier.weight(1f))
                if (look.galaxy && tab == LibraryTab.ALBUMS) ViewButton(app, tab.name, tab.label, orders = false)
                if (tab == LibraryTab.SONGS) {
                    val ctx = PlayContext(PlayContext.Kind.LIBRARY, "Tu biblioteca")
                    PillButton("Reproducir", Icons.Rounded.PlayArrow, { app.player?.play(songs.toList(), 0, ctx) }, primary = true)
                    PillButton("Aleatorio", Icons.Rounded.Shuffle, { app.player?.play(songs.toList(), -1, ctx, shuffle = true) }, primary = false)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        when {
            problem != null && songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty() ->
                Problem(problem!!) { problem = null; end = false; attempt++ }
            tab == LibraryTab.SONGS -> {
                val list = rememberLazyListState()
                LaunchedEffect(list) {
                    snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collectLatest { last ->
                        if (!loading && !end && last >= songs.size - 20) loadMore()
                    }
                }
                ScrollList(app, Modifier.fillMaxSize(), state = list) {
                    itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
                        SongRow(app, s, onPlay = { app.player?.play(songs.toList(), i, PlayContext(PlayContext.Kind.LIBRARY, "Tu biblioteca")) }, accent = LocalLook.current.highlight)
                    }
                    if (loading) item { Loading() }
                    if (!loading && songs.isEmpty()) item { Problem(if (sort == LibrarySort.FAVORITES) "No tienes canciones favoritas." else "No hay canciones.") }
                }
            }
            else -> {
                val state = rememberLazyGridState()
                val count = when (tab) { LibraryTab.ALBUMS -> albums.size; LibraryTab.ARTISTS -> artists.size; else -> playlists.size }
                LaunchedEffect(state) {
                    snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collectLatest { last ->
                        if (!loading && !end && last >= count - 20) loadMore()
                    }
                }
                val cells = when {
                    !showGrid -> GridCells.Adaptive(1000.dp)
                    look.galaxy && view.columns > 0 -> GridCells.Fixed(view.columns)
                    else -> GridCells.Adaptive(180.dp)
                }
                ScrollGrid(app, cells, Modifier.fillMaxSize(), state = state, spacing = if (look.galaxy) view.gap() else 12.dp) {
                    when (tab) {
                        LibraryTab.ALBUMS -> items(albums, key = { it.id }) { a ->
                            if (showGrid) Card(app, a.art, a.title, listOfNotNull(a.artist.ifBlank { null }, a.year?.toString()).joinToString(" · ")) { app.go(Route.Album(a.id)) }
                            else ListItem(app, a.art, a.title, a.artist, round = false) { app.go(Route.Album(a.id)) }
                        }
                        LibraryTab.ARTISTS -> items(artists, key = { it.id }) { a ->
                            if (showGrid) Card(app, a.art, a.name, null, round = true) { app.go(Route.Artist(a.id, a.name)) }
                            else ListItem(app, a.art, a.name, null, round = true) { app.go(Route.Artist(a.id, a.name)) }
                        }
                        else -> items(playlists, key = { it.id }) { p ->
                            if (showGrid && look.galaxy) PlaylistCard(app, p) { app.go(Route.Playlist(p.id, p.name)) }
                            else if (showGrid) Card(app, p.art, p.name, p.songCount?.let(::songsText)) { app.go(Route.Playlist(p.id, p.name)) }
                            else ListItem(app, p.art, p.name, p.songCount?.let(::songsText), round = false) { app.go(Route.Playlist(p.id, p.name)) }
                        }
                    }
                    if (loading) item(span = { GridItemSpan(maxLineSpan) }) { Loading() }
                }
            }
        }
    }
}

@Composable
private fun ListItem(app: AppState, art: Art?, title: String, subtitle: String?, round: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand), verticalAlignment = Alignment.CenterVertically) {
        Cover(app.images, art, 96, Modifier.size(46.dp), shape = if (round) CircleShape else RoundedCornerShape(8.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = LocalLook.current.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------------------------------------------------------------------------------- Álbum, playlist

/**
 * The top of an album or playlist (design «Página de álbum»): glows of the cover's colour
 * (Galaxy) or the colour fading into the page (Inmersivo), the cover, its kind, name, artist,
 * numbers and «Reproducir» / «Aleatorio».
 */
@Composable
private fun CollectionHeader(
    app: AppState,
    art: Art?,
    kind: String,
    title: String,
    artist: String?,
    meta: String,
    favorite: Boolean?,
    onFavorite: () -> Unit,
    onArtist: (() -> Unit)?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    showCover: Boolean = true,
) {
    val look = LocalLook.current
    if (look.galaxy) {
        GalaxyCollectionHeader(app, art, kind.lowercase().replaceFirstChar { it.uppercase() }, title, artist, meta, playlist = kind == "PLAYLIST",
            favorite = favorite, onFavorite = onFavorite, onArtist = onArtist, onPlay = onPlay, onShuffle = onShuffle, showCover = showCover)
        return
    }
    val colour = coverColour(app.images, art)
    val accent = look.accent(colour)
    Box(Modifier.fillMaxWidth().height(380.dp)) {
        if (look.galaxy) {
            Glows(accent, Glow(0.12f, 0.1f, 1.1f, 0.55f), Glow(0.55f, 0.15f, 0.9f, 0.22f))
        } else {
            val c = colour ?: Color(0xFF5A2316)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.6f), look.background))))
        }
        Box(Modifier.matchParentSize().padding(top = 280.dp).background(Brush.verticalGradient(listOf(Color.Transparent, look.background))))
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            if (app.canGoBack) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", app::back)
            Spacer(Modifier.weight(1f))
            if (favorite != null) RoundButton(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) "Quitar de favoritos" else "Añadir a favoritos", onFavorite,
                tint = if (favorite && look.galaxy) accent else Color.White)
        }
        Cover(app.images, art, 600, Modifier.offset(40.dp, 84.dp).size(240.dp).shadow(24.dp, RoundedCornerShape(18.dp)), shape = RoundedCornerShape(18.dp))
        Column(Modifier.offset(316.dp, 104.dp).padding(end = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(kind, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, letterSpacing = 1.sp)
            Text(title, color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold, fontFamily = look.display, lineHeight = 60.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (artist != null) Text(artist, color = if (look.galaxy) Look.lighter(accent, 0.25f) else Color.White.copy(alpha = 0.85f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                modifier = if (onArtist != null) Modifier.clickable(onClick = onArtist).pointerHoverIcon(PointerIcon.Hand) else Modifier)
            Text(meta, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
        }
        Row(Modifier.offset(316.dp, 280.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Reproducir", Icons.Rounded.PlayArrow, onPlay, primary = true, height = 44.dp)
            PillButton("Aleatorio", Icons.Rounded.Shuffle, onShuffle, primary = false, height = 44.dp)
        }
    }
}

@Composable
fun AlbumScreen(app: AppState, id: String) {
    var album by remember(id) { mutableStateOf<Album?>(null) }
    var songs by remember(id) { mutableStateOf<List<Song>?>(null) }
    var problem by remember(id) { mutableStateOf<String?>(null) }
    var favorite by remember(id) { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(id, attempt) {
        try {
            album = app.jellyfin.album(id).also { favorite = it.favorite }
            songs = app.jellyfin.albumSongs(id)
        } catch (e: Exception) {
            problem = failureText(e, "No se ha podido cargar.") ?: throw e
        }
    }
    val a = album
    val list = songs
    if (a == null || list == null) {
        if (problem != null) Problem(problem!!) { problem = null; attempt++ } else Loading()
        return
    }
    val ctx = PlayContext(PlayContext.Kind.ALBUM, a.title)
    val accent = LocalLook.current.accent(coverColour(app.images, a.art))
    // Galaxy (Windows list 3, point 3): the cover big and fixed at the right.
    if (LocalLook.current.galaxy) WithSidePicture(app, a.art, "Carátula de ${a.title}") { atSide -> AlbumList(app, a, list, favorite, { favorite = it }, ctx, accent, showCover = !atSide) }
    else AlbumList(app, a, list, favorite, { favorite = it }, ctx, accent, showCover = true)
}

@Composable
private fun AlbumList(app: AppState, a: Album, list: List<Song>, favorite: Boolean, setFavorite: (Boolean) -> Unit, ctx: PlayContext, accent: Color, showCover: Boolean) {
    ScrollList(app, Modifier.fillMaxSize()) {
        item {
            CollectionHeader(
                app, a.art, "ÁLBUM", a.title, a.artist,
                listOfNotNull(a.year?.toString(), songsText(list.size), lengthText(list.sumOf { it.durationMs })).joinToString(" · "),
                favorite, { app.favorite(a.id, !favorite) { setFavorite(it) } },
                a.artistId?.let { aid -> { app.go(Route.Artist(aid, a.artist)) } },
                { app.player?.play(list, 0, ctx) }, { app.player?.play(list, -1, ctx, shuffle = true) },
                showCover = showCover,
            )
        }
        val discs = list.mapNotNull { it.disc }.distinct().size > 1
        var lastDisc: Int? = null
        list.forEachIndexed { i, s ->
            if (discs && s.disc != lastDisc) {
                lastDisc = s.disc
                item { Text("Disco ${s.disc ?: 1}", color = LocalLook.current.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 32.dp, top = 16.dp, bottom = 4.dp)) }
            }
            item(key = s.id) {
                Box(Modifier.padding(horizontal = 32.dp)) {
                    SongRow(app, s, onPlay = { app.player?.play(list, i, ctx) }, accent = accent, number = s.track ?: (i + 1),
                        subtitle = s.artistLine, height = 60)
                }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
fun PlaylistScreen(app: AppState, id: String, name: String) {
    // The playlist's own cover (Jellyfin's, as in the list of playlists), else its first song's.
    val artOf = remember(id) { app.playlistArt[id] }
    var songs by remember(id) { mutableStateOf<List<Song>?>(null) }
    var problem by remember(id) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(id, attempt) {
        try { songs = app.jellyfin.playlistSongs(id) } catch (e: Exception) { problem = failureText(e, "No se ha podido cargar la playlist.") ?: throw e }
    }
    val list = songs ?: run { if (problem != null) Problem(problem!!) { problem = null; attempt++ } else Loading(); return }
    val ctx = PlayContext(PlayContext.Kind.PLAYLIST, name)
    val galaxy = LocalLook.current.galaxy
    val art = artOf ?: list.firstOrNull { it.art != null }?.art
    // Played from here: «Última escuchada» (Windows list 3, point 10, as on the phone).
    fun play(i: Int, shuffle: Boolean = false) {
        app.markPlaylistPlayed(id)
        app.player?.play(list, i, ctx, shuffle = shuffle)
    }
    // Windows list 3, point 10: the songs placed by dragging them (Galaxy), changing the playlist in
    // Jellyfin (as on the phone); if Jellyfin does not let, it goes back as it was.
    val scope = rememberCoroutineScope()
    val keys = list.mapIndexed { i, s -> s.entryId ?: "$i:${s.id}" }
    val drag = remember(id) { DragOrder(keys) }
    LaunchedEffect(keys) { drag.reset(keys) }
    val bySong = keys.zip(list).toMap()
    val shown = drag.items.mapNotNull(bySong::get)
    val canDrag = galaxy && list.all { it.entryId != null }
    val dropped: (List<String>) -> Unit = { order ->
        songs = order.mapNotNull(bySong::get)
        scope.launch {
            val ok = runCatching { app.reorderPlaylist(id, order) }.getOrDefault(false)
            if (!ok) {
                app.say("Jellyfin no ha dejado cambiar el orden de esta playlist.")
                attempt++
            }
        }
    }
    ScrollList(app, Modifier.fillMaxSize()) {
        item {
            CollectionHeader(app, art, "PLAYLIST", name, null, listOf(songsText(shown.size), lengthText(shown.sumOf { it.durationMs })).joinToString(" · "),
                null, {}, null, { play(0) }, { play(-1, shuffle = true) })
        }
        // Galaxy (Windows list 2, G8): Windows 11's list, with its columns.
        if (galaxy) item { Box(Modifier.padding(start = 48.dp, end = 48.dp, top = 16.dp)) { Column { SongTableHead() } } }
        itemsIndexed(shown, key = { i, s -> s.entryId ?: "$i:${s.id}" }) { i, s ->
            if (galaxy) Box(Modifier.padding(horizontal = 48.dp).dragToOrder(drag, s.entryId ?: "$i:${s.id}", canDrag, dropped)) { SongTableRow(app, i + 1, s) { play(i) } }
            else Box(Modifier.padding(horizontal = 32.dp)) { SongRow(app, s, onPlay = { play(i) }, accent = LocalLook.current.highlight) }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

// ---------------------------------------------------------------------------------- Artista

@Composable
fun ArtistScreen(app: AppState, id: String, name: String) {
    var albums by remember(id) { mutableStateOf<List<Album>?>(null) }
    var top by remember(id) { mutableStateOf<List<Song>>(emptyList()) }
    var problem by remember(id) { mutableStateOf<String?>(null) }
    // Windows list 3, point 3: the artist's own photo (else their first album's cover).
    var photo by remember(id) { mutableStateOf<Art?>(null) }
    LaunchedEffect(id) {
        try {
            albums = app.jellyfin.artistAlbums(id)
            top = app.jellyfin.artistSongs(id)
        } catch (e: Exception) {
            problem = failureText(e, "No se ha podido cargar.") ?: throw e
        }
        photo = runCatching { app.jellyfin.artistArt(id) }.getOrNull()
    }
    val look = LocalLook.current
    val list = albums ?: run { if (problem != null) Problem(problem!!) else Loading(); return }
    val ctx = PlayContext(PlayContext.Kind.ARTIST, name)
    val art = list.firstOrNull()?.art
    val accent = look.accent(coverColour(app.images, art))
    if (look.galaxy) {
        val picture = photo ?: art
        WithSidePicture(app, picture, "Foto de $name") { atSide -> GalaxyArtist(app, name, picture.takeUnless { atSide }, top, list, ctx, accent) }
        return
    }
    ScrollGrid(app, GridCells.Adaptive(180.dp), Modifier.fillMaxSize()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().height(260.dp)) {
                // Galaxy on Windows: no glows (Windows list 2, G1); back is in the bar of sections.
                if (!look.galaxy) Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
                    if (app.canGoBack) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", app::back)
                }
                Column(Modifier.align(Alignment.BottomStart).padding(start = 40.dp, bottom = 24.dp)) {
                    Text("ARTISTA", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, letterSpacing = 1.sp)
                    Text(name, color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold, fontFamily = look.display, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("Reproducir", Icons.Rounded.PlayArrow, { app.player?.play(top, 0, ctx) }, primary = true, height = 44.dp)
                        PillButton("Aleatorio", Icons.Rounded.Shuffle, { app.player?.play(top, -1, ctx, shuffle = true) }, primary = false, height = 44.dp)
                    }
                }
            }
        }
        if (top.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Canciones populares", Modifier.padding(horizontal = 32.dp)) }
            top.take(8).forEachIndexed { i, s ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "t$i") {
                    Box(Modifier.padding(horizontal = 32.dp)) { SongRow(app, s, onPlay = { app.player?.play(top, i, ctx) }, accent = accent) }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Álbumes", Modifier.padding(horizontal = 32.dp)) }
        items(list, key = { it.id }) { a ->
            Box(Modifier.padding(start = 26.dp, end = 26.dp)) { Card(app, a.art, a.title, a.year?.toString()) { app.go(Route.Album(a.id)) } }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(32.dp)) }
    }
}

/**
 * An artist in Galaxy (Windows list 3, point 3): the name, «Reproducir» and «Aleatorio», the
 * popular songs and the albums; the photo at the right (or here, at the top, when [picture] is
 * given: a narrow window).
 */
@Composable
private fun GalaxyArtist(app: AppState, name: String, picture: Art?, top: List<Song>, list: List<Album>, ctx: PlayContext, accent: Color) {
    ScrollGrid(app, GridCells.Adaptive(180.dp), Modifier.fillMaxSize()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
                if (picture != null) {
                    Cover(app.images, picture, 600, Modifier.size(200.dp).shadow(8.dp, RoundedCornerShape(8.dp)), shape = RoundedCornerShape(8.dp), description = "Foto de $name")
                    Spacer(Modifier.width(28.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Artista", style = Fluent.style(12, color = Fluent.textSecondary))
                    Text(name, style = Fluent.style(40, FontWeight.SemiBold).copy(lineHeight = 52.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(albumsText(list.size), style = Fluent.style(14, color = Fluent.textSecondary))
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTextButton(Icons.Rounded.PlayArrow, "Reproducir", { app.player?.play(top, 0, ctx) }, accent = true)
                        IconTextButton(Icons.Rounded.Shuffle, "Aleatorio", { app.player?.play(top, -1, ctx, shuffle = true) }, accent = false)
                    }
                }
            }
        }
        if (top.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Canciones populares", Modifier.padding(horizontal = 48.dp)) }
            top.take(8).forEachIndexed { i, s ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "t$i") {
                    Box(Modifier.padding(horizontal = 48.dp)) { SongRow(app, s, onPlay = { app.player?.play(top, i, ctx) }, accent = accent) }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Álbumes", Modifier.padding(horizontal = 48.dp)) }
        items(list, key = { it.id }) { a ->
            Box(Modifier.padding(start = 42.dp, end = 42.dp)) { Card(app, a.art, a.title, a.year?.toString()) { app.go(Route.Album(a.id)) } }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(32.dp)) }
    }
}

private fun albumsText(n: Int) = if (n == 1) "1 álbum" else "$n álbumes"

// ---------------------------------------------------------------------------------- Playlists, Buscar

@Composable
fun PlaylistsScreen(app: AppState) {
    var lists by remember { mutableStateOf<List<Playlist>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val look = LocalLook.current
    LaunchedEffect(Unit) {
        // The order chosen on the phone too (Windows list 3, point 10).
        app.syncPlaylistOrder()
        try {
            lists = app.jellyfin.playlists().also { l -> l.forEach { p -> p.art?.let { app.playlistArt[p.id] = it } } }
        } catch (e: Exception) {
            problem = failureText(e, "No se han podido cargar las playlists.") ?: throw e
        }
    }
    Column(Modifier.fillMaxSize().padding(start = if (look.galaxy) 48.dp else 32.dp, end = if (look.galaxy) 48.dp else 32.dp, top = if (look.galaxy) 16.dp else 24.dp)) {
        // Galaxy (Windows list 2): the name of the section only in its bar; «Visualización» here.
        val view = app.view("PLAYLISTS")
        if (look.galaxy) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ViewButton(app, "PLAYLISTS", "Playlists", orders = true, shown = { lists?.let { app.playlistOrder.apply(it) }.orEmpty().map { it.id } })
            }
        } else {
            ScreenTitle("Playlists")
        }
        Spacer(Modifier.height(16.dp))
        val all = lists ?: run { if (problem != null) Problem(problem!!) else Loading(); return@Column }
        if (all.isEmpty()) Problem("Todavía no tienes playlists.")
        // Windows list 3, point 10: the phone's order (shared through Jellyfin); with «Personalizado»,
        // the playlists are placed by dragging them (Galaxy).
        val ordered = remember(all, app.playlistOrder) { app.playlistOrder.apply(all) }
        val byId = remember(all) { all.associateBy { it.id } }
        val drag = remember { DragOrder(ordered.map { it.id }) }
        LaunchedEffect(ordered) { drag.reset(ordered.map { it.id }) }
        val l = drag.items.mapNotNull(byId::get)
        val canDrag = look.galaxy && app.playlistOrder.sort == com.rubengb.kalena.desktop.data.PlaylistSort.CUSTOM
        val dropped: (List<String>) -> Unit = { ids -> app.setPlaylistCustom(ids) }
        if (look.galaxy && view.mode == "LIST") {
            ScrollList(app, Modifier.fillMaxSize()) {
                items(l, key = { it.id }) { p ->
                    Box(Modifier.dragToOrder(drag, p.id, canDrag, dropped)) {
                        ListItem(app, p.art, p.name, p.songCount?.let(::songsText), round = false) { app.go(Route.Playlist(p.id, p.name)) }
                    }
                }
            }
            return@Column
        }
        val cells = if (look.galaxy && view.columns > 0) GridCells.Fixed(view.columns) else GridCells.Adaptive(180.dp)
        ScrollGrid(app, cells, Modifier.fillMaxSize(), spacing = if (look.galaxy) view.gap() else 12.dp) {
            items(l, key = { it.id }) { p ->
                if (look.galaxy) Box(Modifier.dragToOrder(drag, p.id, canDrag, dropped)) { PlaylistCard(app, p) { app.go(Route.Playlist(p.id, p.name)) } }
                else Card(app, p.art, p.name, p.songCount?.let(::songsText)) { app.go(Route.Playlist(p.id, p.name)) }
            }
        }
    }
}

/**
 * A playlist in Galaxy (Windows list 2, G7 and point 2): its cover with the frame and Kalena's
 * logo, and under it what «Nombre de las playlists» says (the name, the songs, both or nothing).
 */
@Composable
fun PlaylistCard(app: AppState, p: Playlist, onClick: () -> Unit) {
    val names = app.playlistNames
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = p.name, onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(6.dp)) {
        PlaylistCover(app, p.art, p.name, Modifier.fillMaxWidth().aspectRatio(1f))
        if (names.nameBelow || names.countBelow) Spacer(Modifier.height(8.dp))
        if (names.nameBelow) Text(p.name, style = Fluent.style(14, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (names.countBelow) p.songCount?.let { Text(songsText(it), style = Fluent.style(12, color = Fluent.textSecondary), maxLines = 1) }
    }
}

@Composable
fun SearchScreen(app: AppState) {
    // Galaxy (Windows list 2, G3): what is typed in the bar's «Buscar».
    val galaxy = LocalLook.current.galaxy
    var own by remember { mutableStateOf("") }
    val term = if (galaxy) app.searchTerm else own
    var results by remember { mutableStateOf(SearchResults()) }
    var searching by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!galaxy) runCatching { focus.requestFocus() } }
    LaunchedEffect(term) {
        if (term.isBlank()) { results = SearchResults(); return@LaunchedEffect }
        delay(300)
        searching = true
        // A search cancelled by the next letter typed is not a failure (Jorge's list 1, point 5).
        results = try {
            app.jellyfin.search(term.trim())
        } catch (e: Exception) {
            app.say(failureText(e, "No se ha podido buscar.") ?: throw e)
            SearchResults()
        } finally {
            searching = false
        }
    }
    Column(Modifier.fillMaxSize().padding(start = if (galaxy) 48.dp else 32.dp, end = if (galaxy) 48.dp else 32.dp, top = if (galaxy) 8.dp else 24.dp)) {
        if (!galaxy) ScreenTitle("Buscar")
        if (!galaxy) OutlinedTextField(
            term, { own = it }, singleLine = true, placeholder = { Text("Canciones, álbumes, artistas o playlists") },
            leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).focusRequester(focus),
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.White.copy(alpha = 0.5f), unfocusedBorderColor = Color.White.copy(alpha = 0.2f), cursorColor = Color.White),
        )
        if (searching) Loading()
        val r = results
        if (!searching && term.isNotBlank() && r.isEmpty) Problem("No se ha encontrado nada para «$term».")
        ScrollList(app, Modifier.fillMaxSize().padding(top = 8.dp)) {
            if (r.songs.isNotEmpty()) {
                item { SectionTitle("Canciones") }
                itemsIndexed(r.songs.take(10)) { i, s -> SongRow(app, s, onPlay = { app.player?.play(r.songs, i, PlayContext(PlayContext.Kind.SEARCH, "Búsqueda")) }, accent = LocalLook.current.highlight) }
            }
            if (r.albums.isNotEmpty()) {
                item { SectionTitle("Álbumes") }
                items(r.albums.take(10)) { a -> ListItem(app, a.art, a.title, a.artist, round = false) { app.go(Route.Album(a.id)) } }
            }
            if (r.artists.isNotEmpty()) {
                item { SectionTitle("Artistas") }
                items(r.artists.take(10)) { a -> ListItem(app, a.art, a.name, null, round = true) { app.go(Route.Artist(a.id, a.name)) } }
            }
            if (r.playlists.isNotEmpty()) {
                item { SectionTitle("Playlists") }
                items(r.playlists) { p -> ListItem(app, p.art, p.name, p.songCount?.let(::songsText), round = false) { app.go(Route.Playlist(p.id, p.name)) } }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

// ---------------------------------------------------------------------------------- Ajustes

@Composable
fun SettingsScreen(app: AppState) {
    val look = LocalLook.current
    ScrollList(app, Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 24.dp)) {
        item { ScreenTitle("Ajustes") }
        item { SectionTitle("Estilo") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StyleOption("Galaxy", "Oscuro, con el color de la carátula", look.galaxy) { app.setStyle(true) }
                StyleOption("Inmersivo", "La carátula difuminada detrás", !look.galaxy) { app.setStyle(false) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reducir movimiento", color = Color.White, fontSize = 15.sp)
                    Text("Las ondas de la barra no se mueven", color = look.textSecondary, fontSize = 13.sp)
                }
                Switch(app.prefs.reduceMotion, app::setReduceMotion, colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = Color(0xFF111111)))
            }
        }
        item { SectionTitle("Cuenta") }
        item {
            Column {
                Text(app.session?.userName ?: "", color = Color.White, fontSize = 15.sp)
                Text(app.session?.server ?: "", color = look.textSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                PillButton("Cerrar sesión", null, app::signOut, primary = false)
            }
        }
        // Inicio y barra, Minirreproductor (Windows list 2, points 1, 2 and 4): general.
        item { GeneralSettings(app) }
        // Windows list 3, point 9: the stations of Radio.
        item { RadioSettings(app) }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

/**
 * «Actualizaciones», its own page from the profile (Windows list 3, point 1; before, at the end of
 * Ajustes): Windows' business, in Windows' own look (nothing of the phone's design).
 */
@Composable
fun UpdatesScreen(app: AppState) {
    ScrollList(app, Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 24.dp)) {
        item { UpdatePanel(app, Modifier.padding(bottom = 32.dp)) }
    }
}

@Composable
private fun StyleOption(title: String, text: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(260.dp).clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = if (selected) 0.12f else 0.05f))
            .border(if (selected) 2.dp else 1.dp, Color.White.copy(alpha = if (selected) 0.8f else 0.15f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(16.dp),
    ) {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = if (title == "Galaxy") KalenaFont else null)
        Text(text, color = LocalLook.current.textSecondary, fontSize = 13.sp)
    }
}

// ---------------------------------------------------------------------------------- Entrar

/** Signing in to Jellyfin: the server, the user and the password (sent once, never kept). */
@Composable
fun LoginScreen(app: AppState) {
    val look = LocalLook.current
    var server by remember { mutableStateOf(app.prefs.server ?: "") }
    var user by remember { mutableStateOf(app.prefs.userName ?: "") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun go() {
        if (busy || server.isBlank() || user.isBlank()) return
        busy = true
        problem = null
        scope.launch {
            try {
                val s = app.jellyfin.signIn(server, user, password)
                password = ""
                app.signedIn(s)
            } catch (e: Exception) {
                problem = failureText(e, "No se ha podido iniciar sesión.") ?: throw e
            }
            busy = false
        }
    }
    Box(Modifier.fillMaxSize().background(look.background)) {
        Glows(Color(0xFF3FA7A0), Glow(0.3f, 0.2f, 0.7f, 0.25f), Glow(0.75f, 0.8f, 0.6f, 0.15f))
        Column(Modifier.align(Alignment.Center).width(380.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            KalenaLogo(Modifier.size(96.dp))
            Spacer(Modifier.height(16.dp))
            Text("Kalena", color = Color.White, fontSize = 36.sp, fontFamily = KalenaFont)
            Text("Entra con tu cuenta de Jellyfin", color = look.textSecondary, fontSize = 14.sp)
            Spacer(Modifier.height(24.dp))
            val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.White.copy(alpha = 0.6f), unfocusedBorderColor = Color.White.copy(alpha = 0.2f), cursorColor = Color.White)
            OutlinedTextField(server, { server = it }, label = { Text("Servidor") }, placeholder = { Text("https://jellyfin.tucasa.com") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), colors = colors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(user, { user = it }, label = { Text("Usuario") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = colors,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(password, { password = it }, label = { Text("Contraseña") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = colors,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go() }))
            problem?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(20.dp))
            if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            else PillButton("Entrar", null, ::go, primary = true, height = 44.dp)
        }
    }
}
