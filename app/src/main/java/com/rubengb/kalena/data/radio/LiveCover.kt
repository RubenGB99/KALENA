package com.rubengb.kalena.data.radio

import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * The cover of the song a station says is on (Jorge, 3-nov: Radio's big card shows the song's
 * cover, the station's logo in the small square; the prototype's `playStation`). First your own
 * library (the same song in Jellyfin: its album's cover); else Apple's catalogue (iTunes search,
 * Spain's, with [client], which carries nothing of Jellyfin's). Remembered per song while the
 * app runs, the misses too. Null when nothing fits.
 */
class LiveCover(
    private val client: OkHttpClient,
    private val json: Json,
    private val inLibrary: suspend (String) -> List<Song>,
) {
    private val found = ConcurrentHashMap<String, Result>()

    private data class Result(val ref: ArtworkRef?)

    /**
     * Jorge, 9-nov: «aún teniendo la información de la canción, algunas veces no sale la carátula».
     * A failed search (no connection a moment, a timeout) was remembered as «no cover» for as long
     * as the app ran; now only an answer is remembered, and a failed one is tried again once.
     */
    suspend fun find(artist: String?, title: String): ArtworkRef? {
        val key = norm(artist.orEmpty()) + "|" + norm(title)
        if (title.isBlank()) return null
        found[key]?.let { return it.ref }
        repeat(2) { attempt ->
            var failed = false
            val ref = runCatching { fromLibrary(artist, title) }.onFailure { failed = true }.getOrNull()
                ?: runCatching { fromApple(artist, title) }.onFailure { failed = true }.getOrNull()
                // The station's order may be «Song - Artist».
                ?: if (artist != null) runCatching { fromApple(title, artist) }.onFailure { failed = true }.getOrNull() else null
            if (ref != null || !failed) {
                found[key] = Result(ref)
                return ref
            }
            if (attempt == 0) kotlinx.coroutines.delay(3_000)
        }
        return null
    }

    private suspend fun fromLibrary(artist: String?, title: String): ArtworkRef? {
        val songs = inLibrary(listOfNotNull(artist, title).joinToString(" "))
        return songs.firstOrNull { s -> same(s.title, title) && (artist == null || s.artists.any { a -> sameArtist(a.name, artist) }) }?.artwork
    }

    private suspend fun fromApple(artist: String?, title: String): ArtworkRef? = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", listOfNotNull(artist, title).joinToString(" "))
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "10")
            .addQueryParameter("country", "es")
            .build()
        val body = client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("iTunes ${r.code}")
            r.body?.string()
        } ?: return@withContext null
        val results = (json.parseToJsonElement(body).jsonObject["results"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val hit = results.firstOrNull { o ->
            same(o.str("trackName"), title) && (artist == null || sameArtist(o.str("artistName"), artist))
        // Stations write titles their way (cut short, an extra word): one by the artist whose title
        // starts like the station's, or the other way round.
        } ?: results.firstOrNull { o ->
            artist != null && sameArtist(o.str("artistName"), artist) && closeTitle(o.str("trackName"), title)
        } ?: return@withContext null
        val art = hit.str("artworkUrl100")?.takeIf { it.startsWith("https://") } ?: return@withContext null
        val big = art.replace("100x100bb", "600x600bb")
        ArtworkRef("live:" + big.hashCode().toUInt().toString(16), big, Radio.URL_PICTURE)
    }

    private fun JsonObject.str(k: String): String? = runCatching { this[k]?.jsonPrimitive?.content }.getOrNull()

    companion object {
        /** Lower case, no accents, no «(feat. …)» or «- Remix…», only letters and digits. */
        fun norm(s: String): String {
            val cut = s.substringBefore(" (").substringBefore(" [").substringBefore(" - ")
            val plain = Normalizer.normalize(cut, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            return plain.lowercase().filter { it.isLetterOrDigit() }
        }

        private val SEPARATORS = Regex("(?i)\\s*(,|&|/|\\bfeat\\.?|\\bft\\.?|\\sx\\s|\\sy\\s)\\s*")

        fun same(a: String?, b: String?): Boolean = a != null && b != null && norm(a).isNotEmpty() && norm(a) == norm(b)

        /** One title starts as the other (at least 5 letters): «Tusa» is not «Tusa (Remix)»'s miss. */
        fun closeTitle(a: String?, b: String?): Boolean {
            val x = norm(a ?: return false); val y = norm(b ?: return false)
            return minOf(x.length, y.length) >= 5 && (x.startsWith(y) || y.startsWith(x))
        }

        /** One of the artists a station gives («Jay Wheeler, Omar Courtz») is the song's. */
        fun sameArtist(name: String?, said: String): Boolean {
            val n = norm(name ?: return false)
            if (n.isEmpty()) return false
            return said.split(SEPARATORS).map(::norm).any { it.isNotEmpty() && (it == n || (minOf(it.length, n.length) >= 4 && (n.contains(it) || it.contains(n)))) }
        }
    }
}
