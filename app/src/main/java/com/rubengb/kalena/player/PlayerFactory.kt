package com.rubengb.kalena.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Builds ExoPlayer instances tuned for music streaming from Jellyfin:
 * - all audio requests go through the app's OkHttp client (auth header + LAN/WAN endpoint
 *   switching),
 * - generous buffer so playback survives a Wi-Fi ⇄ mobile data handover,
 * - network errors are retried patiently instead of failing the track,
 * - gapless playback is ExoPlayer's default for playlists (encoder delay/padding honoured).
 */
class PlayerFactory(
    private val context: Context,
    httpClient: OkHttpClient,
    wrap: (DataSource.Factory) -> DataSource.Factory = { it },
) {

    /** Its own queue: a song being read never takes the place of the app's other requests. */
    private val streamingClient = httpClient.newBuilder()
        .dispatcher(okhttp3.Dispatcher())
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Plain network access to Jellyfin (auth + LAN/WAN switching come from the OkHttp client). */
    val networkDataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(
        context,
        OkHttpDataSource.Factory(streamingClient),
    )

    /** What the player reads from: downloads and cache first when available (see CachingDataSources). */
    private val dataSourceFactory: DataSource.Factory by lazy { wrap(networkDataSourceFactory) }

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    /** Main player: handles audio focus and "becoming noisy" (headphones unplugged → pause). */
    fun createMain(floatOutput: Boolean): ExoPlayer = builder(floatOutput)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    /** Secondary player used only during a crossfade; it must not steal audio focus. */
    fun createSecondary(floatOutput: Boolean): ExoPlayer = builder(floatOutput)
        .setAudioAttributes(audioAttributes, false)
        .setHandleAudioBecomingNoisy(false)
        .build()

    /** Kalena Recap's music: takes the audio focus (other apps pause) but is not the session's player. */
    fun createRecap(): ExoPlayer = builder(false)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    private fun builder(floatOutput: Boolean): ExoPlayer.Builder {
        // Galaxy's waves follow the music (Jorge's review of 2.46.0, point 12): Kalena's own sound
        // is measured on its way to the speaker (AudioLevelMeter), nothing else is touched.
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink? =
                androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(androidx.media3.exoplayer.audio.TeeAudioProcessor(com.rubengb.kalena.player.audio.AudioLevelMeter)))
                    .build()
        }.setEnableAudioFloatOutput(floatOutput)
            // FFmpeg when the device has no decoder for the file (ALAC on most phones: Jorge,
            // 10-dic, Rubén's did not play). The device's own decoders still go first.
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setMediaCodecSelector(AudioSoftwareFirst)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 30_000,
                /* maxBufferMs = */ 120_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 3_000,
            )
            .setTargetBufferBytes(48 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(NetworkTolerantLoadErrorPolicy())
        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
    }
}

/**
 * Keeps retrying transient network failures (≈ 40 s in total) so a network change or a brief
 * loss of coverage does not stop the song. HTTP 401/403/404/410 are final.
 */
class NetworkTolerantLoadErrorPolicy : DefaultLoadErrorHandlingPolicy(12) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val e = loadErrorInfo.exception
        if (e is HttpDataSource.InvalidResponseCodeException && e.responseCode in FATAL_CODES) return C.TIME_UNSET
        val base = super.getRetryDelayMsFor(loadErrorInfo)
        if (base == C.TIME_UNSET) return base
        return (1_000L * loadErrorInfo.errorCount).coerceAtMost(5_000L)
    }

    private companion object {
        val FATAL_CODES = setOf(401, 403, 404, 410)
    }
}

/**
 * Audio decoded by Android's own software decoders first (`c2.android.*`, `OMX.google.*`), the
 * maker's after (3.6.8, Jorge, 26-nov: Inner Light, a FLAC of 16 bits / 44.1 kHz sent untouched,
 * came out of the S26 Ultra saturated, some 17 % of the samples at full scale in his recording
 * with the sound from inside, and clean on the tablet with the same file, the cache emptied and
 * Kalena opened again: the phone's own decoder, not the file nor Jellyfin). Only FLAC: Google's is
 * on every Android and exact; others keep the maker's first (Google's AAC applies its own loudness,
 * the review of 26-nov), and video the default.
 */
private val AudioSoftwareFirst = androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
    val infos = androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
    if (mimeType != androidx.media3.common.MimeTypes.AUDIO_FLAC) infos
    else infos.sortedBy { if (isGoogleDecoder(it.name)) 0 else 1 }
}

internal fun isGoogleDecoder(name: String): Boolean = name.startsWith("c2.android.") || name.startsWith("OMX.google.")
