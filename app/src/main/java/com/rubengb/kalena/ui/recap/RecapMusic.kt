package com.rubengb.kalena.ui.recap

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.rubengb.kalena.player.PlaybackService
import com.rubengb.kalena.player.PlayerFactory
import com.rubengb.kalena.player.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

/**
 * The music of the Recap: a fragment of the song each story is about. It pauses what was playing
 * in Kalena when the Recap opens and resumes it when the Recap closes. Its own player, so the
 * fragments never touch the queue, the listening history or what Jellyfin counts as played.
 */
class RecapMusic(
    private val context: Context,
    factory: PlayerFactory,
    private val resolver: StreamResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val player: ExoPlayer = factory.createRecap().apply { repeatMode = Player.REPEAT_MODE_ONE }
    private var main: MediaController? = null
    private var resumeMain = false
    private var current: String? = null
    private var job: Job? = null
    private var muted = false
    private var hidden = false
    private var held = false
    /** Kalena's playback is paused (or there was none): only then may the fragments sound. */
    private val ready = CompletableDeferred<Unit>()

    val isSounding: Boolean get() = player.isPlaying || ambient?.isPlaying == true

    /** The calm loop of the start screen, before «Rebobinar» (Kalena's own, made for the Recap). */
    private var ambient: android.media.MediaPlayer? = null
    private var ambientJob: Job? = null

    /** Starts the start screen's ambient loop (once Kalena's own playback is paused). */
    fun playAmbient() {
        if (ambient != null) return
        ambientJob?.cancel()
        ambientJob = scope.launch {
            ready.await()
            val mp = runCatching { android.media.MediaPlayer.create(context, com.rubengb.kalena.R.raw.recap_ambient) }.getOrNull() ?: return@launch
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            ambient = mp
            if (!held && !hidden) mp.start()
            val steps = 15
            for (i in 1..steps) {
                val v = if (muted) 0f else AMBIENT_VOLUME * i / steps
                mp.setVolume(v, v)
                delay(80)
            }
        }
    }

    /** Fades the ambient loop out and lets it go. */
    fun stopAmbient() {
        val mp = ambient ?: return
        ambient = null
        ambientJob?.cancel()
        ambientJob = scope.launch {
            val steps = 8
            for (i in steps - 1 downTo 0) {
                val v = if (muted) 0f else AMBIENT_VOLUME * i / steps
                runCatching { mp.setVolume(v, v) }
                delay(40)
            }
            runCatching { mp.stop() }
            mp.release()
        }
    }
    val pausedKalena: Boolean get() = resumeMain

    /** Pauses Kalena's own playback (remembering whether it was playing). */
    fun start() {
        scope.launch {
            val c = try {
                MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync().await()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                ready.complete(Unit)
                return@launch
            }
            main = c
            if (c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)) {
                resumeMain = true
                c.pause()
            }
            ready.complete(Unit)
        }
    }

    /** Plays [songId] from a good spot (or keeps the current one); null keeps what is sounding. */
    fun play(songId: String?) {
        if (songId == null || songId == current) return
        current = songId
        job?.cancel()
        job = scope.launch {
            ready.await()
            if (player.isPlaying) fade(player.volume, 0f, 350)
            val item = try {
                resolver.resolve(listOf(MediaItem.Builder().setMediaId(songId).build())).first()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                return@launch
            }
            player.volume = 0f
            player.setMediaItem(item)
            player.prepare()
            // Into the song, where it usually takes off, leaving room for the whole story.
            while (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE) {
                if (player.playerError != null) return@launch
                delay(50)
            }
            val duration = player.duration
            if (duration > 0) player.seekTo((duration * START_FRACTION).toLong().coerceAtMost((duration - FRAGMENT_MS).coerceAtLeast(0)))
            if (!held && !hidden) player.play()
            fade(0f, if (muted) 0f else 1f, 900)
        }
    }

    fun setMuted(mute: Boolean) {
        muted = mute
        player.volume = if (mute) 0f else 1f
        val v = if (mute) 0f else AMBIENT_VOLUME
        ambient?.let { runCatching { it.setVolume(v, v) } }
    }

    /** Hold to pause: the music pauses with the story. */
    fun setPaused(paused: Boolean) {
        held = paused
        follow()
    }

    private fun follow() {
        ambient?.let { runCatching { if (held || hidden) it.pause() else it.start() } }
        if (current == null) return
        if (held || hidden) player.pause() else player.play()
    }

    /** The Recap left the screen (another app, the screen off): silence until it is back. */
    fun setInBackground(background: Boolean) {
        hidden = background
        follow()
    }

    /** Stops the fragments and gives Kalena's playback back, as it was. */
    fun release() {
        job?.cancel()
        ambientJob?.cancel()
        ambient?.let { runCatching { it.stop() }; it.release() }
        ambient = null
        player.release()
        main?.let { c ->
            // Not when Kalena itself was closed (3.11.1: closing Kalena stops the music).
            if (resumeMain && !com.rubengb.kalena.player.CloseRules.closedByUser) c.play()
            c.release()
        }
        main = null
        scope.cancel()
    }

    private suspend fun fade(from: Float, to: Float, ms: Long) {
        val steps = 12
        for (i in 1..steps) {
            player.volume = if (muted) 0f else from + (to - from) * i / steps
            delay(ms / steps)
        }
    }

    private companion object {
        const val START_FRACTION = 0.3
        const val FRAGMENT_MS = 35_000L
        const val AMBIENT_VOLUME = 0.7f
    }
}
