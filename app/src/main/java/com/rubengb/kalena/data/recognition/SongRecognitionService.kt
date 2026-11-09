package com.rubengb.kalena.data.recognition

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs one song identification, only when the user asks for it: checks the provider, the
 * microphone permission and the connection, records a clip of [CLIP_MS] in memory, sends it in
 * one request and reports the result. The microphone is released as soon as the clip is
 * complete, and the samples are wiped when the request is over (or the user leaves). Every
 * attempt that reaches the provider is written to the test record. It knows nothing about AudD.
 */
class SongRecognitionService(
    private val provider: RecognitionProvider,
    private val audio: AudioSource,
    /** Test-phase record of each attempt (metadata only). */
    private val record: suspend (RecognitionTrialLog.Entry) -> Unit = {},
    /** The identifier's own connection check (it never touches Kalena's global offline mode). */
    private val hasInternet: () -> Boolean = { true },
    private val sampleRateHz: Int = MicrophoneCapture.DEFAULT_SAMPLE_RATE,
    /** Debug-only trace (never audio, never credentials). */
    private val debugLog: (String) -> Unit = {},
) {
    /** Whether the provider needs a token typed by the user (AudD); Shazam does not. */
    val needsToken: Boolean get() = provider.needsToken

    fun recognize(clipMs: Long = CLIP_MS): Flow<RecognitionState> = channelFlow {
        send(RecognitionState.Preparing)
        when (val availability = provider.availability()) {
            ProviderAvailability.Ready -> Unit
            ProviderAvailability.NotConfigured -> {
                send(RecognitionState.Failed(RecognitionError.NOT_CONFIGURED))
                return@channelFlow
            }
            is ProviderAvailability.Unavailable -> {
                send(RecognitionState.Failed(availability.reason))
                return@channelFlow
            }
        }
        if (!audio.hasPermission()) {
            send(RecognitionState.Failed(RecognitionError.PERMISSION_DENIED))
            return@channelFlow
        }
        if (!hasInternet()) {
            send(RecognitionState.Failed(RecognitionError.NO_INTERNET))
            return@channelFlow
        }

        val bytesPerSecond = sampleRateHz * 2
        val pcm = ByteArray((bytesPerSecond * clipMs / 1000).toInt() and 1.inv())
        var filled = 0
        var clip: AudioClip? = null
        var sentAt = -1L
        try {
            // 1) Record the clip (the microphone closes as soon as it is complete).
            send(RecognitionState.Listening(clipMs, clipMs))
            val recorded = withTimeoutOrNull(clipMs + RECORDING_GRACE_MS) {
                audio.chunks(sampleRateHz).first { chunk ->
                    val n = minOf(chunk.length, pcm.size - filled)
                    System.arraycopy(chunk.pcm, 0, pcm, filled, n)
                    val level = loudness(chunk.pcm, chunk.length)
                    chunk.pcm.fill(0)
                    filled += n
                    val remaining = clipMs - filled * 1000L / bytesPerSecond
                    // Each block (about a tenth of a second): progress and how loud it sounds.
                    send(RecognitionState.Listening(remaining.coerceAtLeast(0), clipMs, level))
                    filled >= pcm.size
                }
            }
            if (recorded == null) {
                send(RecognitionState.Failed(RecognitionError.MICROPHONE_UNAVAILABLE))
                return@channelFlow
            }
            val wav = AudioClip.fromPcm(pcm, filled, sampleRateHz)
            clip = wav
            pcm.fill(0)

            // 2) One request.
            send(RecognitionState.Identifying)
            sentAt = now()
            val result = provider.identify(wav)
            val took = now() - sentAt
            sentAt = -1L
            wav.clear()
            when (result) {
                is ProviderResult.Match -> {
                    val spotify = SpotifyLinks.check(result.song)
                    record(entry("found", took, wav.durationMs, song = result.song, spotify = spotify, details = result.diagnostics))
                    debugLog("found in ${took}ms; spotify=${spotify.label()}")
                    send(RecognitionState.Found(result.song, spotify))
                }
                is ProviderResult.NoMatch -> {
                    record(entry("no_match", took, wav.durationMs, details = result.diagnostics))
                    debugLog("no match in ${took}ms")
                    send(RecognitionState.NoMatch)
                }
                is ProviderResult.Error -> {
                    record(entry("error", took, wav.durationMs, error = result.kind.name, details = result.diagnostics))
                    debugLog("error ${result.kind} ${result.diagnostics["error_code"] ?: result.diagnostics["http"] ?: ""}")
                    send(RecognitionState.Failed(result.kind))
                }
            }
        } catch (e: MicrophoneUnavailableException) {
            send(RecognitionState.Failed(RecognitionError.MICROPHONE_UNAVAILABLE))
        } catch (e: SecurityException) {
            send(RecognitionState.Failed(RecognitionError.PERMISSION_DENIED))
        } catch (e: CancellationException) {
            // Left while the request was on its way: it may still have been counted by the service.
            if (sentAt >= 0) {
                withContext(NonCancellable) { record(entry("cancelled", now() - sentAt, clip?.durationMs)) }
            }
            throw e
        } finally {
            pcm.fill(0)
            clip?.clear()
        }
    }

    private fun entry(
        outcome: String,
        responseMs: Long?,
        clipMs: Long?,
        error: String? = null,
        song: RecognizedSong? = null,
        spotify: SpotifyCheck? = null,
        details: Map<String, String?> = emptyMap(),
    ) = RecognitionTrialLog.Entry(
        time = System.currentTimeMillis(),
        provider = provider.name,
        outcome = outcome,
        responseMs = responseMs,
        clipMs = clipMs,
        error = error,
        title = song?.title,
        artist = song?.artist,
        album = song?.album,
        releaseDate = song?.releaseDate,
        label = song?.label,
        isrc = song?.isrc,
        durationMs = song?.durationMs,
        spotifyUrl = song?.spotify?.url,
        spotifyName = song?.spotify?.name,
        spotifyArtists = song?.spotify?.artists?.joinToString(", "),
        spotifyAlbum = song?.spotify?.album,
        spotifyIsrc = song?.spotify?.isrc,
        spotifyDurationMs = song?.spotify?.durationMs,
        spotifyCheck = spotify?.label(),
        spotifyOffered = spotify?.offeredUrl != null,
        details = details,
    )

    private fun SpotifyCheck.label() = when (this) {
        SpotifyCheck.Absent -> "absent"
        SpotifyCheck.InvalidUrl -> "invalid_url"
        is SpotifyCheck.IsrcMatch -> "isrc_match"
        is SpotifyCheck.TitleArtistMatch -> "title_artist_match"
        is SpotifyCheck.Mismatch -> "mismatch ($reason)"
    }

    private fun now() = System.nanoTime() / 1_000_000

    companion object {
        /** Length of the clip sent to the provider. */
        const val CLIP_MS = 10_000L
        /** If the microphone delivers nothing for this long beyond the clip, give up. */
        const val RECORDING_GRACE_MS = 5_000L
    }
}

/** How loud a block of 16-bit PCM sounds, 0–1 (root mean square, scaled so music near the phone fills it). */
internal fun loudness(pcm: ByteArray, length: Int): Float {
    var sum = 0.0
    var count = 0
    var i = 0
    while (i + 1 < length) {
        val sample = ((pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)).toShort() / 32768.0
        sum += sample * sample
        count++
        i += 2
    }
    if (count == 0) return 0f
    return (kotlin.math.sqrt(sum / count) * 4).coerceIn(0.0, 1.0).toFloat()
}
