package com.rubengb.kalena.ui.library

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.PushPin
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.rememberCoroutineScope
import com.rubengb.kalena.data.settings.ViewConfig
import com.rubengb.kalena.data.settings.ViewMode
import com.rubengb.kalena.data.settings.ViewSection
import com.rubengb.kalena.ui.components.LocalDownloadedCollections
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import com.rubengb.kalena.ui.components.DropdownMenuItem
import com.rubengb.kalena.ui.components.FilledTonalButton
import com.rubengb.kalena.ui.components.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import com.rubengb.kalena.ui.components.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.AlbumCard
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.ArtistCard
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.CreatePlaylistDialog
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.ListSkeleton
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.components.reorderable
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass

/** Something the library can open (in the same pane on phones, in the detail pane on tablets). */
sealed interface LibraryTarget {
    data class Album(val id: String) : LibraryTarget
    data class Artist(val id: String) : LibraryTarget
    data class Playlist(val id: String) : LibraryTarget
}

@Composable
fun LibraryScreen(
    contentPadding: PaddingValues,
    initialSearch: String?,
    onOpen: (LibraryTarget) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Biblioteca",
    /** Tabs shown; a single tab hides the tab row (library sections pinned to the tab bar). */
    tabs: List<LibraryTab> = LibraryTab.entries,
    initialTab: LibraryTab? = null,
    lockFavorites: Boolean = false,
) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
    val scope = rememberCoroutineScope()
    val vmKey = "library_" + title + "_" + initialSearch.orEmpty()
    val vm: LibraryViewModel = viewModel(key = vmKey) {
        LibraryViewModel(
            container.library, container.playlists, container.sync, container.player, initialSearch,
            initialTab ?: tabs.first().takeIf { tabs.size == 1 }, lockFavorites,
            connected = container.endpoints.state.map { it is com.rubengb.kalena.data.network.ConnectionState.Connected },
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    // The full Biblioteca shows only the sections switched on in Ajustes (Jorge, 4-nov); a page
    // pinned to the bar (one tab) always shows its own.
    val shown = if (tabs.size > 1) tabs.filter { it.section in settings.librarySections }.ifEmpty { tabs } else tabs
    val tab = if (state.tab in shown) state.tab else shown.first()
    LaunchedEffect(tab) { if (state.tab != tab) vm.selectTab(tab) }
    // Opened on this screen (Playlists, Biblioteca…): the opening animation goes in once it has
    // something to show (Jorge's note of 20-oct, point 3: it waited still for its 4 s cap).
    androidx.compose.runtime.LaunchedEffect(tab, state.playlists, state.playlistsError) {
        if (tab != LibraryTab.PLAYLISTS || state.playlists != null || state.playlistsError != null) {
            com.rubengb.kalena.ui.components.StartIntroState.markReady()
        }
    }
    val section = tab.viewSection
    val config = settings.viewConfig(section)
    var viewSheet by remember { mutableStateOf(false) }
    // Search opens from the magnifier in the header (no permanent search bar).
    var searching by rememberSaveable { mutableStateOf(!initialSearch.isNullOrBlank()) }
    val closeSearch = {
        searching = false
        vm.setSearch("")
    }
    BackHandler(enabled = searching, onBack = closeSearch)
    var creatingPlaylist by remember { mutableStateOf(false) }
    if (creatingPlaylist) {
        CreatePlaylistDialog(
            onDismiss = { creatingPlaylist = false },
            onCreate = { name ->
                vm.createPlaylist(name, messenger::show)
                creatingPlaylist = false
            },
        )
    }
    if (viewSheet) {
        ViewOptionsSheet(section, config, onChange = { c ->
            scope.launch { container.settings.update { it.copy(viewConfigs = it.viewConfigs + (section to c)) } }
        }, onDismiss = { viewSheet = false })
    }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
            if (searching) {
                Row(Modifier.padding(start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(
                        state.filter.search,
                        vm::setSearch,
                        placeholder = "Buscar en ${tab.label.lowercase()}",
                        modifier = Modifier.weight(1f),
                        horizontalPadding = 8.dp,
                        autoFocus = true,
                    )
                    IconButton(onClick = closeSearch) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar búsqueda", tint = Sonora.colors.textSecondary)
                    }
                }
            } else {
                Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        // Material: the screens' big title of the prototype (750, 32/36).
                        style = if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialTitles.screen(com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT)
                            else com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, title),
                        color = Sonora.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (tabs.size > 1) {
                        IconButton(onClick = { navigator.openOffline() }) {
                            Icon(Icons.Rounded.DownloadDone, contentDescription = "Descargas", tint = Sonora.colors.textSecondary)
                        }
                    }
                    // Only when Buscar is not in the bar (Jorge, 3-nov): with it there, search there.
                    if (!searchInBar(settings)) IconButton(onClick = { searching = true }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Buscar en ${tab.label.lowercase()}", tint = Sonora.colors.textSecondary)
                    }
                    if (tab == LibraryTab.PLAYLISTS) {
                        IconButton(onClick = { creatingPlaylist = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Nueva playlist", tint = Sonora.colors.textSecondary)
                        }
                    }
                    IconButton(onClick = { viewSheet = true }) {
                        Icon(Icons.Rounded.GridView, contentDescription = "Visualización de ${section.label.lowercase()}", tint = Sonora.colors.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            // Galaxy too (Jorge, 11-nov: «los fijados en Galaxy no funcionan»: pinned, nothing showed).
            if ((com.rubengb.kalena.ui.theme.Sonora.visual.material || com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) && tabs.size > 1 && !searching &&
                com.rubengb.kalena.data.settings.LibrarySection.PINNED in settings.librarySections
            ) PinnedRow(onOpen)
            if (shown.size > 1) {
                val selectedIndex = shown.indexOf(tab)
                ScrollableTabRow(
                    selectedTabIndex = selectedIndex,
                    containerColor = Color.Transparent,
                    contentColor = Sonora.colors.textPrimary,
                    edgePadding = 12.dp,
                    divider = {},
                    indicator = { positions ->
                        if (selectedIndex < positions.size) {
                            TabRowDefaults.PrimaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(positions[selectedIndex]),
                                color = Sonora.colors.accent,
                                width = 28.dp,
                            )
                        }
                    },
                ) {
                    shown.forEach { t ->
                        Tab(
                            selected = tab == t,
                            onClick = { vm.selectTab(t) },
                            text = { Text(t.label, style = MaterialTheme.typography.titleSmall) },
                            selectedContentColor = Sonora.colors.textPrimary,
                            unselectedContentColor = Sonora.colors.textTertiary,
                        )
                    }
                }
            }
            if (tab != LibraryTab.PLAYLISTS) {
                FilterBar(state.copy(tab = tab), vm)
            }
        }
        // Each tab keeps where it was (Jorge, 27-oct): Canciones → Álbumes → back to Canciones shows
        // the list as it was left, not from the top.
        val tabsState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        Box(Modifier.weight(1f)) {
            tabsState.SaveableStateProvider(tab) {
            when (tab) {
                LibraryTab.SONGS -> SongsTab(vm, contentPadding, config, onError = messenger::show)
                LibraryTab.ALBUMS -> AlbumsTab(vm, contentPadding, config, onOpen)
                LibraryTab.ARTISTS -> ArtistsTab(vm, contentPadding, config, onOpen)
                LibraryTab.PLAYLISTS -> PlaylistsTab(
                    state.playlists?.let { all ->
                        val q = state.filter.search.trim()
                        if (q.isEmpty()) all else all.filter { it.name.contains(q, ignoreCase = true) }
                    },
                    state.playlistsError,
                    contentPadding,
                    config,
                    onOpen,
                    vm::loadPlaylists,
                    searching = state.filter.search.isNotBlank(),
                )
            }
            }
        }
    }
}

/** Style Material: what is pinned, small and in a row above the tabs (round for artists). */
@Composable
private fun PinnedRow(onOpen: (LibraryTarget) -> Unit) {
    val container = LocalAppContainer.current
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { container.libraryPins.load() } }
    if (pins.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        items(pins.size, key = { pins[it].kind + pins[it].id }) { i ->
            val p = pins[i]
            Column(
                Modifier.width(64.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) {
                    onOpen(when (p.kind) { "artist" -> LibraryTarget.Artist(p.id); "album" -> LibraryTarget.Album(p.id); else -> LibraryTarget.Playlist(p.id) })
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp)) {
                    com.rubengb.kalena.ui.components.Artwork(
                        p.artwork, contentDescription = null, localPath = p.localPath,
                        modifier = Modifier.fillMaxSize(), size = com.rubengb.kalena.ui.components.ArtSize.SMALL,
                        shape = if (p.kind == "artist") androidx.compose.foundation.shape.CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        monogram = if (p.kind == "artist") p.title else null,
                        // A playlist keeps Kalena's frame and K, as everywhere (Jorge, 12-nov).
                        mark = if (p.kind == "playlist") com.rubengb.kalena.ui.components.CoverMark(p.title) else null,
                    )
                    // The pin, top left (the K is top right), as Material's (Jorge, 12-nov).
                    Box(
                        Modifier.align(Alignment.TopStart).offset(x = (-2).dp, y = (-2).dp).size(20.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Sonora.colors.background.copy(alpha = 0.8f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.PushPin, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(12.dp))
                    }
                }
                Text(p.title, style = MaterialTheme.typography.labelSmall, color = if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) Sonora.colors.textSecondary else scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Whether Buscar is one of the bar's tabs (then the library's own search is not offered). */
fun searchInBar(settings: com.rubengb.kalena.data.settings.AppSettings): Boolean =
    com.rubengb.kalena.data.settings.NavSection.SEARCH in com.rubengb.kalena.data.settings.NavSection.shown(settings.navSlots)

internal val LibraryTab.viewSection: ViewSection
    get() = when (this) {
        LibraryTab.SONGS -> ViewSection.SONGS
        LibraryTab.ALBUMS -> ViewSection.ALBUMS
        LibraryTab.ARTISTS -> ViewSection.ARTISTS
        LibraryTab.PLAYLISTS -> ViewSection.PLAYLISTS
    }

@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 20.dp,
    autoFocus: Boolean = false,
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier = modifier
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
            .fillMaxWidth()
            .glass(KalenaShapes.tile)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Sonora.colors.textTertiary)
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Sonora.colors.textPrimary),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Sonora.colors.accent),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .padding(horizontal = 10.dp, vertical = 14.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textTertiary)
                inner()
            },
        )
        if (value.isNotEmpty()) {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda", tint = Sonora.colors.textSecondary)
            }
        }
    }
}

