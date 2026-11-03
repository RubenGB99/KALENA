package com.rubengb.kalena.data.radio

import android.content.Context
import java.io.File
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * «Emisoras de Kalena» (Jorge's review of 2.46.0, point 15): a short list of Spanish stations
 * with their official live address and a good logo, kept by Rubén and Jorge instead of the
 * community's (Radio Browser's addresses and logos are sometimes old, a city's relay, or broken).
 *
 * The list is `kalena-radio.json`: a copy goes inside the app (assets, so it works the first time
 * and without connection) and the current one is published in the public releases repository
 * under its own fixed release, «radio», never the latest (the updater only reads the latest). It
 * is published by the «Radio» workflow, which first checks that every address sounds. So a
 * changed address reaches the phones without a new version of Kalena.
 */
object KalenaStations {
    /** Where the current list is published (public: nothing of Jellyfin's is sent). */
    const val RELEASE = "https://github.com/RubenGB99/kalena-releases/releases/download/radio/"
    const val FILE = "kalena-radio.json"

    /** Their ids: this, then the list's own id («kalena.los40»). Never one of Radio Browser's. */
    const val PREFIX = "kalena."

    /** The list is asked again at most this often. */
    const val REFRESH_MS = 12L * 60 * 60 * 1000

    @Serializable
    data class Entry(
        val id: String,
        val name: String,
        val url: String,
        /** A file of the «radio» release («los40.png») or a whole https address. */
        val logo: String? = null,
        val tags: String? = null,
        /** Added the first time Radio is opened. */
        val default: Boolean = false,
        /** Other names it has in Radio Browser, to change those for this one (once). */
        val aka: List<String> = emptyList(),
    )

    @Serializable
    data class Document(val version: Int = 1, val stations: List<Entry> = emptyList())

    /** A list's entry as a station; null if it is not usable (no id or name, not a web address). */
    fun station(entry: Entry, base: String = RELEASE): RadioStation? {
        val id = entry.id.trim().lowercase()
        if (id.isEmpty() || !id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
        val url = entry.url.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) return null
        if (entry.name.isBlank()) return null
        val logo = entry.logo?.trim()?.takeIf { it.isNotEmpty() }?.let {
            when {
                it.startsWith("https://") -> it
                it.all { c -> c.isLetterOrDigit() || c in "-_." } && !it.startsWith(".") -> base + it
                else -> null
            }
        }
        return RadioStation(
            uuid = PREFIX + id,
            name = entry.name.trim(),
            url = url,
            favicon = logo,
            country = "ES",
            tags = entry.tags?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** The list's stations, the ones that are usable, each once; null if the text is not a list. */
    fun parse(text: String, base: String = RELEASE): Parsed? = runCatching {
        val doc = json.decodeFromString(Document.serializer(), text)
        val entries = doc.stations.distinctBy { it.id.trim().lowercase() }
        val stations = entries.mapNotNull { e -> station(e, base)?.let { e to it } }
        Parsed(stations.map { it.second }, stations.filter { it.first.default }.map { it.second.uuid }, stations.associate { (e, s) -> s.uuid to e.aka })
    }.getOrNull()?.takeIf { it.stations.isNotEmpty() }

    class Parsed(
        val stations: List<RadioStation>,
        /** The ones added the first time. */
        val defaults: List<String>,
        /** Other names of each one, by its uuid. */
        val aka: Map<String, List<String>>,
    )

    /** A name as it is compared: no accents, no case, no spaces or signs («Melodía FM» = «MELODIA-FM»). */
    fun key(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFD).filter { it.isLetterOrDigit() }.lowercase()

    /**
     * [saved] (the stations added) with the list's [kalena] ones up to date:
     * - one of the list already added: its address, logo and tags as the list says now (the name
     *   given and the picture chosen in Editar stay);
     * - when [migrate], one from Radio Browser whose name is one of the list's (its name or [Parsed.aka]):
     *   changed for the list's, in the same place, keeping the name and picture given. Once: after
     *   that, one added from Radio Browser on purpose stays as it is.
     * Stations added by hand, and the ones the list no longer has, are left as they are.
     */
    fun merge(saved: List<RadioStation>, kalena: Parsed, migrate: Boolean): List<RadioStation> {
        val byUuid = kalena.stations.associateBy { it.uuid }
        val byName = buildMap {
            kalena.stations.forEach { s ->
                put(key(s.name), s)
                kalena.aka[s.uuid].orEmpty().forEach { put(key(it), s) }
            }
        }
        val out = mutableListOf<RadioStation>()
        saved.forEach { old ->
            val match = byUuid[old.uuid]
                ?: if (migrate && !old.byAddress && !old.uuid.startsWith(PREFIX)) byName[key(old.name)] else null
            val next = match?.copy(customName = old.customName, customLogo = old.customLogo) ?: old
            if (out.none { it.uuid == next.uuid }) out += next
        }
        return out
    }

    /**
     * The stations kept now that Radio Browser is gone (Jorge's review of 2.57.0): [saved] with
     * the ones that are Kalena's under another name changed for Kalena's in their place, and only
     * Kalena's and the ones added by their address left.
     */
    fun onlyKalena(saved: List<RadioStation>, kalena: Parsed): List<RadioStation> =
        merge(saved, kalena, migrate = true).filter { it.uuid.startsWith(PREFIX) || it.byAddress }

    /** The copy inside the app. */
    fun bundled(context: Context): Parsed? =
        runCatching { context.assets.open(FILE).bufferedReader().use { it.readText() } }.getOrNull()?.let(::parse)

    /** The last one fetched, kept in Kalena's files. */
    fun kept(context: Context): Parsed? = keptFile(context).takeIf { it.exists() }?.readText()?.let(::parse)

    private fun keptFile(context: Context) = File(context.filesDir, FILE)

    /**
     * The current list, fetched with [client] (one without Jellyfin's session) when the one kept is
     * older than [REFRESH_MS]. Null when it was not asked or could not be read: then the one kept,
     * or the app's copy, is used. Never throws.
     */
    suspend fun fetch(context: Context, client: OkHttpClient, userAgent: String, force: Boolean = false): Parsed? = withContext(Dispatchers.IO) {
        val file = keptFile(context)
        if (!force && file.exists() && System.currentTimeMillis() - file.lastModified() < REFRESH_MS) return@withContext null
        try {
            val request = Request.Builder().url(RELEASE + FILE).header("User-Agent", userAgent).build()
            client.newCall(request).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val text = r.body?.string() ?: return@withContext null
                val parsed = parse(text) ?: return@withContext null
                val tmp = File(file.parentFile, "$FILE.tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(file)) file.writeText(text)
                parsed
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }
}
