package com.rubengb.kalena.watch

import android.content.Context
import android.os.StatFs
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rubengb.kalena.wearlink.WearKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** A song kept on the watch: what it is and how much it takes. */
@Serializable
data class DownloadedSong(
    val id: String,
    val title: String,
    val artist: String? = null,
    val albumId: String? = null,
    val durationMs: Long = 0,
    val bytes: Long = 0,
    val kbps: Int = 128,
)

/** A playlist or album kept on the watch, its songs in order and how its downloading goes. */
@Serializable
data class DownloadedList(
    val kind: String,
    val id: String,
    val name: String,
    val songIds: List<String> = emptyList(),
    /** Something to say about it («No cabe…»), or null. */
    val problem: String? = null,
)

@Serializable
data class DownloadIndex(
    val lists: List<DownloadedList> = emptyList(),
    val songs: Map<String, DownloadedSong> = emptyMap(),
    /** The quality of new downloads, kbps: 96, 128 or 160. */
    val kbps: Int = Downloads.DEFAULT_KBPS,
) {
    fun isDownloaded(kind: String, id: String): Boolean = lists.any { it.kind == kind && it.id == id }
    fun list(kind: String, id: String): DownloadedList? = lists.firstOrNull { it.kind == kind && it.id == id }
    /** Songs of [list] already on the watch. */
    fun ready(list: DownloadedList): Int = list.songIds.count { it in songs }
}

/** What a list would take, before downloading it: [needBytes] more than now, [freeBytes] left. */
data class DownloadPlan(val songs: Int, val needBytes: Long, val freeBytes: Long) {
    val fits: Boolean get() = needBytes + Downloads.MARGIN_BYTES <= freeBytes
}

/** How the downloading goes now (for the settings), or null when nothing is going on. */
data class DownloadProgress(val listName: String, val done: Int, val total: Int)

/**
 * Music kept on the watch (watch 1.8.0, Jorge's note of 21-oct, 2A), to listen without the phone
 * and without Wi-Fi. Whole playlists or albums, made lighter by Jellyfin as they are asked for (MP3
 * at 96, 128 or 160 kbps; 128 by default: some 1.3 GB for 400 songs). They come one at a time, only
 * with Wi-Fi and with the watch charging, so the server stays smooth; a list that changes in Jellyfin
 * is brought up to date by itself. Before starting, what it would take is compared with the space left.
 */
object Downloads {
    const val DEFAULT_KBPS = 128
    val QUALITIES = listOf(96, 128, 160)
    /** Always left free on the watch. */
    const val MARGIN_BYTES = 200L * 1_048_576

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Mutex()

    private val _index = MutableStateFlow(DownloadIndex())
    val index: StateFlow<DownloadIndex> = _index.asStateFlow()
    private val _progress = MutableStateFlow<DownloadProgress?>(null)
    val progress: StateFlow<DownloadProgress?> = _progress.asStateFlow()
    @Volatile private var loaded = false

    fun dir(context: Context): File = File(context.filesDir, "music").apply { mkdirs() }
    private fun artDir(context: Context): File = File(context.filesDir, "music-art").apply { mkdirs() }
    private fun indexFile(context: Context) = File(context.filesDir, "downloads.json")

    fun file(context: Context, songId: String): File = File(dir(context), "${safe(songId)}.mp3")

    /** The cover of a downloaded song's album (or song), under the key the screens use. */
    fun art(context: Context, key: String): ByteArray? {
        if (!key.startsWith(ART_PREFIX)) return null
        return File(artDir(context), safe(key.removePrefix(ART_PREFIX)) + ".jpg").takeIf { it.exists() }?.readBytes()
    }

    fun artKey(song: DownloadedSong): String = ART_PREFIX + (song.albumId ?: song.id)

    fun load(context: Context): DownloadIndex {
        if (!loaded) synchronized(this) {
            if (!loaded) {
                _index.value = runCatching { json.decodeFromString(DownloadIndex.serializer(), indexFile(context).readText()) }.getOrDefault(DownloadIndex())
                loaded = true
            }
        }
        return _index.value
    }

    private fun save(context: Context, index: DownloadIndex) {
        _index.value = index
        val f = indexFile(context)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(json.encodeToString(DownloadIndex.serializer(), index))
        tmp.renameTo(f)
    }

