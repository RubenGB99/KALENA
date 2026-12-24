package com.rubengb.kalena.ui.identify

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays the short official preview (about 30 s) that came with an identified song. Streamed
 * only when the user asks for it, one at a time, nothing is stored. It takes the audio focus,
 * so Kalena's own playback pauses while it sounds. Separate from Kalena's player: it never
 * touches the queue. Created lazily and released with the screen.
 */
class PreviewPlayer(context: Context, private val onError: () -> Unit) {

    private val app = context.applicationContext
    private var player: ExoPlayer? = null

    /** The preview currently playing (or loading), if any. */
    var playingUrl by mutableStateOf<String?>(null)
        private set

    var loading by mutableStateOf(false)
        private set

    /** Stopped halfway, to go on from there (Material's window, 3.13.5; the other styles only start and stop). */
    var paused by mutableStateOf(false)
        private set

    var lengthMs by androidx.compose.runtime.mutableLongStateOf(0L)
        private set

    /** The one that could not be played (no connection…), until something else is tried. */
    var failedUrl by mutableStateOf<String?>(null)
        private set

    /** Comes in softly once there is sound (loading may take longer than the fade itself). */
    private var softly = false

    private val scope = kotlinx.coroutines.MainScope()
    private var fading: kotlinx.coroutines.Job? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_READY -> { loading = false; if (softly) { softly = false; fade(1f, FADE_IN_MS) }; lengthMs = player?.duration?.takeIf { it > 0 } ?: 0L }
                Player.STATE_ENDED -> stop()
                else -> Unit
            }
        }

        // Another app took the sound (a call): it is no longer playing.
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST && playingUrl != null) paused = true
        }

        override fun onPlayerError(error: PlaybackException) {
            val url = playingUrl
            stop()
            failedUrl = url
            onError()
        }
    }

    /** Starts [url], or stops it if it is the one playing. */
    fun toggle(url: String) {
        if (playingUrl == url) stop() else play(url)
    }

    /** How much of it has sounded (0–1). */
    fun fraction(): Float = player?.let { p -> if (p.duration > 0) (p.currentPosition.toFloat() / p.duration).coerceIn(0f, 1f) else 0f } ?: 0f

    /** Starts [url], pauses it or goes on, coming in and out softly. */
    fun playPause(url: String) {
        val p = player
        if (playingUrl != url || p == null) { play(url); player?.volume = 0f; softly = true; return }
        if (paused) { paused = false; p.playWhenReady = true; fade(1f, FADE_IN_MS) }
        else { softly = false; paused = true; fade(0f, FADE_OUT_MS) { p.playWhenReady = false } }
    }

    /** To [fraction] of [url] (started if it was not playing). */
    fun seekTo(url: String, fraction: Float) {
        if (playingUrl != url) playPause(url)
        val p = player ?: return
        // Not known yet how long it is (it is loading): the previews are of thirty seconds.
        p.seekTo((fraction * (p.duration.takeIf { it > 0 } ?: 30_000L)).toLong().coerceAtLeast(0))
    }

    /** Goes silent softly, then stops (the window closes). */
    fun softStop() {
        if (playingUrl == null) return
        softly = false
        fade(0f, FADE_OUT_MS) { stop() }
    }

    private fun fade(to: Float, ms: Long, then: () -> Unit = {}) {
        fading?.cancel()
        fading = scope.launch {
            val p = player ?: return@launch
            val from = p.volume
            val steps = (ms / 16).toInt().coerceAtLeast(1)
            for (i in 1..steps) { p.volume = from + (to - from) * i / steps; delay(16) }
            then()
        }
    }

    private fun play(url: String) {
        fading?.cancel()
        softly = false
        failedUrl = null
        paused = false
        lengthMs = 0L
        val p = player ?: ExoPlayer.Builder(app)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .build()
            .also {
                it.addListener(listener)
                player = it
            }
        playingUrl = url
        loading = true
        p.volume = 1f
        p.setMediaItem(MediaItem.fromUri(url))
        p.prepare()
        p.playWhenReady = true
    }

    fun stop() {
        fading?.cancel()
        paused = false
        player?.let {
            it.stop()
            it.clearMediaItems()
        }
        playingUrl = null
        loading = false
    }

    fun release() {
        fading?.cancel()
        player?.let {
            it.removeListener(listener)
            it.release()
        }
        player = null
        playingUrl = null
        loading = false
    }
}

private const val FADE_IN_MS = 420L
private const val FADE_OUT_MS = 220L
