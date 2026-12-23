package com.rubengb.kalena.data.radio

import android.content.Context
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Live radio (Jorge's list of 26-oct, point 1): real stations from Radio Browser
 * (radio-browser.info, an open database kept by its community, so their addresses stay up to
 * date by themselves). They play in Kalena's own player as a queue of special «songs» whose id
 * starts with [Radio.PREFIX]: previous and next change station, and everything that belongs to
 * Jellyfin (reports, listening history, Recap, lyrics, favourites, Instant Mix) leaves them out.
 */
@Serializable
data class RadioStation(
    /** Its id: «kalena.» and the list's id, or one made when added by its address. */
    val uuid: String,
    val name: String,
    /** Where it sounds («url_resolved»: playlists already opened). */
    val url: String,
    /** Its logo, when it has one. */
    val favicon: String? = null,
    val country: String? = null,
    val tags: String? = null,
    /** The name given in Ajustes → Radio → Editar (Jorge's review of 2.46.0, point 1); null: its own. */
    val customName: String? = null,
    /** The picture chosen as its logo, kept in Kalena's files (an absolute path); null: its own. */
    val customLogo: String? = null,
    /** Added by hand with its address (point 13), not from Radio Browser. */
    val byAddress: Boolean = false,
) {
    /** The name shown everywhere: the one given, or its own. */
    val shownName: String get() = customName?.takeIf { it.isNotBlank() } ?: name

    /** The logo shown: the picture chosen («file://…»), or its own from its web. */
    val logo: String? get() = customLogo?.let { "file://$it" } ?: favicon
}

object Radio {
    /** Id of a station's «song»: this, then its uuid. */
    const val PREFIX = "radio:"
    /** [ArtworkRef.type] of a picture given as a whole address (a station's logo). */
    const val URL_PICTURE = "Url"

    fun isRadio(id: String?): Boolean = id?.startsWith(PREFIX) == true

    fun uuidOf(id: String): String = id.removePrefix(PREFIX)

    /**
     * The key the watch asks a station's logo by: «radio:<uuid>:<hash of its address>». Never the
     * address itself (its «:» broke the key on the phone: Jorge's review of 2.46.0, points 5 and 6),
     * and a new logo is a new key. Null for a cover that is not a station's.
     */
    fun coverKey(ref: ArtworkRef): String? =
        if (ref.type == URL_PICTURE) "${ref.itemId}:${ref.tag.orEmpty().hashCode().toUInt().toString(16)}" else null

    /**
     * Whether [address] answers with sound (point 13: tried before a station added by hand is
     * kept): the start of its answer is asked with [client], one without Jellyfin's session, and
     * closed at once. Audio, a playlist of the live (m3u, m3u8, pls) or a radio server's «icy-»
     * headers count. Blocking: call it off the main thread.
     */
    fun soundsLikeRadio(client: OkHttpClient, address: String): Boolean {
        val request = try {
            Request.Builder().url(address.trim()).header("Icy-MetaData", "1").header("Range", "bytes=0-1023").build()
        } catch (_: IllegalArgumentException) {
            return false
        }
        val quick = client.newBuilder().callTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build()
        return try {
            quick.newCall(request).execute().use { r ->
                if (!r.isSuccessful) return false
                val type = r.header("Content-Type").orEmpty().lowercase()
                type.startsWith("audio/") || "mpegurl" in type || "scpls" in type || "ogg" in type ||
                    r.headers.names().any { it.lowercase().startsWith("icy-") } ||
                    address.substringBefore('?').lowercase().let { it.endsWith(".m3u8") || it.endsWith(".m3u") || it.endsWith(".pls") || it.endsWith(".mp3") || it.endsWith(".aac") }
            }
        } catch (_: java.io.IOException) {
            false
        }
    }

    /** A station's logo as a cover: its whole address is the tag (shown without Jellyfin). */
    fun artwork(station: RadioStation): ArtworkRef? =
        station.logo?.takeIf { it.startsWith("https://") || it.startsWith("http://") || it.startsWith("file://") }
            ?.let { ArtworkRef(PREFIX + station.uuid, it, URL_PICTURE) }

    /**
     * The copy inside the app of a logo of «Emisoras de Kalena» (Jorge, 3-nov: his phone could not
     * reach GitHub's downloads and showed no logo at all): docs/radio travels in the APK's
     * assets/radio. Null for any other picture; a logo added to the list after this version is
     * not inside and is fetched from the release.
     */
    fun bundledLogoName(url: String?): String? =
        url?.takeIf { it.startsWith(KalenaStations.RELEASE) }?.removePrefix(KalenaStations.RELEASE)
            ?.takeIf { n -> n.isNotEmpty() && !n.startsWith(".") && n.all { it.isLetterOrDigit() || it in "-_." } }

    /** [bundledLogoName] as an address Coil reads from the APK. */
    fun bundledLogoUri(ref: ArtworkRef?): String? =
        ref?.takeIf { it.type == URL_PICTURE }?.let { bundledLogoName(it.tag) }?.let { "file:///android_asset/radio/$it" }

    /**
     * A station's logo kept on the phone (notification, lock screen, Auto, the watch), fetched
     * once with [client], which must be one without Jellyfin's session: the station's web never
     * sees anything of Jellyfin's. Only for [station] (added in Ajustes → Radio), never for an
     * address someone else gives. Blocking: call it off the main thread.
     */
    fun logoFile(cacheDir: java.io.File, client: okhttp3.OkHttpClient, station: RadioStation, assets: android.content.res.AssetManager? = null): java.io.File? {
        // The picture chosen for it: already on the phone.
        station.customLogo?.let { path -> return java.io.File(path).takeIf { it.exists() && it.length() > 0L } }
        val logo = artwork(station)?.tag ?: return null
        val dir = java.io.File(cacheDir, "artwork").apply { mkdirs() }
        val file = java.io.File(dir, "radio_${station.uuid.filter { it.isLetterOrDigit() || it == '-' }}_${logo.hashCode().toUInt()}.img")
        if (file.exists() && file.length() > 0L) return file
        // Inside the app: no need to fetch it.
        if (assets != null) bundledLogoName(logo)?.let { name ->
            runCatching {
                val tmp = java.io.File(dir, file.name + ".tmp")
                assets.open("radio/$name").use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (tmp.renameTo(file)) return file
            }
        }
        val request = try { okhttp3.Request.Builder().url(logo).build() } catch (_: IllegalArgumentException) { return null }
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.takeIf { response.isSuccessful } ?: return null
                val tmp = java.io.File(dir, file.name + ".tmp")
                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
                if (tmp.renameTo(file)) file else null
            }
        } catch (_: java.io.IOException) {
            null
        }
    }

    /** The station as a «song» of the player: its name as title, «En directo» as artist. */
    fun song(station: RadioStation): Song = Song(
        id = PREFIX + station.uuid,
        title = station.shownName,
        artists = listOf(ArtistRef(null, LIVE)),
        albumArtist = null,
        album = station.country,
        albumId = null,
        durationMs = 0L,
        trackNumber = null,
        discNumber = null,
        year = null,
        artwork = artwork(station),
        isFavorite = false,
        playCount = 0,
        container = null,
        trackGainDb = null,
        albumGainDb = null,
        hasLyrics = false,
    )

    const val LIVE = "En directo"

    /**
     * How a station is shown while it plays: what it says is on («Canción», «Artista · Emisora»)
     * when it says it, its name and «En directo» otherwise. Songs stay as they are.
     */
    fun shown(song: Song, live: String?): Song {
        if (!isRadio(song.id) || live.isNullOrBlank()) return song
        val (artist, title) = RadioLive.split(live)
        return song.copy(title = title, artists = listOf(ArtistRef(null, listOfNotNull(artist, song.title).joinToString(" · "))))
    }
}

