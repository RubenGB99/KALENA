package com.rubengb.kalena.player.audio

import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import com.rubengb.kalena.player.MediaItems

/**
 * 3.6.13: writes in the [SoundLog] what happens to the sound, to find the micro cuts and the songs
 * that play without sound (Jorge, 5-dic). Only listens: it changes nothing of the playback.
 *
 * - Each song: its format, the decoder that reads it and what goes to Android (and the volumes).
 * - «Corte»: Android's audio ran out of sound to play (an underrun), with how long it waited.
 * - «Sin sonido»: playing, but the sound that leaves the player is silence for [SILENT_MS], or no
 *   sound leaves it at all; with the player's and the phone's volume, to tell a silent file from a
 *   sound turned down on its way.
 * - Waits for data, decoder and output errors, the audio focus and the output used.
 */
@UnstableApi
class SoundWatcher(
    private val player: ExoPlayer,
    private val log: SoundLog,
    private val audio: AudioManager?,
    private val outputName: () -> String?,
    /** A crossfade is going on: the sound comes from a second player meanwhile. */
    private val fading: () -> Boolean = { false },
    private val clock: () -> Long = android.os.SystemClock::elapsedRealtime,
) : AnalyticsListener {

    private var bufferingSince = 0L
    private var silentSince = 0L
    private var silenceTold = false
    private var lastOutput: String? = null
    private var lastSongId: String? = null
    /** Sound has left the player during this song (the meter works on this path). */
    private var heardThisSong = false

    // ------------------------------------------------------------- Song and format

    /** A line of the service's own (e.g. a song converted because nothing in it could be played). */
    fun note(text: String) = log.add(text)

    override fun onMediaItemTransition(eventTime: AnalyticsListener.EventTime, mediaItem: MediaItem?, reason: Int) {
        // The same song replaced in place (a favourite, the radio's title, fresh data from
        // Jellyfin) is not a new song.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem?.mediaId == lastSongId) return
        lastSongId = mediaItem?.mediaId
        val song = MediaItems.song(mediaItem)
        val what = song?.let { "«${it.title}» — ${it.artistLine}" } ?: mediaItem?.mediaMetadata?.title?.toString() ?: return
        val why = when (reason) {
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "sigue sola"
            Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> if (fading()) "tras el fundido" else "elegida"
            Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "repetida"
            else -> "cola nueva"
        }
        log.add("▶ $what (${song?.container ?: "?"}, $why)")
        silentSince = 0L
        silenceTold = false
        heardThisSong = false
    }

    override fun onAudioInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) {
        val bits = when (format.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> " 16 bits"
            C.ENCODING_PCM_24BIT -> " 24 bits"
            C.ENCODING_PCM_32BIT -> " 32 bits"
            C.ENCODING_PCM_FLOAT -> " float"
            else -> ""
        }
        val rate = format.sampleRate.takeIf { it > 0 }?.let { " ${it} Hz" }.orEmpty()
        val kbps = (if (format.averageBitrate > 0) format.averageBitrate else format.bitrate).takeIf { it > 0 }?.let { " ${it / 1000} kbps" }.orEmpty()
        log.add("  formato: ${format.sampleMimeType ?: "?"}$rate$bits, ${format.channelCount} canales$kbps")
    }

    override fun onAudioDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
        log.add("  decodificador: $decoderName")
    }

    override fun onAudioTrackInitialized(eventTime: AnalyticsListener.EventTime, audioTrackConfig: AudioSink.AudioTrackConfig) {
        val track = OutputTrackInfo(audioTrackConfig.encoding, audioTrackConfig.sampleRate, audioTrackConfig.channelConfig, audioTrackConfig.offload)
        log.add("  a Android: ${track.encodingLabel}, ${track.sampleRate} Hz${if (track.offload) ", offload" else ""}, búfer ${audioTrackConfig.bufferSize / 1024} KB")
    }

    // ------------------------------------------------------------- Cuts and errors

    override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        log.add("⚠ CORTE en ${SoundLog.time(player.currentPosition)}: Android se quedó sin sonido (búfer de $bufferSizeMs ms, $elapsedSinceLastFeedMs ms sin recibir)")
    }

    override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
        log.add("⚠ error de la salida de sonido: ${audioSinkError.javaClass.simpleName}")
    }

    override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
        log.add("⚠ error del decodificador: ${audioCodecError.javaClass.simpleName}")
    }

    override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
        log.add("⚠ error del reproductor: ${error.errorCodeName}")
    }

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        val now = clock()
        // During a crossfade the main player waits while the second one sounds: nothing is heard missing.
        if (state == Player.STATE_BUFFERING && player.playWhenReady && !fading()) {
            bufferingSince = now
        } else if (bufferingSince > 0L) {
            val waited = now - bufferingSince
            bufferingSince = 0L
            // Short waits are a song starting; only longer ones matter.
            if (waited >= WAIT_WORTH_MS) log.add("⏳ esperó datos ${waited} ms en ${SoundLog.time(player.currentPosition)}")
        }
    }

    override fun onPlayWhenReadyChanged(eventTime: AnalyticsListener.EventTime, playWhenReady: Boolean, reason: Int) {
        when (reason) {
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> log.add("⏸ otra app se quedó el sonido (foco de audio)")
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> log.add("⏸ se desconectó la salida (auriculares o Bluetooth)")
        }
    }

    override fun onPlaybackSuppressionReasonChanged(eventTime: AnalyticsListener.EventTime, playbackSuppressionReason: Int) {
        if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            log.add("🔇 Android baja o calla el sonido un momento (motivo $playbackSuppressionReason)")
        }
    }

    // ------------------------------------------------------------- Silence

    /** Called about once a second by the service. */
    fun tick() {
        if (!player.isPlaying || fading()) {
            silentSince = 0L
            return
        }
        noteOutput()
        val now = clock()
        if (AudioLevelMeter.fresh) heardThisSong = true
        // «Nothing leaves the player» only counts once the meter has heard this song: with float
        // output (bit-perfect) the meter is left out of the path and never hears anything.
        val silent = (!AudioLevelMeter.fresh && heardThisSong) || (AudioLevelMeter.fresh && AudioLevelMeter.lastDb < SILENT_DB)
        if (!silent) {
            if (silenceTold) log.add("  vuelve a sonar en ${SoundLog.time(player.currentPosition)}")
            silentSince = 0L
            silenceTold = false
            return
        }
        if (silentSince == 0L) silentSince = now
        if (!silenceTold && now - silentSince >= SILENT_MS) {
            silenceTold = true
            val what = if (!AudioLevelMeter.fresh) "no sale sonido del reproductor" else "lo que sale es silencio"
            log.add("⚠ SIN SONIDO desde ${SoundLog.time(player.currentPosition - (now - silentSince))}: $what (${volumes()})")
        }
    }

    private fun volumes(): String {
        val phone = audio?.let {
            val v = it.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            "móvil $v/$max"
        } ?: "móvil ?"
        val kalena = (player.volume * 100).toInt()
        return "volumen de Kalena $kalena %, $phone, salida ${outputName() ?: "?"}"
    }

    private fun noteOutput() {
        val name = outputName() ?: return
        if (name != lastOutput) {
            lastOutput = name
            log.add("🔈 salida: $name")
        }
    }

    companion object {
        /** Below this (dB of full scale) the sound is taken as silence: under any quiet passage. */
        const val SILENT_DB = -70.0
        const val SILENT_MS = 4_000L
        const val WAIT_WORTH_MS = 700L
    }
}
