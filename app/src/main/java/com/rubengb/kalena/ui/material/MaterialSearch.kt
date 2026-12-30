package com.rubengb.kalena.ui.material

import androidx.compose.material.icons.rounded.Mic
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MaterialSearchScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: SearchViewModel = viewModel { SearchViewModel(container.library) }
    androidx.compose.runtime.LaunchedEffect(vm) { vm.warm() }
    val state by vm.state.collectAsStateWithLifecycle()
    val recents by container.recentSearches.items.collectAsStateWithLifecycle()
    // The library's genres and decades (22-dic), worked out once while Kalena is open.
    val (genres, decades, exploreReading, genreSorting) = rememberExploreData()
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
    // Back with the keyboard open closes it but leaves the box focused: that ends the suggestions too,
    // and every result shows (review of 3.11.0).
    val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    val imeWas = remember { booleanArrayOf(false) }
    LaunchedEffect(imeOpen) { if (imeWas[0] && !imeOpen && focused) focus.clearFocus(); imeWas[0] = imeOpen }
    // The genres and decades come in once; coming back to Buscar they are already there.
    var explored by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(genres.isNotEmpty() || decades.isNotEmpty()) { if (genres.isNotEmpty() || decades.isNotEmpty()) { kotlinx.coroutines.delay(1000); explored = true } }
    // Search mode on the back gesture: the query goes, then the keyboard.
    BackHandler(enabled = searching) {
        vm.onQuery("")
        focus.clearFocus()
    }
    val remember: (RecentSearches.Item) -> Unit = { item -> scope.launch { container.recentSearches.add(item) } }

    // 3.8.5 (Rubén, 17-dic, the review of Buscar): on the tablet the page's content is one centred column as
    // wide as the search bar (as Ajustes), so «Borrar todo» and «Ver todo» end where the bar ends; the lists
    // still scroll from edge to edge (the margins are their padding, not a narrower list).
    PickableSongs(state.results?.songs) {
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
                onVoice = com.rubengb.kalena.ui.components.rememberVoiceSearch { vm.onQuery(it) },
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
        val picks = LocalPickScope.current
        LaunchedEffect(filter) { picks?.end() } // Another list: nothing chosen in it would be seen.
        if (k.kind == "start") {
            // Before writing: what was opened from a search and what was identified.
            LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding) {
                if (recents.isNotEmpty()) {
                    item(key = "recents_head") { Heading("Recientes", action = "Borrar todo") { scope.launch { container.recentSearches.clear() } } }
                    item(key = "recents") {
                        Row(Modifier.fillMaxWidth().fadingScroll().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            recents.forEach { r ->
                                RecentChip(r, onClick = {
                                    remember(r)
                                    when (r.kind) {
                                        "artist" -> navigator.openArtist(r.id)
                                        "album" -> navigator.openAlbum(r.id)
                                        "playlist" -> navigator.openPlaylist(r.id)
                                        else -> scope.launch { com.rubengb.kalena.ui.search.playRecentSong(container, r) { messenger.show(it) } }
                                    }
                                }, onRemove = { scope.launch { container.recentSearches.remove(r) } })
                            }
                        }
                    }
                }
                // 22-dic (Rubén, Buscar «tipo app de streaming»): the library's genres and decades.
                if (genres.isNotEmpty() || decades.isNotEmpty() || exploreReading) item(key = "explore") {
                    SearchExplore(
                        if (tablet) 4 else 2, genres, decades, animate = !explored, reading = exploreReading, sorting = genreSorting,
                        onExplore = { e -> (navigator as? AppNavigator)?.openExplore(e.kind, e.id, e.title) },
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
                if (recents.isEmpty() && identified.isEmpty() && genres.isEmpty() && decades.isEmpty() && !exploreReading) {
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
                    val sorted = suggestionsOf(results, remember, navigator) { songs, i ->
                        container.player.play(songs, i, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"), keepShuffle = true)
                    }
                    SearchSuggestions(results.query, sorted, onComplete = { vm.onQuery(it) })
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
        Row(Modifier.padding(horizontal = side).fillMaxWidth().fadingScroll().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                val artist = results.bestArtist()
                item(key = "top") {
                    if (artist != null) TopHit(artist.artwork, "Artista", artist.name, null, round = true, onPlay = {
                        scope.launch {
                            runCatching { container.library.artistSongs(artist.id, shuffle = false) }.getOrNull()?.takeIf { it.isNotEmpty() }
                                ?.let { container.player.play(it, 0, PlaybackContext(ContextType.ARTIST, artist.id, artist.name)) }
                        }
                    }) {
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
                        FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    /** Searching by voice (3.21.0, both styles), when the phone can. */
    onVoice: (() -> Unit)? = null,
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
            // Changed from outside (↖ «Completar»), the cursor goes to the end (review of 3.11.0).
            var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(query, androidx.compose.ui.text.TextRange(query.length))) }
            // Only a change from outside: while what was typed is on its way back, the field keeps it as typed.
            val seen = remember { arrayOf(query) }
            if (query != seen[0]) { seen[0] = query; if (query != field.text) field = androidx.compose.ui.text.input.TextFieldValue(query, androidx.compose.ui.text.TextRange(query.length)) }
            BasicTextField(
                value = field,
                onValueChange = { field = it; if (it.text != query) onQuery(it.text) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).onFocusChanged { onFocus(it.isFocused) },
            )
        }
        if (query.isNotEmpty()) IconButton48("close", "Borrar") { onQuery("") }
        else if (onVoice != null) androidx.compose.material3.IconButton(onClick = onVoice, modifier = Modifier.semantics { contentDescription = "Buscar por voz" }) {
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = scheme.onSurfaceVariant)
        }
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
    // Only an answer from Jellyfin decides it: a failed search (no connection) says nothing, never
    // «No la tienes» for a song that may be yours. The same rule as on Identificar (3.6.12).
    LaunchedEffect(key, libraryRound.intValue) { askLibrary(container, item.title, item.artist, item.album) }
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

/**
 * Whether what [libraryMatches] says is still so (3.13.5: «No la tienes» is said in words now): the
 * library changed ([libraryMatchesOld]), so each one is asked for again, its last answer in place
 * meanwhile; another account ([forgetLibraryMatches]), nothing of the one before stays.
 */
internal val libraryRound = androidx.compose.runtime.mutableIntStateOf(0)
private val matchRound = java.util.concurrent.ConcurrentHashMap<String, Int>()
fun libraryMatchesOld() { androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { libraryRound.intValue++ } }
fun forgetLibraryMatches() { libraryMatches.clear(); matchRound.clear() }

/** Asks Jellyfin for [title] by [artist] unless this round's answer is there. A failure (no connection) says nothing. */
internal suspend fun askLibrary(container: com.rubengb.kalena.di.AppContainer, title: String, artist: String, album: String?) {
    val key = "$title|$artist"
    val round = libraryRound.intValue
    if (key in libraryMatches && matchRound[key].let { it == null || it == round }) { matchRound.putIfAbsent(key, round); return }
    val wanted = com.rubengb.kalena.data.recognition.RecognizedSong(title, artist, album = album)
    val songs = runCatching { container.library.songsTitled(com.rubengb.kalena.data.recognition.LibraryMatch.searchTerm(wanted)) }
        .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull() ?: return
    libraryMatches[key] = com.rubengb.kalena.data.recognition.LibraryMatch.best(wanted, songs)
    matchRound[key] = round
}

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
private fun TopHit(art: com.rubengb.kalena.domain.model.ArtworkRef?, kind: String, title: String, subtitle: String?, round: Boolean, onPlay: (() -> Unit)? = null, onClick: () -> Unit) {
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
        // ▶ plays it (an artist: their songs; 3.21.0, as Galaxy's «Reproducir»); the card opens it.
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(scheme.primary)
                .then(if (onPlay != null) Modifier.clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onPlay) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = if (onPlay != null) "Reproducir" else null, tint = scheme.onPrimary)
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
