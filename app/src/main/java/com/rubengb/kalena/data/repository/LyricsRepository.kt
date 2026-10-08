package com.rubengb.kalena.data.repository

import android.util.LruCache
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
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
    private val memory = LruCache<String, LyricsResult>(40)

    private val cacheEnabled: Boolean get() = settings.current.lyricsCacheEnabled

    suspend fun lyricsFor(song: Song): LyricsResult {
        memory.get(song.id)?.let { return it }
        // Stored lyrics first: no request at all if they are already on the device.
        stored(song.id)?.let { lyrics ->
            return LyricsResult.Found(lyrics).also { memory.put(song.id, it) }
        }
        val result = fromJellyfin(song).let { r ->
            if (r is LyricsResult.Found || !settings.current.externalLyrics) r
            else fromLrcLib(song) ?: r
        }
        if (result !is LyricsResult.Error) memory.put(song.id, result)
        if (result is LyricsResult.Found && cacheEnabled) cacheStore?.put(song.id, Lyrics.serializer(), result.lyrics)
        return result
    }

    private suspend fun stored(id: String): Lyrics? =
        offlineStore?.get(id, Lyrics.serializer()) ?: if (cacheEnabled) cacheStore?.get(id, Lyrics.serializer()) else null

    /**
     * Saves the lyrics of a song that is playing (or about to) so they are available later
     * without connection. Only Jellyfin is asked (the external source is used only when the
     * user opens the lyrics), only when Jellyfin reports that the song has lyrics, and never
     * again once they are stored.
     */
    suspend fun prefetch(song: Song) {
        val s = settings.current
        if (!s.lyricsCacheEnabled || !s.lyricsAutoSave || song.hasLyrics != true || cacheStore == null) return
        if (memory.get(song.id) != null) return
        if (offlineStore?.contains(song.id) == true || cacheStore.contains(song.id)) return
        val result = fromJellyfin(song)
        if (result is LyricsResult.Found) {
            memory.put(song.id, result)
            cacheStore.put(song.id, Lyrics.serializer(), result.lyrics)
        }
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
        memory.put(songId, LyricsResult.Found(lyrics))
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

    private suspend fun fromLrcLib(song: Song): LyricsResult? = withContext(Dispatchers.IO) {
        try {
            val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", song.title)
                .addQueryParameter("artist_name", song.primaryArtist?.name ?: song.albumArtist.orEmpty())
                .apply { song.album?.let { addQueryParameter("album_name", it) } }
                .apply { if (song.durationMs > 0) addQueryParameter("duration", (song.durationMs / 1000).toString()) }
                .build()
            val request = Request.Builder().url(url)
                .header("User-Agent", "Kalena (personal Jellyfin music player)")
                .build()
            externalClient.newCall(request).execute().use { response ->
                if (response.code == 404) return@withContext LyricsResult.NotFound
                if (!response.isSuccessful) return@withContext null
                val obj: JsonObject = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                val synced = (obj["syncedLyrics"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val plain = (obj["plainLyrics"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val lyrics = synced?.let { LrcParser.parse(it, "LRCLIB") } ?: plain?.let { LrcParser.plain(it, "LRCLIB") }
                lyrics?.let { LyricsResult.Found(it) } ?: LyricsResult.NotFound
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
