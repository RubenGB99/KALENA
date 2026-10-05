package com.rubengb.kalena.data.recognition

/**
 * Song identification ("Identificar canción"). Everything here is independent of the
 * recognition SDK: the real engine (ShazamKit, not added yet) plugs in through
 * [RecognitionEngine], [DeveloperTokenProvider] and [MatchEvaluator] without touching the
 * service or the UI. Audio is only processed in memory; nothing is recorded or stored.
 */

/** A song recognised by the engine, with only the metadata it actually provided. */
data class RecognizedSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    /** As given by the engine (a date or a year). */
    val releaseDate: String? = null,
    val artworkUrl: String? = null,
    /** Kept internally to find the same recording elsewhere (never invented). */
    val isrc: String? = null,
    val appleMusicUrl: String? = null,
    val appleMusicId: String? = null,
    val webUrl: String? = null,
)

/**
 * One match proposed by the engine. [signals] holds whatever reliability information the SDK
 * gives (to be filled by the real engine once its API has been checked); the
 * [MatchEvaluator] decides whether the match is reliable.
 */
data class MatchCandidate(
    val song: RecognizedSong,
    val signals: Map<String, Any?> = emptyMap(),
)

/** What the engine reports while it listens. */
sealed interface EngineResult {
    data class Match(val candidates: List<MatchCandidate>) : EngineResult
    /** The engine had enough audio but found nothing (it may keep listening). */
    data object NoMatch : EngineResult
    data class Error(val kind: RecognitionError) : EngineResult
}

/** Why identifying a song failed, without technical details (the UI turns it into text). */
enum class RecognitionError {
    /** The recogniser is not set up yet (no SDK or no developer token). */
    NOT_CONFIGURED,
    PERMISSION_DENIED,
    MICROPHONE_UNAVAILABLE,
    /** The recognition SDK cannot be used on this device. */
    ENGINE_UNAVAILABLE,
    /** The service rejected the credentials. */
    AUTHENTICATION,
    /** The developer token is invalid or expired. */
    TOKEN_INVALID,
    NO_INTERNET,
    /** The recognition service failed or could not be reached. */
    SERVICE,
    /** Something went wrong while recognising. */
    RECOGNITION,
}

/** Whether the engine can be used right now. */
sealed interface EngineAvailability {
    data object Ready : EngineAvailability
    data object NotConfigured : EngineAvailability
    data class Unavailable(val reason: RecognitionError) : EngineAvailability
}

/** Progress of one identification, as shown by "Identificar canción". */
sealed interface RecognitionState {
    data object Preparing : RecognitionState
    data object Listening : RecognitionState
    /** Still listening, with enough audio to be looking for a match. */
    data object Searching : RecognitionState
    data class Found(val song: RecognizedSong) : RecognitionState
    /** No reliable match (the engine found nothing, or nothing it proposed was reliable). */
    data object NoMatch : RecognitionState
    data class Failed(val error: RecognitionError) : RecognitionState
}