@Composable
private fun FilterBar(state: LibraryUiState, vm: LibraryViewModel) {
    var sortMenu by remember { mutableStateOf(false) }
    var yearDialog by remember { mutableStateOf(false) }
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = Sonora.colors.accent.copy(alpha = 0.22f),
        selectedLabelColor = Sonora.colors.textPrimary,
        labelColor = Sonora.colors.textSecondary,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            val sortLabel = when (state.tab) {
                LibraryTab.SONGS -> state.songSort.label
                LibraryTab.ALBUMS -> state.albumSort.label
                else -> state.artistSort.label
            }
            FilterChip(
                selected = false,
                onClick = { sortMenu = true },
                label = { Text(sortLabel) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = chipColors,
            )
            com.rubengb.kalena.ui.components.KalenaMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, header = com.rubengb.kalena.ui.components.SheetHeader.Plain(Icons.AutoMirrored.Rounded.Sort, "Ordenar")) {
                when (state.tab) {
                    LibraryTab.SONGS -> com.rubengb.kalena.data.repository.SongSort.entries.filter { it.name != "RECENT" }.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setSongSort(s); sortMenu = false })
                    }
                    LibraryTab.ALBUMS -> com.rubengb.kalena.data.repository.AlbumSort.entries.filter { it.name != "RECENT" }.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setAlbumSort(s); sortMenu = false })
                    }
                    else -> com.rubengb.kalena.data.repository.ArtistSort.entries.filter { it.name != "RECENT" }.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setArtistSort(s); sortMenu = false })
                    }
                }
            }
        }
        if (!state.favoritesLocked && (Sonora.visual.favorites || state.filter.favoritesOnly)) FilterChip(
            selected = state.filter.favoritesOnly,
            onClick = vm::toggleFavoritesOnly,
            label = { Text("Favoritos") },
            leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) },
            colors = chipColors,
        )
        if (state.tab != LibraryTab.ARTISTS) {
            FilterChip(
                selected = state.filter.year != null,
                onClick = { if (state.filter.year != null) vm.setYear(null) else yearDialog = true },
                label = { Text(state.filter.year?.toString() ?: "Año") },
                trailingIcon = { if (state.filter.year != null) Icon(Icons.Rounded.Close, contentDescription = "Quitar filtro de año", modifier = Modifier.size(16.dp)) },
                colors = chipColors,
            )
        }
    }

    if (yearDialog) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { yearDialog = false },
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Filtrar por año") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(4) },
                    singleLine = true,
                    label = { Text("Año (p. ej. 1997)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(enabled = text.length == 4, onClick = {
                    vm.setYear(text.toIntOrNull())
                    yearDialog = false
                }) { Text("Aplicar") }
            },
            dismissButton = { TextButton(onClick = { yearDialog = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun <T : Any> PagedState(paged: LazyPagingItems<T>, emptyTitle: String, emptyMessage: String): Boolean {
    // When Jellyfin is reachable again, a list that failed loads by itself, without waiting for
    // «Reintentar» (Jorge's review of 2.57.0).
    val connection by LocalAppContainer.current.endpoints.state.collectAsStateWithLifecycle()
    val generation = (connection as? com.rubengb.kalena.data.network.ConnectionState.Connected)?.generation
    LaunchedEffect(generation) {
        if (generation != null && (paged.loadState.refresh is LoadState.Error || paged.loadState.append is LoadState.Error)) paged.retry()
    }
    val refresh = paged.loadState.refresh
    return when {
        // Also the moment before a list kept in memory shows its items again (coming back to a
        // tab): the list waits for them, so it opens where it was left instead of at the top.
        paged.itemCount == 0 && (refresh is LoadState.Loading || (refresh is LoadState.NotLoading && !paged.loadState.append.endOfPaginationReached)) -> {
            ListSkeleton()
            true
        }
        refresh is LoadState.Error && paged.itemCount == 0 -> {
            ErrorState(AppError.from(refresh.error), onRetry = { paged.retry() })
            true
        }
        refresh is LoadState.NotLoading && paged.itemCount == 0 && paged.loadState.append.endOfPaginationReached -> {
            EmptyState(emptyTitle, emptyMessage)
            true
        }
        else -> false
    }
}

@Composable
private fun SongsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onError: (String) -> Unit) {
    val container = LocalAppContainer.current
    val paged = vm.songs.collectAsLazyPagingItems()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }

    if (PagedState(paged, "No hay canciones", "Prueba a cambiar la búsqueda o los filtros.")) return
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "actions") {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { vm.playSongsFrom(0, paged.itemSnapshotList.items, onError) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Reproducir")
                }
                FilledTonalButton(onClick = { vm.shuffleAll(onError) }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Aleatorio")
                }
            }
        }
        items(count = paged.itemCount, key = paged.itemKey { "s_" + it.id }) { index ->
            val song = paged[index] ?: return@items
            val fav = favorites[song.id] ?: song.isFavorite
            SongRow(
                song = song,
                onClick = { vm.playSongsFrom(index, paged.itemSnapshotList.items, onError) },
                onMore = { sheetSong = song },
                isCurrent = player.current?.id == song.id,
                isPlaying = player.isPlaying,
                isFavorite = fav,
                subtitle = listOfNotNull(song.artistLine, song.album).joinToString(" · "),
                onQueue = { container.player.addToQueue(listOf(song)) },
                onToggleFavorite = { toggleFavorite(song.id, fav) },
                showArtwork = config.mode != ViewMode.TEXT,
                compact = config.mode == ViewMode.COMPACT_LIST,
            )
        }
    }
}