/** A station playing in Kalena: its «song» is one of the stations added. */
val Song.isRadio: Boolean get() = Radio.isRadio(id)

/**
 * The stations added in Ajustes → Radio, in their order, kept on the phone. The first time, the
 * ones marked as of the start in «Emisoras de Kalena» ([KalenaStations]) are added.
 */
class RadioStore(
    private val context: Context,
    /** Without Jellyfin's session: only the public list of Kalena's stations is asked with it. */
    private val client: okhttp3.OkHttpClient,
    private val userAgent: String,
) {
    private val prefs = context.getSharedPreferences("radio", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val _stations = MutableStateFlow(read())
    val stations: StateFlow<List<RadioStation>> = _stations.asStateFlow()

    private val _kalena = MutableStateFlow((KalenaStations.kept(context) ?: KalenaStations.bundled(context))?.stations.orEmpty())
    /** «Emisoras de Kalena»: the list kept by Rubén and Jorge, in its order. */
    val kalena: StateFlow<List<RadioStation>> = _kalena.asStateFlow()

    fun find(uuid: String): RadioStation? = _stations.value.firstOrNull { it.uuid == uuid }

    fun add(station: RadioStation) {
        if (_stations.value.any { it.uuid == station.uuid }) return
        save(_stations.value + station)
    }

    /** The last one taken off, to be able to put it back while it sounds (one of the user's own is in no list then). */
    @Volatile private var removed: RadioStation? = null

    /** The station [uuid]: the user's, Kalena's, or the one just taken off. */
    fun known(uuid: String?): RadioStation? = (stations.value + kalena.value).firstOrNull { it.uuid == uuid } ?: removed?.takeIf { it.uuid == uuid }

    fun remove(uuid: String) {
        removed = find(uuid)?.copy(customLogo = null) ?: removed
        find(uuid)?.customLogo?.let { runCatching { java.io.File(it).delete() } }
        save(_stations.value.filterNot { it.uuid == uuid })
    }

    /**
     * Ajustes → Radio → Editar (Jorge's review of 2.46.0, point 1): [name] (blank: its own again)
     * and the logo: [logo] a picture already copied into [logosDir], [resetLogo] back to its own.
     */
    fun edit(uuid: String, name: String?, logo: java.io.File? = null, resetLogo: Boolean = false) {
        val old = find(uuid) ?: return
        val newLogo = when {
            logo != null -> logo.absolutePath
            resetLogo -> null
            else -> old.customLogo
        }
        if (newLogo != old.customLogo) old.customLogo?.let { runCatching { java.io.File(it).delete() } }
        val updated = old.copy(customName = name?.trim()?.takeIf { it.isNotEmpty() && it != old.name }, customLogo = newLogo)
        save(_stations.value.map { if (it.uuid == uuid) updated else it })
    }

    /** Where the pictures chosen as logos are kept (only Kalena's files, removed with the station). */
    val logosDir: java.io.File = java.io.File(context.filesDir, "radio_logos").apply { mkdirs() }

    /**
     * A station added by hand with [name] and the [address] of its live (point 13); its id is
     * made here, never one of Radio Browser's. Null if the address is not a web address.
     */
    fun addByAddress(name: String, address: String): RadioStation? {
        val url = address.trim()
        if (!(url.startsWith("https://") || url.startsWith("http://")) || name.isBlank()) return null
        val station = RadioStation(
            uuid = "kalena-" + java.util.UUID.randomUUID().toString(),
            name = name.trim(),
            url = url,
            byAddress = true,
        )
        add(station)
        return station
    }

    /** The stations in the order they were left after dragging them (Ajustes → Radio). */
    fun setOrder(uuids: List<String>) {
        val byId = _stations.value.associateBy { it.uuid }
        val ordered = uuids.mapNotNull(byId::get)
        save(ordered + _stations.value.filterNot { it.uuid in uuids })
    }

    /**
     * When Radio or Ajustes → Radio is opened: the current list of Kalena's stations (asked at
     * most every 12 h), the ones of the start added the first time, and the ones added brought up
     * to date ([KalenaStations.merge]). The stations from Radio Browser that are in the list are
     * changed for the list's only once, and only with the published list (the one whose addresses
     * the «Radio» workflow checked), never with the app's own copy. Quiet without connection.
     */
    suspend fun refresh(force: Boolean = false) {
        val fetched = KalenaStations.fetch(context, client, userAgent, force)
        val published = fetched ?: KalenaStations.kept(context)
        val list = published ?: KalenaStations.bundled(context) ?: return
        _kalena.value = list.stations
        if (!prefs.getBoolean(SEEDED, false)) {
            val byId = list.stations.associateBy { it.uuid }
            list.defaults.mapNotNull(byId::get).forEach(::add)
            prefs.edit().putBoolean(SEEDED, true).apply()
        }
        // No Radio Browser any more (Jorge's review of 2.57.0): its stations that are Kalena's
        // under another name become Kalena's, in their place; the rest go. The ones added by
        // their address stay.
        val merged = KalenaStations.onlyKalena(_stations.value, list)
        if (merged != _stations.value) save(merged)
    }

    private fun read(): List<RadioStation> = runCatching {
        json.decodeFromString(ListSerializer(RadioStation.serializer()), prefs.getString(KEY, null) ?: return emptyList())
    }.getOrDefault(emptyList())

    private fun save(list: List<RadioStation>) {
        _stations.value = list
        prefs.edit().putString(KEY, json.encodeToString(ListSerializer(RadioStation.serializer()), list)).apply()
    }

    private companion object {
        const val KEY = "stations"
        const val SEEDED = "seeded"
    }
}
