package com.rubengb.kalena.data.recognition

import kotlinx.coroutines.flow.Flow

/**
 * Provides the developer token the recognition service needs. The real implementation will
 * fetch short-lived tokens from Kalena's own secure service (planned: a Cloudflare Worker that
 * keeps the private key as a server secret). No key or token is ever stored in the app or in
 * the repository.
 */
interface DeveloperTokenProvider {
    suspend fun token(): TokenResult
}

sealed interface TokenResult {
    data class Available(val token: String, val expiresAtEpochMs: Long? = null) : TokenResult
    data object NotConfigured : TokenResult
    data class Failed(val error: RecognitionError) : TokenResult
}

/** Placeholder until the secure token service exists: always "not configured". */
object NotConfiguredDeveloperTokenProvider : DeveloperTokenProvider {
    override suspend fun token(): TokenResult = TokenResult.NotConfigured
}

/**
 * The recognition engine (planned: ShazamKit). It receives 16-bit mono PCM from
 * [MicrophoneCapture] through a [RecognitionSession] and reports [EngineResult]s. Replacing
 * [NotConfiguredRecognitionEngine] with the real engine needs no change in
 * [SongRecognitionService] or in the screen.
 */
interface RecognitionEngine {
    suspend fun availability(): EngineAvailability

    /** Opens a streaming session for audio at [sampleRateHz] (only called when [availability] is Ready). */
    suspend fun openSession(sampleRateHz: Int): RecognitionSession
}

interface RecognitionSession : AutoCloseable {
    /** Feeds audio captured at [timestampMs] (monotonic, from the start of the capture). */
    fun feed(pcm: ByteArray, length: Int, timestampMs: Long)

    val results: Flow<EngineResult>

    /** Ends the session and frees its resources (safe to call more than once). */
    override fun close()
}

/** Placeholder until the SDK is added: the recogniser is "not configured". */
object NotConfiguredRecognitionEngine : RecognitionEngine {
    override suspend fun availability(): EngineAvailability = EngineAvailability.NotConfigured

    override suspend fun openSession(sampleRateHz: Int): RecognitionSession =
        throw IllegalStateException("The recognition engine is not configured")
}

/**
 * Decides whether a match is reliable enough to be shown as the identified song. Precision
 * matters more than always showing something: an unreliable match is never shown as a result.
 * The real rules will be based on what the SDK actually reports (checked once it is added).
 */
fun interface MatchEvaluator {
    fun evaluate(match: EngineResult.Match): MatchVerdict
}

sealed interface MatchVerdict {
    data class Reliable(val song: RecognizedSong) : MatchVerdict
    data object Unreliable : MatchVerdict
}

/** Placeholder: with no real engine there is nothing to trust, so nothing is accepted. */
object NotConfiguredMatchEvaluator : MatchEvaluator {
    override fun evaluate(match: EngineResult.Match): MatchVerdict = MatchVerdict.Unreliable
}
