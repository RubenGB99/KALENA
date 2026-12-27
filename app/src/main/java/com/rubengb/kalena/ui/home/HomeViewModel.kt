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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    /** Material: «Tu semana» and «Un día como hoy», kept with the scroll position (see HomeScreen). */
    var materialExtras by androidx.compose.runtime.mutableStateOf(MaterialHomeExtras())

    /** Galaxy's sections that have already risen in (One UI, 3.18.0): back to Inicio, they are simply there. */
    val risen = mutableSetOf<Int>()

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    /**
     * «Que se actualice cada vez que entras» (Rubén, 22-dic): coming back to the app after a while
     * away (a minute or more) brings Inicio anew: other mixes, radios, forgotten favourites…
     */
    private val comeBack = object : androidx.lifecycle.DefaultLifecycleObserver {
        private var leftAt = 0L
        override fun onStop(owner: androidx.lifecycle.LifecycleOwner) { leftAt = System.currentTimeMillis() }
        override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
            if (leftAt != 0L && System.currentTimeMillis() - leftAt >= 60_000) load(silent = true)
        }
    }

    override fun onCleared() {
        runCatching { androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.removeObserver(comeBack) }
    }

    init {
        runCatching { androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(comeBack) }
        load()
        viewModelScope.launch {
            // Bursts (a library scan, the genres saved in Jellyfin) are one reading, a moment after the
            // last (3.12.5: each was its own, one after another, and each cut short the one before).
            sync.events.filter { it is LibraryEvent.Changed || it is LibraryEvent.FullRefresh }.collectLatest {
                delay(1_500)
                loadJob?.join()
                load(silent = true, quiet = true)
            }
        }
    }

    fun refresh() = load(silent = false, userInitiated = true)

    private fun load(silent: Boolean = false, userInitiated: Boolean = false, quiet: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (userInitiated) _state.update { it.copy(refreshing = true) }
            _state.update { it.copy(lastQueue = persistence.load()) }
            library.homeFeed(reshuffle = userInitiated, quiet = quiet).collect { result ->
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
