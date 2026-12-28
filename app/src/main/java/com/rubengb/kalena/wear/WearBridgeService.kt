package com.rubengb.kalena.wear

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearControl
import com.rubengb.kalena.wearlink.WearCoverRequest
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearKind
import com.rubengb.kalena.wearlink.WearPageRequest
import com.rubengb.kalena.wearlink.WearPaths
import com.rubengb.kalena.wearlink.WearPlayRequest
import com.rubengb.kalena.wearlink.WearPlaylist
import com.rubengb.kalena.wearlink.WearResponse
import com.rubengb.kalena.wearlink.WearSearchRequest
import com.rubengb.kalena.wearlink.WearSearchResults
import com.rubengb.kalena.wearlink.WearSongPage
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

/**
 * The phone's side of Kalena on the watch (phase 1, 2.18.0): the watch asks and the phone does
 * it with its own session and player, so the music plays on the phone. Answers through Wear OS's
 * own channel between the two (Bluetooth), only to the Kalena on the watch (same app, same
 * signature). Phones without Google services never receive anything here.
 */
class WearBridgeService : WearableListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container by lazy { (application as KalenaApp).container }

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (!path.startsWith(WearPaths.PREFIX)) return null
        val answer = TaskCompletionSource<ByteArray>()
        scope.launch {
            val bytes = try {
                withTimeout(ANSWER_WITHIN_MS) { handle(path, request) }
            } catch (e: CancellationException) {
                reply(WearResponse(error = "El móvil ha tardado demasiado. Inténtalo otra vez."))
            } catch (e: Exception) {
                reply(WearResponse(error = "No se ha podido hacer en el móvil."))
            }
            answer.trySetResult(bytes)
        }
        return answer.task
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun handle(path: String, request: ByteArray): ByteArray {
        // The watch is in use: follow the tablet (or another device) too, as when Kalena is open.
        runCatching { container.connect.watchAsked() }
        if (container.sessionManager.activeSession() == null) {
            return if (path == WearPaths.ART || path == WearPaths.COVER) ByteArray(0)
            else reply(WearResponse(error = "Abre Kalena en el móvil e inicia sesión."))
        }
        return when (path) {
            WearPaths.PLAYLISTS -> reply(WearResponse(playlists = playlists()))
            WearPaths.SEARCH -> reply(WearResponse(results = search(decode(request, WearSearchRequest.serializer()).query)))
            WearPaths.PLAY -> {
                val error = play(decode(request, WearPlayRequest.serializer()))
                reply(WearResponse(error = error, state = settledState()))
            }
            WearPaths.CONTROL -> {
                val error = control(decode(request, WearControl.serializer()))
                reply(WearResponse(error = error, state = settledState()))
            }
            WearPaths.STATE -> reply(WearResponse(state = state()))
            WearPaths.ART -> art(request.decodeToString())
            WearPaths.PLAYLIST -> reply(WearResponse(page = page(decode(request, WearPageRequest.serializer()))))
            WearPaths.ARTIST -> reply(WearResponse(page = artistPage(decode(request, WearPageRequest.serializer()))))
            WearPaths.ALBUM -> reply(WearResponse(page = albumPage(decode(request, WearPageRequest.serializer()))))
            WearPaths.QUEUE -> reply(WearResponse(page = queuePage(decode(request, WearPageRequest.serializer()))))
            WearPaths.COVER -> cover(decode(request, WearCoverRequest.serializer()))
            WearPaths.HANDOFF -> reply(handoff())
            WearPaths.HOME -> reply(WearResponse(home = home()))
            WearPaths.DEVICES -> reply(WearResponse(devices = devices()))
            WearPaths.LIBRARY -> reply(WearResponse(page = libraryPage(decode(request, WearPageRequest.serializer()))))
            WearPaths.SERVERS -> reply(WearResponse(servers = servers()))
            WearPaths.AUTHORIZE -> reply(WearResponse(error = authorize(decode(request, com.rubengb.kalena.wearlink.WearAuthorize.serializer()).code)))
            WearPaths.PLAY_ON -> {
                val error = playOn(decode(request, com.rubengb.kalena.wearlink.WearPlayOn.serializer()).id)
                reply(WearResponse(error = error, state = settledState()))
            }
            WearPaths.SAVED -> reply(WearResponse(saved = saved(decode(request, com.rubengb.kalena.wearlink.WearSongRequest.serializer()).songId)))
            WearPaths.SAVE -> reply(WearResponse(error = save(decode(request, com.rubengb.kalena.wearlink.WearSave.serializer()))))
            else -> reply(WearResponse(error = "Actualiza Kalena en el móvil."))
        }
    }

    // ------------------------------------------------------------------------------ Library

    /** The playlists in the order the person has on the phone. */
    private suspend fun playlists(): List<WearPlaylist> {
        val all = container.library.playlists()
        return container.playlistOrder.order.value.apply(all).map { WearPlaylist(it.id, it.name, it.songCount) }
    }

    /** «Tu biblioteca» on the watch: the album artists or the albums A–Z, a page at a time. */
    private suspend fun libraryPage(request: WearPageRequest): WearSongPage {
        val start = request.start.coerceAtLeast(0)
        val limit = request.limit.coerceIn(1, 60)
        val (items, total) = if (request.id == WearPaths.LIBRARY_ALBUMS) {
            container.library.albumsPage(start, limit).let { (albums, total) -> albums.map { WearItem(WearKind.ALBUM, it.id, it.title, it.artistLine) } to total }
        } else {
            container.library.albumArtistsPage(start, limit).let { (artists, total) -> artists.map { WearItem(WearKind.ARTIST, it.id, it.name) } to total }
        }
        return WearSongPage(request.id, start, total, songs = items)
    }

    // ------------------------------------------------------------------------------ The watch's own session

    /**
     * The server's addresses for the watch (watch 1.8.0, 21-oct, 2A): at home first, then the
     * one from outside; the one in use now if neither is known. Nothing secret.
     */
    private fun servers(): com.rubengb.kalena.wearlink.WearServers {
        val config = container.endpoints.lastKnownConfig()
        val now = (container.endpoints.state.value as? com.rubengb.kalena.data.network.ConnectionState.Connected)?.endpoint?.url
        val urls = listOfNotNull(config?.lan, config?.wan, now).map { it.toString().let { u -> if (u.endsWith("/")) u else "$u/" } }.distinct()
        return com.rubengb.kalena.wearlink.WearServers(urls, container.sessionManager.activeSession()?.userName)
    }

    /**
     * The phone approves the watch's «Quick Connect» [code] with its own session, so the watch gets
     * its own access (never a password). A sentence when Jellyfin refuses.
     */
    private suspend fun authorize(code: String): String? {
        val userId = container.sessionManager.activeSession()?.userId ?: return "Inicia sesión en Kalena en el móvil."
        if (code.isBlank() || code.length > 12 || !code.all { it.isLetterOrDigit() }) return "El código no es válido."
        return try {
            val r = container.api.quickConnectAuthorize(code, userId)
            when {
                r.isSuccessful -> null
                r.code() == 401 || r.code() == 403 -> "Activa «Conexión rápida» en Jellyfin (Panel → General)."
                else -> "Jellyfin no ha aceptado el código."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "No se ha podido hablar con Jellyfin."
        }
    }

    // ------------------------------------------------------------------------------ Devices

    /**
     * «Reproducir en…» (watch 1.8.0, Jorge's note of 21-oct, 2B): the phone and the other devices
     * of Kalena Connect, the one where the music plays now marked.
     */
    private suspend fun devices(): List<com.rubengb.kalena.wearlink.WearDevice> {
        val connect = container.connect
        val others = runCatching { connect.refresh() }.getOrDefault(connect.devices.value)
        val controlling = connect.controlling.value
        val phone = com.rubengb.kalena.wearlink.WearDevice(
            com.rubengb.kalena.wearlink.WearDevice.PHONE, "Este móvil", "phone", active = controlling == null,
        )
        return listOf(phone) + others.map { d ->
            com.rubengb.kalena.wearlink.WearDevice(
                d.sessionId, d.name, WearStates.deviceKind(d.name, d.client),
                active = controlling?.sessionId == d.sessionId,
            )
        }
    }

    /** The music moves to the device [id] (or back to the phone); a sentence if it cannot. */
    private suspend fun playOn(id: String): String? {
        val connect = container.connect
        if (id == com.rubengb.kalena.wearlink.WearDevice.PHONE) {
            if (connect.controlling.value != null) connect.bringHere(null)
            return null
        }
        val device = (connect.devices.value.firstOrNull { it.sessionId == id }
            ?: runCatching { connect.refresh() }.getOrDefault(emptyList()).firstOrNull { it.sessionId == id })
            ?: return "Ese dispositivo ya no está disponible."
        connect.moveTo(device)
        return null
    }

    /** Inicio as the phone last had it (its mixes are played and drawn from it). */
    @Volatile private var feed: com.rubengb.kalena.data.repository.HomeFeed? = null
    @Volatile private var feedAt = 0L
    /**
     * Every mix the watch has been sent (3.10.0): the style mixes change each time Inicio is read,
     * so one the watch still shows may not be in the newest one; it still plays.
     */
    private val seenMixes = java.util.concurrent.ConcurrentHashMap<String, com.rubengb.kalena.data.repository.SmartMix>()

    /**
     * Inicio: the one read in the last few minutes at once; if not, fresh if it comes in a few
     * seconds, and otherwise the one kept on the phone (never a full read every time the watch opens).
     */
    private suspend fun homeFeed(): com.rubengb.kalena.data.repository.HomeFeed? {
        feed?.takeIf { System.currentTimeMillis() - feedAt < HOME_FRESH_MS }?.let { return it }
        // The one kept on the phone comes first: fresh only when the read from Jellyfin ends well.
        var last: com.rubengb.kalena.core.Outcome<*>? = null
        val ended = withTimeoutOrNull(HOME_WAIT_MS) {
            container.library.homeFeed().collect { r ->
                last = r
                if (r is com.rubengb.kalena.core.Outcome.Success) { feed = r.value; r.value.smartMixes.forEach { seenMixes[it.key] = it } }
            }
            true
        } == true
        // Its last answer (after the kept one) is Jellyfin's: fresh only if it came, and well.
        val fresh = ended && last is com.rubengb.kalena.core.Outcome.Success
        val now = System.currentTimeMillis()
        // Not fresh (slow or no server): the kept one is used for a minute, then tried again.
        feedAt = if (fresh) now else now - HOME_FRESH_MS + HOME_RETRY_MS
        return feed
    }

    /**
     * The watch's start by sections (watch 1.8.0, Rubén, 21-oct): the playlists in the phone's
     * order, the mixes and moods of Inicio, and what played or came lately. Empty ones are left out.
     */
    private suspend fun home(): com.rubengb.kalena.wearlink.WearHome {
        val home = homeFeed()
        val playlists = playlists().take(HOME_PLAYLISTS).map { WearItem(WearKind.PLAYLIST, it.id, it.name, it.songCount?.let(::songsLabel)) }
        fun albums(list: List<com.rubengb.kalena.domain.model.Album>) = list.take(HOME_ITEMS).map { WearItem(WearKind.ALBUM, it.id, it.title, it.artistLine) }
        fun mixes(list: List<com.rubengb.kalena.data.repository.SmartMix>) = list.take(HOME_ITEMS).map { WearItem(WearKind.MIX, it.key, it.title, it.subtitle) }
        val sections = listOf(
            com.rubengb.kalena.wearlink.WearSection("Tus playlists", playlists),
            com.rubengb.kalena.wearlink.WearSection("Mezclas para ti", mixes(home?.smartMixes.orEmpty())),
            com.rubengb.kalena.wearlink.WearSection("Escuchado hace poco", albums(home?.recentAlbums.orEmpty())),
            com.rubengb.kalena.wearlink.WearSection(
                "Tus artistas",
                home?.recentArtists.orEmpty().take(HOME_ITEMS).map { WearItem(WearKind.ARTIST, it.id, it.name) },
            ),
            com.rubengb.kalena.wearlink.WearSection("Añadido hace poco", albums(home?.recentlyAdded.orEmpty())),
        ).filter { it.items.isNotEmpty() }
        return com.rubengb.kalena.wearlink.WearHome(sections)
    }

    private fun songsLabel(count: Int) = if (count == 1) "1 canción" else "$count canciones"

    /** A mix of Inicio by its key (from Inicio as it was last read; read again if it is not there). */
    private suspend fun mix(key: String): com.rubengb.kalena.data.repository.SmartMix? {
        fun find(f: com.rubengb.kalena.data.repository.HomeFeed?) = f?.smartMixes?.firstOrNull { it.key == key }
        return find(feed) ?: seenMixes[key] ?: find(homeFeed()) ?: seenMixes[key]
    }

    /**
     * «Añadir a lista» (watch 1.8.0): whether [songId] is in favourites and in each playlist (in
     * the phone's order). The playlists are looked at a few at a time.
     */
    private suspend fun saved(songId: String): com.rubengb.kalena.wearlink.WearSaved {
        val favorite = container.favorites.overrides.value[songId]
            ?: container.player.state.value.current?.takeIf { it.id == songId }?.isFavorite
            ?: container.library.song(songId).song.isFavorite
        val lists = playlists()
        val slots = kotlinx.coroutines.sync.Semaphore(4)
        val inside = kotlinx.coroutines.coroutineScope {
            lists.map { p ->
                async { slots.withPermit { runCatching { songId in container.playlists.contents(p.id).keys }.getOrDefault(false) } }
            }.map { it.await() }
        }
        return com.rubengb.kalena.wearlink.WearSaved(
            songId = songId,
            favorite = favorite,
            playlists = lists.mapIndexed { i, p -> com.rubengb.kalena.wearlink.WearSavedIn(p.id, p.name, inside[i]) },
            favoritesOn = container.settings.current.favorites,
        )
    }

    /** «Hecho» on the watch: the song in or out of favourites and playlists; a sentence if something failed. */
    private suspend fun save(request: com.rubengb.kalena.wearlink.WearSave): String? {
        var failed = 0
        request.favorite?.let { if (container.library.setFavorite(request.songId, it) is com.rubengb.kalena.core.Outcome.Failure) failed++ }
        request.add.forEach { if (container.playlists.addSongs(it, listOf(request.songId)) is com.rubengb.kalena.core.Outcome.Failure) failed++ }
        request.remove.forEach { if (container.playlists.removeSong(it, request.songId) is com.rubengb.kalena.core.Outcome.Failure) failed++ }
        // The heart on the watch follows at once.
        container.wearState.push()
        return if (failed == 0) null else "No se ha podido guardar en todas las listas."
    }

    /** The songs of a playlist kept for a moment, so its pages do not ask Jellyfin each time. */
    private var kept: Pair<String, List<com.rubengb.kalena.domain.model.Song>>? = null
    private var keptAt = 0L

    // Every list the watch gets has each song once, by its Jellyfin id (Jorge's note of 13-oct,
    // night): the lists, their counts and what plays from them always match.
    private suspend fun playlistSongs(id: String): List<com.rubengb.kalena.domain.model.Song> {
        val now = System.currentTimeMillis()
        kept?.takeIf { it.first == id && now - keptAt < KEEP_SONGS_MS }?.let { return it.second }
        val songs = container.library.playlistSongs(id).distinctBy { it.id }
        kept = id to songs
        keptAt = now
        return songs
    }

    /** An artist's songs kept for a moment (by album, the newest first), for the pages. */
    private var keptArtist: Pair<String, List<com.rubengb.kalena.domain.model.Song>>? = null
    private var keptArtistAt = 0L

    private suspend fun artistSongs(id: String): List<com.rubengb.kalena.domain.model.Song> {
        val now = System.currentTimeMillis()
        keptArtist?.takeIf { it.first == id && now - keptArtistAt < KEEP_SONGS_MS }?.let { return it.second }
        val songs = container.library.artistSongsNewestFirst(id).distinctBy { it.id }
        keptArtist = id to songs
        keptArtistAt = now
        return songs
    }

    /** A page of an artist's songs for their screen on the watch: title and album. */
    private suspend fun artistPage(request: WearPageRequest): WearSongPage =
        page(request.id, artistSongs(request.id), request) { it.album }

    /** An album's songs kept for a moment, in the album's order. */
    private var keptAlbum: Pair<String, List<com.rubengb.kalena.domain.model.Song>>? = null
    private var keptAlbumAt = 0L

    private suspend fun albumSongs(id: String): List<com.rubengb.kalena.domain.model.Song> {
        val now = System.currentTimeMillis()
        keptAlbum?.takeIf { it.first == id && now - keptAlbumAt < KEEP_SONGS_MS }?.let { return it.second }
        val songs = container.library.albumSongs(id).distinctBy { it.id }
        keptAlbum = id to songs
        keptAlbumAt = now
        return songs
    }

    /** A page of an album's songs for its screen on the watch: title, track and disc. */
    private suspend fun albumPage(request: WearPageRequest): WearSongPage {
        val songs = albumSongs(request.id)
        val start = request.start.coerceIn(0, songs.size)
        val end = (start + request.limit.coerceIn(1, 100)).coerceAtMost(songs.size)
        return WearSongPage(
            id = request.id,
            start = start,
            total = songs.size,
            durationMs = songs.sumOf { it.durationMs },
            songs = songs.subList(start, end).map { WearItem(WearKind.SONG, it.id, it.title, track = it.trackNumber, disc = it.discNumber) },
        )
    }

    /**
     * A page of the queue for the watch's «Cola»: the song playing first, then the next ones in
     * the order they will play (shuffle included), each song once, with its place in the queue.
     */
    private fun queuePage(request: WearPageRequest): WearSongPage {
        val s = container.player.state.value
        val from = s.queue.indexOfFirst { it.index == s.currentIndex }.coerceAtLeast(0)
        val entries = s.queue.drop(from).distinctBy { it.song.id }
        val start = request.start.coerceIn(0, entries.size)
        val end = (start + request.limit.coerceIn(1, 100)).coerceAtMost(entries.size)
        return WearSongPage(
            id = "queue",
            start = start,
            total = entries.size,
            songs = entries.subList(start, end).map { WearItem(WearKind.SONG, it.song.id, it.song.title, it.song.artistLine, queueIndex = it.index) },
        )
    }

    /** A page of a playlist's songs, in its order in Jellyfin (the watch loads them bit by bit). */
    private suspend fun page(request: WearPageRequest): WearSongPage =
        page(request.id, playlistSongs(request.id), request) { it.artistLine }

    private fun page(
        id: String,
        songs: List<com.rubengb.kalena.domain.model.Song>,
        request: WearPageRequest,
        subtitle: (com.rubengb.kalena.domain.model.Song) -> String?,
    ): WearSongPage {
        val start = request.start.coerceIn(0, songs.size)
        val end = (start + request.limit.coerceIn(1, 100)).coerceAtMost(songs.size)
        return WearSongPage(
            id = id,
            start = start,
            total = songs.size,
            durationMs = songs.sumOf { it.durationMs },
            songs = songs.subList(start, end).map { WearItem(WearKind.SONG, it.id, it.title, subtitle(it)) },
        )
    }

    private suspend fun search(query: String): WearSearchResults {
        val r = container.library.search(query)
        return WearSearchResults(
            query = r.query,
            artists = r.artists.take(5).map { WearItem(WearKind.ARTIST, it.id, it.name) },
            albums = r.albums.take(6).map { WearItem(WearKind.ALBUM, it.id, it.title, it.artistLine) },
            playlists = r.playlists.take(5).map { WearItem(WearKind.PLAYLIST, it.id, it.name) },
            songs = r.songs.take(10).map { WearItem(WearKind.SONG, it.id, it.title, it.artistLine) },
        )
    }

    // ------------------------------------------------------------------------------ Playback

    /** Starts what [request] says on the phone; a sentence for the watch when it could not. */
    private suspend fun play(request: WearPlayRequest): String? {
        if (!container.player.ensureConnected()) return "Abre Kalena en el móvil para empezar a reproducir."
        val item = request.item
        val library = container.library
        val (songs, context) = when (item.kind) {
            WearKind.PLAYLIST -> playlistSongs(item.id) to PlaybackContext(ContextType.PLAYLIST, item.id, item.title)
            WearKind.ALBUM -> albumSongs(item.id) to PlaybackContext(ContextType.ALBUM, item.id, item.title)
            // From a song of their screen on the watch: in that screen's order (13-oct).
            WearKind.ARTIST -> (if (request.newestFirst) artistSongs(item.id) else library.artistSongsAlbumOrder(item.id).distinctBy { it.id }) to
                PlaybackContext(ContextType.ARTIST, item.id, item.title)
            WearKind.SONG -> listOf(library.song(item.id).song) to PlaybackContext(ContextType.SONG, item.id, item.title)
            // A mix of Inicio (watch 1.8.0): built now, as when it is touched on the phone.
            WearKind.MIX -> {
                val mix = mix(item.id) ?: return "Esta mezcla ya no está. Abre Inicio en el móvil."
                library.mixSongs(mix.source) to PlaybackContext(ContextType.MIX, null, mix.title)
            }
            else -> return "Actualiza Kalena en el móvil."
        }
        if (songs.isEmpty()) return "No hay canciones para reproducir."
        container.player.play(songs, request.startIndex.coerceIn(0, songs.size - 1), context, shuffle = request.shuffle)
        return null
    }

    /** Does what the watch asked; a sentence for the watch when it could not. */
    private suspend fun control(control: WearControl): String? {
        val player = container.player
        val timer = container.sleepTimer
        // Controlling another device (watch 1.8.0): its own volume, 0 to 100.
        val remote = container.connect.controlling.value
        if (remote != null && control.action in listOf(WearAction.VOLUME_UP, WearAction.VOLUME_DOWN, WearAction.VOLUME_SET)) {
            val now = remote.volume ?: 50
            val to = when (control.action) {
                WearAction.VOLUME_UP -> now + 5
                WearAction.VOLUME_DOWN -> now - 5
                else -> control.volumeStep ?: now
            }
            container.connect.setRemoteVolume(to.coerceIn(0, 100))
            return null
        }
        when (control.action) {
            WearAction.TOGGLE -> if (player.ensureConnected()) player.togglePlayPauseThere()
            WearAction.NEXT -> player.next()
            WearAction.PREVIOUS -> player.previous()
            WearAction.SHUFFLE -> player.setShuffle(!player.state.value.shuffle)
            WearAction.REPEAT -> player.cycleRepeat()
            WearAction.FAVORITE -> player.state.value.current?.let { song ->
                val now = container.favorites.overrides.value[song.id] ?: song.isFavorite
                container.library.setFavorite(song.id, !now)
            }
            WearAction.SLEEP_MINUTES -> control.minutes?.takeIf { it > 0 }?.let { timer.start(it) }
            WearAction.SLEEP_END_OF_SONG -> timer.startEndOfSong()
            WearAction.SLEEP_OFF -> timer.cancel()
            WearAction.VOLUME_UP -> audio().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            WearAction.VOLUME_DOWN -> audio().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
            WearAction.VOLUME_SET -> control.volumeStep?.let {
                val max = audio().getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio().setStreamVolume(AudioManager.STREAM_MUSIC, it.coerceIn(0, max), 0)
            }
            WearAction.SEEK -> control.positionMs?.let { player.seekTo(it.coerceAtLeast(0)) }
            WearAction.RESUME -> return resume()
            WearAction.SKIP_TO -> control.queueIndex?.let { player.skipTo(it) }
            WearAction.PLAY_AT -> return playAt(control.queueIndex, control.positionMs ?: 0)
        }
        return null
    }

    /**
     * The last song, where it was and with the same queue (watch 1.3.0): wakes Kalena's player,
     * which loads the saved queue by itself, and plays it. Says why when it cannot.
     */
    private suspend fun resume(): String? {
        val player = container.player
        if (!player.ensureConnected()) return "Abre Kalena en el móvil."
        if (player.state.value.current == null) {
            // The player loads the saved queue as it starts: a moment.
            withTimeoutOrNull(RESUME_WAIT_MS) { player.state.first { it.current != null } }
                ?: return if (container.queuePersistence.load() == null) "No hay nada que retomar." else "Abre Kalena en el móvil."
        }
        if (container.endpoints.awaitConnected(SERVER_WAIT_MS) == null) return "El servidor no está disponible ahora."
        if (!player.state.value.isPlaying) player.togglePlayPauseThere()
        // It really started? (Android can stop a closed app from playing from the background.)
        val started = withTimeoutOrNull(START_WAIT_MS) { player.state.first { it.isPlaying || (it.playWhenReady && it.isBuffering) } }
        return if (started == null) "Abre Kalena en el móvil." else null
    }

    /**
     * The music passes to the watch's speaker (watch 1.7.0): what plays and what comes next (in
     * the order it plays), from where it was; the phone pauses. With the server's address in use
     * now and the session's header, so the watch asks Jellyfin itself (only for this; see
     * [WearHandoff]). Nothing of it is written to any log.
     */
    private suspend fun handoff(): WearResponse {
        val player = container.player
        if (!player.ensureConnected()) return WearResponse(error = "Abre Kalena en el móvil.")
        val s = player.state.value
        if (s.current == null) return WearResponse(error = "No suena nada en el móvil.")
        val connected = container.endpoints.awaitConnected(SERVER_WAIT_MS) ?: return WearResponse(error = "El servidor no está disponible ahora.")
        val server = connected.endpoint.url.toString().let { if (it.endsWith("/")) it else "$it/" }
        val from = s.queue.indexOfFirst { it.index == s.currentIndex }.coerceAtLeast(0)
        val songs = s.queue.drop(from).take(HANDOFF_SONGS).map { e ->
            com.rubengb.kalena.wearlink.WearHandoffSong(
                id = e.song.id,
                title = e.song.title,
                artist = e.song.artistLine,
                artKey = e.song.artwork?.let(WearStates::artKey),
                durationMs = e.song.durationMs,
                queueIndex = e.index,
            )
        }
        val position = player.positionOnMain().coerceAtLeast(0)
        if (s.isPlaying) player.pauseLocal()
        return WearResponse(
            handoff = com.rubengb.kalena.wearlink.WearHandoff(
                server = server,
                authorization = container.sessionManager.authorizationHeader(),
                deviceId = container.identity.deviceId,
                songs = songs,
                positionMs = position,
                contextTitle = s.currentContext?.title,
                shuffle = s.shuffle,
                repeat = when (s.repeatMode) {
                    androidx.media3.common.Player.REPEAT_MODE_ONE -> 1
                    androidx.media3.common.Player.REPEAT_MODE_ALL -> 2
                    else -> 0
                },
            ),
        )
    }

    /** Back from the watch's speaker (watch 1.7.0): that song of the queue, from there, playing. */
    private suspend fun playAt(queueIndex: Int?, positionMs: Long): String? {
        val player = container.player
        if (!player.ensureConnected()) return "Abre Kalena en el móvil."
        if (queueIndex != null && queueIndex != player.state.value.currentIndex) player.skipTo(queueIndex)
        player.seekTo(positionMs.coerceAtLeast(0))
        if (!player.state.value.isPlaying) player.togglePlayPauseThere()
        return null
    }

    /** The state once the player has had a moment to do what was asked. */
    private suspend fun settledState(): WearState {
        delay(350)
        return state()
    }

    private suspend fun state(): WearState = WearStates.build(this, container)

    private fun audio(): AudioManager = getSystemService(AudioManager::class.java)

    /**
     * The cover the watch asks for by its [key] (watch 1.6.0, Jorge's note of 16-oct, point 13:
     * asking for «what plays now» could bring the next song's cover when they changed quickly, and
     * the watch kept it under the wrong song). Small and still; empty without one. An older watch
     * sends no key: what plays now.
     */
    private suspend fun art(key: String): ByteArray {
        // A station's logo (watch 1.13.2 era, Jorge's review of 2.46.0, points 5 and 6): its key holds
        // no address; a station no longer added has none (the watch keeps its placeholder).
        if (com.rubengb.kalena.data.radio.Radio.isRadio(key)) {
            val radio = WearStates.radioRefForKey(container, key) ?: return ByteArray(0)
            return WearStates.stillJpeg(this, container, radio, null, WearStates.ART_SIZE)
        }
        val ref = WearStates.refForKey(key) ?: WearStates.currentArt(container) ?: return ByteArray(0)
        return WearStates.stillJpeg(this, container, ref, null, WearStates.ART_SIZE)
    }

    /**
     * The cover of a playlist (the one chosen on the phone, if any), album, artist or song, as
     * the phone shows it, always still; empty when it has none (the watch keeps its coloured tile).
     */
    private suspend fun cover(request: WearCoverRequest): ByteArray {
        // Up to the watch's whole width (watch 1.17.0: Inicio's cards and a page's cover).
        val size = request.size.coerceIn(48, 480)
        // A mix (watch 1.8.0): the first cover of its songs, as on the phone.
        if (request.kind == WearKind.MIX) {
            val ref = mix(request.id)?.covers?.firstOrNull() ?: return ByteArray(0)
            return WearStates.stillJpeg(this, container, ref, null, size)
        }
        // A song (the watch's queue, 1.8.0): its album's cover, as everywhere else.
        if (request.kind == WearKind.SONG) {
            val ref = runCatching { container.library.song(request.id).song.artwork }.getOrNull() ?: ArtworkRef(request.id, null)
            return WearStates.stillJpeg(this, container, ref, null, size)
        }
        val local = if (request.kind == WearKind.PLAYLIST) container.settings.current.localPlaylistCovers[request.id] else null
        val file = local?.let { java.io.File(it) }?.takeIf { it.exists() }
        return WearStates.stillJpeg(this, container, if (file == null) ArtworkRef(request.id, null) else null, file, size)
    }

    private fun <T> decode(bytes: ByteArray, serializer: kotlinx.serialization.KSerializer<T>): T =
        WearJson.decodeFromString(serializer, bytes.decodeToString())

    private fun reply(response: WearResponse): ByteArray =
        WearJson.encodeToString(WearResponse.serializer(), response).encodeToByteArray()

    companion object {
        private const val ANSWER_WITHIN_MS = 12_000L
        private const val KEEP_SONGS_MS = 60_000L
        /** Inicio for the watch: fresh if it comes in this long. */
        private const val HOME_WAIT_MS = 4_000L
        /** Inicio read this recently is used as it is. */
        private const val HOME_FRESH_MS = 10 * 60_000L
        /** How soon Inicio is asked again when the last read did not end well. */
        private const val HOME_RETRY_MS = 60_000L
        /** Playlists and other things per section of the watch's start. */
        private const val HOME_PLAYLISTS = 8
        private const val HOME_ITEMS = 8
        private const val RESUME_WAIT_MS = 6_000L
        private const val SERVER_WAIT_MS = 4_000L
        private const val START_WAIT_MS = 5_000L
        /** Songs the watch takes with it (the one playing and the next ones). */
        private const val HANDOFF_SONGS = 100
    }
}
