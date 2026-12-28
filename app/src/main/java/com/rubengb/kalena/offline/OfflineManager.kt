package com.rubengb.kalena.offline

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import com.rubengb.kalena.data.jellyfin.DeviceIdentity
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.data.network.NetworkStatusSource
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.settings.DownloadQuality
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.cache.MediaCaches
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.Executors

/** An album or playlist the user marked for offline listening. */
@Serializable
data class OfflineCollection(
    val id: String,
    val type: Type,
    val title: String,
    val subtitle: String? = null,
    val artwork: ArtworkRef? = null,
    val localCover: String? = null,
    val songIds: List<String> = emptyList(),
    /** Songs of a playlist whose download was deleted by hand: not downloaded again on their own (3.19.15). */
    val excluded: Set<String> = emptySet(),
) {
    @Serializable
    enum class Type { ALBUM, PLAYLIST }
}

@Serializable
private data class OfflineState(
    /** Songs downloaded on their own ("Descargar" on a song). */
    val singles: Set<String> = emptySet(),
    val collections: List<OfflineCollection> = emptyList(),
    /** Those of [singles] that were let go by a playlist, not chosen one by one: back in it if they return (3.19.15). */
    val letGo: Set<String> = emptySet(),
)

/** Metadata stored with every download so the offline section works without the server. */
@Serializable
private data class DownloadMeta(val song: Song, val quality: DownloadQuality)

data class OfflineSong(
    val song: Song,
    val state: Int,
    val percent: Float,
    val bytes: Long,
    val quality: DownloadQuality,
) {
    val completed: Boolean get() = state == Download.STATE_COMPLETED
    val failed: Boolean get() = state == Download.STATE_FAILED
    val pending: Boolean get() = state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING || state == Download.STATE_RESTARTING
}

/** Playable location of a download: the exact request that filled the offline cache. */
data class LocalSource(val uri: Uri, val cacheKey: String, val quality: DownloadQuality)

/**
 * Manual downloads ("Descargar para escuchar sin conexión"), built on Media3's DownloadManager:
 * files go to the offline store (never evicted), the download survives the app being closed
 * thanks to [KalenaDownloadService], and "Descargar solo mediante Wi-Fi" is a DownloadManager
 * requirement (unmetered network).
 *
 * Quality "Original" downloads the untouched file. Lower qualities ask Jellyfin to convert the
 * file to MP3 at that bitrate — the server does the conversion; the phone never re-encodes.
 */
