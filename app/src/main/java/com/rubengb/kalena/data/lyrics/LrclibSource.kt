package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * LRCLIB (lrclib.net): free lyrics made by its community. Only title, artist, album and length
 * are sent, never anything about the Jellyfin server. Blocking calls: run them off the main thread.
 *
 * [findSynced] and [get] are what Kalena already used (moved here unchanged); [candidates] is for
 * «Buscar letra y tiempos» in the editor.
 */
class LrclibSource(
    private val client: OkHttpClient,
    private val json: Json,
    private val base: HttpUrl = "https://lrclib.net/api/".toHttpUrl(),
) {
    /**
     * Lyrics with times for [song] in LRCLIB (null: none, or only without times): the exact match
     * by title, artist, album and duration, or else the closest search result of the same length.
     * Connection problems are thrown.
     */
    fun findSynced(song: Song): Lyrics? {
        val artist = song.primaryArtist?.name ?: song.albumArtist.orEmpty()
        val exact = lrcLib(getUrl(song))?.let { it as? JsonObject }?.let { syncedOf(it) }
        if (exact != null) return exact
        val results = lrcLib(searchUrl(song.title, artist)) as? JsonArray ?: return null
        val seconds = song.durationMs / 1000.0
        return results.asSequence()
            .mapNotNull { it as? JsonObject }
            .filter { o ->
                val d = (o["duration"] as? JsonPrimitive)?.content?.toDoubleOrNull()
                // The same recording: a different length is another version (live, remix, edit).
                song.durationMs <= 0 || (d != null && kotlin.math.abs(d - seconds) <= DURATION_SLACK_S)
            }
            .firstNotNullOfOrNull { syncedOf(it) }
    }

    /** LRCLIB's exact match for [song] (null: not found). Connection problems are thrown. */
    fun get(song: Song): JsonElement? = lrcLib(getUrl(song))

    /**
     * Every version LRCLIB has for [song], for the user to choose: its exact match first, then
     * what a search by title and artist finds (other lengths too: [CandidateCheck] marks them).
     */
    fun candidates(song: Song): ProviderResult {
        val artist = song.primaryArtist?.name ?: song.albumArtist.orEmpty()
        val found = ArrayList<JsonObject>()
        var failure: ProviderResult.Failed? = null
        for (url in listOf(getUrl(song), searchUrl(song.title, artist))) {
            when (val a = call(url)) {
                is Answer.Body -> when (val body = parse(a.text)) {
                    is JsonObject -> found += body
                    is JsonArray -> body.mapNotNullTo(found) { it as? JsonObject }
                    else -> failure = failure ?: ProviderResult.Failed("LRCLIB ha respondido algo que no se puede leer")
                }
                Answer.NotFound -> Unit
                is Answer.Error -> failure = failure ?: a.failed
            }
        }
        val candidates = found
            .distinctBy { (it["id"] as? JsonPrimitive)?.content ?: it.toString() }
            .mapNotNull { candidateOf(it) }
            .take(MAX_VERSIONS)
        return when {
            candidates.isNotEmpty() -> ProviderResult.Found(candidates)
            failure != null -> failure!!
            else -> ProviderResult.NotFound
        }
    }

    private fun candidateOf(obj: JsonObject): LyricsCandidate? {
        val synced = obj.string("syncedLyrics")
        val plain = obj.string("plainLyrics")
        val lyrics = synced?.let { LrcParser.parse(it, "LRCLIB") } ?: plain?.let { LrcParser.plain(it, "LRCLIB") } ?: return null
        val timed = lyrics.sync != LyricsSync.NONE
        return LyricsCandidate(
            provider = LyricsProvider.LRCLIB,
            origin = LyricsOrigin.LRCLIB,
            originLabel = "lrclib",
            declaredSync = when (lyrics.sync) { LyricsSync.WORD -> "word"; LyricsSync.LINE -> "line"; LyricsSync.NONE -> null },
            title = obj.string("trackName"),
            artist = obj.string("artistName"),
            durationMs = (obj["duration"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.let { (it * 1000).toLong() },
            lines = lyrics.lines.map { l ->
                CandidateLine(
                    text = l.text,
                    startMs = if (timed) l.startMs else null,
                    endMs = null,
                    pieces = if (timed) l.cues.map { c -> TimedPiece(l.text.substring(c.startChar, c.endChar), c.startMs, c.endMs) } else emptyList(),
                )
            },
        )
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun syncedOf(obj: JsonObject): Lyrics? =
        (obj["syncedLyrics"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.let { LrcParser.parse(it, "LRCLIB") }?.takeIf { it.sync != LyricsSync.NONE }

    private fun getUrl(song: Song) = base.newBuilder().addPathSegment("get")
        .addQueryParameter("track_name", song.title)
        .addQueryParameter("artist_name", song.primaryArtist?.name ?: song.albumArtist.orEmpty())
        .apply { song.album?.let { addQueryParameter("album_name", it) } }
        .apply { if (song.durationMs > 0) addQueryParameter("duration", (song.durationMs / 1000).toString()) }
        .build()

    private fun searchUrl(title: String, artist: String) = base.newBuilder().addPathSegment("search")
        .addQueryParameter("track_name", title)
        .addQueryParameter("artist_name", artist)
        .build()

    /** The JSON LRCLIB answers (null: not found). Connection problems are thrown. */
    private fun lrcLib(url: HttpUrl): JsonElement? = request(url).execute().use { response ->
        if (response.code == 404) return null
        if (!response.isSuccessful) throw IOException("LRCLIB: HTTP ${response.code}")
        json.parseToJsonElement(response.body?.string().orEmpty())
    }

    private sealed interface Answer {
        data class Body(val text: String) : Answer
        data object NotFound : Answer
        data class Error(val failed: ProviderResult.Failed) : Answer
    }

    /** Like [lrcLib], but every problem is an answer: the editor shows it and lets the user retry. */
    private fun call(url: HttpUrl): Answer = try {
        request(url).execute().use { response ->
            when {
                response.code == 404 -> Answer.NotFound
                response.isSuccessful -> Answer.Body(response.body?.string().orEmpty())
                else -> Answer.Error(httpFailure("LRCLIB", response.code))
            }
        }
    } catch (e: IOException) {
        Answer.Error(ProviderResult.Failed("No se ha podido conectar con LRCLIB"))
    }

    private fun parse(text: String): JsonElement? = try {
        json.parseToJsonElement(text)
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun request(url: HttpUrl) = client.newCall(
        Request.Builder().url(url)
            .header("User-Agent", "Kalena (personal Jellyfin music player)")
            .build()
    )

    companion object {
        /** LRCLIB's own exact match allows ±2 s. */
        const val DURATION_SLACK_S = 2.0
        private const val MAX_VERSIONS = 6
    }
}

/** A provider's HTTP error, told so the user knows it is temporary (or not). */
internal fun httpFailure(provider: String, code: Int): ProviderResult.Failed = when {
    code == 429 -> ProviderResult.Failed("$provider recibe demasiadas peticiones; prueba dentro de un rato", code)
    code == 408 || code >= 500 -> ProviderResult.Failed("$provider no responde (error $code)", code)
    else -> ProviderResult.Failed("$provider ha rechazado la búsqueda (error $code)", code, retryable = false)
}
