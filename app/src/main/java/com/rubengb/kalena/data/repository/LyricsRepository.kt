package com.rubengb.kalena.data.repository

import android.util.LruCache
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.lyrics.LrclibSource
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import retrofit2.HttpException

sealed interface LyricsResult {
    data class Found(val lyrics: Lyrics) : LyricsResult
    data object NotFound : LyricsResult
    data class Error(val error: AppError) : LyricsResult
}

/**
 * Lyrics come from Jellyfin (`GET /Audio/{id}/Lyrics`: embedded tags, .lrc/.txt sidecar files or
 * server lyric plugins). An optional external source (LRCLIB) can be enabled in Settings; it is
 * isolated here, never receives the Jellyfin token and is off by default.
 */
class LyricsRepository(
    private val api: JellyfinApi,
    private val externalClient: OkHttpClient,
    private val json: Json,
    private val settings: SettingsRepository,
    /** Lyrics already loaded, kept for offline use (limited; cleared from Settings → Letras). */
    private val cacheStore: JsonDiskCache? = null,
    /** Lyrics of downloaded songs: kept until the download is removed. */
    private val offlineStore: JsonDiskCache? = null,
) {
    /** What was shown recently, with when it was read (checked with Jellyfin again after [FRESH_MS]). */
    private class Entry(val result: LyricsResult, val at: Long)

    private val memory = LruCache<String, Entry>(40)

    /** Songs whose lyrics were already checked with Jellyfin in this session (see [prefetch]). */
    private val checked = java.util.Collections.synchronizedSet(HashSet<String>())

    private val cacheEnabled: Boolean get() = settings.current.lyricsCacheEnabled

    private fun recent(songId: String): LyricsResult? =
        memory.get(songId)?.takeIf { System.currentTimeMillis() - it.at < FRESH_MS }?.result

    /**
     * The lyrics of [song] already on this device (null: none), without asking anyone: shown at
     * once while [lyricsFor] checks them with Jellyfin.
     */
    suspend fun onDevice(song: Song): Lyrics? =
        (memory.get(song.id)?.result as? LyricsResult.Found)?.lyrics ?: stored(song.id)

    /**
     * The lyrics of [song] as Jellyfin has them now, so a lyric edited on another device shows here
     * too (lyrics saved on the device were shown as they were, without asking again). Without
     * connection, the copy on the device. LRCLIB (if turned on) only when Jellyfin has none.
     */
    suspend fun lyricsFor(song: Song): LyricsResult {
        recent(song.id)?.let { return it }
        val stored = stored(song.id)
        checked += song.id
        val server = fromJellyfin(song)
        val external = settings.current.externalLyrics
        val result = when (server) {
            is LyricsResult.Found -> server
            // No connection (or the server failed): what is on the device.
            is LyricsResult.Error -> stored?.let { LyricsResult.Found(it) } ?: (if (external) fromLrcLib(song) else null) ?: server
            LyricsResult.NotFound -> when {
                // Found in LRCLIB before: kept without asking it again.
                stored != null && stored.source != JELLYFIN -> LyricsResult.Found(stored)
                external -> fromLrcLib(song) ?: LyricsResult.NotFound
                else -> LyricsResult.NotFound
            }
        }
        if (result !is LyricsResult.Error) memory.put(song.id, Entry(result, System.currentTimeMillis()))
        if (server !is LyricsResult.Error) keep(song.id, stored, (result as? LyricsResult.Found)?.lyrics)
        return result
    }

    /** The copies on the device follow Jellyfin: changed when they changed there, removed when removed. */
    private suspend fun keep(songId: String, stored: Lyrics?, now: Lyrics?) {
        if (now == stored) return
        if (now == null) {
            if (stored?.source == JELLYFIN) {
                cacheStore?.remove(songId)
                if (offlineStore?.contains(songId) == true) offlineStore.remove(songId)
            }
            return
        }
        if (offlineStore?.contains(songId) == true) offlineStore.put(songId, Lyrics.serializer(), now)
        if (cacheEnabled) cacheStore?.put(songId, Lyrics.serializer(), now)
    }

    private suspend fun stored(id: String): Lyrics? =
        offlineStore?.get(id, Lyrics.serializer()) ?: if (cacheEnabled) cacheStore?.get(id, Lyrics.serializer()) else null

    /**
     * Saves the lyrics of a song that is playing (or about to) so they are available later
     * without connection. Only Jellyfin is asked (the external source is used only when the
     * user opens the lyrics), only when Jellyfin reports that the song has lyrics, and once per
     * session for lyrics already stored (to catch edits made on another device).
     */
    suspend fun prefetch(song: Song) {
        val s = settings.current
        if (!s.lyricsCacheEnabled || !s.lyricsAutoSave || song.hasLyrics != true || cacheStore == null) return
        if (recent(song.id) != null || !checked.add(song.id)) return
        val stored = stored(song.id)
        val result = fromJellyfin(song)
        if (result is LyricsResult.Error) {
            checked -= song.id
            return
        }
        memory.put(song.id, Entry(result, System.currentTimeMillis()))
        keep(song.id, stored, (result as? LyricsResult.Found)?.lyrics)
    }

    /** Keeps the lyrics of a downloaded song available without connection. */
    suspend fun pinForOffline(song: Song) {
        if (offlineStore == null) return
        val result = lyricsFor(song)
        if (result is LyricsResult.Found) offlineStore.put(song.id, Lyrics.serializer(), result.lyrics)
    }

    suspend fun unpinOffline(songId: String) {
        offlineStore?.remove(songId)
    }

    /** Edited lyrics of [songId]: shown at once, and kept wherever the old ones were saved. */
    suspend fun replace(songId: String, lyrics: Lyrics) {
        memory.put(songId, Entry(LyricsResult.Found(lyrics), System.currentTimeMillis()))
        if (offlineStore?.contains(songId) == true) offlineStore.put(songId, Lyrics.serializer(), lyrics)
        if (cacheEnabled && cacheStore != null) cacheStore.put(songId, Lyrics.serializer(), lyrics)
    }

    /** Forgets every saved copy of the lyrics of [songId] (they are read from Jellyfin again). */
    suspend fun forget(songId: String) {
        memory.remove(songId)
        cacheStore?.remove(songId)
        if (offlineStore?.contains(songId) == true) offlineStore.remove(songId)
    }

    /**
     * Set by [com.rubengb.kalena.data.edit.SongEditor]: lyrics fresh from Jellyfin go through it,
     * so edited lyrics that something put back to the original are restored.
     */
    var reconcile: (suspend (songId: String, fetched: Lyrics?) -> Lyrics?)? = null

    fun invalidate(songId: String? = null) {
        if (songId == null) memory.evictAll() else memory.remove(songId)
    }

    private companion object {
        const val JELLYFIN = "Jellyfin"

        /** Lyrics shown in the last two minutes are not asked again (changing songs back and forth). */
        const val FRESH_MS = 2 * 60_000L
    }

    /** Forgets the saved lyrics but keeps those of downloaded songs. */
    suspend fun clearCache() {
        memory.evictAll()
        cacheStore?.clear()
    }

    /** Saved lyrics (count, bytes) and lyrics kept for downloads (count, bytes). */
    suspend fun usage(): Pair<Pair<Int, Long>, Pair<Int, Long>> =
        (cacheStore?.usage() ?: (0 to 0L)) to (offlineStore?.usage() ?: (0 to 0L))

    private suspend fun fromJellyfin(song: Song): LyricsResult {
        val check = reconcile
        if (song.hasLyrics == false && check == null) return LyricsResult.NotFound
        return try {
            // With edits possible, a song listed without lyrics is still asked (it may have just got them).
            val fetched = fetchJellyfin(song.id)
            val shown = check?.invoke(song.id, fetched) ?: fetched
            shown?.let { LyricsResult.Found(it) } ?: LyricsResult.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 404) LyricsResult.NotFound else LyricsResult.Error(AppError.from(e))
        } catch (e: Exception) {
            LyricsResult.Error(AppError.from(e))
        }
    }

    private suspend fun fetchJellyfin(songId: String): Lyrics? = try {
        Lyrics.fromJellyfin(api.lyrics(songId))
    } catch (e: HttpException) {
        if (e.code() == 404) null else throw e
    }

    /**
     * The lyrics Jellyfin has for [song] now (null: none), as Kalena shows them. Errors are thrown,
     * so «Letras para toda la biblioteca» never takes a failed request for a song without lyrics.
     */
    suspend fun fromServer(song: Song): Lyrics? {
        if (song.hasLyrics == false && reconcile == null) return null
        val fetched = fetchJellyfin(song.id)
        return reconcile?.invoke(song.id, fetched) ?: fetched
    }

    /** LRCLIB, the optional external source (also used by «Buscar letra y tiempos»). */
    val lrclib = LrclibSource(externalClient, json)

    /**
     * Lyrics with times for [song] in LRCLIB (null: none, or only without times): the exact match
     * by title, artist, album and duration, or else the closest search result of the same length.
     */
    suspend fun findSynced(song: Song): Lyrics? = withContext(Dispatchers.IO) { lrclib.findSynced(song) }

    private suspend fun fromLrcLib(song: Song): LyricsResult? = withContext(Dispatchers.IO) {
        try {
            val obj = lrclib.get(song)?.jsonObject ?: return@withContext LyricsResult.NotFound
            val synced = (obj["syncedLyrics"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val plain = (obj["plainLyrics"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val lyrics = synced?.let { LrcParser.parse(it, "LRCLIB") } ?: plain?.let { LrcParser.plain(it, "LRCLIB") }
            lyrics?.let { LyricsResult.Found(it) } ?: LyricsResult.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
