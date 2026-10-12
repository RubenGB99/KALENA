package com.rubengb.kalena.wear

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
                control(decode(request, WearControl.serializer()))
                reply(WearResponse(state = settledState()))
            }
            WearPaths.STATE -> reply(WearResponse(state = state()))
            WearPaths.ART -> art()
            WearPaths.PLAYLIST -> reply(WearResponse(page = page(decode(request, WearPageRequest.serializer()))))
            WearPaths.COVER -> cover(decode(request, WearCoverRequest.serializer()))
            else -> reply(WearResponse(error = "Actualiza Kalena en el móvil."))
        }
    }

    // ------------------------------------------------------------------------------ Library

    /** The playlists in the order the person has on the phone. */
    private suspend fun playlists(): List<WearPlaylist> {
        val all = container.library.playlists()
        return container.playlistOrder.order.value.apply(all).map { WearPlaylist(it.id, it.name, it.songCount) }
    }

    /** The songs of a playlist kept for a moment, so its pages do not ask Jellyfin each time. */
    private var kept: Pair<String, List<com.rubengb.kalena.domain.model.Song>>? = null
    private var keptAt = 0L

    private suspend fun playlistSongs(id: String): List<com.rubengb.kalena.domain.model.Song> {
        val now = System.currentTimeMillis()
        kept?.takeIf { it.first == id && now - keptAt < KEEP_SONGS_MS }?.let { return it.second }
        val songs = container.library.playlistSongs(id)
        kept = id to songs
        keptAt = now
        return songs
    }

    /** A page of a playlist's songs, in its order in Jellyfin (the watch loads them bit by bit). */
    private suspend fun page(request: WearPageRequest): WearSongPage {
        val songs = playlistSongs(request.id)
        val start = request.start.coerceIn(0, songs.size)
        val end = (start + request.limit.coerceIn(1, 100)).coerceAtMost(songs.size)
        return WearSongPage(
            id = request.id,
            start = start,
            total = songs.size,
            durationMs = songs.sumOf { it.durationMs },
            songs = songs.subList(start, end).map { WearItem(WearKind.SONG, it.id, it.title, it.artistLine) },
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
            WearKind.ALBUM -> library.albumSongs(item.id) to PlaybackContext(ContextType.ALBUM, item.id, item.title)
            WearKind.ARTIST -> library.artistSongs(item.id, shuffle = false) to PlaybackContext(ContextType.ARTIST, item.id, item.title)
            WearKind.SONG -> listOf(library.song(item.id).song) to PlaybackContext(ContextType.SONG, item.id, item.title)
            else -> return "Actualiza Kalena en el móvil."
        }
        if (songs.isEmpty()) return "No hay canciones para reproducir."
        container.player.play(songs, request.startIndex.coerceIn(0, songs.size - 1), context, shuffle = request.shuffle)
        return null
    }

    private suspend fun control(control: WearControl) {
        val player = container.player
        val timer = container.sleepTimer
        when (control.action) {
            WearAction.TOGGLE -> if (player.ensureConnected()) player.togglePlayPause()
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
        }
    }

    /** The state once the player has had a moment to do what was asked. */
    private suspend fun settledState(): WearState {
        delay(350)
        return state()
    }

    private fun state(): WearState {
        val s = container.player.state.value
        val song = s.current
        val timer = container.sleepTimer.state.value
        val context = s.currentContext
        return WearState(
            songId = song?.id,
            title = song?.title,
            artist = song?.artistLine,
            isPlaying = s.isPlaying || (s.playWhenReady && s.isBuffering),
            shuffle = s.shuffle,
            repeat = s.repeatMode,
            favorite = song?.let { container.favorites.overrides.value[it.id] ?: it.isFavorite } ?: false,
            contextKind = when (context?.type) {
                ContextType.PLAYLIST -> WearKind.PLAYLIST
                ContextType.ALBUM -> WearKind.ALBUM
                ContextType.ARTIST -> WearKind.ARTIST
                ContextType.SONG -> WearKind.SONG
                else -> null
            },
            contextId = context?.id,
            contextTitle = context?.title,
            sleepMinutesLeft = timer?.minutesLeft(),
            sleepEndOfSong = timer?.endOfSong == true,
            artKey = song?.artwork?.let { "${it.itemId}:${it.tag}" },
            positionMs = if (song != null) container.player.currentPositionNow().coerceAtLeast(0) else 0,
            durationMs = s.durationMs.takeIf { it > 0 } ?: song?.durationMs ?: 0,
            volume = audio().let { a ->
                val max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                a.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            },
        )
    }

    private fun audio(): AudioManager = getSystemService(AudioManager::class.java)

    /** The cover of what is playing, small (the watch shows it dimmed); empty without one. */
    private suspend fun art(): ByteArray {
        val ref = container.player.state.value.current?.artwork ?: return ByteArray(0)
        return jpeg(JellyfinUrls.image(ref.itemId, ref.tag, ART_SIZE, ref.type), ART_SIZE)
    }

    /**
     * The cover of a playlist (the one chosen on the phone, if any), album, artist or song, as
     * the phone shows it; empty when it has none (the watch keeps its coloured tile).
     */
    private suspend fun cover(request: WearCoverRequest): ByteArray {
        val size = request.size.coerceIn(48, 240)
        val local = if (request.kind == WearKind.PLAYLIST) container.settings.current.localPlaylistCovers[request.id] else null
        val data: Any = local?.let { java.io.File(it) }?.takeIf { it.exists() }
            ?: JellyfinUrls.image(request.id, null, size)
        return jpeg(data, size)
    }

    private suspend fun jpeg(data: Any, size: Int): ByteArray {
        val request = ImageRequest.Builder(this)
            .data(data)
            .size(size)
            .allowHardware(false)
            .build()
        val bitmap = (container.imageLoader.execute(request) as? SuccessResult)?.drawable
            ?.let { (it as? BitmapDrawable)?.bitmap } ?: return ByteArray(0)
        return withContext(Dispatchers.Default) {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                out.toByteArray()
            }
        }
    }

    private fun <T> decode(bytes: ByteArray, serializer: kotlinx.serialization.KSerializer<T>): T =
        WearJson.decodeFromString(serializer, bytes.decodeToString())

    private fun reply(response: WearResponse): ByteArray =
        WearJson.encodeToString(WearResponse.serializer(), response).encodeToByteArray()

    companion object {
        private const val ANSWER_WITHIN_MS = 12_000L
        private const val ART_SIZE = 320
        private const val KEEP_SONGS_MS = 60_000L
    }
}