    /** Space the downloads take and space left on the watch, in bytes. */
    fun usedBytes(context: Context): Long = dir(context).listFiles()?.sumOf { it.length() } ?: 0
    fun freeBytes(context: Context): Long = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(0)

    suspend fun setQuality(context: Context, kbps: Int) = lock.withLock {
        withContext(Dispatchers.IO) { save(context, load(context).copy(kbps = kbps.takeIf { it in QUALITIES } ?: DEFAULT_KBPS)) }
    }

    /** About how many bytes [durationMs] of music takes at [kbps]. */
    fun estimate(durationMs: Long, kbps: Int): Long = (durationMs / 1000.0 * kbps * 1000 / 8 * 1.03).toLong()

    /**
     * What downloading [kind] [id] would take ([session] asks Jellyfin for its songs): only what
     * is not on the watch yet, against the space left.
     */
    suspend fun plan(context: Context, session: WatchSession, kind: String, id: String): DownloadPlan = withContext(Dispatchers.IO) {
        val index = load(context)
        val songs = WatchLibrary.songs(context, session, kind, id)
        val need = songs.filter { it.id !in index.songs }.sumOf { estimate(it.durationMs, index.kbps) }
        DownloadPlan(songs.size, need, freeBytes(context))
    }

    /** Keeps [kind] [id] on the watch: its songs come with Wi-Fi and charging. */
    suspend fun add(context: Context, kind: String, id: String, name: String) {
        lock.withLock {
            withContext(Dispatchers.IO) {
                val index = load(context)
                if (index.isDownloaded(kind, id)) return@withContext
                save(context, index.copy(lists = index.lists + DownloadedList(kind, id, name)))
            }
        }
        schedule(context, now = true)
    }

    /** Takes [kind] [id] off the watch (its songs too, unless another kept list has them). */
    suspend fun remove(context: Context, kind: String, id: String) = lock.withLock {
        withContext(Dispatchers.IO) {
            val index = load(context)
            save(context, prune(context, index.copy(lists = index.lists.filterNot { it.kind == kind && it.id == id })))
        }
    }

    /** Everything off the watch. */
    suspend fun removeAll(context: Context) = lock.withLock {
        withContext(Dispatchers.IO) {
            dir(context).listFiles()?.forEach { it.delete() }
            artDir(context).listFiles()?.forEach { it.delete() }
            save(context, DownloadIndex(kbps = load(context).kbps))
        }
    }

    /** Songs no kept list has any more: deleted. */
    private fun prune(context: Context, index: DownloadIndex): DownloadIndex {
        val wanted = index.lists.flatMap { it.songIds }.toSet()
        val gone = index.songs.keys - wanted
        gone.forEach { file(context, it).delete() }
        return index.copy(songs = index.songs - gone)
    }

    /**
     * The downloading, in the background: now (once) and every half a day to bring lists up to
     * date. Only with Wi-Fi (or any network that is not metered), charging and with room.
     */
    fun schedule(context: Context, now: Boolean = false) {
        // Any network to start; the pass itself asks for the Wi-Fi ([WifiOnly]) and never downloads otherwise.
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresCharging(true)
            .setRequiresStorageNotLow(true)
            .build()
        val work = WorkManager.getInstance(context)
        if (now) {
            work.enqueueUniqueWork(
                ONCE,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<DownloadWorker>().setConstraints(constraints).build(),
            )
        }
        work.enqueueUniquePeriodicWork(
            PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DownloadWorker>(12, TimeUnit.HOURS).setConstraints(constraints).build(),
        )
    }

    /** One pass: every kept list brought up to date and its missing songs downloaded, one at a time. */
    internal suspend fun run(context: Context): Boolean {
        // One pass at a time (the one-off and the periodic one can be due together): the other
        // simply ends, as this one already does everything.
        if (!running.tryLock()) return true
        try {
            return runAlone(context)
        } finally {
            running.unlock()
        }
    }

    private val running = Mutex()

    private suspend fun runAlone(context: Context): Boolean {
        val session = WatchAccount.load(context) ?: return true
        if (load(context).lists.isEmpty()) return true
        // Only by Wi-Fi (Jorge's note): Wear OS keeps it off while the phone is near, so it is asked for.
        val wifi = WifiOnly.acquire(context) ?: return false
        try {
            return pass(context, session)
        } finally {
            WifiOnly.release(context, wifi)
        }
    }