@Composable
private fun <T : Any> ModeGrid(
    paged: LazyPagingItems<T>,
    config: ViewConfig,
    contentPadding: PaddingValues,
    key: (T) -> String,
    /** Animated covers move here (albums), standing still while scrolling and with battery saver on. */
    animatedCovers: Boolean = false,
    toItem: (T) -> LibItem,
) {
    val m = gridMetrics(config)
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest { state.animateScrollToItem(0) }
    val animate = animatedCovers && !com.rubengb.kalena.ui.components.rememberPowerSaveMode()
    val scrolling = state.isScrollInProgress
    LazyVerticalGrid(
        state = state,
        columns = gridCells(config),
        contentPadding = PaddingValues(
            start = m.horizontal, end = m.horizontal, top = 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(m.spacing),
        verticalArrangement = Arrangement.spacedBy(m.rowSpacing),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(count = paged.itemCount, key = paged.itemKey { key(it) }) { index ->
            val value = paged[index] ?: return@items
            LibItemView(toItem(value).let { if (animate) it.copy(animate = true, paused = scrolling) else it }, config.mode)
        }
    }
}

/**
 * Material and Galaxy: holding an album, artist or playlist pins it to the row at the top of the
 * library (or takes it away); null elsewhere.
 */
@Composable
private fun rememberPinToggle(): ((com.rubengb.kalena.data.library.LibraryPins.Pin) -> Unit)? {
    // Galaxy too, as Material (Jorge, 11-nov).
    if (!com.rubengb.kalena.ui.theme.Sonora.visual.material && !com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) return null
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    return remember(container) {
        { pin ->
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            scope.launch {
                messenger.show(when (container.libraryPins.toggle(pin)) {
                    com.rubengb.kalena.data.library.LibraryPins.Toggle.PINNED -> "${pin.title} fijado arriba"
                    com.rubengb.kalena.data.library.LibraryPins.Toggle.UNPINNED -> "${pin.title} ya no está fijado"
                    com.rubengb.kalena.data.library.LibraryPins.Toggle.FULL -> "Puedes fijar hasta 8. Quita uno para fijar otro"
                })
            }
        }
    }
}

@Composable
private fun AlbumsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.albums.collectAsLazyPagingItems()
    val offline = LocalDownloadedCollections.current
    if (PagedState(paged, "No hay álbumes", "Prueba a cambiar la búsqueda o los filtros.")) return
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxy
    val pin = rememberPinToggle()
    ModeGrid(paged, config, contentPadding, key = { "a_" + it.id }, animatedCovers = true) { album ->
        LibItem(
            title = album.title,
            subtitle = listOfNotNull(album.artistLine.ifBlank { null }, album.year?.toString()).joinToString(" · ").ifBlank { null },
            artwork = album.artwork,
            placeholder = Icons.Rounded.Album,
            onClick = { onOpen(LibraryTarget.Album(album.id)) },
            onLongClick = pin?.let { p -> { p(com.rubengb.kalena.data.library.LibraryPins.Pin("album", album.id, album.title, album.artwork?.itemId, album.artwork?.tag, album.artwork?.type ?: "Primary")) } },
            offline = album.id in offline,
            titleFont = galaxy,
        )
    }
}

