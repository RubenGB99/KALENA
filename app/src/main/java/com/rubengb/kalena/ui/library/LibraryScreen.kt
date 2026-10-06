package com.rubengb.kalena.ui.library

import androidx.compose.foundation.background
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Category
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.domain.model.Genre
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
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass

/** Something the library can open (in the same pane on phones, in the detail pane on tablets). */
sealed interface LibraryTarget {
    data class Album(val id: String) : LibraryTarget
    data class Artist(val id: String) : LibraryTarget
    data class Playlist(val id: String) : LibraryTarget
    data class Genre(val id: String, val name: String) : LibraryTarget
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
        LibraryViewModel(container.library, container.playlists, container.sync, container.player, initialSearch, initialTab ?: tabs.first().takeIf { tabs.size == 1 }, lockFavorites)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val tab = if (state.tab in tabs) state.tab else tabs.first()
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
                        style = MaterialTheme.typography.headlineLarge,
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
                    IconButton(onClick = { searching = true }) {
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
            if (tabs.size > 1) {
                val selectedIndex = tabs.indexOf(tab)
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
                    tabs.forEach { t ->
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
            if (tab != LibraryTab.PLAYLISTS && tab != LibraryTab.GENRES) {
                FilterBar(state.copy(tab = tab), vm)
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                LibraryTab.SONGS -> SongsTab(vm, contentPadding, config, onError = messenger::show)
                LibraryTab.ALBUMS -> AlbumsTab(vm, contentPadding, config, onOpen)
                LibraryTab.ARTISTS -> ArtistsTab(vm, contentPadding, config, onOpen)
                LibraryTab.GENRES -> GenresTab(vm, contentPadding, config, onOpen)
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

private val LibraryTab.viewSection: ViewSection
    get() = when (this) {
        LibraryTab.SONGS -> ViewSection.SONGS
        LibraryTab.ALBUMS -> ViewSection.ALBUMS
        LibraryTab.ARTISTS -> ViewSection.ARTISTS
        LibraryTab.GENRES -> ViewSection.GENRES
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
    var genrePicker by remember { mutableStateOf(false) }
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
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                when (state.tab) {
                    LibraryTab.SONGS -> com.rubengb.kalena.data.repository.SongSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setSongSort(s); sortMenu = false })
                    }
                    LibraryTab.ALBUMS -> com.rubengb.kalena.data.repository.AlbumSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setAlbumSort(s); sortMenu = false })
                    }
                    else -> com.rubengb.kalena.data.repository.ArtistSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setArtistSort(s); sortMenu = false })
                    }
                }
            }
        }
        if (!state.favoritesLocked) FilterChip(
            selected = state.filter.favoritesOnly,
            onClick = vm::toggleFavoritesOnly,
            label = { Text("Favoritos") },
            leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) },
            colors = chipColors,
        )
        FilterChip(
            selected = state.filter.genre != null,
            onClick = { if (state.filter.genre != null) vm.setGenre(null) else genrePicker = true },
            label = { Text(state.filter.genre?.name ?: "Género") },
            trailingIcon = { if (state.filter.genre != null) Icon(Icons.Rounded.Close, contentDescription = "Quitar filtro de género", modifier = Modifier.size(16.dp)) },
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

    if (genrePicker) {
        ModalBottomSheet(onDismissRequest = { genrePicker = false }, containerColor = com.rubengb.kalena.ui.theme.frostedSurface(Sonora.colors)) {
            com.rubengb.kalena.ui.theme.FrostedBackdrop()
            Text("Filtrar por género", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(state.genres, key = { it.id }) { genre ->
                    Text(
                        genre.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Sonora.colors.textPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                vm.setGenre(genre)
                                genrePicker = false
                            }
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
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
    val refresh = paged.loadState.refresh
    return when {
        refresh is LoadState.Loading && paged.itemCount == 0 -> {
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
    toItem: (T) -> LibItem,
) {
    val m = gridMetrics(config)
    LazyVerticalGrid(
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
            LibItemView(toItem(value), config.mode)
        }
    }
}

@Composable
private fun AlbumsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.albums.collectAsLazyPagingItems()
    val offline = LocalDownloadedCollections.current
    if (PagedState(paged, "No hay álbumes", "Prueba a cambiar la búsqueda o los filtros.")) return
    ModeGrid(paged, config, contentPadding, key = { "a_" + it.id }) { album ->
        LibItem(
            title = album.title,
            subtitle = listOfNotNull(album.artistLine.ifBlank { null }, album.year?.toString()).joinToString(" · ").ifBlank { null },
            artwork = album.artwork,
            placeholder = Icons.Rounded.Album,
            onClick = { onOpen(LibraryTarget.Album(album.id)) },
            offline = album.id in offline,
            mark = com.rubengb.kalena.ui.components.CoverMark(album.title, logo = false),
        )
    }
}

@Composable
private fun ArtistsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.artists.collectAsLazyPagingItems()
    if (PagedState(paged, "No hay artistas", "Prueba a cambiar la búsqueda o los filtros.")) return
    ModeGrid(paged, config, contentPadding, key = { "r_" + it.id }) { artist ->
        LibItem(
            title = artist.name,
            subtitle = if (config.mode.isGrid) null else "Artista",
            artwork = artist.artwork,
            placeholder = Icons.Rounded.Person,
            monogram = artist.name,
            onClick = { onOpen(LibraryTarget.Artist(artist.id)) },
            round = true,
        )
    }
}

private val GenrePalette = listOf(
    Color(0xFFFF4F7B), Color(0xFF7C4DFF), Color(0xFF00B8D4), Color(0xFFFF9A62),
    Color(0xFF43A047), Color(0xFFF2C94C), Color(0xFFE040FB), Color(0xFF1E88E5),
)

@Composable
private fun GenresTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.genres.collectAsLazyPagingItems()
    if (PagedState(paged, "No hay géneros", "Jellyfin no tiene géneros para tu música.")) return
    ModeGrid(paged, config, contentPadding, key = { "g_" + it.id }) { genre ->
        val color = GenrePalette[(genre.name.hashCode() and 0x7fffffff) % GenrePalette.size]
        LibItem(
            title = genre.name,
            subtitle = null,
            // Coloured tiles keep their original look; other modes show the genre image if any.
            artwork = if (config.mode == ViewMode.GRID_CARDS) null else genre.artwork,
            placeholder = Icons.Rounded.Category,
            onClick = { onOpen(LibraryTarget.Genre(genre.id, genre.name)) },
            color = color,
        )
    }
}

@Composable
fun GenreTile(genre: Genre, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.7f)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.55f), Sonora.colors.backgroundElevated)))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
    ) {
        Text(
            genre.name,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart),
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
    when {
        playlists == null && error != null -> ErrorState(error, onRetry)
        playlists == null -> ListSkeleton()
        else -> {
            val m = gridMetrics(config)
            LazyVerticalGrid(
                columns = gridCells(config),
                contentPadding = PaddingValues(start = m.horizontal, end = m.horizontal, top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(m.spacing),
                verticalArrangement = Arrangement.spacedBy(m.rowSpacing),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (playlists.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        if (searching) EmptyState("Sin resultados", "Ninguna playlist coincide con la búsqueda.")
                        else EmptyState("Sin playlists", "Crea tu primera playlist con el botón + de arriba; se guardará en Jellyfin.")
                    }
                }
                gridItems(playlists, key = { it.id }) { playlist ->
                    LibItemView(
                        LibItem(
                            title = playlist.name,
                            subtitle = playlist.songCount?.let { com.rubengb.kalena.core.pluralEs(it, "canción", "canciones") },
                            artwork = playlist.artwork,
                            localPath = playlist.localCoverPath,
                            placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
                            onClick = { onOpen(LibraryTarget.Playlist(playlist.id)) },
                            offline = playlist.id in offline,
                            mark = com.rubengb.kalena.ui.components.CoverMark(playlist.name),
                        ),
                        config.mode,
                    )
                }
            }
        }
    }
}
