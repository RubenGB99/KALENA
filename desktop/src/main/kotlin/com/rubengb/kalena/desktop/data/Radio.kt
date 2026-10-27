package com.rubengb.kalena.desktop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Live radio on Windows (Jorge's «Kalena para Windows · Lista 3», point 9; the phone's since its
 * list of 26-oct): real stations from Radio Browser, the stations added in Ajustes → Radio, on
 * this computer (the phone keeps its own). They play in Kalena's own player as a queue of special
 * «songs» whose id starts with [Radio.PREFIX]: previous and next change station, and everything
 * that is Jellyfin's (reports, lyrics, favourites) leaves them out.
 */
@Serializable
data class RadioStation(
    /** Radio Browser's «stationuuid». */
    val uuid: String,
    val name: String,
    /** Where it sounds («url_resolved»: playlists already opened). */
    val url: String,
    val favicon: String? = null,
    val country: String? = null,
    val tags: String? = null,
)

object Radio {
    /** Id of a station's «song»: this, then its uuid. */
    const val PREFIX = "radio:"
    const val LIVE = "En directo"
    /** Jorge's four, added the first time Radio opens (as on the phone). */
    val DEFAULTS = listOf("LOS40", "LOS40 Classic", "Europa FM", "Melodía FM")

    fun isRadio(id: String?): Boolean = id?.startsWith(PREFIX) == true

    fun uuidOf(id: String): String = id.removePrefix(PREFIX)

    /** The station as a «song» of the player: its name as title, «En directo» as artist, its logo. */
    fun song(station: RadioStation): Song = Song(
        id = PREFIX + station.uuid,
        title = station.name,
        artists = listOf(LIVE),
        album = null,
        albumId = null,
        durationMs = 0L,
        track = null,
        disc = null,
        art = logo(station),
        favorite = false,
        year = null,
    )

    /** A station's logo as a cover: its whole address is the tag (Images reads it without Jellyfin). */
    fun logo(station: RadioStation): Art? =
        station.favicon?.takeIf { it.startsWith("https://") || it.startsWith("http://") }?.let { Art(PREFIX + station.uuid, it) }

    /**
     * How a station is shown while it plays: what it says is on («Canción», «Artista · Emisora»)
     * when it says it; its name and «En directo» otherwise.
     */
    fun shown(song: Song, live: String?): Song {
        if (!isRadio(song.id) || live.isNullOrBlank()) return song
        val i = live.indexOf(" - ")
        val (artist, title) = if (i <= 0) null to live else live.substring(0, i).trim() to live.substring(i + 3).trim()
        return song.copy(title = title, artists = listOf(listOfNotNull(artist, song.title).joinToString(" · ")))
    }

    /** The station's text of what is on («Artista - Canción»), or "" for an empty one (ads, a dash, a web address). */
    fun liveText(raw: String?): String? {
        val t = raw?.trim() ?: return null
        val clean = t.trim('-', ' ', '|')
        return if (clean.length < 2 || clean.startsWith("http", ignoreCase = true)) "" else t
    }
}

/**
 * Radio Browser's public API (no key, no account): its servers are mirrors of each other; if one
 * does not answer, the next one is asked. Only the words typed and the country go there, never
 * anything of Jellyfin's (its own client, without Jellyfin's header).
 */
class RadioBrowser(
    private val userAgent: String,
    private val servers: List<String> = SERVERS,
    private val client: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Stations whose name has [term] (all, if blank), in [countryCode] if given, the most voted first. */
    suspend fun search(term: String, countryCode: String? = null, limit: Int = 40): List<RadioStation> = withContext(Dispatchers.IO) {
        var last: Exception? = null
        for (server in servers) {
            try {
                val url = "${server.trimEnd('/')}/json/stations/search".toHttpUrl().newBuilder()
                    .apply { if (term.isNotBlank()) addQueryParameter("name", term.trim()) }
                    .apply { if (countryCode != null) addQueryParameter("countrycode", countryCode) }
                    .addQueryParameter("hidebroken", "true")
                    .addQueryParameter("order", "votes")
                    .addQueryParameter("reverse", "true")
                    .addQueryParameter("limit", limit.toString())
                    .build()
                client.newCall(Request.Builder().url(url).header("User-Agent", userAgent).build()).execute().use { r ->
                    if (!r.isSuccessful) throw java.io.IOException("Radio Browser ${r.code}")
                    val body = r.body?.string().orEmpty()
                    return@withContext (json.parseToJsonElement(body) as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::station) }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                last = e
            }
        }
        throw last ?: java.io.IOException("Radio Browser no contesta")
    }

    private fun station(o: JsonObject): RadioStation? {
        fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val uuid = str("stationuuid") ?: return null
        val url = str("url_resolved") ?: str("url") ?: return null
        if ((o["lastcheckok"] as? JsonPrimitive)?.intOrNull == 0) return null
        return RadioStation(uuid, str("name")?.trim() ?: return null, url, str("favicon"), str("countrycode"), str("tags"))
    }

    companion object {
        val SERVERS = listOf("de1", "de2", "fi1", "nl1").map { "https://$it.api.radio-browser.info" }
    }
}
