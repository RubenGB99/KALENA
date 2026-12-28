package com.rubengb.kalena.data.repository

import com.rubengb.kalena.data.cache.JsonDiskCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer

/**
 * Which songs are in at least one of the user's playlists (Jorge's review of 2.57.0: a check in
 * the song lists). Kept on the phone, so the mark is there at once and without connection; it is
 * brought up to date when Kalena connects, comes back to the front, and at once for a playlist
 * changed from Kalena. Only Jellyfin's ids: one light request per playlist, a few at a time.
 */
class PlaylistMembership(
    private val scope: CoroutineScope,
    private val library: LibraryRepository,
    private val playlists: PlaylistRepository,
    private val store: JsonDiskCache,
) {
    private val byPlaylist = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    /** Each playlist's songs (ids), as last read. */
    val contents: StateFlow<Map<String, Set<String>>> = byPlaylist.asStateFlow()

    private val _songIds = MutableStateFlow<Set<String>>(emptySet())

    /** Ids of the songs that are in some playlist. */
    val songIds: StateFlow<Set<String>> = _songIds.asStateFlow()

    private val _songCounts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** In how many of your playlists each song is (Jorge's list of 8-nov: ✓, ✓✓ for two, the number from three). */
    val songCounts: StateFlow<Map<String, Int>> = _songCounts.asStateFlow()

    private val lock = Mutex()
    private var running: Job? = null

    init {
        scope.launch {
            store.get(KEY, serializer)?.let(::publish)
            playlists.changes.collect { id -> refreshOne(id) }
        }
    }

    /** Reads every playlist again (in the background; a call while one runs is ignored). */
    fun refresh() {
        if (running?.isActive == true) return
        running = scope.launch {
            val all = runCatching { library.playlists() }.getOrNull() ?: return@launch
            val gate = Semaphore(PARALLEL)
            val read = coroutineScope {
                all.map { p ->
                    async { gate.withPermit { p.id to runCatching { playlists.contents(p.id).keys }.getOrNull() } }
                }.awaitAll()
            }
            lock.withLock {
                val before = byPlaylist.value
                // A playlist that could not be read keeps what was known of it.
                val now = read.associate { (id, songs) -> id to (songs ?: before[id].orEmpty()) }
                save(now)
            }
        }
    }

    private fun refreshOne(playlistId: String) {
        scope.launch {
            val songs = runCatching { playlists.contents(playlistId).keys }
            lock.withLock {
                val map = byPlaylist.value.toMutableMap()
                songs.onSuccess { map[playlistId] = it }
                    // Deleted (or no longer reachable): read all again to know which.
                    .onFailure { refresh(); return@withLock }
                save(map)
            }
        }
    }

    private suspend fun save(map: Map<String, Set<String>>) {
        publish(map)
        runCatching { store.put(KEY, serializer, map) }
    }

    private fun publish(map: Map<String, Set<String>>) {
        byPlaylist.value = map
        _songIds.value = map.values.flatMapTo(HashSet()) { it }
        val counts = HashMap<String, Int>()
        for (songs in map.values) for (id in songs) counts[id] = (counts[id] ?: 0) + 1
        _songCounts.value = counts
    }

    private companion object {
        const val KEY = "playlist-songs"
        const val PARALLEL = 4
        val serializer = MapSerializer(String.serializer(), SetSerializer(String.serializer()))
    }
}
