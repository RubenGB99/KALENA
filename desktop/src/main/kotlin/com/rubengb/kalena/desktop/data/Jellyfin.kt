package com.rubengb.kalena.desktop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Something Jellyfin said no to, with a sentence to show (never the server's raw answer). */
class JellyfinException(message: String, val code: Int = 0) : IOException(message)

/**
 * Kalena for Windows talking to Jellyfin: sign-in, the library, an album, a playlist, search,
 * lyrics, favourites, pictures and the address of each song's sound. Only HTTPS servers, or
 * addresses inside the home network (as the phone allows).
 */
class Jellyfin(
    val deviceId: String,
    private val deviceName: String,
    private val version: String,
    client: OkHttpClient = OkHttpClient(),
) {
    private val http = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    var session: Session? = null

    /** Ajustes → Sonido → Calidad: the AAC bitrate, or null for the original file. */
    @Volatile
    var quality: Int? = null

    /** `Authorization: MediaBrowser Client="Kalena", Device=…, DeviceId=…, Version=…, Token=…`. */
    fun authorization(token: String? = session?.token): String = buildString {
        append("MediaBrowser Client=\"Kalena\", Device=\"").append(enc(deviceName))
        append("\", DeviceId=\"").append(enc(deviceId)).append("\", Version=\"").append(enc(version)).append('"')
        if (!token.isNullOrBlank()) append(", Token=\"").append(enc(token)).append('"')
    }

    // ------------------------------------------------------------------ Sign-in

    /** Signs in with [user] and [password] on [server]; the password is sent once and never kept. */
    suspend fun signIn(server: String, user: String, password: String): Session {
        val base = normalizeServer(server) ?: throw JellyfinException("La dirección del servidor no es válida.")
        if (!allowed(base)) throw JellyfinException("Usa una dirección https:// (o una de tu red de casa).")
        val body = buildJsonObject { put("Username", user); put("Pw", password) }
        val answer = call(base, "Users/AuthenticateByName", post = body, token = null) as? JsonObject
            ?: throw JellyfinException("Jellyfin no ha contestado como se esperaba.")
        val token = answer.str("AccessToken") ?: throw JellyfinException("Usuario o contraseña incorrectos.")
        val u = answer["User"] as? JsonObject
        return Session(base.toString().trimEnd('/'), u?.str("Id") ?: "", u?.str("Name") ?: user, token)
            .also { session = it }
    }

    suspend fun signOut() {
        val s = session ?: return
        runCatching { call(s.server.toHttpUrlOrNull()!!, "Sessions/Logout", post = JsonObject(emptyMap())) }
        session = null
    }

    // ------------------------------------------------------------------ Library

    suspend fun songs(sort: LibrarySort, start: Int = 0, limit: Int = 200): List<Song> =
        items(base("Audio", sort) + page(start, limit)).map(::song)

    suspend fun albums(sort: LibrarySort, start: Int = 0, limit: Int = 200): List<Album> =
        items(base("MusicAlbum", sort) + page(start, limit) + ("fields" to "ChildCount,CumulativeRunTimeTicks")).map(::album)

    suspend fun artists(start: Int = 0, limit: Int = 300): List<Artist> {
        val q = mapOf("userId" to uid(), "sortBy" to "SortName", "sortOrder" to "Ascending") + page(start, limit) + images()
        return list(get("Artists/AlbumArtists", q)).map(::artist)
    }

    suspend fun playlists(): List<Playlist> =
        items(mapOf("userId" to uid(), "includeItemTypes" to "Playlist", "recursive" to "true", "sortBy" to "SortName", "fields" to "ChildCount,DateCreated") + images())
            .map(::playlist)

    suspend fun album(id: String): Album =
        items(mapOf("userId" to uid(), "ids" to id, "fields" to "ChildCount,CumulativeRunTimeTicks,Overview") + images()).firstOrNull()?.let(::album)
            ?: throw JellyfinException("No se ha encontrado el álbum.")

    suspend fun albumSongs(id: String): List<Song> =
        items(mapOf("userId" to uid(), "parentId" to id, "includeItemTypes" to "Audio", "recursive" to "true", "sortBy" to "ParentIndexNumber,IndexNumber,SortName") + images())
            .map(::song)

    suspend fun artistAlbums(artistId: String): List<Album> =
        items(mapOf("userId" to uid(), "albumArtistIds" to artistId, "includeItemTypes" to "MusicAlbum", "recursive" to "true",
            "sortBy" to "ProductionYear,SortName", "sortOrder" to "Descending", "fields" to "ChildCount,CumulativeRunTimeTicks") + images())
            .map(::album)

    /** The artist's own photo in Jellyfin (Windows list 3, point 3), if it has one. */
    suspend fun artistArt(artistId: String): Art? =
        items(mapOf("userId" to uid(), "ids" to artistId) + images()).firstOrNull()?.let(::artist)?.art

    /** One artist by its name (a link in a list that only has the name). */
    suspend fun artistNamed(name: String): Artist? =
        list(get("Artists", mapOf("userId" to uid(), "searchTerm" to name, "limit" to "20") + images())).map(::artist).firstOrNull { it.name.equals(name, ignoreCase = true) }

    suspend fun artistSongs(artistId: String, limit: Int = 100): List<Song> =
        items(mapOf("userId" to uid(), "artistIds" to artistId, "includeItemTypes" to "Audio", "recursive" to "true", "sortBy" to "PlayCount,SortName",
            "sortOrder" to "Descending", "limit" to limit.toString()) + images()).map(::song)

    // ------------------------------------------------------------- Material's window (29-dic)

    /** The library's songs in parts, the newest first, with when they came in (Canciones in columns). */
    suspend fun songsPart(start: Int, limit: Int, favorites: Boolean = false): List<Song> =
        items(mapOf("userId" to uid(), "includeItemTypes" to "Audio", "recursive" to "true", "sortBy" to "DateCreated,SortName", "sortOrder" to "Descending,Ascending",
            "fields" to "DateCreated,Genres") + page(start, limit) + images() + (if (favorites) mapOf("isFavorite" to "true") else emptyMap())).map(::song)

    /** Songs by [sort] («DatePlayed», «PlayCount», «Random»); [played] true: only the ones heard; false: only the ones not. */
    suspend fun songsBy(sort: String, limit: Int, played: Boolean): List<Song> =
        items(mapOf("userId" to uid(), "includeItemTypes" to "Audio", "recursive" to "true", "sortBy" to sort, "sortOrder" to "Descending",
            "isPlayed" to played.toString(), "limit" to limit.toString(), "fields" to "Genres") + images()).map(::song)

    /** Songs of Inicio's mixes: of some [artists], of some [years], or the favourites; by [sort]. */
    suspend fun songsOf(artists: List<String> = emptyList(), years: IntRange? = null, favorites: Boolean = false, sort: String = "Random", limit: Int = 50): List<Song> =
        items(mapOf("userId" to uid(), "includeItemTypes" to "Audio", "recursive" to "true", "sortBy" to sort, "sortOrder" to "Descending", "limit" to limit.toString()) + images() +
            (if (artists.isNotEmpty()) mapOf("artistIds" to artists.joinToString(",")) else emptyMap()) + (if (years != null) mapOf("years" to years.joinToString(",")) else emptyMap()) +
            (if (favorites) mapOf("isFavorite" to "true") else emptyMap())).map(::song)

    /** Some albums, by chance. */
    suspend fun someAlbums(limit: Int): List<Album> =
        items(mapOf("userId" to uid(), "includeItemTypes" to "MusicAlbum", "recursive" to "true", "sortBy" to "Random", "limit" to limit.toString()) + images()).map(::album)

    /** Artists by their ids, with their photos. */
    suspend fun artistsOf(ids: List<String>): List<Artist> = if (ids.isEmpty()) emptyList() else items(mapOf("userId" to uid(), "ids" to ids.joinToString(",")) + images()).map(::artist)

    /** The file of each of [ids], as Jellyfin analysed it: format, resolution, Dolby Atmos… (the phone's «Información»). */
    suspend fun files(ids: List<String>): Map<String, SongFile> = ids.distinct().chunked(50).flatMap { part ->
        items(mapOf("userId" to uid(), "ids" to part.joinToString(","), "fields" to "MediaSources,Genres"))
    }.mapNotNull { o ->
        runCatching { json.decodeFromJsonElement(com.rubengb.kalena.data.jellyfin.dto.BaseItemDto.serializer(), o) }.getOrNull()?.let { d ->
            d.id to SongFile(com.rubengb.kalena.domain.model.FileAudioInfo.from(d), d.normalizationGain, d.albumNormalizationGain, d.genres.orEmpty())
        }
    }.toMap()

    /** The albums that came in last. */
    suspend fun newAlbums(limit: Int): List<Album> =
        items(mapOf("userId" to uid(), "includeItemTypes" to "MusicAlbum", "recursive" to "true", "sortBy" to "DateCreated", "sortOrder" to "Descending",
            "limit" to limit.toString(), "fields" to "ChildCount") + images()).map(::album)

    suspend fun addToPlaylist(id: String, songs: List<String>) {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        songs.chunked(100).forEach { part ->
            call(s.server.toHttpUrlOrNull()!!, "Playlists/$id/Items", query = mapOf("userId" to uid(), "ids" to part.joinToString(",")), post = JsonObject(emptyMap()))
        }
    }

    suspend fun removeFromPlaylist(id: String, entries: List<String>) {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        entries.chunked(100).forEach { part -> call(s.server.toHttpUrlOrNull()!!, "Playlists/$id/Items", query = mapOf("entryIds" to part.joinToString(",")), delete = true) }
    }

    suspend fun createPlaylist(name: String, songs: List<String>) {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        call(s.server.toHttpUrlOrNull()!!, "Playlists", post = JsonObject(mapOf("Name" to JsonPrimitive(name), "UserId" to JsonPrimitive(uid()), "MediaType" to JsonPrimitive("Audio"),
            "Ids" to JsonArray(songs.map { JsonPrimitive(it) }))))
    }

    /** Songs like [songId] (Jellyfin's «mezcla instantánea»), for «Reproducción automática». */
    suspend fun instantMix(songId: String, limit: Int = 50): List<Song> =
        list(get("Items/$songId/InstantMix", mapOf("userId" to uid(), "limit" to limit.toString()) + images())).map(::song)

    suspend fun playlistSongs(id: String): List<Song> =
        list(get("Playlists/$id/Items", mapOf("userId" to uid()) + images())).map(::song)

    // ---------------------------------------------------------- Orden (Windows list 3, point 10)

    /** Kalena's display preferences [id] in the user's Jellyfin account (as the phone keeps them). */
    suspend fun displayPreferences(id: String, client: String): JsonObject =
        (get("DisplayPreferences/$id", mapOf("userId" to uid(), "client" to client)) as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun saveDisplayPreferences(id: String, client: String, prefs: JsonObject) {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        call(s.server.toHttpUrlOrNull()!!, "DisplayPreferences/$id", query = mapOf("userId" to uid(), "client" to client), post = prefs)
    }

    /** The playlist's entries, in its order in Jellyfin. */
    suspend fun playlistEntries(id: String): List<String> =
        list(get("Playlists/$id/Items", mapOf("userId" to uid(), "enableImages" to "false", "enableUserData" to "false", "limit" to "5000")))
            .map { it.str("PlaylistItemId") ?: it.str("Id")!! }

    /** Moves [entryId] of playlist [id] to [index], as Jellyfin does it (see [PlaylistMoves]). */
    suspend fun movePlaylistEntry(id: String, entryId: String, index: Int) {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        call(s.server.toHttpUrlOrNull()!!, "Playlists/$id/Items/$entryId/Move/$index", post = JsonObject(emptyMap()))
    }

    suspend fun serverVersion(): String? = runCatching { (get("System/Info/Public", emptyMap()) as? JsonObject)?.str("Version") }.getOrNull()

    suspend fun search(term: String): SearchResults {
        if (term.isBlank()) return SearchResults()
        val q = mapOf("userId" to uid(), "searchTerm" to term, "recursive" to "true", "limit" to "60",
            "includeItemTypes" to "Audio,MusicAlbum,MusicArtist,Playlist", "fields" to "ChildCount") + images()
        val found = items(q)
        return SearchResults(
            songs = found.filter { it.str("Type") == "Audio" }.map(::song),
            albums = found.filter { it.str("Type") == "MusicAlbum" }.map(::album),
            artists = distinctArtists(found.filter { it.str("Type") == "MusicArtist" }.map(::artist)),
            playlists = found.filter { it.str("Type") == "Playlist" }.map(::playlist),
        )
    }

    /**
     * The song's lyrics as they are in Jellyfin (29-dic, Rubén: «usaré letras puestas manualmente», none from
     * the internet), with the times of each word or syllable their file has; null when it has none. The
     * ones put with Kalena on the phone by syllables come from the copy it keeps, as Jellyfin's file
     * only holds whole words.
     */
    suspend fun timedLyrics(songId: String): com.rubengb.kalena.domain.model.Lyrics? {
        val o = try { get("Audio/$songId/Lyrics", emptyMap()) } catch (e: JellyfinException) { if (e.code == 404) return null else throw e } ?: return null
        val l = com.rubengb.kalena.domain.model.Lyrics.fromJellyfin(json.decodeFromJsonElement(com.rubengb.kalena.data.jellyfin.dto.LyricDto.serializer(), o)) ?: return null
        if (l.syllables || l.sync != com.rubengb.kalena.domain.model.LyricsSync.WORD) return l
        val copy = runCatching { displayPreferences("kalena-ed-" + songId.replace("-", ""), "kalena") }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; null }
        val syl = ((copy?.get("CustomPrefs") as? JsonObject)?.get("syl") as? JsonPrimitive)?.contentOrNull ?: return l
        val fine = com.rubengb.kalena.data.repository.LrcParser.fromFile(syl)?.cleaned() ?: return l
        // Only of these same lyrics: the same words in lines that start at the same time.
        fun starts(x: com.rubengb.kalena.domain.model.Lyrics) = x.lines.map { (it.startMs ?: -1) / 10 }
        return if (fine.syllables && com.rubengb.kalena.domain.model.Lyrics.sameText(fine, l) && starts(fine) == starts(l)) fine else l
    }

    /** The picture itself, as it was put in Jellyfin (an animated one keeps moving), or only its first [bytes]. */
    fun originalRequest(art: Art, bytes: Int? = null): Request {
        val s = session ?: error("Sin sesión")
        return Request.Builder().url("${s.server}/Items/${art.itemId}/Images/Primary?tag=${enc(art.tag)}").header("Authorization", authorization())
            .apply { if (bytes != null) header("Range", "bytes=0-${bytes - 1}") }.build()
    }

    /** The song's lyrics (synced when Jellyfin has the times); empty when it has none. */
    suspend fun lyrics(songId: String): List<LyricLine> = try {
        val o = get("Audio/$songId/Lyrics", emptyMap()) as? JsonObject
        (o?.get("Lyrics") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { l ->
            LyricLine(l.str("Text").orEmpty(), (l["Start"] as? JsonPrimitive)?.longOrNull?.let { it / 10_000 })
        }
    } catch (e: JellyfinException) {
        if (e.code == 404) emptyList() else throw e
    }

    suspend fun setFavorite(itemId: String, favorite: Boolean) {
        val s = session ?: return
        call(s.server.toHttpUrlOrNull()!!, "Users/${s.userId}/FavoriteItems/$itemId", post = JsonObject(emptyMap()), delete = !favorite)
    }

    // ------------------------------------------------------------------ Playback

    /** The song's file as it is (FLAC, Hi-Res…): mpv plays it all. The token goes in a header, not here. */
    fun streamUrl(songId: String): String {
        val s = session ?: error("Sin sesión")
        val bitrate = quality
        // Ajustes → Sonido → Calidad: below «Original», Jellyfin's AAC in HLS (as the phone's), so it seeks well.
        if (bitrate != null) return "${s.server}/Audio/$songId/master.m3u8?mediaSourceId=$songId&audioCodec=aac&audioBitRate=$bitrate" +
            "&maxAudioChannels=2&transcodingMaxAudioChannels=2&segmentContainer=ts&playSessionId=${enc(deviceId)}-$songId&deviceId=${enc(deviceId)}"
        return "${s.server}/Audio/$songId/stream?static=true&deviceId=${enc(deviceId)}"
    }

    /** The headers mpv sends with each song (the session's token, never in the address). */
    fun streamHeaders(): List<String> = listOf("Authorization: ${authorization()}")

    /**
     * «Reproduciendo» / progress / stopped, so Jellyfin counts plays and shows it in its panel; with
     * [extra], also what Kalena Connect reads from the other devices (the queue, the volume, shuffle
     * and repeat), so the phone or the tablet can bring the music from here at the same second.
     */
    suspend fun reportPlaying(songId: String, extra: Extra? = null) = report("Sessions/Playing", songId, 0, false, extra)
    suspend fun reportProgress(songId: String, positionMs: Long, paused: Boolean, extra: Extra? = null) = report("Sessions/Playing/Progress", songId, positionMs, paused, extra)
    suspend fun reportStopped(songId: String, positionMs: Long) = report("Sessions/Playing/Stopped", songId, positionMs, false, null)

    /** Kalena Connect's part of a report: [queue] the ids in order, [volume] 0–100. */
    data class Extra(val queue: List<String>, val volume: Int, val shuffle: Boolean, val repeat: String)

    private suspend fun report(path: String, songId: String, positionMs: Long, paused: Boolean, extra: Extra?) {
        val s = session ?: return
        runCatching {
            call(s.server.toHttpUrlOrNull()!!, path, post = buildJsonObject {
                put("ItemId", songId)
                put("PositionTicks", positionMs * 10_000)
                put("IsPaused", paused)
                put("CanSeek", true)
                put("PlayMethod", "DirectPlay")
                if (extra != null) {
                    put("VolumeLevel", extra.volume)
                    put("RepeatMode", extra.repeat)
                    put("PlaybackOrder", if (extra.shuffle) "Shuffle" else "Default")
                    put("NowPlayingQueue", JsonArray(extra.queue.mapIndexed { i, id -> buildJsonObject { put("Id", id); put("PlaylistItemId", "playlistItem$i") } }))
                }
            })
        }
    }

    // ------------------------------------------------------------- Kalena Connect

    /** This computer can be controlled from the other Kalenas (and any Jellyfin app). */
    suspend fun reportCapabilities() {
        val s = session ?: return
        runCatching {
            call(s.server.toHttpUrlOrNull()!!, "Sessions/Capabilities/Full", post = buildJsonObject {
                put("PlayableMediaTypes", JsonArray(listOf(JsonPrimitive("Audio"))))
                put("SupportedCommands", JsonArray(CONNECT_COMMANDS.map { JsonPrimitive(it) }))
                put("SupportsMediaControl", true)
                put("SupportsPersistentIdentifier", true)
            })
        }
    }

    /**
     * Kalena Connect's note of a device's queue (Jellyfin keeps a session's queue only when it
     * stops playing): one note per device in the user's display preferences, as Android's.
     */
    suspend fun queueNote(ofDeviceId: String): List<String>? = runCatching {
        val prefs = get("DisplayPreferences/$QUEUE_ID_PREFIX$ofDeviceId", mapOf("userId" to uid(), "client" to "kalena")) as? JsonObject
        val custom = prefs?.get("CustomPrefs") as? JsonObject
        (custom?.get("ids") as? JsonPrimitive)?.contentOrNull?.split(",")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** This computer's name as the other devices see it. */
    val name: String get() = deviceName

    /**
     * Kalena Connect (Windows 1.10.0, as Android 3.5.0): the last song that sounded on any of the
     * user's devices, its queue and its second, in one note all of them read and write.
     */
    class LastPlayed(val device: String, val name: String, val current: String, val ids: List<String>, val positionMs: Long, val at: Long, val from: String?)

    suspend fun lastPlayed(): LastPlayed? = runCatching {
        val prefs = get("DisplayPreferences/$LAST_ID", mapOf("userId" to uid(), "client" to "kalena")) as? JsonObject
        val custom = prefs?.get("CustomPrefs") as? JsonObject ?: return@runCatching null
        fun text(key: String) = (custom[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        LastPlayed(
            device = text("device") ?: return@runCatching null,
            name = text("name") ?: "otro dispositivo",
            current = text("current") ?: return@runCatching null,
            ids = text("ids")?.split(",")?.filter { it.isNotBlank() }.orEmpty(),
            positionMs = text("pos")?.toLongOrNull() ?: 0L,
            at = text("at")?.toLongOrNull() ?: return@runCatching null,
            from = text("from"),
        )
    }.getOrNull()

    suspend fun writeLastPlayed(current: String, ids: List<String>, positionMs: Long, at: Long, from: String?) {
        val s = session ?: return
        runCatching {
            val path = "DisplayPreferences/$LAST_ID"
            val q = mapOf("userId" to uid(), "client" to "kalena")
            val prefs = (get(path, q) as? JsonObject) ?: JsonObject(emptyMap())
            val custom = buildJsonObject {
                put("device", deviceId)
                put("name", deviceName)
                put("current", current)
                put("ids", ids.joinToString(","))
                put("pos", positionMs.coerceAtLeast(0).toString())
                put("at", at.toString())
                if (!from.isNullOrBlank()) put("from", from)
            }
            call(s.server.toHttpUrlOrNull()!!, path, post = JsonObject(prefs + ("CustomPrefs" to custom)), query = q)
        }
    }

    /** Notes this computer's queue ([current] playing) for the other devices. */
    suspend fun writeQueueNote(current: String, ids: List<String>) {
        val s = session ?: return
        runCatching {
            val path = "DisplayPreferences/$QUEUE_ID_PREFIX$deviceId"
            val q = mapOf("userId" to uid(), "client" to "kalena")
            val prefs = (get(path, q) as? JsonObject) ?: JsonObject(emptyMap())
            val custom = buildJsonObject {
                put("current", current)
                put("ids", ids.joinToString(","))
                put("at", System.currentTimeMillis().toString())
            }
            call(s.server.toHttpUrlOrNull()!!, path, post = JsonObject(prefs + ("CustomPrefs" to custom)), query = q)
        }
    }

    /** The user's sessions that can be controlled (also inactive ones), as Jellyfin gives them. */
    suspend fun sessions(): List<JsonObject> =
        (get("Sessions", mapOf("controllableByUserId" to uid())) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    /** Plays [ids] on another session from [startIndex] at [positionMs] ([command] PlayNow, PlayNext, PlayLast). */
    suspend fun playOn(sessionId: String, ids: List<String>, startIndex: Int, positionMs: Long, command: String = "PlayNow") {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        call(s.server.toHttpUrlOrNull()!!, "Sessions/$sessionId/Playing", post = JsonObject(emptyMap()), query = mapOf(
            "playCommand" to command, "itemIds" to ids.joinToString(","), "startIndex" to startIndex.toString(),
            "startPositionTicks" to (positionMs * 10_000).toString(),
        ))
    }

    /** Pause, Unpause, PlayPause, NextTrack, Seek ([seekMs])… on another session. */
    suspend fun playstateOn(sessionId: String, command: String, seekMs: Long? = null) {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        call(s.server.toHttpUrlOrNull()!!, "Sessions/$sessionId/Playing/$command", post = JsonObject(emptyMap()),
            query = if (seekMs != null) mapOf("seekPositionTicks" to (seekMs * 10_000).toString()) else emptyMap())
    }

    /** A general command (SetVolume, SetShuffleQueue, SetRepeatMode…) to another session. */
    suspend fun commandOn(sessionId: String, name: String, arguments: Map<String, String>) {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        call(s.server.toHttpUrlOrNull()!!, "Sessions/$sessionId/Command", post = buildJsonObject {
            put("Name", name)
            put("Arguments", buildJsonObject { arguments.forEach { (k, v) -> put(k, v) } })
        })
    }

    /** These songs, in the order of [ids] (the ones Jellyfin no longer has are left out). */
    suspend fun songsByIds(ids: List<String>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val found = ids.chunked(100).flatMap { part -> items(mapOf("userId" to uid(), "ids" to part.joinToString(",")) + images()).map(::song) }
            .associateBy { it.id }
        return ids.mapNotNull { found[it] }
    }

    /** Jellyfin's socket (`/socket`), where the other devices' orders arrive; null without a session. */
    fun openSocket(listener: okhttp3.WebSocketListener): okhttp3.WebSocket? {
        val s = session ?: return null
        val url = s.server.toHttpUrlOrNull()?.newBuilder()?.addPathSegment("socket")?.addQueryParameter("deviceId", deviceId)?.build() ?: return null
        val socketClient = http.newBuilder().readTimeout(0, TimeUnit.SECONDS).pingInterval(30, TimeUnit.SECONDS).build()
        return socketClient.newWebSocket(Request.Builder().url(url).header("Authorization", authorization()).build(), listener)
    }

    /** A picture of Jellyfin's at most [size] pixels, as an address (pictures need no token). */
    fun imageUrl(art: Art, size: Int): String {
        val s = session ?: error("Sin sesión")
        // A user's own picture (the profile, Windows list 2, point 5) lives under Users.
        val owner = if (art.itemId.startsWith(USER_PICTURE)) "Users/${art.itemId.removePrefix(USER_PICTURE)}" else "Items/${art.itemId}"
        return "${s.server}/$owner/Images/Primary?maxWidth=$size&maxHeight=$size&quality=90&tag=${enc(art.tag)}"
    }

    /**
     * The profile (Windows list 2, point 5): the user's name and picture, the server's name and
     * version, and how many songs, albums and artists there are. What cannot be read stays null.
     */
    suspend fun profile(): Profile {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        val me = runCatching { get("Users/${uid()}", emptyMap()) as? JsonObject }.getOrNull()
        val info = runCatching { get("System/Info/Public", emptyMap()) as? JsonObject }.getOrNull()
        val counts = runCatching { get("Items/Counts", mapOf("userId" to uid())) as? JsonObject }.getOrNull()
        return Profile(
            name = me?.str("Name") ?: s.userName,
            picture = me?.str("PrimaryImageTag")?.let { Art(USER_PICTURE + s.userId, it) },
            serverName = info?.str("ServerName"),
            serverVersion = info?.str("Version"),
            songs = counts?.int("SongCount"),
            albums = counts?.int("AlbumCount"),
            artists = counts?.int("ArtistCount"),
        )
    }

    fun request(url: String): Request = Request.Builder().url(url).header("Authorization", authorization()).build()
    val httpClient: OkHttpClient get() = http

    // ------------------------------------------------------------------ Plumbing

    private fun uid() = session?.userId ?: throw JellyfinException("Inicia sesión primero.")
    private fun images() = mapOf("enableImageTypes" to "Primary", "imageTypeLimit" to "1")
    private fun page(start: Int, limit: Int) = mapOf("startIndex" to start.toString(), "limit" to limit.toString())

    private fun base(type: String, sort: LibrarySort): Map<String, String> {
        val q = mutableMapOf("userId" to uid(), "includeItemTypes" to type, "recursive" to "true") + images()
        return q + when (sort) {
            LibrarySort.TITLE -> mapOf("sortBy" to if (type == "Audio") "Name" else "SortName", "sortOrder" to "Ascending")
            LibrarySort.FAVORITES -> mapOf("sortBy" to "SortName", "sortOrder" to "Ascending", "isFavorite" to "true")
            LibrarySort.YEAR -> mapOf("sortBy" to "ProductionYear,SortName", "sortOrder" to "Descending,Ascending")
        }
    }

    private suspend fun items(q: Map<String, String>): List<JsonObject> = list(get("Items", q))
    private fun list(e: JsonElement?): List<JsonObject> = ((e as? JsonObject)?.get("Items") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    private suspend fun get(path: String, q: Map<String, String>): JsonElement? {
        val s = session ?: throw JellyfinException("Inicia sesión primero.")
        return call(s.server.toHttpUrlOrNull()!!, path, query = q)
    }

    private suspend fun call(
        base: HttpUrl,
        path: String,
        query: Map<String, String> = emptyMap(),
        post: JsonObject? = null,
        delete: Boolean = false,
        token: String? = session?.token,
    ): JsonElement? = withContext(Dispatchers.IO) {
        val url = base.newBuilder().apply {
            path.split('/').forEach { addPathSegment(it) }
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val b = Request.Builder().url(url).header("Authorization", authorization(token)).header("Accept", "application/json")
        when {
            delete -> b.delete()
            post != null -> b.post(post.toString().toRequestBody("application/json".toMediaType()))
        }
        try {
            http.newCall(b.build()).execute().use { r ->
                val text = r.body?.string().orEmpty()
                when {
                    r.isSuccessful -> if (text.isBlank()) null else json.parseToJsonElement(text)
                    r.code == 401 -> throw JellyfinException(if (token == null) "Usuario o contraseña incorrectos." else "La sesión ha caducado. Vuelve a iniciar sesión.", 401)
                    r.code == 404 -> throw JellyfinException("No encontrado.", 404)
                    else -> throw JellyfinException("Jellyfin ha contestado con un error (${r.code}).", r.code)
                }
            }
        } catch (e: JellyfinException) {
            throw e
        } catch (e: IOException) {
            throw JellyfinException("No se ha podido conectar con el servidor. Comprueba la dirección y la conexión.")
        }
    }

    companion object {
        /** Where each device notes its queue (Kalena Connect; the same as Android's). */
        const val QUEUE_ID_PREFIX = "kalena-queue-"
        /** Where the last song that sounded on any device is noted (the same as Android's). */
        const val LAST_ID = "kalena-last"

        /** The orders this computer obeys (Kalena Connect). */
        val CONNECT_COMMANDS = listOf("SetVolume", "VolumeUp", "VolumeDown", "ToggleMute", "Mute", "Unmute", "SetRepeatMode", "SetShuffleQueue", "DisplayMessage")

        /** «jellyfin.casa.com» → «https://jellyfin.casa.com»; null if it is not an address. */
        fun normalizeServer(input: String): HttpUrl? {
            val t = input.trim().trimEnd('/')
            if (t.isEmpty()) return null
            val withScheme = if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
            return withScheme.toHttpUrlOrNull()
        }

        /** HTTPS, or plain HTTP only inside the home network (private addresses, «.local»). */
        fun allowed(url: HttpUrl): Boolean {
            if (url.isHttps) return true
            val h = url.host
            return h == "localhost" || h.endsWith(".local") || h.startsWith("10.") || h.startsWith("192.168.") ||
                h.startsWith("127.") || Regex("^172\\.(1[6-9]|2[0-9]|3[01])\\.").containsMatchIn(h)
        }

        private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        /** [Art.itemId] of a user's picture: this, then the user's id. */
        const val USER_PICTURE = "user:"

        internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
        private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
        private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
        private fun JsonObject.fav(): Boolean = ((this["UserData"] as? JsonObject)?.get("IsFavorite") as? JsonPrimitive)?.booleanOrNull ?: false
        private fun JsonObject.art(): Art? {
            val tag = ((this["ImageTags"] as? JsonObject)?.get("Primary") as? JsonPrimitive)?.contentOrNull
            if (tag != null) return Art(str("Id")!!, tag)
            val albumTag = str("AlbumPrimaryImageTag") ?: return null
            return Art(str("AlbumId") ?: return null, albumTag)
        }
        private fun JsonObject.names(k: String): List<String> = (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

        internal fun song(o: JsonObject) = Song(
            id = o.str("Id")!!,
            title = o.str("Name") ?: "Sin título",
            artists = o.names("Artists").ifEmpty { listOfNotNull(o.str("AlbumArtist")) },
            album = o.str("Album"),
            albumId = o.str("AlbumId"),
            durationMs = (o.long("RunTimeTicks") ?: 0) / 10_000,
            track = o.int("IndexNumber"),
            disc = o.int("ParentIndexNumber"),
            art = o.art(),
            favorite = o.fav(),
            year = o.int("ProductionYear"),
            entryId = o.str("PlaylistItemId"),
            added = o.str("DateCreated"),
            plays = ((o["UserData"] as? JsonObject)?.get("PlayCount") as? JsonPrimitive)?.intOrNull ?: 0,
            lastPlayed = ((o["UserData"] as? JsonObject)?.get("LastPlayedDate") as? JsonPrimitive)?.contentOrNull,
            genre = o.names("Genres").firstOrNull(),
            artistIds = (o["ArtistItems"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("Id") }.takeIf { it.size == o.names("Artists").size }.orEmpty(),
        )

        internal fun album(o: JsonObject) = Album(
            id = o.str("Id")!!,
            title = o.str("Name") ?: "Sin título",
            artist = o.str("AlbumArtist") ?: o.names("Artists").joinToString(", "),
            artistId = ((o["AlbumArtists"] as? JsonArray)?.firstOrNull() as? JsonObject)?.str("Id"),
            year = o.int("ProductionYear"),
            songCount = o.int("ChildCount") ?: o.int("SongCount"),
            durationMs = (o.long("CumulativeRunTimeTicks") ?: o.long("RunTimeTicks"))?.let { it / 10_000 },
            art = o.art(),
            favorite = o.fav(),
            overview = o.str("Overview")?.trim()?.takeIf { it.isNotEmpty() },
        )

        /**
         * Each artist once (Jorge's list 1, point 4): by Jellyfin's id, and by name when Jellyfin
         * has two entries for the same one; the one with the photo stays, in the first's place.
         */
        fun distinctArtists(list: List<Artist>): List<Artist> {
            val byName = LinkedHashMap<String, Artist>()
            for (a in list.distinctBy { it.id }) {
                val key = a.name.trim().lowercase()
                val kept = byName[key]
                if (kept == null || (kept.art == null && a.art != null)) byName[key] = a
            }
            return byName.values.toList()
        }

        internal fun artist(o: JsonObject) = Artist(o.str("Id")!!, o.str("Name") ?: "Artista", o.art())
        internal fun playlist(o: JsonObject) = Playlist(o.str("Id")!!, o.str("Name") ?: "Playlist", o.int("ChildCount"), o.art(), o.str("DateCreated"))
    }
}
