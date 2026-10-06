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

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_READY -> loading = false
                Player.STATE_ENDED -> stop()
                else -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stop()
            onError()
        }
    }

    /** Starts [url], or stops it if it is the one playing. */
    fun toggle(url: String) {
        if (playingUrl == url) stop() else play(url)
    }

    private fun play(url: String) {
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
        p.setMediaItem(MediaItem.fromUri(url))
        p.prepare()
        p.playWhenReady = true
    }

    fun stop() {
        player?.let {
            it.stop()
            it.clearMediaItems()
        }
        playingUrl = null
        loading = false
    }

    fun release() {
        player?.let {
            it.removeListener(listener)
            it.release()
        }
        player = null
        playingUrl = null
        loading = false
    }
}
