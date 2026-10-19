package com.rubengb.kalena.widget

import android.app.Application
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.player.PlayerConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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

    fun start() {
        scope.launch {
            player.state
                .map { Triple(it.current, it.isPlaying, it.currentContext) }
                .distinctUntilChanged { a, b -> a.first?.id == b.first?.id && a.second == b.second && a.third == b.third }
                .collect { (song, playing, context) ->
                    if (!hasWidget()) return@collect
                    try {
                        if (context?.type == ContextType.PLAYLIST && context.id != null) WidgetStore.usedPlaylist(app, context.id)
                        if (song != null) {
                            val old = WidgetStore.song(app)
                            val colour = if (old?.id == song.id) old.colour else coverColour(song.artwork)
                            if (old?.id != song.id) saveCover(song.artwork)
                            WidgetStore.saveSong(app, WidgetStore.Song(song.id, song.title, song.artistLine, playing, colour))
                        } else {
                            // Nothing playing: the last song stays, to go on with one touch.
                            WidgetStore.song(app)?.let { WidgetStore.saveSong(app, it.copy(playing = false)) }
                        }
                        refreshPlaylists()
                        KalenaWidget().updateAll(app)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Next change.
                    }
                }
        }
    }

    /** A widget was just put on the screen: fill it at once. */
    fun refreshNow() {
        scope.launch {
            runCatching {
                playlistsAt = 0L
                val s = player.state.value
                s.current?.let { song ->
                    saveCover(song.artwork)
                    WidgetStore.saveSong(app, WidgetStore.Song(song.id, song.title, song.artistLine, s.isPlaying, coverColour(song.artwork)))
                }
                refreshPlaylists()
                KalenaWidget().updateAll(app)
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

    private suspend fun saveCover(ref: ArtworkRef?) {
        val file = WidgetStore.coverFile(app)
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
            .decoderFactory(coil.decode.BitmapFactoryDecoder.Factory())
            .build()
        return ((app.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
    }

    private companion object {
        const val COVER_PX = 256
        const val PLAYLIST_PX = 160
        const val PLAYLISTS_EVERY_MS = 10 * 60_000L
    }
}
