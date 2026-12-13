package com.rubengb.kalena.widget

import android.app.Application
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.allowHardware
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.player.PlayerConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the home-screen widget up to date (Jorge's note of 16-oct, point 14): when the song changes
 * or plays/pauses (from the app, the watch or the notification, all through the same player) and
 * nothing else, so it costs no battery in between. Only while there is a widget on the screen.
 */
class WidgetUpdater(
    private val app: Application,
    private val scope: CoroutineScope,
    private val player: PlayerConnection,
    private val library: LibraryRepository,
) {
    private var playlistsAt = 0L

    /** Changing the style (Galaxy ⇄ Material) draws the widget again in the other look. */
    fun watchStyle(styles: kotlinx.coroutines.flow.Flow<Any>) {
        scope.launch {
            styles.distinctUntilChanged().drop(1).collect {
                if (hasWidget()) runCatching { WidgetStore.changes.value = WidgetStore.changes.value + 1; refreshNow() }
            }
        }
    }

    fun start() {
        scope.launch {
            player.state
                .map { st ->
                    // «Repetir todo»: after the last, the first again (as the service counts them).
                    val ahead = st.upcoming + if (st.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ALL) st.queue.takeWhile { it.index != st.currentIndex } else emptyList()
                    Triple(st.current, st.isPlaying, st.currentContext) to ahead.take(UP_NEXT).map { e -> WidgetStore.UpNext(e.song.title, e.song.artistLine) }
                }
                .distinctUntilChanged { (a, an), (b, bn) -> a.first?.id == b.first?.id && a.first?.artwork == b.first?.artwork && a.second == b.second && a.third == b.third && an == bn }
                .collect { (change, next) ->
                    latest = change
                    latestUpNext = next
                    if (!hasWidget()) return@collect
                    try {
                        refreshLatest()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Next change.
                    }
                }
        }
    }

    /**
     * From the playback service itself (2.34.1): with Kalena in the background its connection to
     * the player is let go, so [start] no longer hears a pause or a new song from the notification
     * or the headphones and the widget stayed on «pause» (Rubén, 20-oct). The service always does.
     */
    fun fromService(item: androidx.media3.common.MediaItem?, playing: Boolean, upNext: List<androidx.media3.common.MediaItem>? = null) {
        val next = upNext?.mapNotNull { com.rubengb.kalena.player.MediaItems.song(it) }?.take(UP_NEXT)?.map { WidgetStore.UpNext(it.title, it.artistLine) }
        // The same as the last one heard from the service (shuffle, a queue that grows at its end):
        // not drawn again (review: each redraw sends the pictures again).
        val key = listOf(item?.mediaId, playing, next ?: latestUpNext)
        if (key == lastFromService) return
        lastFromService = key
        // The latest one is what is drawn, even if two changes in a row are saved out of order.
        latest = Triple(com.rubengb.kalena.player.MediaItems.song(item), playing, com.rubengb.kalena.player.MediaItems.context(item))
        if (next != null) latestUpNext = next
        scope.launch {
            if (!hasWidget()) return@launch
            try {
                refreshLatest()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Next change.
            }
        }
    }

    /** Draws the last change heard, from the app or the service. */
    private suspend fun refreshLatest() = refreshing.withLock {
        val (song, playing, context) = latest ?: return@withLock
        refreshLocked(song, playing, context)
    }

    /** The last change heard (from the app's player or the service), set in the order they come. */
    @Volatile private var latest: Triple<com.rubengb.kalena.domain.model.Song?, Boolean, com.rubengb.kalena.domain.model.PlaybackContext?>? = null

    @Volatile private var lastFromService: List<Any?>? = null

    /** The next songs heard last («A continuación», 3.6.35). */
    @Volatile private var latestUpNext: List<WidgetStore.UpNext> = emptyList()

    /** One at a time: the app and the service may both ask at once. */
    private val refreshing = kotlinx.coroutines.sync.Mutex()

    /** Saves what the widget shows for [song] playing from [context] and redraws it (under [refreshing]). */
    private suspend fun refreshLocked(song: com.rubengb.kalena.domain.model.Song?, playing: Boolean, context: com.rubengb.kalena.domain.model.PlaybackContext?) {
        if (context?.type == ContextType.PLAYLIST && context.id != null) WidgetStore.usedPlaylist(app, context.id)
        if (song != null) {
            val old = WidgetStore.song(app)
            // The song and play/pause at once (Jorge, 13-dic, video: the widget stuck on an old song
            // with ▶ while others played): what can wait for the network (cover, colour, the
            // playlist's cover) comes after, each with a time limit, and never holds this one back.
            if (old?.id != song.id || old.playing != playing || old.upNext != latestUpNext) {
                WidgetStore.saveSong(
                    app,
                    (old ?: WidgetStore.Song(song.id, song.title, song.artistLine, playing, KalenaWidget.DEFAULT_COLOUR))
                        .copy(id = song.id, title = song.title, artist = song.artistLine, playing = playing, upNext = latestUpNext, art = if (old?.id == song.id) old.art else null),
                )
                redraw()
            }
            val kind = when (context?.type) {
                ContextType.PLAYLIST -> KIND_PLAYLIST
                ContextType.ALBUM -> KIND_ALBUM
                else -> null
            }
            val contextId = context?.id?.takeIf { kind != null }
            // The cover the song has now (its tag changes when it is changed in Jellyfin: Jorge's
            // note of 20-oct, point 1, the widget kept the old one while the song was the same).
            val art = song.artwork?.still()?.let { "${it.itemId}:${it.type}:${it.tag}" }
            val newArt = old?.id != song.id || old.art != art || !WidgetStore.coverFile(app).exists()
            val sameContext = old != null && old.contextId == contextId && old.contextKind == kind && !(kind == KIND_ALBUM && newArt)
            // A new playlist or album: its cover and colour (asked once, not on every song).
            val newContext = kind != null && (!sameContext || !WidgetStore.contextCoverFile(app).exists())
            val contextArt = if (!newContext) null else when (kind) {
                KIND_PLAYLIST -> slow { library.playlists().firstOrNull { it.id == contextId }?.artwork }
                else -> song.artwork
            }
            // The colour of what the widget shows big: the playlist's or album's cover, or the song's.
            val colour = when {
                kind != null && !newContext -> old!!.colour
                kind != null -> slow { coverColour(contextArt ?: song.artwork) } ?: old?.colour ?: KalenaWidget.DEFAULT_COLOUR
                !newArt && old?.contextKind == null -> old!!.colour
                else -> slow { coverColour(song.artwork) } ?: old?.colour ?: KalenaWidget.DEFAULT_COLOUR
            }
            // Not saved in time: no picture rather than the one of the song before (it is asked again next time).
            if (newArt && slow { saveCover(song.artwork) } == null) WidgetStore.coverFile(app).delete()
            if (newContext && slow { saveCover(contextArt, WidgetStore.contextCoverFile(app)) } == null) WidgetStore.contextCoverFile(app).delete()
            WidgetStore.saveSong(
                app,
                WidgetStore.Song(song.id, song.title, song.artistLine, playing, colour, kind, contextId, context?.title?.takeIf { kind != null }, art, latestUpNext),
            )
        } else {
            // Nothing playing: the last song stays, to go on with one touch.
            WidgetStore.song(app)?.let { WidgetStore.saveSong(app, it.copy(playing = false)) }
        }
        // Its playlists unreachable (no network) never leaves the widget showing the old state.
        slow { refreshPlaylists() }
        redraw()
    }

    /** Once per change, for a widget Glance keeps alive (see [WidgetStore.changes]); updateAll for the rest. */
    private suspend fun redraw() {
        WidgetStore.changes.update { it + 1 }
        val done = kotlinx.coroutines.withTimeoutOrNull(SLOW_MS) { runCatching { KalenaWidget().updateAll(app) }.onFailure { if (it is CancellationException) throw it; note("no se pudo dibujar", it) } }
        if (done == null) note("dibujar tardó más de ${SLOW_MS / 1000} s", null)
    }

    /**
     * Something that waits for Jellyfin or the pictures: at most [SLOW_MS], and a failure only skips
     * it. Before, one that never answered held [refreshing] and with it every later change: the
     * widget stayed on one song until Kalena was closed.
     */
    private suspend fun <T> slow(block: suspend () -> T): T? =
        kotlinx.coroutines.withTimeoutOrNull(SLOW_MS) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                note("falló un paso", e)
                null
            }
        }

    /** In the sound log (Ajustes), so the next time it fails we see why. */
    private fun note(what: String, e: Throwable?) {
        runCatching { (app as? com.rubengb.kalena.KalenaApp)?.container?.soundLog?.add("🧩 widget: $what${e?.let { " (${it.javaClass.simpleName}: ${it.message?.take(80)})" }.orEmpty()}") }
    }

    /** A widget was just put on the screen: fill it at once. */
    fun refreshNow() {
        scope.launch {
            runCatching {
                playlistsAt = 0L
                if (latest == null) player.state.value.let { latest = Triple(it.current, it.isPlaying, it.currentContext) }
                refreshLatest()
            }
        }
    }

    private suspend fun hasWidget(): Boolean =
        runCatching { GlanceAppWidgetManager(app).getGlanceIds(KalenaWidget::class.java).isNotEmpty() }.getOrDefault(false)

    /** The last playlists used first, then the rest in the person's order; at most ten, each with its small cover. */
    private suspend fun refreshPlaylists() {
        val now = System.currentTimeMillis()
        val recent = WidgetStore.recentPlaylistIds(app)
        val shown = WidgetStore.playlists(app).map { it.id }
        if (now - playlistsAt < PLAYLISTS_EVERY_MS && recent.take(shown.size) == shown.take(recent.size)) return
        playlistsAt = now
        val all = library.playlists()
        val byId = all.associateBy { it.id }
        val ordered = (recent.mapNotNull { byId[it] } + all.filter { it.id !in recent }).take(WidgetStore.MAX_PLAYLISTS)
        ordered.forEach { p ->
            val file = WidgetStore.playlistCoverFile(app, p.id)
            if (!file.exists()) bitmapOf(p.artwork, PLAYLIST_PX)?.let { WidgetStore.saveBitmap(file, it) }
        }
        WidgetStore.savePlaylists(app, ordered.map { WidgetStore.Playlist(it.id, it.name) })
    }

    private suspend fun saveCover(ref: ArtworkRef?, file: java.io.File = WidgetStore.coverFile(app)) {
        val bmp = bitmapOf(ref?.still(), COVER_PX)
        if (bmp != null) WidgetStore.saveBitmap(file, bmp) else file.delete()
    }

    /** The cover's main colour, darkened just enough for white text. */
    private suspend fun coverColour(ref: ArtworkRef?): Int {
        val r = ref?.still() ?: return KalenaWidget.DEFAULT_COLOUR
        val colours = com.rubengb.kalena.ui.theme.loadColors(app, app.imageLoader, JellyfinUrls.image(r.itemId, r.tag, 96, r.type))
        return colours?.dominant?.toArgb() ?: KalenaWidget.DEFAULT_COLOUR
    }

    private suspend fun bitmapOf(ref: ArtworkRef?, px: Int): Bitmap? {
        val r = ref ?: return null
        val request = ImageRequest.Builder(app)
            .data(JellyfinUrls.image(r.itemId, r.tag, px, r.type))
            .size(px)
            .allowHardware(false)
            .decoderFactory(coil3.decode.BitmapFactoryDecoder.Factory())
            .build()
        return ((app.imageLoader.execute(request) as? SuccessResult)?.image?.asDrawable(app.resources) as? BitmapDrawable)?.bitmap
    }

    companion object {
        /** How many of the next songs the widget keeps. */
        const val UP_NEXT = 6
        const val KIND_PLAYLIST = "playlist"
        const val KIND_ALBUM = "album"
        private const val COVER_PX = 256
        private const val PLAYLIST_PX = 160
        private const val PLAYLISTS_EVERY_MS = 10 * 60_000L
        /** How long a step of the widget may wait for the network or for Android. */
        private const val SLOW_MS = 10_000L
    }
}
