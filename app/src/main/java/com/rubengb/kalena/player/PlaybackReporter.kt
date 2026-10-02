package com.rubengb.kalena.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.scrobble.PlayEvent
import com.rubengb.kalena.player.scrobble.ScrobbleSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Translates player events into play-tracking events (start / progress every 10 s / stop) for
 * all [ScrobbleSink]s. Jellyfin uses them to update play counts, "last played" (which feeds the
 * "recently played" sections) and the dashboard's now-playing view.
 */
class PlaybackReporter(
    private val player: Player,
    /** Main-thread scope: the player may only be read from its application thread. */
    private val scope: CoroutineScope,
    /** Long-lived scope for network reports (survives the service being destroyed). */
    private val ioScope: CoroutineScope,
    private val sinks: List<ScrobbleSink>,
) : Player.Listener {

    /** Reports are sent strictly in order (start → progress → stop). */
    private val serial = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private var current: Tracked? = null
    private var progressJob: Job? = null

    private data class Tracked(val song: Song, val playSessionId: String, val transcoded: Boolean)

    fun start() {
        player.addListener(this)
        player.currentMediaItem?.let { begin(it) }
    }

    fun stop() {
        player.removeListener(this)
        finish(completed = false)
        progressJob?.cancel()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val previous = current
        if (previous != null && previous.song.id == mediaItem?.mediaId &&
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
        ) {
            return // Same song, only its metadata/queue changed.
        }
        if (previous != null && previous.song.id == mediaItem?.mediaId && reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
            finish(completed = true)
        } else {
            finish(completed = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        }
        mediaItem?.let { begin(it) }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        report { sink, event -> sink.onProgress(event) }
        if (isPlaying) startProgressLoop() else progressJob?.cancel()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) finish(completed = true)
    }

    private fun begin(item: MediaItem) {
        val song = MediaItems.song(item) ?: return
        val transcoded = MediaItems.delivery(item)?.method == DeliveryMethod.TRANSCODED
        current = Tracked(song, UUID.randomUUID().toString().replace("-", ""), transcoded)
        report { sink, event -> sink.onStart(event) }
        if (player.isPlaying) startProgressLoop()
    }

    private fun finish(completed: Boolean) {
        val tracked = current ?: return
        val event = eventFor(tracked, if (completed) tracked.song.durationMs else player.currentPosition)
        current = null
        ioScope.launch(serial) { sinks.forEach { it.onStop(event, completed) } }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(10_000)
                report { sink, event -> sink.onProgress(event) }
            }
        }
    }

    private fun report(action: suspend (ScrobbleSink, PlayEvent) -> Unit) {
        val tracked = current ?: return
        val event = eventFor(tracked, player.currentPosition)
        ioScope.launch(serial) { sinks.forEach { action(it, event) } }
    }

    private fun eventFor(tracked: Tracked, positionMs: Long) = PlayEvent(
        song = tracked.song,
        playSessionId = tracked.playSessionId,
        positionMs = positionMs.coerceAtLeast(0),
        isPaused = !player.isPlaying,
        transcoded = tracked.transcoded,
        repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> "RepeatOne"
            Player.REPEAT_MODE_ALL -> "RepeatAll"
            else -> "RepeatNone"
        },
        shuffle = player.shuffleModeEnabled,
    )
}
