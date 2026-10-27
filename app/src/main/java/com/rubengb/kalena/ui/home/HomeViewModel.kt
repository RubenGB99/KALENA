package com.rubengb.kalena.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.repository.HomeFeed
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.sync.LibraryEvent
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.player.PersistedQueue
import com.rubengb.kalena.player.QueuePersistence
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Inicio's sections that need their own trip to Jellyfin (Inmersivo), chosen for one session
 * ([HomeSession]): they stay as they are until Kalena is opened again.
 */
data class HomeExtras(
    val seed: Long,
    val spotlight: com.rubengb.kalena.data.repository.ArtistDetail? = null,
    val because: com.rubengb.kalena.domain.model.Album? = null,
    val similar: List<com.rubengb.kalena.domain.model.Album> = emptyList(),
    val onThisDay: List<OnThisDay> = emptyList(),
)

data class HomeUiState(
    val feed: HomeFeed? = null,
    val loading: Boolean = true,
    val error: AppError? = null,
    val refreshing: Boolean = false,
    val lastQueue: PersistedQueue? = null,
)

class HomeViewModel(
    private val library: LibraryRepository,
    private val sync: SyncManager,
    private val persistence: QueuePersistence,
) : ViewModel() {

    /**
     * Scroll position of Home, kept here (it lives as long as Home is in the back stack) so
     * coming back from an album, artist, playlist… shows Home exactly where it was left.
     */
    val listState = androidx.compose.foundation.lazy.LazyListState()

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    private val _extras = MutableStateFlow<HomeExtras?>(null)
    val extras: StateFlow<HomeExtras?> = _extras.asStateFlow()
    private var extrasJob: Job? = null

    /**
     * Loads Inmersivo's own sections for the session [seed] from [feed] (the artist and the album
     * are picked among what was listened to lately), once per session: a refresh or a library change
     * leaves them as they are, so nothing changes under the finger.
     */
    fun ensureExtras(feed: HomeFeed, seed: Long) {
        if (_extras.value?.seed == seed || extrasJob?.isActive == true) return
        extrasJob = viewModelScope.launch {
            val artistIds = (feed.recentArtists.map { it.id } + feed.mostPlayed.mapNotNull { it.primaryArtist?.id }).distinct()
            val artistId = pickFor(artistIds, seed, salt = 1)
            val because = pickFor(feed.recentAlbums.take(8), seed, salt = 2)
            val spotlight = artistId?.let { id ->
                async {
                    runCatching {
                        library.artist(id).firstOrNull { it is Outcome.Success }?.let { (it as Outcome.Success).value }
                    }.getOrNull()
                }
            }
            val similar = because?.let { a -> async { runCatching { library.similarAlbums(a.id) }.getOrDefault(emptyList()) } }
            val dated = async {
                val today = java.time.LocalDate.now()
                runCatching { onThisDay(library.datedAlbums(today), today) }.getOrDefault(emptyList())
            }
            _extras.value = HomeExtras(
                seed = seed,
                spotlight = spotlight?.await()?.takeIf { it.topSongs.isNotEmpty() || it.albums.isNotEmpty() },
                because = because,
                similar = similar?.await().orEmpty(),
                onThisDay = dated.await(),
            )
        }
    }

    init {
        load()
        viewModelScope.launch {
            sync.events.collect { event ->
                // Coalesce bursts of events (a library scan emits many).
                if (event is LibraryEvent.Changed || event is LibraryEvent.FullRefresh) {
                    delay(1_500)
                    load(silent = true)
                }
            }
        }
    }

    fun refresh() = load(silent = false, userInitiated = true)

    private fun load(silent: Boolean = false, userInitiated: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (userInitiated) _state.update { it.copy(refreshing = true) }
            _state.update { it.copy(lastQueue = persistence.load()) }
            library.homeFeed().collect { result ->
                when (result) {
                    is Outcome.Success -> {
                        com.rubengb.kalena.ui.components.IntroTrace.note("inicio")
                        _state.update { it.copy(feed = result.value, loading = false, error = null) }
                    }
                    is Outcome.Failure -> _state.update {
                        it.copy(loading = false, error = if (it.feed == null || !silent) result.error else it.error)
                    }
                }
            }
            _state.update { it.copy(refreshing = false) }
        }
    }
}
