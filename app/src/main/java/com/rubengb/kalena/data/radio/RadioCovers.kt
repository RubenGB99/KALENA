package com.rubengb.kalena.data.radio

import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.Normalizer
import java.util.Locale

/**
 * The cover of what a station is playing (Rubén, 3-nov: «que aparezca la portada de la canción si
 * sale el título y artista que está sonando en la radio»). Stations only send «Artista - Canción»;
 * the picture is looked for, in this order:
 *  1. in your own library ([library]: the song, or the artist's album with that song), so it is the
 *     very cover you have;
 *  2. in Deezer's public catalogue (no account or key; its search answers in a fraction of a second),
 *     only when the title and artist it returns match what the station said.
 * Each answer (also «none») is remembered while Kalena is open, so a song is looked for once.
 */
class RadioCovers(
    private val client: OkHttpClient,
    private val json: Json,
    private val library: suspend (title: String, artist: String?) -> ArtworkRef?,
    private val deezerBase: String = "https://api.deezer.com/",
) {
    private val known = object : LinkedHashMap<String, Result>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Result>?) = size > 200
    }

    private class Result(val ref: ArtworkRef?)

    /** The cover for [live] («Artista - Canción», as the station sends it), or null. */
    suspend fun cover(live: String): ArtworkRef? {
        val (artist, title) = RadioLive.split(live)
        if (title.isBlank() || artist.isNullOrBlank()) return null
        val key = norm(artist) + "|" + norm(title)
        synchronized(known) { known[key] }?.let { return it.ref }
        val found = try {
            library(title, artist) ?: deezer(artist, title)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        synchronized(known) { known[key] = Result(found) }
        return found
    }

    private suspend fun deezer(artist: String, title: String): ArtworkRef? = withContext(Dispatchers.IO) {
        val url = (deezerBase + "search").toHttpUrl().newBuilder()
            .addQueryParameter("q", "artist:\"${firstArtist(artist)}\" track:\"${cleanTitle(title)}\"")
            .addQueryParameter("limit", "5")
            .build()
        val body = client.newCall(Request.Builder().url(url).build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
            ?: return@withContext null
        val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return@withContext null
        val wantArtist = norm(firstArtist(artist))
        val wantTitle = norm(cleanTitle(title))
        val hit = data.map { it.jsonObject }.firstOrNull { o ->
            val a = norm((o["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.content.orEmpty())
            val t = norm(cleanTitle(o["title"]?.jsonPrimitive?.content.orEmpty()))
            matches(a, wantArtist) && matches(t, wantTitle)
        } ?: return@withContext null
        val cover = (hit["album"] as? JsonObject)?.let { it["cover_xl"] ?: it["cover_big"] }?.jsonPrimitive?.content
            ?.takeIf { it.startsWith("https://") } ?: return@withContext null
        ArtworkRef("radiocover:" + cover.hashCode().toUInt().toString(16), cover, Radio.URL_PICTURE)
    }

    companion object {
        /** Lower case, no accents, no punctuation: «Beyoncé» and «BEYONCE» are the same. */
        fun norm(s: String): String = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9ñ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        /** The first of several artists («Karol G, Anuel AA», «A feat. B», «A & B», «A x B»). */
        fun firstArtist(s: String): String = s.split(Regex(",|&| feat\\.? | ft\\.? | x | y | con ", RegexOption.IGNORE_CASE)).first().trim()

        /** A title without what stations and shops add: «(feat. …)», «- Radio Edit», «[Remix]». */
        fun cleanTitle(s: String): String = s.replace(Regex("\\s*[(\\[].*?[)\\]]"), "").replace(Regex("\\s+-\\s+.*$"), "").trim()

        /** Equal, or one contains the other (whole words), as stations shorten or lengthen names. */
        fun matches(a: String, b: String): Boolean = a.isNotEmpty() && b.isNotEmpty() && (a == b || " $a ".contains(" $b ") || " $b ".contains(" $a "))
    }
}
