package com.rubengb.kalena.desktop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.Normalizer
import java.util.concurrent.TimeUnit

/**
 * «Emisoras de Kalena» on Windows (Jorge's review of Windows 1.5.0: the phone had them, Windows
 * did not): the same list as the phone's, `kalena-radio.json`, kept by Rubén and Jorge. A copy
 * goes inside the app (the phone's own, copied when building) and the current one is read from
 * the public releases repository, from its fixed release «radio», at most every 12 h, so a changed
 * address arrives without a new version. Same ids («kalena.los40») as on the phone.
 */
object KalenaStations {
    const val RELEASE = "https://github.com/RubenGB99/kalena-releases/releases/download/radio/"
    const val FILE = "kalena-radio.json"
    const val PREFIX = "kalena."
    const val REFRESH_MS = 12L * 60 * 60 * 1000

    @Serializable
    data class Entry(
        val id: String,
        val name: String,
        val url: String,
        val logo: String? = null,
        val tags: String? = null,
        val default: Boolean = false,
        val aka: List<String> = emptyList(),
    )

    @Serializable
    data class Document(val version: Int = 1, val stations: List<Entry> = emptyList())

    class Parsed(
        val stations: List<RadioStation>,
        /** The ones added the first time. */
        val defaults: List<String>,
        /** Other names of each one, by its uuid. */
        val aka: Map<String, List<String>>,
    )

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
        return RadioStation(uuid = PREFIX + id, name = entry.name.trim(), url = url, favicon = logo, country = "ES",
            tags = entry.tags?.trim()?.takeIf { it.isNotEmpty() })
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** The list's usable stations, each once; null if the text is not a list. */
    fun parse(text: String, base: String = RELEASE): Parsed? = runCatching {
        val doc = json.decodeFromString(Document.serializer(), text)
        val entries = doc.stations.distinctBy { it.id.trim().lowercase() }
        val stations = entries.mapNotNull { e -> station(e, base)?.let { e to it } }
        Parsed(stations.map { it.second }, stations.filter { it.first.default }.map { it.second.uuid }, stations.associate { (e, s) -> s.uuid to e.aka })
    }.getOrNull()?.takeIf { it.stations.isNotEmpty() }

    /** A name as it is compared: no accents, no case, no spaces or signs. */
    fun key(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFD).filter { it.isLetterOrDigit() }.lowercase()

    /**
     * [saved] with the list's ones up to date: one of the list already added takes its address,
     * name, logo and tags as the list says now; when [migrate], one from Radio Browser whose name
     * is one of the list's (its name or another it has) is changed for the list's, in the same
     * place (once). Others are left as they are.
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
            val next = byUuid[old.uuid] ?: (if (migrate && !old.uuid.startsWith(PREFIX)) byName[key(old.name)] else null) ?: old
            if (out.none { it.uuid == next.uuid }) out += next
        }
        return out
    }

    /**
     * The stations kept now that Radio Browser is gone (Jorge's review of 2.57.0): [saved] with
     * the ones that are Kalena's under another name changed for Kalena's in their place, and only
     * Kalena's left.
     */
    fun onlyKalena(saved: List<RadioStation>, kalena: Parsed): List<RadioStation> =
        merge(saved, kalena, migrate = true).filter { it.uuid.startsWith(PREFIX) }

    /** The copy inside the app. */
    fun bundled(): Parsed? = runCatching {
        KalenaStations::class.java.getResourceAsStream("/$FILE")?.bufferedReader()?.use { it.readText() }
    }.getOrNull()?.let(::parse)

    /** The last one fetched, kept in [dir]. */
    fun kept(dir: File): Parsed? = File(dir, FILE).takeIf { it.exists() }?.readText()?.let(::parse)

    private val client by lazy { OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build() }

    /**
     * The current list, when the one kept in [dir] is older than [REFRESH_MS] (or [force]). Null
     * when it was not asked or could not be read: then the one kept, or the app's copy. Never throws.
     */
    suspend fun fetch(dir: File, userAgent: String, force: Boolean = false): Parsed? = withContext(Dispatchers.IO) {
        val file = File(dir, FILE)
        if (!force && file.exists() && System.currentTimeMillis() - file.lastModified() < REFRESH_MS) return@withContext null
        try {
            client.newCall(Request.Builder().url(RELEASE + FILE).header("User-Agent", userAgent).build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val text = r.body?.string() ?: return@withContext null
                val parsed = parse(text) ?: return@withContext null
                dir.mkdirs()
                val tmp = File(dir, "$FILE.tmp")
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
