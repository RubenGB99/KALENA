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
    PLAYLISTS("Playlists"),
    ;

    /** Its switch in Ajustes → Inicio y barra → Biblioteca. */
    val section: com.rubengb.kalena.data.settings.LibrarySection
        get() = when (this) {
            SONGS -> com.rubengb.kalena.data.settings.LibrarySection.SONGS
            ALBUMS -> com.rubengb.kalena.data.settings.LibrarySection.ALBUMS
            ARTISTS -> com.rubengb.kalena.data.settings.LibrarySection.ARTISTS
            PLAYLISTS -> com.rubengb.kalena.data.settings.LibrarySection.PLAYLISTS
        }
}

data class LibraryUiState(
    val tab: LibraryTab = LibraryTab.ALBUMS,
    val songSort: SongSort = SongSort.TITLE,
    val albumSort: AlbumSort = AlbumSort.ADDED,
    val artistSort: ArtistSort = ArtistSort.NAME,
    val filter: LibraryFilter = LibraryFilter(),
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
    /** Whether Jellyfin can be reached: the playlists' error goes by itself when it can again. */
    private val connected: Flow<Boolean>? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(
        LibraryUiState(
            filter = LibraryFilter(search = initialSearch.orEmpty(), favoritesOnly = lockFavorites),
            tab = initialTab ?: if (initialSearch.isNullOrBlank()) LibraryTab.ALBUMS else LibraryTab.SONGS,
            favoritesLocked = lockFavorites,
            // The order chosen last time (Jorge, 11-nov).
            songSort = LibraryOrderStore.read("song", SongSort.TITLE),
            albumSort = LibraryOrderStore.read("album", AlbumSort.ADDED),
            artistSort = LibraryOrderStore.read("artist", ArtistSort.NAME),
        )
    )
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    /** Playlists changed from Kalena (created, songs added…), and when the last one was. */
    private val ownPlaylistIds = java.util.Collections.synchronizedSet(HashSet<String>())
    @Volatile private var lastOwnPlaylistChange = 0L

    /**
     * Reloads the paged lists when Jellyfin reports library changes, where they are (3.6.10: before,
     * new lists from the top, and the grid jumped back in the middle of scrolling).
     */
    private val reloader = com.rubengb.kalena.data.repository.PagingReloader()

    private val debouncedFilter: Flow<LibraryFilter> = _state.map { it.filter }.distinctUntilChanged().debounce(300)

    val songs: Flow<PagingData<Song>> = combine(_state.map { it.songSort }.distinctUntilChanged(), debouncedFilter) { s, f -> s to f }
        .flatMapLatest { (sort, filter) -> library.songsPager(sort, filter, reloader) }
        .cachedIn(viewModelScope)

    val albums: Flow<PagingData<Album>> = combine(_state.map { it.albumSort }.distinctUntilChanged(), debouncedFilter) { s, f -> s to f }
        .flatMapLatest { (sort, filter) -> library.albumsPager(sort, filter, reloader) }
        .cachedIn(viewModelScope)

    val artists: Flow<PagingData<Artist>> = combine(_state.map { it.artistSort }.distinctUntilChanged(), debouncedFilter) { s, f -> s to f }
        .flatMapLatest { (sort, filter) -> library.artistsPager(sort, filter, reloader) }
        .cachedIn(viewModelScope)

    init {
        loadPlaylists()
        viewModelScope.launch {
            sync.events.collect { event ->
                val reload = when (event) {
                    is LibraryEvent.FullRefresh -> true
                    is LibraryEvent.Changed -> LibraryReload.needed(
                        event,
                        playlistIds = _state.value.playlists.orEmpty().map { it.id }.toSet() + ownPlaylistIds,
                        lastOwnPlaylistChange = lastOwnPlaylistChange,
                        now = System.currentTimeMillis(),
                    )
                    else -> null
                } ?: return@collect
                if (reload) reloader.reload()
                loadPlaylists()
            }
        }
        viewModelScope.launch {
            playlistRepo.changes.collect { id ->
                ownPlaylistIds += id
                lastOwnPlaylistChange = System.currentTimeMillis()
                loadPlaylists()
            }
        }
        connected?.let { flow ->
            viewModelScope.launch {
                flow.distinctUntilChanged().collect { up -> if (up && _state.value.playlistsError != null) loadPlaylists() }
            }
        }
    }

    fun selectTab(tab: LibraryTab) = _state.update { it.copy(tab = tab) }
    fun setSearch(q: String) = _state.update { it.copy(filter = it.filter.copy(search = q)) }
    fun setSongSort(s: SongSort) { LibraryOrderStore.put("song", s.name); _state.update { it.copy(songSort = s) } }
    fun setAlbumSort(s: AlbumSort) { LibraryOrderStore.put("album", s.name); _state.update { it.copy(albumSort = s) } }
    fun setArtistSort(s: ArtistSort) { LibraryOrderStore.put("artist", s.name); _state.update { it.copy(artistSort = s) } }
    fun toggleFavoritesOnly() {
        if (lockFavorites) return
        _state.update { it.copy(filter = it.filter.copy(favoritesOnly = !it.filter.favoritesOnly)) }
    }
    fun setYear(y: Int?) = _state.update { it.copy(filter = it.filter.copy(year = y)) }
    fun clearFilters() = _state.update { it.copy(filter = LibraryFilter(search = it.filter.search, favoritesOnly = lockFavorites)) }

    /**
     * The playlists: the ones kept on the phone at once, then Jellyfin's. Jorge's note of 20-oct,
     * point 4: not giving up at the first failure (Kalena just opened, the network still waking
     * up): a couple more tries a moment apart, and the error only with nothing to show.
     */
    fun loadPlaylists() {
        playlistsJob?.cancel()
        playlistsJob = viewModelScope.launch {
            if (_state.value.playlists.isNullOrEmpty()) {
                library.keptPlaylists()?.let { kept -> _state.update { if (it.playlists.isNullOrEmpty()) it.copy(playlists = kept) else it } }
            }
            var last: Outcome<List<com.rubengb.kalena.domain.model.Playlist>> = outcome { library.playlists() }
            var attempt = 1
            while (last is Outcome.Failure && attempt < PLAYLIST_ATTEMPTS) {
                kotlinx.coroutines.delay(PLAYLIST_RETRY_MS * attempt)
                last = outcome { library.playlists() }
                attempt++
            }
            when (val r = last) {
                is Outcome.Success -> _state.update { it.copy(playlists = r.value, playlistsError = null) }
                is Outcome.Failure -> _state.update { it.copy(playlistsError = r.error.takeIf { _ -> it.playlists.isNullOrEmpty() }) }
            }
        }
    }

    private var playlistsJob: kotlinx.coroutines.Job? = null

    /**
     * Plays the library list from [index] in the order on screen (up to 500 songs ahead). [loaded]
     * is the list as shown, with nulls where a page is not loaded yet. The tapped song always plays
     * first (3.3.3): the list used to be asked again from [index], and with «Recientes» or «Más
     * escuchadas» (which move as you listen) or equal titles, that place held another song.
     */
    fun playSongsFrom(index: Int, loaded: List<Song?>, onError: (String) -> Unit) {
        val s = _state.value
        val context = if (lockFavorites) PlaybackContext(ContextType.FAVORITES, title = "Favoritos")
        else PlaybackContext(ContextType.LIBRARY, title = "Canciones")
        val head = shownFrom(index, loaded)
        if (s.songSort == SongSort.RANDOM && head.isNotEmpty()) {
            player.play(head, 0, context, keepShuffle = true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            when (val r = outcome {
                if (head.size >= LibraryRepository.MAX_QUEUE) emptyList()
                else library.librarySongs(s.songSort, s.filter, index + head.size, shuffle = false)
            }) {
                is Outcome.Success -> player.play(joinQueue(head, r.value), 0, context, keepShuffle = true)
                is Outcome.Failure -> if (head.isNotEmpty()) player.play(head, 0, context, keepShuffle = true) else onError(r.error.message)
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

    private companion object {
        /** Tries before saying Jellyfin cannot be reached, the next one a little later each time. */
        const val PLAYLIST_ATTEMPTS = 3
        const val PLAYLIST_RETRY_MS = 1_200L
    }
}

/**
 * Whether Jellyfin's «la biblioteca ha cambiado» has to reload the lists of songs, albums and
 * artists from the top (Jorge, 27-oct: adding a song to a playlist from Canciones made the list
 * jump, several times, since Jellyfin says so a few times in a row and each one started the lists
 * again; the playlists' sheet could even close by itself). A change that only touches playlists
 * changes nothing in those lists: then only the playlists are read again. Neither for a while
 * after a playlist was changed from Kalena, unless something was added or removed for real.
 */
internal object LibraryReload {
    /** After a playlist changed from Kalena, Jellyfin's echoes of it for this long are not a reason. */
    const val OWN_PLAYLIST_WINDOW_MS = 20_000L

    fun needed(event: LibraryEvent.Changed, playlistIds: Set<String>, lastOwnPlaylistChange: Long, now: Long): Boolean {
        val playlists = playlistIds.mapTo(HashSet(), ::plain)
        val ids = (event.added + event.updated + event.removed).map(::plain)
        if (ids.isEmpty()) return false
        if (ids.all { it in playlists }) return false
        val addedOrRemoved = (event.added + event.removed).any { plain(it) !in playlists }
        return addedOrRemoved || now - lastOwnPlaylistChange > OWN_PLAYLIST_WINDOW_MS
    }

    /** Jellyfin writes ids with and without dashes, in either case. */
    private fun plain(id: String) = id.replace("-", "").lowercase()
}

/** The songs shown from [index] on, up to the first one not loaded yet (and at most 500). */
internal fun shownFrom(index: Int, loaded: List<Song?>): List<Song> =
    loaded.drop(index).takeWhile { it != null }.filterNotNull().take(LibraryRepository.MAX_QUEUE)

/** [head] (what is on screen) and then the server's [rest], without repeating a song, at most 500. */
internal fun joinQueue(head: List<Song>, rest: List<Song>): List<Song> {
    val seen = head.mapTo(HashSet()) { it.id }
    return (head + rest.filter { seen.add(it.id) }).take(LibraryRepository.MAX_QUEUE)
}
