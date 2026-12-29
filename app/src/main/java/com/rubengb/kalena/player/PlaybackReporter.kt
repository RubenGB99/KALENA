package com.rubengb.kalena.player

import com.rubengb.kalena.data.radio.Radio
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

    /**
     * Where the song being left was when the player moved on (3.10.0, Rubén 22-dic: «que al escuchar
     * la canción al 90 %-100 % cuente como reproducción»). By the time [onMediaItemTransition] comes,
     * [Player.currentPosition] is already the next song's (about 0), so a song skipped at 95 % was
     * reported as left at the start and never counted; the player tells where the old one was in
     * [onPositionDiscontinuity], which comes first.
     */
    private var leftAt: Pair<String, Long>? = null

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
        val left = leftAt?.takeIf { it.first == previous?.song?.id }?.second
        leftAt = null
        if (previous != null && previous.song.id == mediaItem?.mediaId && reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
            finish(completed = true)
        } else {
            finish(completed = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO, positionMs = left,
                // Stopped by a cut or a file that failed, it is Kalena that moves on, not the user.
                skipped = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && player.playbackState != Player.STATE_IDLE)
        }
        mediaItem?.let { begin(it) }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        // The queue had ended and the same song sounds again: another listen (3.12.5). The player does
        // not say it changed songs, so it was neither reported nor counted. Only from its beginning: going
        // back a little after the end is not another listen.
        if (isPlaying && current == null && player.currentPosition < 15_000L) player.currentMediaItem?.let { begin(it) }
        report { sink, event -> sink.onProgress(event) }
        if (isPlaying) startProgressLoop() else progressJob?.cancel()
    }

    /** A seek is reported at once, so other devices (Kalena Connect) see the new position. */
    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        // Leaving the song (skipped, removed from the queue…): where it was, for [finish].
        val old = oldPosition.mediaItem?.mediaId
        if (old != null && old == current?.song?.id && old != newPosition.mediaItem?.mediaId) leftAt = old to oldPosition.positionMs
        if (reason == Player.DISCONTINUITY_REASON_SEEK && old == newPosition.mediaItem?.mediaId) report { sink, event -> sink.onProgress(event) }
    }

    /** Shuffle and repeat too, so a device following this one (Kalena Connect) shows them at once. */
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        report { sink, event -> sink.onProgress(event) }
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        report { sink, event -> sink.onProgress(event) }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) finish(completed = true)
    }

    private fun begin(item: MediaItem) {
        val song = MediaItems.song(item) ?: return
        // A radio station is not Jellyfin's: neither reported nor kept in the listening history (Recap).
        if (Radio.isRadio(song.id)) {
            current = null
            return
        }
        val transcoded = MediaItems.delivery(item)?.method == DeliveryMethod.TRANSCODED
        current = Tracked(song, UUID.randomUUID().toString().replace("-", ""), transcoded)
        report { sink, event -> sink.onStart(event) }
        if (player.isPlaying) startProgressLoop()
    }

    private fun finish(completed: Boolean, positionMs: Long? = null, skipped: Boolean = false) {
        val tracked = current ?: return
        val event = eventFor(tracked, if (completed) tracked.song.durationMs else positionMs ?: player.currentPosition).copy(skipped = skipped)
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
        queue = queueAround(),
    )

    /** The queue in play order (up to 100 songs from a little before the current one). */
    private fun queueAround(): List<String> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val shuffle = player.shuffleModeEnabled
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(shuffle)
        while (index != androidx.media3.common.C.INDEX_UNSET && order.size < timeline.windowCount) {
            order += index
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
        }
        val at = order.indexOf(player.currentMediaItemIndex).coerceAtLeast(0)
        val from = (at - 10).coerceAtLeast(0)
        return order.subList(from, (from + 100).coerceAtMost(order.size)).map { player.getMediaItemAt(it).mediaId }
    }
}