@Composable
private fun ArtistsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.artists.collectAsLazyPagingItems()
    if (PagedState(paged, "No hay artistas", "Prueba a cambiar la búsqueda o los filtros.")) return
    val pin = rememberPinToggle()
    ModeGrid(paged, config, contentPadding, key = { "r_" + it.id }) { artist ->
        LibItem(
            title = artist.name,
            subtitle = if (config.mode.isGrid) null else "Artista",
            artwork = artist.artwork,
            placeholder = Icons.Rounded.Person,
            monogram = artist.name,
            onClick = { onOpen(LibraryTarget.Artist(artist.id)) },
            onLongClick = pin?.let { p -> { p(com.rubengb.kalena.data.library.LibraryPins.Pin("artist", artist.id, artist.name, artist.artwork?.itemId, artist.artwork?.tag, artist.artwork?.type ?: "Primary")) } },
            round = true,
        )
    }
}

@Composable
private fun PlaylistsTab(
    playlists: List<Playlist>?,
    error: AppError?,
    contentPadding: PaddingValues,
    config: ViewConfig,
    onOpen: (LibraryTarget) -> Unit,
    onRetry: () -> Unit,
    searching: Boolean = false,
) {
    val offline = LocalDownloadedCollections.current
    // The order chosen in «Visualización · Orden» (kept in Jellyfin for every device).
    val store = LocalAppContainer.current.playlistOrder
    val order by store.order.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { store.sync() }
    val ordered = remember(playlists, order) { playlists?.let(order::apply) }
    var shown by remember(ordered) { mutableStateOf(ordered) }
    // «Personalizado»: hold a playlist and drag it (not while searching: only part is listed).
    val dragging = order.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM && !searching
    LaunchedEffect(ordered, searching) { if (!searching) ordered?.let { list -> store.shown(list.map { it.id }) } }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val pin = rememberPinToggle()
    com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest { gridState.animateScrollToItem(0) }
    val reorder = com.rubengb.kalena.ui.components.rememberGridReorder(
        gridState,
        onMove = { from, to ->
            shown = shown?.toMutableList()?.apply {
                val a = indexOfFirst { it.id == from }
                val b = indexOfFirst { it.id == to }
                if (a >= 0 && b >= 0) add(b, removeAt(a))
            }
        },
        onEnd = { shown?.let { list -> store.setCustom(list.map { it.id }) } },
        canMoveOver = { key -> shown?.any { it.id == key } == true },
    )
    when {
        playlists == null && error != null -> ErrorState(error, onRetry)
        playlists == null -> ListSkeleton()
        else -> {
            val list = shown.orEmpty()
            val m = gridMetrics(config)
            LazyVerticalGrid(
                state = gridState,
                columns = gridCells(config),
                contentPadding = PaddingValues(start = m.horizontal, end = m.horizontal, top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(m.spacing),
                verticalArrangement = Arrangement.spacedBy(m.rowSpacing),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (list.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        if (searching) EmptyState("Sin resultados", "Ninguna playlist coincide con la búsqueda.")
                        else EmptyState("Sin playlists", "Crea tu primera playlist con el botón + de arriba; se guardará en Jellyfin.")
                    }
                }
                gridItems(list, key = { it.id }) { playlist ->
                    LibItemView(
                        LibItem(
                            title = playlist.name,
                            subtitle = playlist.songCount?.let { com.rubengb.kalena.core.pluralEs(it, "canción", "canciones") },
                            artwork = playlist.artwork,
                            localPath = playlist.localCoverPath,
                            placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
                            onClick = { onOpen(LibraryTarget.Playlist(playlist.id)) },
                            // Holding pins it, except while «Personalizado» lets you drag them.
                            onLongClick = pin?.takeIf { !dragging }?.let { p -> { p(com.rubengb.kalena.data.library.LibraryPins.Pin("playlist", playlist.id, playlist.name, playlist.artwork?.itemId, playlist.artwork?.tag, localPath = playlist.localCoverPath)) } },
                            offline = playlist.id in offline,
                            mark = com.rubengb.kalena.ui.components.CoverMark(playlist.name, outline = true),
                        ),
                        config.mode,
                        modifier = Modifier
                            .then(if (reorder.dragging == playlist.id) Modifier else Modifier.animateItem())
                            .reorderable(reorder, playlist.id, enabled = dragging),
                    )
                }
            }
        }
    }
}
