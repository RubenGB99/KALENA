package com.rubengb.sonora.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
import com.rubengb.sonora.core.AppError
import com.rubengb.sonora.domain.model.Genre
import com.rubengb.sonora.domain.model.Playlist
import com.rubengb.sonora.domain.model.Song
import com.rubengb.sonora.ui.components.AlbumCard
import com.rubengb.sonora.ui.components.ArtSize
import com.rubengb.sonora.ui.components.ArtistCard
import com.rubengb.sonora.ui.components.Artwork
import com.rubengb.sonora.ui.components.CreatePlaylistDialog
import com.rubengb.sonora.ui.components.EmptyState
import com.rubengb.sonora.ui.components.ErrorState
import com.rubengb.sonora.ui.components.LoadingState
import com.rubengb.sonora.ui.components.SongActionsSheet
import com.rubengb.sonora.ui.components.SongRow
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalMessenger
import com.rubengb.sonora.ui.navigation.rememberFavoriteToggler
import com.rubengb.sonora.ui.theme.Sonora
import com.rubengb.sonora.ui.theme.glass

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
) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val vm: LibraryViewModel = viewModel(key = "library_" + initialSearch.orEmpty()) {
        LibraryViewModel(container.library, container.playlists, container.sync, container.player, initialSearch)
    }
    val state by vm.state.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
            Text(
                "Biblioteca",
                style = MaterialTheme.typography.headlineLarge,
                color = Sonora.colors.textPrimary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))
            SearchField(state.filter.search, vm::setSearch, placeholder = "Buscar en ${state.tab.label.lowercase()}")
            ScrollableTabRow(
                selectedTabIndex = state.tab.ordinal,
                containerColor = Color.Transparent,
                contentColor = Sonora.colors.textPrimary,
                edgePadding = 12.dp,
                divider = {},
                indicator = { positions ->
                    if (state.tab.ordinal < positions.size) {
                        TabRowDefaults.PrimaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(positions[state.tab.ordinal]),
                            color = Sonora.colors.accent,
                            width = 28.dp,
                        )
                    }
                },
            ) {
                LibraryTab.entries.forEach { tab ->
                    Tab(
                        selected = state.tab == tab,
                        onClick = { vm.selectTab(tab) },
                        text = { Text(tab.label, style = MaterialTheme.typography.titleSmall) },
                        selectedContentColor = Sonora.colors.textPrimary,
                        unselectedContentColor = Sonora.colors.textTertiary,
                    )
                }
            }
            if (state.tab != LibraryTab.PLAYLISTS && state.tab != LibraryTab.GENRES) {
                FilterBar(state, vm)
            }
        }
        Box(Modifier.weight(1f)) {
            when (state.tab) {
                LibraryTab.SONGS -> SongsTab(vm, contentPadding, onError = messenger::show)
                LibraryTab.ALBUMS -> AlbumsTab(vm, contentPadding, onOpen)
                LibraryTab.ARTISTS -> ArtistsTab(vm, contentPadding, onOpen)
                LibraryTab.GENRES -> GenresTab(vm, contentPadding, onOpen)
                LibraryTab.PLAYLISTS -> PlaylistsTab(state.playlists, state.playlistsError, contentPadding, onOpen, vm::loadPlaylists) { name ->
                    vm.createPlaylist(name, messenger::show)
                }
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(16.dp))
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
                    LibraryTab.SONGS -> com.rubengb.sonora.data.repository.SongSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setSongSort(s); sortMenu = false })
                    }
                    LibraryTab.ALBUMS -> com.rubengb.sonora.data.repository.AlbumSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setAlbumSort(s); sortMenu = false })
                    }
                    else -> com.rubengb.sonora.data.repository.ArtistSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setArtistSort(s); sortMenu = false })
                    }
                }
            }
        }
        FilterChip(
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
        ModalBottomSheet(onDismissRequest = { genrePicker = false }, containerColor = Sonora.colors.backgroundElevated) {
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
            title = { Text("Filtrar por año") },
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
            LoadingState()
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
private fun SongsTab(vm: LibraryViewModel, contentPadding: PaddingValues, onError: (String) -> Unit) {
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
            )
        }
    }
}

@Composable
private fun AlbumsTab(vm: LibraryViewModel, contentPadding: PaddingValues, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.albums.collectAsLazyPagingItems()
    if (PagedState(paged, "No hay álbumes", "Prueba a cambiar la búsqueda o los filtros.")) return
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(
            start = 20.dp, end = 20.dp, top = 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(count = paged.itemCount, key = paged.itemKey { "a_" + it.id }) { index ->
            val album = paged[index] ?: return@items
            AlbumCard(album, onClick = { onOpen(LibraryTarget.Album(album.id)) }, width = 400.dp, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ArtistsTab(vm: LibraryViewModel, contentPadding: PaddingValues, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.artists.collectAsLazyPagingItems()
    if (PagedState(paged, "No hay artistas", "Prueba a cambiar la búsqueda o los filtros.")) return
    LazyVerticalGrid(
        columns = GridCells.Adaptive(120.dp),
        contentPadding = PaddingValues(
            start = 20.dp, end = 20.dp, top = 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(count = paged.itemCount, key = paged.itemKey { "r_" + it.id }) { index ->
            val artist = paged[index] ?: return@items
            ArtistCard(artist, onClick = { onOpen(LibraryTarget.Artist(artist.id)) }, width = 400.dp, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun GenresTab(vm: LibraryViewModel, contentPadding: PaddingValues, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.genres.collectAsLazyPagingItems()
    if (PagedState(paged, "No hay géneros", "Jellyfin no tiene géneros para tu música.")) return
    val palette = listOf(
        Color(0xFFFF4F7B), Color(0xFF7C4DFF), Color(0xFF00B8D4), Color(0xFFFF9A62),
        Color(0xFF43A047), Color(0xFFF2C94C), Color(0xFFE040FB), Color(0xFF1E88E5),
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(count = paged.itemCount, key = paged.itemKey { "g_" + it.id }) { index ->
            val genre = paged[index] ?: return@items
            GenreTile(genre, palette[(genre.name.hashCode() and 0x7fffffff) % palette.size]) {
                onOpen(LibraryTarget.Genre(genre.id, genre.name))
            }
        }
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
    onOpen: (LibraryTarget) -> Unit,
    onRetry: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        CreatePlaylistDialog(onDismiss = { creating = false }, onCreate = { onCreate(it); creating = false })
    }
    when {
        playlists == null && error != null -> ErrorState(error, onRetry)
        playlists == null -> LoadingState()
        else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item(key = "new") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { creating = true }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(60.dp).glass(RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, contentDescription = null, tint = Sonora.colors.accent) }
                    Spacer(Modifier.width(14.dp))
                    Text("Nueva playlist", style = MaterialTheme.typography.titleMedium, color = Sonora.colors.accent)
                }
            }
            if (playlists.isEmpty()) {
                item(key = "empty") { EmptyState("Sin playlists", "Crea tu primera playlist; se guardará en Jellyfin.") }
            }
            items(playlists, key = { it.id }) { playlist ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { onOpen(LibraryTarget.Playlist(playlist.id)) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(
                        playlist.artwork,
                        localPath = playlist.localCoverPath,
                        contentDescription = null,
                        modifier = Modifier.size(60.dp),
                        size = ArtSize.SMALL,
                        shape = RoundedCornerShape(12.dp),
                        placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        playlist.songCount?.let { Text(com.rubengb.sonora.core.pluralEs(it, "canción", "canciones"), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary) }
                    }
                }
            }
        }
    }
}
