package com.rubengb.kalena.data.lyrics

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
import java.util.concurrent.TimeUnit

/**
 * LiriQo: an unofficial service run by one person that gathers lyrics with times from several
 * sources (Apple Music, KuGou, QQ Music, NetEase, LRCLIB…), each with its own terms. Only used
 * when the user turns it on and asks for it in the editor: one request per search, never retried
 * on its own. Only title, artist and length are sent. Blocking: run it off the main thread.
 */
class LiriqoSource(
    client: OkHttpClient,
    private val json: Json,
    private val base: HttpUrl = "https://api.liriqo-alfarrizi.my.id/v1/".toHttpUrl(),
) {
    // It gathers several sources and can take ~10 s; no retries.
    private val client = client.newBuilder().callTimeout(30, TimeUnit.SECONDS).retryOnConnectionFailure(false).build()

    fun candidates(song: Song): ProviderResult {
        val url = base.newBuilder().addPathSegment("lyrics")
            .addQueryParameter("title", song.title)
            .addQueryParameter("artist", song.primaryArtist?.name ?: song.albumArtist.orEmpty())
            .apply { if (song.durationMs > 0) addQueryParameter("duration", (song.durationMs / 1000).toString()) }
            // With «debug» every version says which source it comes from.
            .addQueryParameter("debug", "1")
            .build()
        val request = Request.Builder().url(url)
            .header("User-Agent", "Kalena (personal Jellyfin music player)")
            .header("Accept", "application/json")
            .build()
        val text = try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) return ProviderResult.NotFound
                if (!response.isSuccessful) return httpFailure("LiriQo", response.code)
                response.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            return ProviderResult.Failed("No se ha podido conectar con LiriQo")
        }
        return parse(text, song.durationMs.takeIf { it > 0 })
    }

    /** What LiriQo answered, as versions to choose from. Pure: tested without the network. */
    internal fun parse(text: String, songDurationMs: Long?): ProviderResult {
        val body = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: return ProviderResult.Failed("LiriQo ha respondido algo que no se puede leer")
        val meta = body["metadata"] as? JsonObject
        val tracks = (body["tracks"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val duration = meta?.number("duration")?.let { if (it > 10_000) it.toLong() else (it * 1000).toLong() }
        val candidates = tracks.mapNotNull { track ->
            val timed = (track["timed"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            if (timed.isEmpty()) return@mapNotNull null
            val toMs = unitOf(timed, (songDurationMs ?: duration)?.let { it / 1000.0 })
            val provider = track.string("provider")
            val upstream = track.string("upstreamProvider")
            LyricsCandidate(
                provider = LyricsProvider.LIRIQO,
                origin = LyricsOrigin.of(upstream ?: provider),
                originLabel = listOfNotNull(provider, upstream).joinToString("/"),
                declaredSync = track.string("syncLevel"),
                title = meta?.string("title"),
                artist = meta?.string("artist"),
                durationMs = duration,
                lines = timed.map { line ->
                    CandidateLine(
                        text = line.string("text").orEmpty(),
                        startMs = line.number("start")?.let(toMs),
                        endMs = line.number("end")?.let(toMs),
                        pieces = (line["words"] as? JsonArray).orEmpty().mapNotNull { w ->
                            val o = w as? JsonObject ?: return@mapNotNull null
                            val start = o.number("start")?.let(toMs) ?: return@mapNotNull null
                            TimedPiece(o.string("text").orEmpty(), start, o.number("end")?.let(toMs))
                        },
                    )
                },
            )
        }
        return if (candidates.isEmpty()) ProviderResult.NotFound else ProviderResult.Found(candidates)
    }

    /**
     * Its times are milliseconds, but that is not documented: if every start fits in the song as
     * seconds, they are seconds (a 3-minute song has starts up to ~180, not ~180 000).
     */
    private fun unitOf(timed: List<JsonObject>, durationS: Double?): (Double) -> Long {
        val biggest = timed.mapNotNull { it.number("start") }.maxOrNull() ?: 0.0
        val seconds = if (durationS != null && durationS > 0) biggest <= durationS * 1.5 else biggest < 3000
        return if (seconds) { v -> Math.round(v * 1000) } else { v -> Math.round(v) }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
}