    private suspend fun pass(context: Context, session: WatchSession): Boolean = try {
        // What a pass cut short left half written (one pass at a time, so none is being written now).
        dir(context).listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
        // Covers no kept song uses any more (from lists taken off since).
        lock.withLock {
            val covers = load(context).songs.values.map { safe(it.albumId ?: it.id) + ".jpg" }.toSet()
            artDir(context).listFiles()?.filter { it.name !in covers }?.forEach { it.delete() }
        }
        passLists(context, session)
    } finally {
        // However it ends (error, stopped by Android), the settings no longer say it is downloading.
        _progress.value = null
    }

    private suspend fun passLists(context: Context, session: WatchSession): Boolean {
        for (list in load(context).lists.toList()) {
            val songs = runCatching { WatchLibrary.songs(context, session, list.kind, list.id) }.getOrElse { return false }
            // The list as Jellyfin has it now; a song that left it is deleted (if no other list has it).
            lock.withLock {
                val index = load(context)
                val updated = index.lists.map { if (it.kind == list.kind && it.id == list.id) it.copy(songIds = songs.map { s -> s.id }, problem = null) else it }
                save(context, prune(context, index.copy(lists = updated)))
            }
            val index = load(context)
            val missing = songs.filter { it.id !in index.songs }
            val need = missing.sumOf { estimate(it.durationMs, index.kbps) }
            if (need + MARGIN_BYTES > freeBytes(context)) {
                // Said before starting, not halfway (Jorge's note).
                lock.withLock { save(context, load(context).let { i -> i.copy(lists = i.lists.map { if (it.kind == list.kind && it.id == list.id) it.copy(problem = "No cabe: hacen falta ${megabytes(need)} y quedan ${megabytes(freeBytes(context))}") else it }) }) }
                continue
            }
            for ((i, song) in missing.withIndex()) {
                // Taken off the watch meanwhile (✕, «Borrar todas»): its songs no longer come.
                if (load(context).list(list.kind, list.id) == null) break
                _progress.value = DownloadProgress(list.name, songs.size - missing.size + i, songs.size)
                val bytes = try {
                    fetch(WatchLibrary.downloadUrl(session, song.id, index.kbps), WatchAccount.header(context, session.token), file(context, song.id))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _progress.value = null
                    return false
                }
                runCatching { saveArt(context, session, song) }
                lock.withLock {
                    val now = load(context)
                    // Kept only if some kept list still has it (it may have been removed while it came).
                    if (now.lists.any { song.id in it.songIds }) {
                        save(context, now.copy(songs = now.songs + (song.id to song.copy(bytes = bytes, kbps = index.kbps))))
                    } else {
                        file(context, song.id).delete()
                    }
                }
            }
        }
        _progress.value = null
        return true
    }

    /** The cover of [song]'s album, small, kept with the music (for the screens without the phone). */
    private fun saveArt(context: Context, session: WatchSession, song: DownloadedSong) {
        val target = File(artDir(context), safe(song.albumId ?: song.id) + ".jpg")
        if (target.exists()) return
        val url = "${session.server}Items/${song.albumId ?: song.id}/Images/Primary?maxWidth=$ART_SIZE&maxHeight=$ART_SIZE&quality=85"
        runCatching { fetch(url, WatchAccount.header(context, session.token), target) }
    }

    /** Downloads [url] into [target] (whole, or not at all); its size. */
    private fun fetch(url: String, authorization: String, target: File): Long {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        c.setRequestProperty("Authorization", authorization)
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            val tmp = File(target.parentFile, target.name + ".part")
            try {
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it, 64 * 1024) } }
                if (!tmp.renameTo(target)) throw java.io.IOException("rename")
            } catch (e: Throwable) {
                tmp.delete()
                throw e
            }
            return target.length()
        } finally {
            c.disconnect()
        }
    }

    fun megabytes(bytes: Long): String = when {
        bytes >= 1_073_741_824 -> "%.1f GB".format(java.util.Locale("es", "ES"), bytes / 1_073_741_824.0)
        else -> "${(bytes / 1_048_576).coerceAtLeast(if (bytes > 0) 1 else 0)} MB"
    }

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' }

    private const val ART_PREFIX = "dl:"
    private const val ART_SIZE = 240
    private const val ONCE = "kalena-downloads"
    private const val PERIODIC = "kalena-downloads-update"
}

