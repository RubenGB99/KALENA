package com.rubengb.kalena.watch

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.rubengb.kalena.wearlink.WearHandoff
import com.rubengb.kalena.wearlink.WearHandoffSong
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLEncoder
import java.util.UUID

/**
 * Kalena playing on the watch's own speaker (watch 1.7.0, Rubén, 20-oct): the phone hands over
 * what plays ([WearHandoff]) and the watch asks Jellyfin for it itself, through its Wi-Fi or LTE,
 * or through the phone when it has neither (Wear OS does that on its own). The session's header
 * is kept only here, in memory, while it plays: never written to disk or to any log.
 *
 * Everything is called on the main thread (the watch's screens and [WatchPlaybackService]).
 */
object WatchSpeaker {

    private val _state = MutableStateFlow<WearState?>(null)
    /** What plays on the watch, in the phone's words; null while the music is not on the watch. */
    val state: StateFlow<WearState?> = _state.asStateFlow()

    val active: Boolean get() = player != null

    internal var player: ExoPlayer? = null
        private set
    private var handoff: WearHandoff? = null
    private var appContext: Context? = null

    /** Starts the music on the watch from [handoff] (the phone has already paused). */
    @OptIn(UnstableApi::class)
    fun start(context: Context, handoff: WearHandoff) {
        stop()
        val app = context.applicationContext
        appContext = app
        this.handoff = handoff
        val http = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(mapOf("Authorization" to handoff.authorization))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val exo = ExoPlayer.Builder(app)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        val session = UUID.randomUUID().toString().replace("-", "")
        exo.setMediaItems(handoff.songs.map { item(handoff, it, session) }, 0, handoff.positionMs)
        exo.repeatMode = when (handoff.repeat) {
            1 -> Player.REPEAT_MODE_ONE
            2 -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        exo.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = publish()
        })
        exo.prepare()
        exo.play()
        player = exo
        publish()
        // The system's media controls and the watch's notification, as any music app.
        runCatching { app.startService(Intent(app, WatchPlaybackService::class.java)) }
    }

    /** Stops the music on the watch and forgets the session's header. */
    fun stop() {
        player?.let { p ->
            p.stop()
            p.release()
        }
        player = null
        handoff = null
        _state.value = null
        appContext?.let { runCatching { it.stopService(Intent(it, WatchPlaybackService::class.java)) } }
    }

    /** Where the music is now, to hand it back to the phone: its place in the phone's queue and the position. */
    fun handBack(): Pair<Int, Long>? {
        val p = player ?: return null
        val song = handoff?.songs?.getOrNull(p.currentMediaItemIndex) ?: return null
        return song.queueIndex to p.currentPosition.coerceAtLeast(0)
    }

    /** The songs from the one playing on, for «Cola» on the watch: (index here, song). */
    fun queue(): List<Pair<Int, WearHandoffSong>> {
        val p = player ?: return emptyList()
        val songs = handoff?.songs ?: return emptyList()
        return songs.indices.drop(p.currentMediaItemIndex.coerceAtLeast(0)).map { it to songs[it] }
    }

    fun toggle() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else {
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            if (p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition(0)
            p.play()
        }
    }

    fun next() { player?.takeIf { it.hasNextMediaItem() }?.seekToNextMediaItem() }

    fun previous() { player?.seekToPrevious() }

    fun seek(positionMs: Long) { player?.seekTo(positionMs.coerceAtLeast(0)) }

    fun skipTo(index: Int) { player?.takeIf { index in 0 until it.mediaItemCount }?.seekToDefaultPosition(index) }

    fun shuffle() { player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }

    fun cycleRepeat() {
        player?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    /** The watch's own music volume to [step] (0…its maximum). */
    fun setVolume(step: Int) {
        val audio = audio() ?: return
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, step.coerceIn(0, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0)
        publish()
    }

    fun volumeBy(delta: Int) {
        val audio = audio() ?: return
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (delta > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
        publish()
    }

    private fun audio(): AudioManager? = appContext?.getSystemService(AudioManager::class.java)

    /** [song] as Jellyfin streams it to the watch: AAC by HLS, light and seekable. */
    private fun item(handoff: WearHandoff, song: WearHandoffSong, session: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(Uri.parse(streamUrl(handoff.server, song.id, handoff.deviceId, session)))
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist).build())
            .build()

    /** The same conversion the phone uses for its own lighter qualities (AAC, HLS). */
    internal fun streamUrl(server: String, id: String, deviceId: String, session: String): String =
        "${server}Audio/$id/master.m3u8?mediaSourceId=$id&audioCodec=aac&audioBitRate=$BITRATE&maxAudioChannels=2" +
            "&transcodingMaxAudioChannels=2&segmentContainer=ts&playSessionId=$session&deviceId=${URLEncoder.encode(deviceId, "UTF-8")}"

    /** The watch's player in the phone's words, so every screen shows it as it does the phone's. */
    private fun publish() {
        val p = player ?: return
        val h = handoff ?: return
        val song = h.songs.getOrNull(p.currentMediaItemIndex)
        val audio = audio()
        val max = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
        val step = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        _state.value = WearState(
            songId = song?.id,
            title = song?.title,
            artist = song?.artist,
            isPlaying = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING),
            shuffle = p.shuffleModeEnabled,
            repeat = when (p.repeatMode) {
                Player.REPEAT_MODE_ONE -> 1
                Player.REPEAT_MODE_ALL -> 2
                else -> 0
            },
            contextTitle = h.contextTitle,
            artKey = song?.artKey,
            positionMs = p.currentPosition.coerceAtLeast(0),
            positionAt = System.currentTimeMillis(),
            durationMs = p.duration.takeIf { it > 0 } ?: song?.durationMs ?: 0,
            volume = if (max > 0) step.toFloat() / max else null,
            volumeStep = step,
            volumeMax = max,
            output = ON_WATCH,
        )
    }

    /** What the volume screen says the music comes out of. */
    const val ON_WATCH = "Reloj"

    /** AAC, enough for the watch's speaker and light on its connection. */
    private const val BITRATE = 160_000
}

/** The system's side of [WatchSpeaker]: its media session (notification, controls) while it plays. */
class WatchPlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        val player = WatchSpeaker.player ?: return null
        session?.takeIf { it.player === player }?.let { return it }
        session?.release()
        return MediaSession.Builder(this, player).build().also { session = it; addSession(it) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Its session at once, so the system shows the music playing on the watch.
        WatchSpeaker.player?.let { p ->
            if (session?.player !== p) {
                session?.release()
                session = MediaSession.Builder(this, p).build().also { addSession(it) }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Kalena closed from the recent apps while paused: nothing keeps playing.
        if (WatchSpeaker.player?.isPlaying != true) {
            WatchSpeaker.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
