package com.rubengb.kalena.data.recognition

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs one song identification: checks that the engine is set up and the microphone allowed,
 * streams microphone audio into a [RecognitionSession] and stops at the first match the
 * [MatchEvaluator] considers reliable, at an engine error or after [timeoutMs] (no match).
 * The microphone and the session are always released when it ends, including when the
 * collector cancels (the user leaves or cancels). It knows nothing about the concrete SDK.
 */
class SongRecognitionService(
    private val engine: RecognitionEngine,
    private val evaluator: MatchEvaluator,
    private val audio: AudioSource,
    /** The identifier's own connection check (it never touches Kalena's global offline mode). */
    private val hasInternet: () -> Boolean = { true },
    private val sampleRateHz: Int = MicrophoneCapture.DEFAULT_SAMPLE_RATE,
) {
    fun recognize(timeoutMs: Long = DEFAULT_TIMEOUT_MS, searchingAfterMs: Long = SEARCHING_AFTER_MS): Flow<RecognitionState> = channelFlow {
        send(RecognitionState.Preparing)
        when (val availability = engine.availability()) {
            EngineAvailability.Ready -> Unit
            EngineAvailability.NotConfigured -> {
                send(RecognitionState.Failed(RecognitionError.NOT_CONFIGURED))
                return@channelFlow
            }
            is EngineAvailability.Unavailable -> {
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
        val session = try {
            engine.openSession(sampleRateHz)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(RecognitionState.Failed(RecognitionError.ENGINE_UNAVAILABLE))
            return@channelFlow
        }
        try {
            send(RecognitionState.Listening)
            val outcome = withTimeoutOrNull(timeoutMs) {
                coroutineScope {
                    val capture = launch {
                        var searching = false
                        audio.chunks(sampleRateHz).collect { chunk ->
                            session.feed(chunk.pcm, chunk.length, chunk.timestampMs)
                            if (!searching && chunk.timestampMs >= searchingAfterMs) {
                                searching = true
                                send(RecognitionState.Searching)
                            }
                        }
                    }
                    try {
                        session.results.mapNotNull { result ->
                            when (result) {
                                is EngineResult.Match -> (evaluator.evaluate(result) as? MatchVerdict.Reliable)?.let { RecognitionState.Found(it.song) }
                                // Keep listening: more audio may still give a reliable match.
                                EngineResult.NoMatch -> null
                                is EngineResult.Error -> RecognitionState.Failed(result.kind)
                            }
                        }.first()
                    } finally {
                        capture.cancel()
                    }
                }
            }
            send(outcome ?: RecognitionState.NoMatch)
        } catch (e: MicrophoneUnavailableException) {
            send(RecognitionState.Failed(RecognitionError.MICROPHONE_UNAVAILABLE))
        } catch (e: SecurityException) {
            send(RecognitionState.Failed(RecognitionError.PERMISSION_DENIED))
        } finally {
            session.close()
        }
    }

    companion object {
        /** Never keep the microphone open longer than this. */
        const val DEFAULT_TIMEOUT_MS = 20_000L
        /** After this much audio the screen says it is looking for a match. */
        const val SEARCHING_AFTER_MS = 3_000L
    }
}
