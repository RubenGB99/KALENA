package com.rubengb.sonora.data.repository

import android.util.LruCache
import com.rubengb.sonora.core.AppError
import com.rubengb.sonora.data.cache.JsonDiskCache
import com.rubengb.sonora.data.jellyfin.JellyfinApi
import com.rubengb.sonora.data.settings.SettingsRepository
import com.rubengb.sonora.domain.model.Lyrics
import com.rubengb.sonora.domain.model.Song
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
    /** Lyrics already seen (cleared with "Borrar caché"). */
    private val cacheStore: JsonDiskCache? = null,
    /** Lyrics of downloaded songs: kept until the download is removed. */
    private val offlineStore: JsonDiskCache? = null,
) {
    private val memory = LruCache<String, LyricsResult>(40)

    suspend fun lyricsFor(song: Song): LyricsResult {
        memory.get(song.id)?.let { return it }
        stored(song.id)?.let { lyrics ->
            return LyricsResult.Found(lyrics).also { memory.put(song.id, it) }
        }
        val result = fromJellyfin(song).let { r ->
            if (r is LyricsResult.Found || !settings.current.externalLyrics) r
            else fromLrcLib(song) ?: r
        }
        if (result !is LyricsResult.Error) memory.put(song.id, result)
        if (result is LyricsResult.Found) cacheStore?.put(song.id, Lyrics.serializer(), result.lyrics)
        return result
    }

    private suspend fun stored(id: String): Lyrics? =
        offlineStore?.get(id, Lyrics.serializer()) ?: cacheStore?.get(id, Lyrics.serializer())

    /** Keeps the lyrics of a downloaded song available without connection. */
    suspend fun pinForOffline(song: Song) {
        if (offlineStore == null) return
        val result = lyricsFor(song)
        if (result is LyricsResult.Found) offlineStore.put(song.id, Lyrics.serializer(), result.lyrics)
    }

    suspend fun unpinOffline(songId: String) {
        offlineStore?.remove(songId)
    }

    fun invalidate(songId: String? = null) {
        if (songId == null) memory.evictAll() else memory.remove(songId)
    }

    /** "Borrar caché": forgets cached lyrics but keeps those of downloaded songs. */
    suspend fun clearCache() {
        memory.evictAll()
        cacheStore?.clear()
    }

    private suspend fun fromJellyfin(song: Song): LyricsResult {
        if (song.hasLyrics == false) return LyricsResult.NotFound
        return try {
            Lyrics.fromJellyfin(api.lyrics(song.id))?.let { LyricsResult.Found(it) } ?: LyricsResult.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 404) LyricsResult.NotFound else LyricsResult.Error(AppError.from(e))
        } catch (e: Exception) {
            LyricsResult.Error(AppError.from(e))
        }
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
                .header("User-Agent", "Sonora (personal Jellyfin music player)")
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