/** [Downloads]' background pass (WorkManager: Wi-Fi, charging, room). */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (Downloads.run(applicationContext)) Result.success() else Result.retry()
}

/**
 * What the watch asks Jellyfin itself with its own session (watch 1.8.0): the songs of a playlist
 * or album, and their addresses to download or play.
 */
object WatchLibrary {
    private val json = Json { ignoreUnknownKeys = true }

    /** The songs of [kind] [id] in their order (a playlist's, or an album's by disc and track). */
    fun songs(context: Context, session: WatchSession, kind: String, id: String): List<DownloadedSong> {
        val fields = "fields=RunTimeTicks&enableImages=false&enableUserData=false"
        val url = when (kind) {
            WearKind.ALBUM -> "${session.server}Users/${session.userId}/Items?ParentId=$id&IncludeItemTypes=Audio&Recursive=true&SortBy=ParentIndexNumber,IndexNumber,SortName&$fields"
            else -> "${session.server}Playlists/$id/Items?userId=${session.userId}&$fields"
        }
        val items = get(context, session, url)["Items"]?.jsonArray ?: JsonArray(emptyList())
        return items.mapNotNull { e ->
            val o = e.jsonObject
            if (o["Type"]?.jsonPrimitive?.content != "Audio") return@mapNotNull null
            val artists = (o["Artists"] as? JsonArray)?.joinToString(", ") { it.jsonPrimitive.content }
            DownloadedSong(
                id = o["Id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                title = o["Name"]?.jsonPrimitive?.content.orEmpty(),
                artist = artists?.takeIf { it.isNotBlank() } ?: o["AlbumArtist"]?.jsonPrimitive?.content,
                albumId = o["AlbumId"]?.jsonPrimitive?.content,
                durationMs = (o["RunTimeTicks"]?.jsonPrimitive?.longOrNull ?: 0L) / 10_000,
            )
        }.distinctBy { it.id }
    }

    /** The song made lighter by Jellyfin as it is asked for: MP3 at [kbps]. */
    fun downloadUrl(session: WatchSession, songId: String, kbps: Int): String =
        "${session.server}Audio/$songId/stream.mp3?audioCodec=mp3&audioBitRate=${kbps * 1000}&audioChannels=2&static=false"

    private fun get(context: Context, session: WatchSession, url: String): JsonObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("Authorization", WatchAccount.header(context, session.token))
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            return json.parseToJsonElement(c.inputStream.use { it.readBytes().decodeToString() }).jsonObject
        } finally {
            c.disconnect()
        }
    }
}

/**
 * The watch's Wi-Fi for the downloads (Jorge's note of 21-oct: «solo con wifi»): Wear OS keeps it
 * off while the phone is near (it goes through the phone's Bluetooth), so it is asked for and the
 * app's connections go through it while downloading; then it is let go.
 */
internal object WifiOnly {
    suspend fun acquire(context: Context): android.net.ConnectivityManager.NetworkCallback? {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return null
        val found = kotlinx.coroutines.CompletableDeferred<android.net.Network?>()
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                found.complete(network)
            }
            override fun onUnavailable() {
                found.complete(null)
            }
        }
        val request = android.net.NetworkRequest.Builder()
            .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        return try {
            cm.requestNetwork(request, callback)
            val network = kotlinx.coroutines.withTimeoutOrNull(WIFI_WAIT_MS) { found.await() }
            if (network == null) {
                cm.unregisterNetworkCallback(callback)
                null
            } else {
                cm.bindProcessToNetwork(network)
                callback
            }
        } catch (_: Exception) {
            runCatching { cm.unregisterNetworkCallback(callback) }
            null
        }
    }

    fun release(context: Context, callback: android.net.ConnectivityManager.NetworkCallback) {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        runCatching { cm.bindProcessToNetwork(null) }
        runCatching { cm.unregisterNetworkCallback(callback) }
    }

    private const val WIFI_WAIT_MS = 30_000L
}
