package com.rubengb.kalena.ui.search

import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.rubengb.kalena.ui.theme.glass
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import com.rubengb.kalena.ui.components.focusBlur
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.repository.SearchResults
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.AlbumCard
import com.rubengb.kalena.ui.components.ArtistCard
import com.rubengb.kalena.ui.components.Carousel
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.ListSkeleton
import com.rubengb.kalena.ui.components.MessageState
import com.rubengb.kalena.ui.components.PlaylistCard
import com.rubengb.kalena.ui.components.SectionHeader
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.library.SearchField
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.rubengb.kalena.ui.home.oneUiGlass

data class SearchUiState(
    val query: String = "",
    val results: SearchResults? = null,
    val loading: Boolean = false,
    val error: AppError? = null,
)

@OptIn(FlowPreview::class)
class SearchViewModel(private val library: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()
    private val queries = MutableStateFlow("")
    private val names = MutableStateFlow(0)
    private var warming: kotlinx.coroutines.Job? = null

    /** Buscar is on screen: the library's names, so what is written with a mistake is found too (3.19.20). */
    fun warm() {
        if (warming?.isActive != true) warming = viewModelScope.launch { library.warmSearch { names.update { it + 1 } } }
    }

    init {
        viewModelScope.launch {
            // Looked for again when the names are ready: what was written before may have a mistake.
            kotlinx.coroutines.flow.combine(queries.debounce(300).distinctUntilChanged(), names) { q, _ -> q }.collectLatest { q -> search(q) }
        }
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        queries.value = q
    }

    fun retry() {
        viewModelScope.launch { search(queries.value) }
    }

    private suspend fun search(q: String) {
        if (q.trim().length < 2) {
            _state.update { it.copy(results = null, loading = false, error = null) }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        when (val r = outcome { library.search(q) }) {
            is Outcome.Success -> _state.update { it.copy(results = r.value, loading = false) }
            is Outcome.Failure -> _state.update { it.copy(error = r.error, loading = false) }
        }
    }
}

/** The results' filters (as Material's, 3.3.0): only for what was found. */
private enum class SearchFilter(val label: String) { ALL("Todo"), SONGS("Canciones"), ALBUMS("Álbumes"), ARTISTS("Artistas"), PLAYLISTS("Playlists") }

/**
 * Buscar in style Galaxy. 3.3.0 (Jorge, 18-nov: «la única diferencia entre Galaxy y Material sea el
 * aspecto»): what Material's Buscar does, in Galaxy's look — before writing, «Recientes» (what was
 * opened from a search, «Borrar todo»), «Identificadas» and «Explorar» (the categories made from
 * the library); with results, the filters Todo / Canciones / Álbumes / Artistas / Playlists and,
 * first, the best match.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = com.rubengb.kalena.ui.navigation.LocalMessenger.current
    val vm: SearchViewModel = viewModel { SearchViewModel(container.library) }
    androidx.compose.runtime.LaunchedEffect(vm) { vm.warm() }
    val state by vm.state.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val recents by container.recentSearches.items.collectAsStateWithLifecycle()
    val identified by container.identifyHistory.items.collectAsStateWithLifecycle()
    val categories by androidx.compose.runtime.produceState(com.rubengb.kalena.ui.material.SearchCategories.kept ?: emptyList()) {
        if (com.rubengb.kalena.ui.material.SearchCategories.kept == null) value = runCatching {
            com.rubengb.kalena.ui.material.SearchCategories.propose(container.library.allAlbums(), container.library.playlists())
                .also { if (it.isNotEmpty()) com.rubengb.kalena.ui.material.SearchCategories.kept = it }
        }.getOrDefault(emptyList())
    }
    // 22-dic (Buscar «tipo app de streaming», in both styles): the library's genres and decades.
    val (genres, decades, exploreReading, genreSorting) = com.rubengb.kalena.ui.material.rememberExploreData()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        runCatching { container.recentSearches.load() }
        runCatching { container.identifyHistory.load() }
    }
    val tablet = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val keep: (com.rubengb.kalena.data.search.RecentSearches.Item) -> Unit = { item -> scope.launch { container.recentSearches.add(item) } }
    val toggleFavorite = rememberFavoriteToggler()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    val appNavigator = navigator as? com.rubengb.kalena.ui.navigation.AppNavigator

    var focused by remember { mutableStateOf(false) }
    val searching = focused || state.query.isNotEmpty()
    // The microphone (Jorge, 30-dic): what is said is searched.
    val voice = com.rubengb.kalena.ui.components.rememberVoiceSearch { vm.onQuery(it) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // Back with the keyboard open closes it but leaves the box focused: that ends the suggestions too,
    // and every result shows (review of 3.11.0).
    val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    val imeWas = remember { booleanArrayOf(false) }
    androidx.compose.runtime.LaunchedEffect(imeOpen) { if (imeWas[0] && !imeOpen && focused) focusManager.clearFocus(); imeWas[0] = imeOpen }
    // The genres and decades come in once; coming back to Buscar they are already there.
    var explored by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(genres.isNotEmpty() || decades.isNotEmpty()) { if (genres.isNotEmpty() || decades.isNotEmpty()) { kotlinx.coroutines.delay(1000); explored = true } }
    // Back leaves the search and brings the title back (as in Material; the review of 9-dic).
    androidx.activity.compose.BackHandler(enabled = searching) { vm.onQuery(""); focusManager.clearFocus() }
    // Galaxy's tablet (Jorge, 21-dic, as Material's of 3.8.5): Buscar in a centred column as wide as a
    // 720 dp bar (with its 20 dp sides), not from edge to edge.
    Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
    Column(if (tablet && Sonora.visual.galaxyNew) Modifier.fillMaxHeight().widthIn(max = GALAXY_SEARCH_W).fillMaxWidth() else Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
            val identifyHere = container.settings.settings.collectAsStateWithLifecycle().value.identifyInSearch ?: Sonora.visual.material
            // Title ⇄ bar (Jorge, 9-dic, «Blur Focus»): while searching the title goes, blurring, and
            // the bar takes its place; it comes back when the search is left.
            androidx.compose.animation.AnimatedVisibility(
                visible = !searching,
                enter = androidx.compose.animation.expandVertically(tween(com.rubengb.kalena.ui.components.FocusMotion.IN_MS)) + androidx.compose.animation.fadeIn(tween(com.rubengb.kalena.ui.components.FocusMotion.IN_MS)),
                exit = androidx.compose.animation.shrinkVertically(tween(com.rubengb.kalena.ui.components.FocusMotion.OUT_MS)) + androidx.compose.animation.fadeOut(tween(com.rubengb.kalena.ui.components.FocusMotion.OUT_MS)),
                label = "searchTitle",
            ) {
            androidx.compose.foundation.layout.Row(Modifier.focusBlur(this).padding(start = 20.dp, end = 8.dp, bottom = 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Buscar", style = if (Sonora.visual.galaxyNew) MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) else com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, "Buscar"), color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
                // «Identificar canción» lives here when chosen in Ajustes → Inicio y barra (Jorge, 3-nov).
                if (identifyHere) com.rubengb.kalena.ui.components.IconButton(onClick = { appNavigator?.openIdentify() }) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.GraphicEq, contentDescription = "Identificar canción", tint = Sonora.colors.accent)
                }
            }
            }
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(Modifier.weight(1f).onFocusChanged { focused = it.hasFocus }) {
                    SearchField(state.query, vm::onQuery, placeholder = "Canciones, álbumes, artistas, playlists…", onVoice = voice)
                }
                // Identificar stays at hand while the title is gone (it lived in the title's row).
                androidx.compose.animation.AnimatedVisibility(
                    visible = searching && identifyHere,
                    enter = androidx.compose.animation.fadeIn(tween(com.rubengb.kalena.ui.components.FocusMotion.IN_MS)),
                    exit = androidx.compose.animation.fadeOut(tween(com.rubengb.kalena.ui.components.FocusMotion.OUT_MS)),
                    label = "searchIdentify",
                ) {
                    com.rubengb.kalena.ui.components.IconButton(onClick = { appNavigator?.openIdentify() }, modifier = Modifier.padding(end = 8.dp)) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.GraphicEq, contentDescription = "Identificar canción", tint = Sonora.colors.accent)
                    }
                }
            }
        }
        // «Blur Focus» (Jorge, 9-dic): each thing shown (the start, each search's results…) comes in
        // from a blur; the results drawn are the ones of their own moment, not the newest.
        val now = state.results
        val kind = when {
            state.query.trim().length < 2 && (recents.isNotEmpty() || identified.isNotEmpty() || categories.isNotEmpty() || genres.isNotEmpty() || decades.isNotEmpty() || exploreReading) -> "start"
            state.query.trim().length < 2 -> "hint"
            state.error != null && now == null -> "error"
            // Also the wait before searching: one swap (start → loading), as in Material.
            now == null -> "loading"
            now != null && now.isEmpty -> "none:" + now.query
            // 22-dic (as Material): while writing, suggestions; with the keyboard closed, all the results.
            focused && now != null -> "suggest:" + now.query
            else -> "results:" + now?.query
        }
        com.rubengb.kalena.ui.components.FocusSwap(Shown(kind, now), Modifier.fillMaxSize()) { k ->
        val results = k.results
        // Each list keeps its own filter, born in «Todo» (the one going does not jump while it fades).
        var filter by remember { mutableStateOf(SearchFilter.ALL) }
        // Galaxy (Jorge, 30-dic, option A): each part in its block; on a tablet the recent and the identified beside the genres.
        val openRecent: (com.rubengb.kalena.data.search.RecentSearches.Item) -> Unit = { r ->
            keep(r)
            when (r.kind) {
                "artist" -> navigator.openArtist(r.id)
                "album" -> navigator.openAlbum(r.id)
                "playlist" -> navigator.openPlaylist(r.id)
                else -> scope.launch { com.rubengb.kalena.ui.search.playRecentSong(container, r) { messenger.show(it) } }
            }
        }
        val recentBlock: @Composable (Modifier) -> Unit = { m ->
            GalaxySearchBlock(m, glass = true) {
                SectionHeaderAction("Recientes", "Borrar todo") { scope.launch { container.recentSearches.clear() } }
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    recents.forEach { r -> GalaxyRecentChip(r, onClick = { openRecent(r) }, onRemove = { scope.launch { container.recentSearches.remove(r) } }) }
                }
            }
        }
        val identifiedBlock: @Composable (Modifier) -> Unit = { m ->
            GalaxySearchBlock(m, glass = false, colour = true) {
                SectionHeader("Identificadas", onSeeAll = { appNavigator?.openIdentify() })
                identified.take(if (tablet) 4 else 5).forEach { item ->
                    GalaxyIdentifiedRow(item, onPlay = { song -> container.player.play(listOf(song), 0, PlaybackContext(ContextType.SEARCH, title = song.title)) }, onMissing = {
                        messenger.show("«${item.title}» no está en tu biblioteca")
                    })
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        val exploreBlock: @Composable (Modifier, Int) -> Unit = { m, cols ->
            GalaxySearchBlock(m, glass = false) {
                com.rubengb.kalena.ui.material.SearchExplore(
                    cols, genres, decades,
                    onExplore = { e -> appNavigator?.openExplore(e.kind, e.id, e.title) },
                    gutter = 14.dp, head = { SectionHeader(it) }, animate = !explored, reading = exploreReading, sorting = genreSorting,
                )
                Spacer(Modifier.height(10.dp))
            }
        }
        val categoryOpen: (com.rubengb.kalena.ui.material.SearchCategory) -> Unit = { c ->
            when {
                c.id.startsWith("playlist:") -> navigator.openPlaylist(c.id.removePrefix("playlist:"))
                c.id == "favorites" -> appNavigator?.openFavorites()
                c.id == "recent" -> { com.rubengb.kalena.ui.library.GalaxyLibraryLaunch.albumsByAdded = true; navigator.openLibrary() }
            }
        }
        when {
            k.kind == "start" && Sonora.visual.galaxyNew ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                    val side = if (tablet) 20.dp else 12.dp
                    val exploreOn = genres.isNotEmpty() || decades.isNotEmpty() || exploreReading
                    if (tablet && exploreOn && (recents.isNotEmpty() || identified.isNotEmpty())) item(key = "g_top") {
                        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = side, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            exploreBlock(Modifier.weight(2f), 4)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (recents.isNotEmpty()) recentBlock(Modifier.fillMaxWidth())
                                if (identified.isNotEmpty()) identifiedBlock(Modifier.fillMaxWidth())
                            }
                        }
                    } else {
                        if (recents.isNotEmpty()) item(key = "g_recents") { recentBlock(Modifier.padding(horizontal = side, vertical = 6.dp)) }
                        if (exploreOn) item(key = "g_explore") { exploreBlock(Modifier.padding(horizontal = side, vertical = 6.dp), if (tablet) 4 else 2) }
                        if (identified.isNotEmpty()) item(key = "g_identified") { identifiedBlock(Modifier.padding(horizontal = side, vertical = 6.dp)) }
                    }
                    if (categories.isNotEmpty()) item(key = "g_categories") {
                        GalaxySearchBlock(Modifier.padding(horizontal = side, vertical = 6.dp), glass = false, bare = true) {
                            SectionHeader("Explorar")
                            com.rubengb.kalena.ui.material.SearchCategoryGrid(categories, columns = if (tablet) 4 else 2, onOpen = categoryOpen, modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp))
                        }
                    }
                }
            k.kind == "start" ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                    if (recents.isNotEmpty()) {
                        item(key = "recents_head") { SectionHeaderAction("Recientes", "Borrar todo") { scope.launch { container.recentSearches.clear() } } }
                        item(key = "recents") {
                            androidx.compose.foundation.layout.Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                recents.forEach { r ->
                                    GalaxyRecentChip(r, onClick = {
                                        keep(r)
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
                    if (genres.isNotEmpty() || decades.isNotEmpty() || exploreReading) item(key = "explore") {
                        com.rubengb.kalena.ui.material.SearchExplore(
                            if (tablet) 4 else 2, genres, decades,
                            onExplore = { e -> appNavigator?.openExplore(e.kind, e.id, e.title) },
                            gutter = 20.dp, head = { SectionHeader(it) }, animate = !explored, reading = exploreReading, sorting = genreSorting,
                        )
                    }
                    if (identified.isNotEmpty()) {
                        item(key = "identified_head") { SectionHeader("Identificadas", onSeeAll = { appNavigator?.openIdentify() }) }
                        itemsIndexed(identified.take(if (tablet) 6 else 5), key = { i, it -> "id$i-" + it.time }) { _, item ->
                            GalaxyIdentifiedRow(item, onPlay = { song -> container.player.play(listOf(song), 0, PlaybackContext(ContextType.SEARCH, title = song.title)) }, onMissing = {
                                messenger.show("«${item.title}» no está en tu biblioteca")
                            })
                        }
                    }
                    if (categories.isNotEmpty()) {
                        item(key = "categories_head") { SectionHeader("Explorar") }
                        item(key = "categories") {
                            com.rubengb.kalena.ui.material.SearchCategoryGrid(categories, columns = if (tablet) 4 else 2, onOpen = { c ->
                                when {
                                    c.id.startsWith("playlist:") -> navigator.openPlaylist(c.id.removePrefix("playlist:"))
                                    c.id == "favorites" -> appNavigator?.openFavorites()
                                    // Galaxy's own Biblioteca, in Álbumes newest added first (review of 3.3.0:
                                    // Material's flag did nothing here and stayed set for Material).
                                    c.id == "recent" -> { com.rubengb.kalena.ui.library.GalaxyLibraryLaunch.albumsByAdded = true; navigator.openLibrary() }
                                }
                            }, modifier = Modifier.padding(horizontal = 20.dp))
                        }
                    }
                }
            results != null && k.kind.startsWith("suggest:") -> LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                item(key = "suggest") {
                    com.rubengb.kalena.ui.material.SearchSuggestions(results.query, com.rubengb.kalena.ui.material.suggestionsOf(results, keep, navigator) { songs, i ->
                        container.player.play(songs, i, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"), keepShuffle = true)
                    }, onComplete = { vm.onQuery(it) })
                }
                item(key = "all") {
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().clickable { focusManager.clearFocus() }.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        androidx.compose.material3.Icon(Icons.Rounded.Search, contentDescription = null, tint = Sonora.colors.accent)
                        Text("Ver todos los resultados de «${results.query}»", style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.accent, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
            k.kind == "hint" -> MessageState(
                Icons.Rounded.Search,
                "Busca en tu biblioteca",
                "Escribe al menos dos letras. Los resultados vienen directamente de tu servidor Jellyfin.",
                null,
                null,
            )
            k.kind == "loading" -> ListSkeleton()
            k.kind == "error" -> state.error?.let { ErrorState(it, onRetry = vm::retry) }
            results != null && results.isEmpty -> EmptyState("Sin resultados", "No hay nada que coincida con «${results.query}».")
            results != null -> Column(Modifier.fillMaxSize()) {
                val shown = SearchFilter.entries.filter {
                    when (it) {
                        SearchFilter.ALL -> true
                        SearchFilter.SONGS -> results.songs.isNotEmpty()
                        SearchFilter.ALBUMS -> results.albums.isNotEmpty()
                        SearchFilter.ARTISTS -> results.artists.isNotEmpty()
                        SearchFilter.PLAYLISTS -> results.playlists.isNotEmpty()
                    }
                }
                val chipColors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Sonora.colors.accent.copy(alpha = 0.22f),
                    selectedLabelColor = Sonora.colors.textPrimary,
                    labelColor = Sonora.colors.textSecondary,
                )
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    shown.forEach { f -> com.rubengb.kalena.ui.components.FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }, colors = chipColors) }
                }
                val all = filter == SearchFilter.ALL
                val gNew = Sonora.visual.galaxyNew
                LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                    if (all) {
                        val artist = results.bestArtist()
                        item(key = "top") {
                            if (artist != null) GalaxyTopHit(artist.artwork, "Artista", artist.name, null, round = true, onPlay = {
                                scope.launch {
                                    runCatching { container.library.artistSongs(artist.id, shuffle = false) }.getOrNull()?.takeIf { it.isNotEmpty() }
                                        ?.let { container.player.play(it, 0, PlaybackContext(ContextType.ARTIST, artist.id, artist.name)) }
                                }
                            }) {
                                keep(com.rubengb.kalena.data.search.RecentSearches.Item("artist", artist.id, artist.name, artist.artwork?.itemId, artist.artwork?.tag, artist.artwork?.type ?: "Primary"))
                                navigator.openArtist(artist.id)
                            } else results.songs.firstOrNull()?.let { s ->
                                val play = {
                                    keep(com.rubengb.kalena.data.search.RecentSearches.Item("song", s.id, s.title, s.artwork?.itemId, s.artwork?.tag, albumId = s.albumId))
                                    container.player.play(results.songs, 0, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"))
                                }
                                GalaxyTopHit(s.artwork, "Canción", s.title, s.artistLine, round = false, onPlay = play, onOpenLabel = s.albumId?.let { "Ver álbum" },
                                    onOpenAlt = s.albumId?.let { id -> { navigator.openAlbum(id) } }) { play() }
                            }
                        }
                    }
                    if ((all || filter == SearchFilter.ARTISTS) && results.artists.isNotEmpty()) {
                        item(key = "artists") {
                            Column {
                                SectionHeader("Artistas")
                                Carousel(results.artists, key = { it.id }) {
                                    ArtistCard(it, onClick = {
                                        keep(com.rubengb.kalena.data.search.RecentSearches.Item("artist", it.id, it.name, it.artwork?.itemId, it.artwork?.tag, it.artwork?.type ?: "Primary"))
                                        navigator.openArtist(it.id)
                                    }, width = 110.dp)
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                    if ((all || filter == SearchFilter.SONGS) && results.songs.isNotEmpty()) {
                        item(key = "songs_header") {
                            SectionHeader("Canciones", onSeeAll = if (all) ({ navigator.openLibrary(results.query) }) else null)
                        }
                        // Galaxy: the first five in a block (as Material's five; «Ver todo» for the rest).
                        val songsShown = if (all && gNew) results.songs.take(5) else results.songs
                        itemsIndexed(songsShown, key = { _, s -> "s" + s.id }) { index, song ->
                            val fav = favorites[song.id] ?: song.isFavorite
                            val inBlock = all && gNew
                            Box(if (!inBlock) Modifier else Modifier.padding(horizontal = 12.dp).clip(
                                RoundedCornerShape(topStart = if (index == 0) 26.dp else 0.dp, topEnd = if (index == 0) 26.dp else 0.dp,
                                    bottomStart = if (index == songsShown.lastIndex) 26.dp else 0.dp, bottomEnd = if (index == songsShown.lastIndex) 26.dp else 0.dp),
                            ).background(com.rubengb.kalena.ui.home.OneUi.card).padding(top = if (index == 0) 6.dp else 0.dp, bottom = if (index == songsShown.lastIndex) 6.dp else 0.dp)) {
                            SongRow(
                                song = song,
                                onClick = {
                                    keep(com.rubengb.kalena.data.search.RecentSearches.Item("song", song.id, song.title, song.artwork?.itemId, song.artwork?.tag, albumId = song.albumId))
                                    container.player.play(results.songs, index, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"), keepShuffle = true)
                                },
                                onMore = { sheetSong = song },
                                isCurrent = player.current?.id == song.id,
                                isPlaying = player.isPlaying,
                                isFavorite = fav,
                                subtitle = listOfNotNull(song.artistLine, song.album).joinToString(" · "),
                                onQueue = { container.player.addToQueue(listOf(song)) },
                                onToggleFavorite = { toggleFavorite(song.id, fav) },
                            )
                            }
                        }
                    }
                    if ((all || filter == SearchFilter.ALBUMS) && results.albums.isNotEmpty()) {
                        item(key = "albums") {
                            Column {
                                SectionHeader("Álbumes")
                                Carousel(results.albums, key = { it.id }) {
                                    AlbumCard(it, onClick = {
                                        keep(com.rubengb.kalena.data.search.RecentSearches.Item("album", it.id, it.title, it.artwork?.itemId, it.artwork?.tag))
                                        navigator.openAlbum(it.id)
                                    })
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                    if ((all || filter == SearchFilter.PLAYLISTS) && results.playlists.isNotEmpty()) {
                        item(key = "playlists") {
                            Column {
                                SectionHeader("Playlists")
                                Carousel(results.playlists, key = { it.id }) {
                                    PlaylistCard(it, onClick = {
                                        keep(com.rubengb.kalena.data.search.RecentSearches.Item("playlist", it.id, it.name, it.artwork?.itemId, it.artwork?.tag))
                                        navigator.openPlaylist(it.id)
                                    })
                                }
                                Spacer(Modifier.height(12.dp))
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
private data class Shown(val kind: String, val results: SearchResults?) {
    // Only the kind tells two apart (fresher results of the same search do not swap).
    override fun equals(other: Any?) = other is Shown && other.kind == kind
    override fun hashCode() = kind.hashCode()
}

/** Galaxy's heading with a text action at its end («Borrar todo»). */
@Composable
private fun SectionHeaderAction(title: String, action: String, onAction: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(
            action, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.accent,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/** A recent search in Galaxy's look: a glass pill with its picture, its name and an «x». */
@Composable
private fun GalaxyRecentChip(item: com.rubengb.kalena.data.search.RecentSearches.Item, onClick: () -> Unit, onRemove: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.height(40.dp).glass(RoundedCornerShape(50)).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(5.dp))
        com.rubengb.kalena.ui.components.Artwork(
            item.artwork, contentDescription = null, modifier = Modifier.size(30.dp), size = com.rubengb.kalena.ui.components.ArtSize.SMALL,
            shape = if (item.kind == "artist") CircleShape else RoundedCornerShape(8.dp), monogram = if (item.kind == "artist") item.title else null,
        )
        Text(item.title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).widthIn(max = 160.dp))
        Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove).semantics { contentDescription = "Quitar ${item.title}" }, contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Icon(Icons.Rounded.Close, contentDescription = null, tint = Sonora.colors.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

/** An identified song in Galaxy's look: yours (a tick, a touch plays it) or «No la tienes». */
@Composable
private fun GalaxyIdentifiedRow(item: com.rubengb.kalena.data.recognition.IdentifyHistory.Item, onPlay: (Song) -> Unit, onMissing: () -> Unit) {
    val container = LocalAppContainer.current
    val key = item.title + "|" + item.artist
    val matches = com.rubengb.kalena.ui.material.libraryMatches
    val found = matches[key]
    androidx.compose.runtime.LaunchedEffect(key) {
        if (key in matches) return@LaunchedEffect
        val wanted = com.rubengb.kalena.data.recognition.RecognizedSong(item.title, item.artist, album = item.album)
        val songs = runCatching { container.library.songsTitled(com.rubengb.kalena.data.recognition.LibraryMatch.searchTerm(wanted)) }.getOrNull() ?: return@LaunchedEffect
        // The same rule as «Ya la tienes» on Identificar (3.6.12), so the two never disagree.
        matches[key] = com.rubengb.kalena.data.recognition.LibraryMatch.best(wanted, songs)
    }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { found?.let(onPlay) ?: onMissing() }.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        coil3.compose.AsyncImage(
            model = item.artworkUrl, contentDescription = null,
            modifier = Modifier.size(52.dp).clip(com.rubengb.kalena.ui.theme.KalenaShapes.art).background(Sonora.colors.backgroundElevated),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${item.artist} · ${com.rubengb.kalena.ui.material.whenIdentified(item.time)}", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            found != null -> androidx.compose.material3.Icon(Icons.Rounded.CheckCircle, contentDescription = "En tu biblioteca", tint = Sonora.colors.accent, modifier = Modifier.size(22.dp))
            key in matches -> Text(
                "No la tienes", style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary,
                modifier = Modifier.glass(RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * The best match in Galaxy's look (Jorge, 30-dic, option A): a big glass card, its picture, what it is, and
 * «Reproducir» and «Abrir» (a song: «Reproducir» and its album).
 */
@Composable
private fun GalaxyTopHit(
    art: com.rubengb.kalena.domain.model.ArtworkRef?, kind: String, title: String, subtitle: String?, round: Boolean,
    onPlay: (() -> Unit)? = null, onOpenLabel: String? = "Abrir", onOpenAlt: (() -> Unit)? = null, onClick: () -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).then(Modifier.oneUiGlass(RoundedCornerShape(26.dp)))
            .clip(RoundedCornerShape(26.dp)).clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        com.rubengb.kalena.ui.components.Artwork(
            art, contentDescription = null, modifier = Modifier.size(96.dp), size = com.rubengb.kalena.ui.components.ArtSize.MEDIUM,
            shape = if (round) CircleShape else RoundedCornerShape(18.dp), monogram = if (round) title else null,
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Mejor resultado · $kind", style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary)
            Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onPlay != null) androidx.compose.foundation.layout.Row(
                    Modifier.height(38.dp).clip(RoundedCornerShape(50)).background(if (Sonora.colors.isDark) Color.White else Sonora.colors.textPrimary)
                        .clickable(role = Role.Button, onClick = onPlay).padding(horizontal = 14.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Sonora.colors.background, modifier = Modifier.size(20.dp))
                    Text("Reproducir", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.background, modifier = Modifier.padding(start = 4.dp))
                }
                val open = onOpenAlt ?: onClick.takeIf { onPlay != null }
                if (open != null && onOpenLabel != null) Box(
                    Modifier.height(38.dp).clip(RoundedCornerShape(50)).background(Sonora.colors.textPrimary.copy(alpha = 0.12f))
                        .clickable(role = Role.Button, onClick = open).padding(horizontal = 14.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { Text(onOpenLabel, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary) }
            }
        }
    }
}

/** A block of Galaxy's Buscar (as Inicio's): glass, or a dark card. */
@Composable
private fun GalaxySearchBlock(
    modifier: Modifier,
    glass: Boolean,
    /** A «colour» block (the balance of 31-dic): the accent of the aurora, deepened, white text on it. */
    colour: Boolean = false,
    /** The bare aurora: no block at all. */
    bare: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    val accent = Sonora.colors.accent
    val ground = when {
        bare -> Modifier
        colour -> Modifier.clip(shape).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(
            androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.62f), androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.4f))))
        glass -> Modifier.oneUiGlass(shape).clip(shape)
        else -> Modifier.clip(shape).background(com.rubengb.kalena.ui.home.OneUi.card)
    }
    Column(modifier.fillMaxWidth().then(ground).padding(top = 4.dp)) {
        if (colour) androidx.compose.runtime.CompositionLocalProvider(
            com.rubengb.kalena.ui.theme.LocalSonoraColors provides com.rubengb.kalena.ui.theme.DarkSonoraColors.copy(accent = Color.White),
        ) { content() } else content()
    }
}

/** Galaxy's tablet: how wide Buscar's column is (a 720 dp bar and its 20 dp sides). */
private val GALAXY_SEARCH_W = 760.dp

/**
 * A song of «Recientes» plays by its id (3.12.5: it was searched by its title among the first
 * results, and one with a common title, or without connection, did nothing at all when touched).
 */
internal suspend fun playRecentSong(container: com.rubengb.kalena.di.AppContainer, item: com.rubengb.kalena.data.search.RecentSearches.Item, say: (String) -> Unit) {
    val downloaded = container.offline.completedSongs(listOf(item.id)).firstOrNull()
    val song = downloaded ?: when (val r = outcome { container.library.songsByIds(listOf(item.id)).firstOrNull() }) {
        is Outcome.Success -> r.value ?: return say("«${item.title}» ya no está en tu biblioteca")
        is Outcome.Failure -> return say(r.error.message)
    }
    container.player.play(listOf(song), 0, PlaybackContext(ContextType.SEARCH, title = song.title))
}
