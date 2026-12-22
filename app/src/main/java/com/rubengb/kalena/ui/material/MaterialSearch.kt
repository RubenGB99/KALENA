package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.components.asCollection
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.search.RecentSearches
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.search.SearchViewModel
import kotlinx.coroutines.launch

/** Buscar's result filters (prototype): shown only for what was found. */
private enum class Filter(val label: String) { ALL("Todo"), SONGS("Canciones"), ALBUMS("Álbumes"), ARTISTS("Artistas"), PLAYLISTS("Playlists") }

/**
 * Buscar in style Material (prototype, 2-nov): the title, Material 3's search bar with
 * «Identificar» at its end; before writing, «Recientes» (what was opened from a search) and
 * «Identificadas» (songs identified with the microphone: yours with a tick, the rest «No la
 * tienes»); while writing, the title goes and the results come with their filters and, first, the
 * best match. The searching itself is Jellyfin's, as before.
 */
@Composable
fun MaterialSearchScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: SearchViewModel = viewModel { SearchViewModel(container.library) }
    val state by vm.state.collectAsStateWithLifecycle()
    val recents by container.recentSearches.items.collectAsStateWithLifecycle()
    // (Worked out once while Kalena is open: the whole library each time Buscar opened.)
    val categories by androidx.compose.runtime.produceState(SearchCategories.kept ?: emptyList()) {
        if (SearchCategories.kept == null) value = runCatching {
            SearchCategories.propose(container.library.allAlbums(), container.library.playlists()).also { if (it.isNotEmpty()) SearchCategories.kept = it }
        }.getOrDefault(emptyList())
    }
    // The library's genres and decades (22-dic), worked out once while Kalena is open.
    val genres by androidx.compose.runtime.produceState(SearchExploreData.genres ?: emptyList()) {
        if (SearchExploreData.genres == null) value = runCatching { container.library.exploreGenres() }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) SearchExploreData.genres = it }
    }
    val decades by androidx.compose.runtime.produceState(SearchExploreData.decades ?: emptyList()) {
        if (SearchExploreData.decades == null) value = runCatching { container.library.exploreDecades() }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) SearchExploreData.decades = it }
    }
    val identified by container.identifyHistory.items.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    LaunchedEffect(Unit) {
        runCatching { container.recentSearches.load() }
        runCatching { container.identifyHistory.load() }
    }
    var focused by remember { mutableStateOf(false) }
    val searching = focused || state.query.isNotEmpty()
    // Search mode on the back gesture: the query goes, then the keyboard.
    BackHandler(enabled = searching) {
        vm.onQuery("")
        focus.clearFocus()
    }
    val remember: (RecentSearches.Item) -> Unit = { item -> scope.launch { container.recentSearches.add(item) } }

    // 3.8.5 (Rubén, 17-dic, the review of Buscar): on the tablet the page's content is one centred column as
    // wide as the search bar (as Ajustes), so «Borrar todo» and «Ver todo» end where the bar ends; the lists
    // still scroll from edge to edge (the margins are their padding, not a narrower list).
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val side = if (tablet) ((maxWidth - 752.dp) / 2).coerceAtLeast(0.dp) else 0.dp
    val ld = androidx.compose.ui.platform.LocalLayoutDirection.current
    val listPadding = PaddingValues(
        start = contentPadding.calculateStartPadding(ld) + side, top = contentPadding.calculateTopPadding(),
        end = contentPadding.calculateEndPadding(ld) + side, bottom = contentPadding.calculateBottomPadding(),
    )
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(horizontal = side)) {
            AnimatedVisibility(
                visible = !searching,
                // Timed as «Blur Focus» (Jorge, 9-dic), without the blur in Material.
                enter = expandVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + fadeIn(com.rubengb.kalena.ui.theme.Expressive.effects()),
                exit = shrinkVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
                label = "searchTitle",
            ) {
                Text("Buscar", style = MaterialTitles.screen(tablet), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp))
            }
            SearchBar(
                query = state.query,
                onQuery = vm::onQuery,
                searching = searching,
                onFocus = { focused = it },
                onLead = {
                    if (searching) {
                        vm.onQuery("")
                        focus.clearFocus()
                    }
                },
                // In Buscar only if it lives here (Ajustes → Inicio y barra); else it is in the bar.
                onIdentify = if (container.settings.settings.collectAsStateWithLifecycle().value.identifyInSearch ?: true) {
                    { (navigator as? AppNavigator)?.openIdentify() }
                } else null,
                // At most 720 wide (Material 3's search bar): the tablet's column is 752 with its 16 each side.
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 720.dp),
            )
        }
        // «Blur Focus» without the blur (Jorge, 9-dic): each thing shown fades and focuses in, a touch
        // small; the results drawn are the ones of their own moment.
        val now = state.results
        val kind = when {
            !searching || state.query.trim().length < 2 -> "start"
            now == null -> if (state.error != null) "error" else "loading"
            // 22-dic (as Spotify): while writing, suggestions; with the keyboard closed («Buscar»), all the results.
            focused && !now.isEmpty -> "suggest:" + now.query
            else -> "results:" + now.query
        }
        com.rubengb.kalena.ui.components.FocusSwap(MShown(kind, now), Modifier.fillMaxSize()) { k ->
        Column(Modifier.fillMaxSize()) {
        val results = k.results
        // Each list keeps its own filter, born in «Todo» (the one going does not jump while it fades).
        var filter by remember { mutableStateOf(Filter.ALL) }
        if (k.kind == "start") {
            // Before writing: what was opened from a search and what was identified.
            LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding) {
                if (recents.isNotEmpty()) {
                    item(key = "recents_head") { Heading("Recientes", action = "Borrar todo") { scope.launch { container.recentSearches.clear() } } }
                    item(key = "recents") {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            recents.forEach { r ->
                                RecentChip(r, onClick = {
                                    remember(r)
                                    when (r.kind) {
                                        "artist" -> navigator.openArtist(r.id)
                                        "album" -> navigator.openAlbum(r.id)
                                        "playlist" -> navigator.openPlaylist(r.id)
                                        else -> scope.launch {
                                            runCatching { container.library.search(r.title).songs.firstOrNull { it.id == r.id } }.getOrNull()
                                                ?.let { container.player.play(listOf(it), 0, PlaybackContext(ContextType.SEARCH, title = it.title)) }
                                        }
                                    }
                                }, onRemove = { scope.launch { container.recentSearches.remove(r) } })
                            }
                        }
                    }
                }
                // 22-dic (Rubén, Buscar «tipo app de streaming»): the library's genres and decades, and the shortcuts.
                if (genres.isNotEmpty() || decades.isNotEmpty() || categories.isNotEmpty()) item(key = "explore") {
                    SearchExplore(
                        if (tablet) 4 else 2, genres, decades, categories,
                        onExplore = { e -> (navigator as? AppNavigator)?.openExplore(e.kind, e.id, e.title) },
                        onShortcut = { c ->
                            when {
                                c.id.startsWith("playlist:") -> navigator.openPlaylist(c.id.removePrefix("playlist:"))
                                c.id == "favorites" -> (navigator as? AppNavigator)?.openFavorites()
                                // Biblioteca › Álbumes, newest added first.
                                c.id == "recent" -> { MaterialLibraryLaunch.albumsByAdded = true; navigator.openLibrary() }
                            }
                        },
                    )
                }
                if (identified.isNotEmpty()) {
                    item(key = "identified_head") { Heading("Identificadas", action = "Ver todo") { (navigator as? AppNavigator)?.openIdentify() } }
                    // Two with the same time (the history merged from two devices, or the tests' seeded one) crashed the list: the place goes in the key too.
                    itemsIndexed(identified.take(if (tablet) 6 else 5), key = { i, it -> "id$i-" + it.time }) { _, item ->
                        IdentifiedRow(item, onPlay = { song -> container.player.play(listOf(song), 0, PlaybackContext(ContextType.SEARCH, title = song.title)) }, onMissing = {
                            messenger.show("«${item.title}» no está en tu biblioteca")
                        })
                    }
                }
                if (recents.isEmpty() && identified.isEmpty() && categories.isEmpty() && genres.isEmpty()) {
                    item(key = "hint") {
                        Text(
                            "Busca en tu biblioteca o toca la onda para identificar una canción.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                        )
                    }
                }
            }
            return@Column
        }
        if (results != null && k.kind.startsWith("suggest:")) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding) {
                item(key = "suggest") {
                    val q = results.query
                    val list = buildList {
                        results.artists.take(2).forEach { a -> add(Suggestion("Artista", a.name, null, a.artwork) {
                            remember(RecentSearches.Item("artist", a.id, a.name, a.artwork?.itemId, a.artwork?.tag, a.artwork?.type ?: "Primary")); navigator.openArtist(a.id) }) }
                        results.albums.take(2).forEach { a -> add(Suggestion("Álbum", a.title, a.artistLine.ifBlank { null }, a.artwork) {
                            remember(RecentSearches.Item("album", a.id, a.title, a.artwork?.itemId, a.artwork?.tag)); navigator.openAlbum(a.id) }) }
                        results.songs.take(4).forEachIndexed { i, s -> add(Suggestion("Canción", s.title, s.artistLine, s.artwork) {
                            remember(RecentSearches.Item("song", s.id, s.title, s.artwork?.itemId, s.artwork?.tag, albumId = s.albumId))
                            container.player.play(results.songs, i, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: $q"), keepShuffle = true) }) }
                        results.playlists.take(1).forEach { p -> add(Suggestion("Playlist", p.name, null, p.artwork) {
                            remember(RecentSearches.Item("playlist", p.id, p.name, p.artwork?.itemId, p.artwork?.tag)); navigator.openPlaylist(p.id) }) }
                    }
                    // The written part first: names that begin with it, then those that have it.
                    val sorted = list.sortedBy { if (it.title.lowercase().startsWith(q.trim().lowercase())) 0 else 1 }
                    SearchSuggestions(state.query, sorted, onComplete = { vm.onQuery(it) })
                }
                item(key = "all") {
                    // «Ver todos los resultados»: the keyboard goes and every result shows.
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { focus.clearFocus() }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        MSym("search", tint = MaterialTheme.colorScheme.primary)
                        Text("Ver todos los resultados de «${results.query}»", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            return@Column
        }
        if (results == null) {
            if (state.error != null) com.rubengb.kalena.ui.components.ErrorState(state.error!!, onRetry = vm::retry, modifier = Modifier.padding(horizontal = side)) else com.rubengb.kalena.ui.components.ListSkeleton(Modifier.padding(horizontal = side))
            return@Column
        }
        val shown = Filter.entries.filter {
            when (it) {
                Filter.ALL -> true
                Filter.SONGS -> results.songs.isNotEmpty()
                Filter.ALBUMS -> results.albums.isNotEmpty()
                Filter.ARTISTS -> results.artists.isNotEmpty()
                Filter.PLAYLISTS -> results.playlists.isNotEmpty()
            }
        }
        Row(Modifier.padding(horizontal = side).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { f -> FilterChip(f.label, on = filter == f) { filter = f } }
        }
        if (results.isEmpty) {
            // 3.8.5: as the other empty states (the cookie with its symbol).
            com.rubengb.kalena.ui.components.EmptyState(
                "Sin resultados", "No hay nada en tu biblioteca que coincida con «${results.query}».",
                Modifier.padding(horizontal = side), icon = androidx.compose.material.icons.Icons.Rounded.SearchOff,
            )
            return@Column
        }
        val all = filter == Filter.ALL
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding) {
            // The best match first: an artist whose name is what was written, else the first song.
            if (all) {
                val q = results.query.trim().lowercase()
                val artist = results.artists.firstOrNull { it.name.lowercase().startsWith(q) }
                item(key = "top") {
                    if (artist != null) TopHit(artist.artwork, "Artista", artist.name, null, round = true) {
                        remember(RecentSearches.Item("artist", artist.id, artist.name, artist.artwork?.itemId, artist.artwork?.tag, artist.artwork?.type ?: "Primary"))
                        navigator.openArtist(artist.id)
                    } else results.songs.firstOrNull()?.let { s ->
                        TopHit(s.artwork, "Canción", s.title, s.artistLine, round = false) {
                            remember(RecentSearches.Item("song", s.id, s.title, s.artwork?.itemId, s.artwork?.tag, albumId = s.albumId))
                            container.player.play(results.songs, 0, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"))
                        }
                    }
                }
            }
            if ((all || filter == Filter.SONGS) && results.songs.isNotEmpty()) {
                // «Ver todo»: every song that matches, in Biblioteca (as Galaxy's, 3.3.0).
                item(key = "songs_head") { if (all) Heading("Canciones", action = "Ver todo") { navigator.openLibrary(results.query) } else Heading("Canciones") }
                val songs = if (all) results.songs.take(5) else results.songs
                itemsIndexed(songs, key = { _, s -> "s" + s.id }) { index, song ->
                    MaterialSongRow(
                        song, listOfNotNull(song.artistLine, song.album).joinToString(" · "),
                        current = player.current?.id == song.id,
                        onPlay = {
                            remember(RecentSearches.Item("song", song.id, song.title, song.artwork?.itemId, song.artwork?.tag, albumId = song.albumId))
                            container.player.play(results.songs, index, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"), keepShuffle = true)
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
            if ((all || filter == Filter.ALBUMS) && results.albums.isNotEmpty()) {
                item(key = "albums") {
                    Column {
                        Heading("Álbumes")
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(results.albums, key = { it.id }) { a ->
                                Tile(a.artwork, a.title, a.artistLine, round = false, collection = a.asCollection()) {
                                    remember(RecentSearches.Item("album", a.id, a.title, a.artwork?.itemId, a.artwork?.tag))
                                    navigator.openAlbum(a.id)
                                }
                            }
                        }
                    }
                }
            }
            if ((all || filter == Filter.ARTISTS) && results.artists.isNotEmpty()) {
                item(key = "artists") {
                    Column {
                        Heading("Artistas")
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(results.artists, key = { it.id }) { a ->
                                Tile(a.artwork, a.name, null, round = true, collection = a.asCollection()) {
                                    remember(RecentSearches.Item("artist", a.id, a.name, a.artwork?.itemId, a.artwork?.tag, a.artwork?.type ?: "Primary"))
                                    navigator.openArtist(a.id)
                                }
                            }
                        }
                    }
                }
            }
            if ((all || filter == Filter.PLAYLISTS) && results.playlists.isNotEmpty()) {
                item(key = "playlists") {
                    Column {
                        Heading("Playlists")
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(results.playlists, key = { it.id }) { p ->
                                Tile(p.artwork, p.name, p.songCount?.let { "$it canciones" }, round = false, collection = p.asCollection()) {
                                    remember(RecentSearches.Item("playlist", p.id, p.name, p.artwork?.itemId, p.artwork?.tag))
                                    navigator.openPlaylist(p.id)
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        }
    }
    }
}

/** What Buscar shows, with the results of that moment (for [com.rubengb.kalena.ui.components.FocusSwap]). */
private data class MShown(val kind: String, val results: com.rubengb.kalena.data.repository.SearchResults?) {
    override fun equals(other: Any?) = other is MShown && other.kind == kind
    override fun hashCode() = kind.hashCode()
}

/** Material 3's search bar: a 56 dp pill; «Identificar» (the wave) at its end when it lives in Buscar. */
@Composable
private fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    searching: Boolean,
    onFocus: (Boolean) -> Unit,
    onLead: () -> Unit,
    onIdentify: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    Row(
        // Google's own measures and colour for it (Material 3 Expressive, 3.7.0): its input field's height and shape,
        // the search bar's container colour.
        modifier.fillMaxWidth().height(androidx.compose.material3.SearchBarDefaults.InputFieldHeight).clip(androidx.compose.material3.SearchBarDefaults.inputFieldShape)
            .background(androidx.compose.material3.SearchBarDefaults.colors().containerColor).clickable { focusRequester.requestFocus() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).padding(start = 4.dp).clip(CircleShape).clickable(enabled = searching, role = Role.Button, onClick = onLead)
                .semantics { contentDescription = if (searching) "Salir de la búsqueda" else "Buscar" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (searching) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Search, contentDescription = null, tint = scheme.onSurface)
        }
        Box(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Canciones, artistas, álbumes…", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).onFocusChanged { onFocus(it.isFocused) },
            )
        }
        if (query.isNotEmpty()) IconButton48("close", "Borrar") { onQuery("") }
        // 3.8.5: Material 3 Expressive's tonal icon button (its circle squares up while pressed).
        val idPress = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        if (onIdentify != null) androidx.compose.material3.FilledTonalIconButton(
            onClick = onIdentify,
            shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
            interactionSource = idPress,
            modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.padding(end = 6.dp).size(44.dp).pressOf(idPress) }.semantics { contentDescription = "Identificar canción" },
        ) { Icon(Icons.Rounded.GraphicEq, contentDescription = null) }
    }
}

@Composable
private fun Heading(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (action != null) TextButton(action, MaterialTheme.colorScheme.primary, compact = true, onClick = onAction)
    }
}

/** A recent search: picture, name and an «x» to take it away (Material 3's input chip). */
@Composable
private fun RecentChip(item: RecentSearches.Item, onClick: () -> Unit, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // 3.8.5 (Rubén, 17-dic: «las búsquedas con la imagen del artista, álbum o canción en una píldora de
    // Material»): a tonal pill, its picture at the start (round for an artist, a soft square otherwise).
    Row(
        Modifier.height(40.dp).clip(CircleShape).background(scheme.surfaceContainerHigh).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(4.dp))
        Artwork(item.artwork, contentDescription = null, modifier = Modifier.size(32.dp), size = ArtSize.SMALL, shape = if (item.kind == "artist") CircleShape else RoundedCornerShape(10.dp), monogram = if (item.kind == "artist") item.title else null)
        Text(item.title, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).widthIn(max = 160.dp))
        Box(Modifier.padding(end = 4.dp).size(32.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove).semantics { contentDescription = "Quitar ${item.title}" }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}


/**
 * An identified song: in your library (a tick, a touch plays it) or not («No la tienes»). Whether
 * it is yours is looked up once, by title and artist, in Jellyfin.
 */
@Composable
private fun IdentifiedRow(item: IdentifyHistory.Item, onPlay: (Song) -> Unit, onMissing: () -> Unit) {
    val container = LocalAppContainer.current
    val scheme = MaterialTheme.colorScheme
    val key = item.title + "|" + item.artist
    val found = libraryMatches[key]
    LaunchedEffect(key) {
        if (key in libraryMatches) return@LaunchedEffect
        // Only an answer from Jellyfin decides it: a failed search (no connection) says nothing,
        // never «No la tienes» for a song that may be yours.
        val wanted = com.rubengb.kalena.data.recognition.RecognizedSong(item.title, item.artist, album = item.album)
        val songs = runCatching { container.library.songsTitled(com.rubengb.kalena.data.recognition.LibraryMatch.searchTerm(wanted)) }.getOrNull() ?: return@LaunchedEffect
        // The same rule as «Ya la tienes» on Identificar (3.6.12), so the two never disagree.
        libraryMatches[key] = com.rubengb.kalena.data.recognition.LibraryMatch.best(wanted, songs)
    }
    val mine = found != null
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { found?.let(onPlay) ?: onMissing() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        coil3.compose.AsyncImage(
            model = item.artworkUrl,
            contentDescription = null,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(scheme.surfaceContainerHigh),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${item.artist} · ${whenIdentified(item.time)}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            mine -> Box(Modifier.size(24.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = "En tu biblioteca", tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
            }
            key in libraryMatches -> Text(
                "No la tienes",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, scheme.outlineVariant, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/** Identified songs already looked up in the library (title|artist → the song, or null: not there). */
internal val libraryMatches = mutableStateMapOf<String, Song?>()

internal fun whenIdentified(time: Long): String {
    val now = java.util.Calendar.getInstance()
    val then = java.util.Calendar.getInstance().apply { timeInMillis = time }
    val days = ((now.timeInMillis - time) / 86_400_000L).toInt()
    val hm = String.format(java.util.Locale.ROOT, "%d:%02d", then.get(java.util.Calendar.HOUR_OF_DAY), then.get(java.util.Calendar.MINUTE))
    return when {
        now.get(java.util.Calendar.DAY_OF_YEAR) == then.get(java.util.Calendar.DAY_OF_YEAR) && now.get(java.util.Calendar.YEAR) == then.get(java.util.Calendar.YEAR) -> "Hoy, $hm"
        days <= 1 -> "Ayer, $hm"
        days < 7 -> java.text.SimpleDateFormat("EEEE", java.util.Locale.forLanguageTag("es-ES")).format(java.util.Date(time)).replaceFirstChar { it.uppercase() }
        else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("es-ES")).format(java.util.Date(time)).removeSuffix(".")
    }
}

/** The best match: a wide card with a play button. */
@Composable
private fun TopHit(art: com.rubengb.kalena.domain.model.ArtworkRef?, kind: String, title: String, subtitle: String?, round: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainer).clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(art, contentDescription = null, modifier = Modifier.size(72.dp), size = ArtSize.SMALL, shape = if (round) CircleShape else RoundedCornerShape(12.dp), monogram = if (round) title else null)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(kind.uppercase(), style = MaterialTheme.typography.labelSmall, color = scheme.primary)
            Text(title, style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = scheme.onPrimary)
        }
    }
}

/** A result in a row: picture (round for artists) and its name. */
@Composable
private fun Tile(art: com.rubengb.kalena.domain.model.ArtworkRef?, title: String, subtitle: String?, round: Boolean, collection: com.rubengb.kalena.ui.components.CollectionRef? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // 3.8.10: held, its menu (as Galaxy's search cards).
    val menu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
    Column(Modifier.width(132.dp).combinedClickable(role = Role.Button, onClick = onClick, onLongClick = if (collection != null && menu != null) ({ menu(collection) }) else null, onLongClickLabel = if (collection != null && menu != null) "Más opciones" else null)) {
        Artwork(art, contentDescription = null, modifier = Modifier.size(132.dp), size = ArtSize.MEDIUM, shape = if (round) CircleShape else RoundedCornerShape(16.dp), monogram = if (round) title else null)
        Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
