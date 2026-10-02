package com.rubengb.kalena.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.repository.AlbumSort
import com.rubengb.kalena.data.repository.ArtistSort
import com.rubengb.kalena.data.repository.LibraryFilter
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.repository.PlaylistRepository
import com.rubengb.kalena.data.repository.SongSort
import com.rubengb.kalena.data.sync.LibraryEvent
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.Genre
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerConnection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
    SONGS("Canciones"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    GENRES("Géneros"),
    PLAYLISTS("Playlists"),
}

data class LibraryUiState(
    val tab: LibraryTab = LibraryTab.ALBUMS,
    val songSort: SongSort = SongSort.TITLE,
    val albumSort: AlbumSort = AlbumSort.ADDED,
    val artistSort: ArtistSort = ArtistSort.NAME,
    val filter: LibraryFilter = LibraryFilter(),
    val genres: List<Genre> = emptyList(),
    val playlists: List<Playlist>? = null,
    val playlistsError: AppError? = null,
    val busy: Boolean = false,
    val favoritesLocked: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class LibraryViewModel(
    private val library: LibraryRepository,
    private val playlistRepo: PlaylistRepository,
    private val sync: SyncManager,
    private val player: PlayerConnection,
    initialSearch: String?,
    initialTab: LibraryTab? = null,
    /** Favourites section: the "favourites only" filter is always on. */
    private val lockFavorites: Boolean = false,
) : ViewModel() {

    private val _state = MutableStateFlow(
        LibraryUiState(
            filter = LibraryFilter(search = initialSearch.orEmpty(), favoritesOnly = lockFavorites),
            tab = initialTab ?: if (initialSearch.isNullOrBlank()) LibraryTab.ALBUMS else LibraryTab.SONGS,
            favoritesLocked = lockFavorites,
        )
    )
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    /** Bumped when Jellyfin reports library changes so paged lists reload. */
    private val refreshTick = MutableStateFlow(0)

    private val debouncedFilter: Flow<LibraryFilter> = _state.map { it.filter }.distinctUntilChanged().debounce(300)

    val songs: Flow<PagingData<Song>> = combine(_state.map { it.songSort }.distinctUntilChanged(), debouncedFilter, refreshTick) { s, f, _ -> s to f }
        .flatMapLatest { (sort, filter) -> library.songsPager(sort, filter) }
        .cachedIn(viewModelScope)

    val albums: Flow<PagingData<Album>> = combine(_state.map { it.albumSort }.distinctUntilChanged(), debouncedFilter, refreshTick) { s, f, _ -> s to f }
        .flatMapLatest { (sort, filter) -> library.albumsPager(sort, filter) }
        .cachedIn(viewModelScope)

    val artists: Flow<PagingData<Artist>> = combine(_state.map { it.artistSort }.distinctUntilChanged(), debouncedFilter, refreshTick) { s, f, _ -> s to f }
        .flatMapLatest { (sort, filter) -> library.artistsPager(sort, filter) }
        .cachedIn(viewModelScope)

    val genres: Flow<PagingData<Genre>> = combine(debouncedFilter.map { it.search }.distinctUntilChanged(), refreshTick) { q, _ -> q }
        .flatMapLatest { library.genresPager(it) }
        .cachedIn(viewModelScope)

    init {
        loadPlaylists()
        viewModelScope.launch {
            when (val r = outcome { library.genres() }) {
                is Outcome.Success -> _state.update { it.copy(genres = r.value) }
                is Outcome.Failure -> Unit
            }
        }
        viewModelScope.launch {
            sync.events.collect { event ->
                if (event is LibraryEvent.Changed || event is LibraryEvent.FullRefresh) {
                    refreshTick.value = refreshTick.value + 1
                    loadPlaylists()
                }
            }
        }
        viewModelScope.launch {
            playlistRepo.changes.collect { loadPlaylists() }
        }
    }

    fun selectTab(tab: LibraryTab) = _state.update { it.copy(tab = tab) }
    fun setSearch(q: String) = _state.update { it.copy(filter = it.filter.copy(search = q)) }
    fun setSongSort(s: SongSort) = _state.update { it.copy(songSort = s) }
    fun setAlbumSort(s: AlbumSort) = _state.update { it.copy(albumSort = s) }
    fun setArtistSort(s: ArtistSort) = _state.update { it.copy(artistSort = s) }
    fun toggleFavoritesOnly() {
        if (lockFavorites) return
        _state.update { it.copy(filter = it.filter.copy(favoritesOnly = !it.filter.favoritesOnly)) }
    }
    fun setGenre(g: Genre?) = _state.update { it.copy(filter = it.filter.copy(genre = g)) }
    fun setYear(y: Int?) = _state.update { it.copy(filter = it.filter.copy(year = y)) }
    fun clearFilters() = _state.update { it.copy(filter = LibraryFilter(search = it.filter.search, favoritesOnly = lockFavorites)) }

    fun loadPlaylists() {
        viewModelScope.launch {
            when (val r = outcome { library.playlists() }) {
                is Outcome.Success -> _state.update { it.copy(playlists = r.value, playlistsError = null) }
                is Outcome.Failure -> _state.update { it.copy(playlistsError = r.error) }
            }
        }
    }

    /** Plays the library list from [index] in the current order (up to 500 songs ahead). */
    fun playSongsFrom(index: Int, visible: List<Song>, onError: (String) -> Unit) {
        val s = _state.value
        val context = if (lockFavorites) PlaybackContext(ContextType.FAVORITES, title = "Favoritos")
        else PlaybackContext(ContextType.LIBRARY, title = "Canciones")
        if (s.songSort == SongSort.RANDOM) {
            player.play(visible.drop(index), 0, context)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            when (val r = outcome { library.librarySongs(s.songSort, s.filter, index, shuffle = false) }) {
                is Outcome.Success -> player.play(r.value, 0, context)
                is Outcome.Failure -> onError(r.error.message)
            }
            _state.update { it.copy(busy = false) }
        }
    }

    fun shuffleAll(onError: (String) -> Unit) {
        val s = _state.value
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            when (val r = outcome { library.librarySongs(s.songSort, s.filter, 0, shuffle = true) }) {
                is Outcome.Success -> player.play(r.value, 0, PlaybackContext(ContextType.LIBRARY, title = "Aleatorio"), shuffle = true)
                is Outcome.Failure -> onError(r.error.message)
            }
            _state.update { it.copy(busy = false) }
        }
    }

    fun createPlaylist(name: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = playlistRepo.create(name, emptyList())) {
                is Outcome.Success -> onResult("Playlist «$name» creada")
                is Outcome.Failure -> onResult(r.error.message)
            }
            loadPlaylists()
        }
    }
}
