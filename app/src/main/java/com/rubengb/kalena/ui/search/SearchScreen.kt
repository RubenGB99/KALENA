package com.rubengb.kalena.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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

    init {
        viewModelScope.launch {
            queries.debounce(300).distinctUntilChanged().collectLatest { q -> search(q) }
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

@Composable
fun SearchScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val vm: SearchViewModel = viewModel { SearchViewModel(container.library) }
    val state by vm.state.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
            val identifyHere = container.settings.settings.collectAsStateWithLifecycle().value.identifyInSearch ?: Sonora.visual.material
            androidx.compose.foundation.layout.Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Buscar", style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, "Buscar"), color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
                // «Identificar canción» lives here when chosen in Ajustes → Inicio y barra (Jorge, 3-nov).
                if (identifyHere) com.rubengb.kalena.ui.components.IconButton(onClick = { (navigator as? com.rubengb.kalena.ui.navigation.AppNavigator)?.openIdentify() }) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.GraphicEq, contentDescription = "Identificar canción", tint = Sonora.colors.accent)
                }
            }
            Spacer(Modifier.height(10.dp))
            SearchField(state.query, vm::onQuery, placeholder = "Canciones, álbumes, artistas, playlists…")
        }
        val results = state.results
        when {
            state.query.trim().length < 2 -> MessageState(
                Icons.Rounded.Search,
                "Busca en tu biblioteca",
                "Escribe al menos dos letras. Los resultados vienen directamente de tu servidor Jellyfin.",
                null,
                null,
            )
            state.loading && results == null -> ListSkeleton()
            state.error != null && results == null -> ErrorState(state.error!!, onRetry = vm::retry)
            results != null && results.isEmpty -> EmptyState("Sin resultados", "No hay nada que coincida con «${results.query}».")
            results != null -> LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                if (results.artists.isNotEmpty()) {
                    item(key = "artists") {
                        Column {
                            SectionHeader("Artistas")
                            Carousel(results.artists, key = { it.id }) { ArtistCard(it, onClick = { navigator.openArtist(it.id) }, width = 110.dp) }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                if (results.songs.isNotEmpty()) {
                    item(key = "songs_header") {
                        SectionHeader("Canciones", onSeeAll = { navigator.openLibrary(results.query) })
                    }
                    itemsIndexed(results.songs, key = { _, s -> "s" + s.id }) { index, song ->
                        val fav = favorites[song.id] ?: song.isFavorite
                        SongRow(
                            song = song,
                            onClick = {
                                container.player.play(results.songs, index, PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"))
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
                if (results.albums.isNotEmpty()) {
                    item(key = "albums") {
                        Column {
                            SectionHeader("Álbumes")
                            Carousel(results.albums, key = { it.id }) { AlbumCard(it, onClick = { navigator.openAlbum(it.id) }) }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                if (results.playlists.isNotEmpty()) {
                    item(key = "playlists") {
                        Column {
                            SectionHeader("Playlists")
                            Carousel(results.playlists, key = { it.id }) { PlaylistCard(it, onClick = { navigator.openPlaylist(it.id) }) }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}
