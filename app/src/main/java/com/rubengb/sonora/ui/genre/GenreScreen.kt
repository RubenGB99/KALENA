package com.rubengb.sonora.ui.genre

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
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
import com.rubengb.sonora.core.Outcome
import com.rubengb.sonora.core.outcome
import com.rubengb.sonora.data.repository.GenreDetail
import com.rubengb.sonora.data.repository.LibraryRepository
import com.rubengb.sonora.domain.model.ContextType
import com.rubengb.sonora.domain.model.PlaybackContext
import com.rubengb.sonora.domain.model.Song
import com.rubengb.sonora.player.PlayerConnection
import com.rubengb.sonora.ui.components.AlbumCard
import com.rubengb.sonora.ui.components.Carousel
import com.rubengb.sonora.ui.components.DetailHero
import com.rubengb.sonora.ui.components.DetailState
import com.rubengb.sonora.ui.components.ErrorState
import com.rubengb.sonora.ui.components.LoadingState
import com.rubengb.sonora.ui.components.DetailSkeleton
import com.rubengb.sonora.ui.components.PlayButton
import com.rubengb.sonora.ui.components.SectionHeader
import com.rubengb.sonora.ui.components.ShuffleButton
import com.rubengb.sonora.ui.components.SongActionsSheet
import com.rubengb.sonora.ui.components.SongRow
import com.rubengb.sonora.ui.components.loadInto
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalMessenger
import com.rubengb.sonora.ui.navigation.LocalNavigator
import com.rubengb.sonora.ui.navigation.rememberFavoriteToggler
import com.rubengb.sonora.ui.theme.rememberArtworkColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class GenreViewModel(private val library: LibraryRepository, private val player: PlayerConnection, private val genreId: String) : ViewModel() {
    private val _state = MutableStateFlow(DetailState<GenreDetail>())
    val state: StateFlow<DetailState<GenreDetail>> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun load() {
        job = viewModelScope.loadInto(_state, job) { library.genre(genreId) }
    }

    fun play(shuffle: Boolean, name: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = outcome { library.genreSongs(genreId, shuffle) }) {
                is Outcome.Success -> player.play(r.value, 0, PlaybackContext(ContextType.GENRE, genreId, name), shuffle = shuffle)
                is Outcome.Failure -> onError(r.error.message)
            }
        }
    }
}

@Composable
fun GenreScreen(genreId: String, name: String, contentPadding: PaddingValues, showBack: Boolean = true) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: GenreViewModel = viewModel(key = "genre_$genreId") { GenreViewModel(container.library, container.player, genreId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }

    val detail = state.data
    when {
        detail == null && state.loading -> DetailSkeleton()
        detail == null -> state.error?.let { ErrorState(it, onRetry = vm::load) }
        else -> {
            val art = detail.genre.artwork ?: detail.albums.firstOrNull()?.artwork
            val colors = rememberArtworkColors(art)
            val context = PlaybackContext(ContextType.GENRE, genreId, name)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
                item(key = "hero") {
                    DetailHero(
                        artwork = art,
                        colors = colors,
                        title = name,
                        subtitle = "Género",
                        meta = null,
                        onBack = if (showBack) navigator::back else null,
                        placeholderIcon = Icons.Rounded.Category,
                    ) {
                        PlayButton(onClick = { vm.play(false, name, messenger::show) })
                        ShuffleButton(onClick = { vm.play(true, name, messenger::show) })
                    }
                }
                if (detail.albums.isNotEmpty()) {
                    item(key = "albums") {
                        Column {
                            SectionHeader("Álbumes")
                            Carousel(detail.albums, key = { it.id }) { AlbumCard(it, onClick = { navigator.openAlbum(it.id) }) }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                if (detail.songs.isNotEmpty()) {
                    item(key = "songs_header") { SectionHeader("Canciones") }
                    itemsIndexed(detail.songs, key = { _, s -> s.id }) { index, song ->
                        val fav = favorites[song.id] ?: song.isFavorite
                        SongRow(
                            song = song,
                            onClick = { container.player.play(detail.songs, index, context) },
                            onMore = { sheetSong = song },
                            isCurrent = player.current?.id == song.id,
                            isPlaying = player.isPlaying,
                            isFavorite = fav,
                            onQueue = { container.player.addToQueue(listOf(song)) },
                            onToggleFavorite = { toggleFavorite(song.id, fav) },
                        )
                    }
                }
            }
        }
    }
}