class OfflineManager(
    private val context: Context,
    private val caches: MediaCaches,
    network: DataSource.Factory,
    private val httpClient: OkHttpClient,
    private val settings: SettingsRepository,
    private val networkStatus: NetworkStatusSource,
    private val lyrics: LyricsRepository,
    private val identity: DeviceIdentity,
    private val json: Json,
    private val scope: CoroutineScope,
    /** Whether Jellyfin answers now. */
    private val connected: () -> Boolean = { true },
) {
    val downloadManager: DownloadManager = DownloadManager(
        context,
        caches.database,
        caches.offlineCache,
        network,
        Executors.newFixedThreadPool(2),
    ).apply {
        maxParallelDownloads = 2
        minRetryCount = 5
    }

    private val stateFile = File(context.filesDir, "offline/collections.json")
    private val mutex = Mutex()
    private val _state = MutableStateFlow(OfflineState())
    private val _songs = MutableStateFlow<Map<String, OfflineSong>>(emptyMap())
    private var sources: Map<String, LocalSource> = emptyMap()
    private var progressJob: Job? = null
    /** Whether [DownloadsWorker] has been asked for, for what is pending now. */
    @Volatile private var scheduled = false

    /** Every download (completed, queued, failed) by song id. */
    val songs: StateFlow<Map<String, OfflineSong>> = _songs.asStateFlow()
    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIds: StateFlow<Set<String>> = _downloadedIds.asStateFlow()
    private val _collections = MutableStateFlow<List<OfflineCollection>>(emptyList())
    val collections: StateFlow<List<OfflineCollection>> = _collections.asStateFlow()

    init {
        downloadManager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) {
                scope.launch { refresh() }
            }

            override fun onDownloadRemoved(manager: DownloadManager, download: Download) {
                scope.launch { refresh() }
            }
        })
        scope.launch {
            _state.value = loadState()
            _collections.value = _state.value.collections
            refresh()
        }
        scope.launch {
            settings.settings.map { it.downloadWifiOnly }.distinctUntilChanged().collect { wifiOnly ->
                val requirements = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
                withContext(Dispatchers.Main) { downloadManager.requirements = requirements }
                if (_songs.value.values.any { it.pending }) DownloadsWorker.schedule(context, wifiOnly, again = true)
            }
        }
    }

    /** Where to play [songId] from if it is downloaded (null otherwise). */
    fun localSource(songId: String): LocalSource? = sources[songId]?.takeIf { caches.isDownloaded(it.cacheKey) }

    fun isWaitingForWifi(): Boolean =
        (downloadManager.notMetRequirements and Requirements.NETWORK_UNMETERED) != 0 && _songs.value.values.any { it.pending }

    // ---------------------------------------------------------------- Actions

    suspend fun downloadSongs(songs: List<Song>) {
        mutex.withLock { save(_state.value.let { s -> s.copy(singles = s.singles + songs.map { it.id }, letGo = s.letGo - songs.map { it.id }.toSet()) }) }
        enqueue(songs)
    }

    suspend fun downloadCollection(collection: OfflineCollection, songs: List<Song>) {
        val entry = collection.copy(songIds = songs.map { it.id })
        mutex.withLock {
            val others = _state.value.collections.filterNot { it.id == entry.id }
            // Those a playlist had let go and are in this one are its own again.
            val back = _state.value.letGo.intersect(entry.songIds.toSet())
            save(_state.value.let { it.copy(collections = others + entry, singles = it.singles - back, letGo = it.letGo - back) })
        }
        scope.launch { OfflineArtwork.save(collection.artwork, httpClient) }
        enqueue(songs)
    }

    /** Removes one song everywhere (on its own and inside downloaded albums/playlists). */
    suspend fun removeSong(songId: String) {
        mutex.withLock {
            val s = _state.value
            save(
                s.copy(
                    singles = s.singles - songId,
                    letGo = s.letGo - songId,
                    collections = s.collections.map {
                        if (songId !in it.songIds) it
                        else it.copy(songIds = it.songIds - songId, excluded = if (it.type == OfflineCollection.Type.PLAYLIST) it.excluded + songId else it.excluded)
                    },
                )
            )
        }
        deleteFiles(listOf(songId))
    }

    /** Removes an album/playlist download; songs still needed by other downloads are kept. */
    suspend fun removeCollection(collectionId: String) {
        val orphans = mutex.withLock {
            val s = _state.value
            val removed = s.collections.firstOrNull { it.id == collectionId } ?: return
            val remaining = s.collections.filterNot { it.id == collectionId }
            save(s.copy(collections = remaining))
            val stillNeeded = s.singles + remaining.flatMap { it.songIds }
            removed.songIds.filterNot { it in stillNeeded }
        }
        deleteFiles(orphans)
    }

    suspend fun removeAll() {
        mutex.withLock { save(OfflineState()) }
        withContext(Dispatchers.Main) { DownloadService.sendRemoveAllDownloads(context, KalenaDownloadService::class.java, false) }
    }

    /**
     * A downloaded playlist brought up to date with [songs], what it has now in Jellyfin (3.19.15,
     * Rubén 28-dic: the songs added to it later were never downloaded). The new ones are downloaded;
     * the ones taken out of it leave the playlist but stay on the phone as songs of their own, so
     * nothing is ever deleted by itself (a server with its disk away answers with a shorter list).
     */
    suspend fun syncPlaylist(id: String, songs: List<Song>) {
        if (songs.isEmpty()) return
        val fresh = mutex.withLock {
            val s = _state.value
            val old = s.collections.firstOrNull { it.id == id && it.type == OfflineCollection.Type.PLAYLIST } ?: return
            val change = playlistChange(old, songs.map { it.id }) ?: return
            val others = s.collections.filterNot { it.id == id }.flatMapTo(HashSet()) { it.songIds }
            val gone = change.left.filter { it !in others && it !in s.singles && it in _songs.value }
            val back = s.letGo.intersect(change.songIds.toSet())
            save(
                s.copy(
                    singles = s.singles - back + gone,
                    letGo = s.letGo - back + gone,
                    collections = s.collections.map { if (it.id == id) it.copy(songIds = change.songIds, excluded = change.excluded) else it },
                )
            )
            songs.filter { it.id in change.added }.distinctBy { it.id }
        }
        if (fresh.isNotEmpty()) enqueue(fresh)
    }

    /** Whether a downloaded playlist is not what Jellyfin has now ([ids]): cheap, before reading it whole. */
    fun isPlaylistBehind(id: String, ids: Set<String>): Boolean {
        val c = _collections.value.firstOrNull { it.id == id && it.type == OfflineCollection.Type.PLAYLIST } ?: return false
        return ids.isNotEmpty() && ids - c.excluded != c.songIds.toSet()
    }

    /** Times each failed one was tried again since Kalena started: one that is gone from Jellyfin, not for ever. */
    private val retries = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val lastRetry = java.util.concurrent.atomic.AtomicLong(0)

    /** The ones that failed (a cut, the server off) are tried again: when Jellyfin is back, not in a row. */
    suspend fun retryFailed(atOnce: Boolean = false) {
        refresh()
        // With Jellyfin off it would only fail again.
        if (!connected() || _songs.value.values.none { it.failed }) return
        val now = android.os.SystemClock.elapsedRealtime()
        val last = lastRetry.get()
        if (!atOnce && last != 0L && now - last < RETRY_FAILED_MS) return
        lastRetry.set(now)
        val requests = withContext(Dispatchers.IO) {
            try {
                downloadManager.downloadIndex.getDownloads(Download.STATE_FAILED).use { c ->
                    buildList { while (c.moveToNext()) c.download.request.takeIf { retries.getOrDefault(it.id, 0) < MAX_RETRIES }?.let(::add) }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
        requests.forEach { retries.merge(it.id, 1, Int::plus) }
        add(requests)
    }

    /**
     * What is left to download goes on for up to [maxMs], without the service (see [DownloadsWorker]).
     * True when nothing is left, nor failed with tries to spare (Jellyfin off: another turn).
     */
    suspend fun goOn(maxMs: Long): Boolean {
        kotlinx.coroutines.withTimeoutOrNull(CONNECT_MS) { while (!connected()) delay(500) }
        retryFailed(atOnce = true)
        refresh()
        // What was just asked for takes a moment to be written down.
        kotlinx.coroutines.withTimeoutOrNull(5_000) {
            while (_songs.value.values.none { it.pending } && _songs.value.values.any { it.failed }) {
                delay(250)
                refresh()
            }
        }
        if (done()) return true
        withContext(Dispatchers.Main) { downloadManager.resumeDownloads() }
        kotlinx.coroutines.withTimeoutOrNull(maxMs) {
            while (_songs.value.values.any { it.pending }) {
                delay(2_000)
                refresh()
            }
        }
        return done()
    }

    private fun done() = _songs.value.values.none { it.pending || (it.failed && retries.getOrDefault(it.song.id, 0) < MAX_RETRIES) }

    /** Called when the app comes to the foreground: restarts downloads left pending. */
    fun resumeIfPending() {
        scope.launch {
            refresh()
            if (_songs.value.values.any { it.pending }) {
                withContext(Dispatchers.Main) {
                    try {
                        DownloadService.start(context, KalenaDownloadService::class.java)
                    } catch (_: Exception) {
                        // Not allowed right now (e.g. background start restrictions); retried next time.
                    }
                }
            }
        }
    }

    fun isCollectionDownloaded(id: String): Boolean = _collections.value.any { it.id == id }

    /** Downloaded songs in a stable order (by album, then track). */
    fun completedSongs(ids: Collection<String>? = null): List<Song> = _songs.value.values
        .filter { it.completed && (ids == null || it.song.id in ids) }
        .map { it.song }
        .let { list ->
            if (ids != null) {
                val byId = list.associateBy { it.id }
                ids.mapNotNull { byId[it] }
            } else list.sortedWith(compareBy({ it.albumArtist ?: it.artistLine }, { it.album }, { it.discNumber ?: 1 }, { it.trackNumber ?: 0 }))
        }

    // ---------------------------------------------------------------- Internals

    private suspend fun enqueue(songs: List<Song>) {
        val quality = settings.current.downloadQuality
        val existing = _songs.value
        val requests = songs.filter { s -> existing[s.id]?.let { it.completed || it.pending } != true }.map { song -> request(song, quality) }
        if (requests.isEmpty()) return
        requests.forEach { retries.remove(it.id) }
        add(requests)
        // Covers and lyrics so the offline section looks the same without connection.
        scope.launch {
            songs.forEach { song ->
                OfflineArtwork.save(song.artwork, httpClient)
                try {
                    lyrics.pinForOffline(song)
                } catch (_: Exception) {
                    // Lyrics are optional.
                }
            }
        }
    }

    private suspend fun add(requests: List<DownloadRequest>) = withContext(Dispatchers.Main) {
        requests.forEach {
            try {
                DownloadService.sendAddDownload(context, KalenaDownloadService::class.java, it, false)
            } catch (_: IllegalStateException) {
                // Kalena in the background (a playlist changed on another device): Android does not
                // let the service start, so they go without it, and [DownloadsWorker] sees to the rest.
                downloadManager.addDownload(it)
                downloadManager.resumeDownloads()
            }
        }
    }

    private fun request(song: Song, quality: DownloadQuality): DownloadRequest {
        val bitrate = quality.bitrate
        val (uri, key) = if (bitrate == null) {
            JellyfinUrls.staticStream(song.id) to "orig:${song.id}"
        } else {
            JellyfinUrls.progressiveMp3(song.id, bitrate, identity.deviceId) to "dl$bitrate:${song.id}"
        }
        val meta = json.encodeToString(DownloadMeta.serializer(), DownloadMeta(song, quality))
        return DownloadRequest.Builder(song.id, Uri.parse(uri))
            .setCustomCacheKey(key)
            .setData(meta.toByteArray())
            .build()
    }

    private suspend fun deleteFiles(ids: List<String>) {
        if (ids.isEmpty()) return
        withContext(Dispatchers.Main) {
            ids.forEach { DownloadService.sendRemoveDownload(context, KalenaDownloadService::class.java, it, false) }
        }
        ids.forEach { lyrics.unpinOffline(it) }
    }

    private suspend fun refresh() {
        val downloads = withContext(Dispatchers.IO) {
            val list = mutableListOf<Download>()
            try {
                downloadManager.downloadIndex.getDownloads().use { cursor ->
                    while (cursor.moveToNext()) list += cursor.download
                }
            } catch (_: Exception) {
                // Index not available yet.
            }
            list
        }
        val songs = mutableMapOf<String, OfflineSong>()
        val newSources = mutableMapOf<String, LocalSource>()
        for (d in downloads) {
            if (d.state == Download.STATE_REMOVING) continue
            val meta = try {
                json.decodeFromString(DownloadMeta.serializer(), String(d.request.data))
            } catch (_: Exception) {
                continue
            }
            songs[d.request.id] = OfflineSong(meta.song, d.state, d.percentDownloaded.coerceAtLeast(0f), d.bytesDownloaded, meta.quality)
            val key = d.request.customCacheKey ?: continue
            newSources[d.request.id] = LocalSource(d.request.uri, key, meta.quality)
        }
        sources = newSources
        _songs.value = songs
        _downloadedIds.value = songs.values.filter { it.completed }.map { it.song.id }.toSet()
        val pending = songs.values.any { it.pending }
        if (pending) watchProgress()
        if (pending != scheduled) {
            scheduled = pending
            // Asked for as soon as there is something to download: Kalena may be closed at any moment.
            if (pending) DownloadsWorker.schedule(context, settings.settings.first().downloadWifiOnly)
        }
    }

    /** DownloadManager does not report progress by itself: poll while something is downloading. */
    private fun watchProgress() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive && _songs.value.values.any { it.pending }) {
                delay(1_000)
                refresh()
            }
        }
    }

    private suspend fun loadState(): OfflineState = withContext(Dispatchers.IO) {
        try {
            if (stateFile.exists()) json.decodeFromString(OfflineState.serializer(), stateFile.readText()) else OfflineState()
        } catch (_: Exception) {
            OfflineState()
        }
    }

    private suspend fun save(state: OfflineState) {
        _state.value = state
        _collections.value = state.collections
        withContext(Dispatchers.IO) {
            try {
                stateFile.parentFile?.mkdirs()
                val tmp = File(stateFile.parentFile, stateFile.name + ".tmp")
                tmp.writeText(json.encodeToString(OfflineState.serializer(), state))
                tmp.renameTo(stateFile)
            } catch (_: Exception) {
                // Downloads themselves are tracked by DownloadManager; this only groups them.
            }
        }
    }

    companion object {
        private const val RETRY_FAILED_MS = 10 * 60_000L
        private const val MAX_RETRIES = 5
        private const val CONNECT_MS = 30_000L

        class PlaylistChange(val songIds: List<String>, val excluded: Set<String>, val added: Set<String>, val left: List<String>)

        /** From the downloaded playlist [old] to [now], its songs in Jellyfin; null when nothing changes. */
        fun playlistChange(old: OfflineCollection, now: List<String>): PlaylistChange? {
            if (now.isEmpty()) return null
            val here = now.toSet()
            val excluded = old.excluded.filterTo(HashSet()) { it in here }
            val songIds = now.filter { it !in excluded }
            if (songIds == old.songIds && excluded == old.excluded) return null
            val before = old.songIds.toSet()
            return PlaylistChange(songIds, excluded, songIds.filterTo(HashSet()) { it !in before }, before.filter { it !in here })
        }
    }

    @Suppress("unused")
    private fun onCellular(): Boolean = networkStatus.status.value.type == com.rubengb.kalena.data.network.NetworkType.CELLULAR
}
