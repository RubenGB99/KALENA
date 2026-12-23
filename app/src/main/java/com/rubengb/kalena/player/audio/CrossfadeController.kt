package com.rubengb.kalena.player.audio

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.MediaItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Crossfade between consecutive tracks.
 *
 * ExoPlayer plays a playlist through a single audio pipeline, which is what makes gapless
 * playback possible but also means it cannot overlap two songs. Crossfade therefore uses a
 * short-lived second player: near the end of a track the next one starts on the secondary
 * player while volumes follow an equal-power curve; once the fade ends the main player (the one
 * attached to the MediaSession, notification and Android Auto) is moved to the same position of
 * the next track and the secondary player is released.
 *
 * Predictable rules when features conflict:
 * - Gapless wins inside continuous albums (consecutive tracks of the same album) when
 *   "Respetar álbumes continuos" is on: no crossfade there.
 * - Repeat-one: no crossfade (the same track would fade into itself).
 * - Shuffle: the fade goes to the next track in shuffle order.
 * - Manual skips, seeks, pauses or queue edits cancel an ongoing fade immediately.
 * - Tracks shorter than twice the fade duration + 5 s are not crossfaded.
 */
class CrossfadeController(
    private val main: ExoPlayer,
    private val mixer: VolumeMixer,
    private val scope: CoroutineScope,
    private val createSecondary: () -> ExoPlayer,
    private val settings: () -> AppSettings,
    private val normalizationFor: (MediaItem) -> Float,
    private val onFadingChanged: (Boolean) -> Unit,
) : Player.Listener {

    private var monitor: Job? = null
    private var fadeJob: Job? = null
    private var secondary: ExoPlayer? = null
    private var targetIndex = C.INDEX_UNSET
    private var handingOff = false

    val isFading: Boolean get() = fadeJob?.isActive == true

    fun start() {
        main.addListener(this)
        monitor = scope.launch {
            while (isActive) {
                check()
                delay(200)
            }
        }
    }

    fun stop() {
        main.removeListener(this)
        monitor?.cancel()
        cancel()
    }

    private fun check() {
        if (isFading) return
        val s = settings()
        if (!s.crossfadeEnabled || s.bitPerfect) return
        if (!main.isPlaying || main.repeatMode == Player.REPEAT_MODE_ONE) return
        val nextIndex = main.nextMediaItemIndex
        // (One song on «Repetir todo»: the next is itself.)
        if (nextIndex == C.INDEX_UNSET || nextIndex == main.currentMediaItemIndex) return
        val fadeMs = s.crossfadeSeconds * 1000L
        val duration = main.duration
        if (duration == C.TIME_UNSET || duration < fadeMs * 2 + 5_000) return
        val remaining = duration - main.currentPosition
        if (remaining > fadeMs || remaining < 500) return
        val current = MediaItems.song(main.currentMediaItem)
        val next = MediaItems.song(main.getMediaItemAt(nextIndex))
        if (s.crossfadeSkipContinuousAlbums && isContinuousAlbum(current, next)) return
        begin(nextIndex, remaining)
    }

    private fun begin(nextIndex: Int, fadeDurationMs: Long) {
        val nextItem = main.getMediaItemAt(nextIndex)
        targetIndex = nextIndex
        val sec = createSecondary().also { secondary = it }
        sec.volume = 0f
        sec.setMediaItem(nextItem)
        sec.prepare()
        sec.playWhenReady = true
        onFadingChanged(true)

        fadeJob = scope.launch {
            val ready = withTimeoutOrNull(4_000) {
                while (sec.playbackState != Player.STATE_READY) delay(40)
                true
            }
            if (ready == null) {
                cancel()
                return@launch
            }
            // The song ended while the next was getting ready: it is already sounding by itself.
            if (main.currentMediaItemIndex == targetIndex) {
                cancel()
                return@launch
            }
            val nextGain = normalizationFor(nextItem)
            val start = SystemClock.elapsedRealtime()
            // What is really left: getting the next one ready takes its time, and the song ended with the
            // fade halfway, the next beginning twice at once (3.12.5).
            val duration = (main.duration - main.currentPosition).coerceIn(500L, fadeDurationMs.coerceAtLeast(500))
            while (isActive) {
                val t = ((SystemClock.elapsedRealtime() - start).toFloat() / duration).coerceIn(0f, 1f)
                mixer.fade = cos(t * PI / 2).toFloat()
                sec.volume = (nextGain * sin(t * PI / 2)).toFloat()
                if (t >= 1f || main.playbackState == Player.STATE_ENDED || main.currentMediaItemIndex == targetIndex) break
                delay(40)
            }
            handOff(sec, nextGain)
        }
    }

    /** Moves the main player onto the next track at the secondary player's position. */
    private suspend fun handOff(sec: ExoPlayer, nextGain: Float) {
        handingOff = true
        try {
            mixer.fade = 0f
            main.seekTo(targetIndex, sec.currentPosition + 250)
            main.playWhenReady = true
            if (main.playbackState == Player.STATE_IDLE) main.prepare()
            val ready = withTimeoutOrNull(5_000) {
                while (main.playbackState != Player.STATE_READY) delay(30)
                true
            }
            if (ready != null) {
                val drift = sec.currentPosition - main.currentPosition
                if (abs(drift) > 60) {
                    main.seekTo(sec.currentPosition + 40)
                    withTimeoutOrNull(1_000) {
                        while (main.playbackState != Player.STATE_READY) delay(20)
                    }
                }
            }
            // Short equal-power swap between two copies of the same audio.
            val steps = 6
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                mixer.fade = sin(t * PI / 2).toFloat()
                sec.volume = (nextGain * cos(t * PI / 2)).toFloat()
                delay(25)
            }
        } finally {
            mixer.fade = 1f
            releaseSecondary()
            handingOff = false
            onFadingChanged(false)
        }
    }

    fun cancel() {
        fadeJob?.cancel()
        fadeJob = null
        releaseSecondary()
        mixer.fade = 1f
        handingOff = false
        onFadingChanged(false)
    }

    private fun releaseSecondary() {
        secondary?.let {
            try {
                it.stop()
                it.release()
            } catch (_: Exception) {
            }
        }
        secondary = null
    }

    // ---- Interruptions by the user cancel the fade -------------------------------------------

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (!handingOff && isFading && reason == Player.DISCONTINUITY_REASON_SEEK) cancel()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!handingOff && isFading && !playWhenReady) cancel()
    }

    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
        if (!handingOff && isFading && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
            // Queue edited: the planned next track may no longer be next.
            if (main.nextMediaItemIndex != targetIndex && main.currentMediaItemIndex != targetIndex) cancel()
        }
    }

    companion object {
        fun isContinuousAlbum(current: Song?, next: Song?): Boolean {
            if (current == null || next == null) return false
            if (current.albumId == null || current.albumId != next.albumId) return false
            val ct = current.trackNumber
            val nt = next.trackNumber
            if (ct == null || nt == null) return true
            val sameDisc = (current.discNumber ?: 1) == (next.discNumber ?: 1)
            return (sameDisc && nt == ct + 1) || ((next.discNumber ?: 1) == (current.discNumber ?: 1) + 1 && nt == 1)
        }
    }
}
