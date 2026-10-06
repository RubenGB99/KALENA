package com.rubengb.kalena.data.recognition

/**
 * Song identification ("Identificar canción"). The UI and [SongRecognitionService] only know
 * these models and [RecognitionProvider]; the concrete service (AudD today) lives behind the
 * provider, so it can be replaced or put behind Kalena's own server without touching them.
 * Audio is only kept in memory for one request; nothing is recorded or stored.
 */

/** A song as identified by the provider: only the data it actually returned (never invented). */
data class RecognizedSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    /** As given by the provider (a date or a year). */
    val releaseDate: String? = null,
    val label: String? = null,
    val artworkUrl: String? = null,
    /** ISRC from the music metadata (Apple Music block), when present. */
    val isrc: String? = null,
    val durationMs: Long? = null,
    val appleMusicUrl: String? = null,
    /** Short official preview (about 30 s) returned with the result, streamed only on request. */
    val previewUrl: String? = null,
    /** The Spotify track the provider attached, as returned (validated before it is offered). */
    val spotify: SpotifyTrack? = null,
)

/** Spotify data exactly as returned by the provider. */
data class SpotifyTrack(
    val id: String?,
    val url: String?,
    val name: String?,
    val artists: List<String>,
    val album: String?,
    val isrc: String?,
    val durationMs: Long?,
)

/** What one identification request returned. */
sealed interface ProviderResult {
    data class Match(val song: RecognizedSong, val diagnostics: Map<String, String?> = emptyMap()) : ProviderResult
    /** The provider processed the clip and found nothing (AudD: `result: null`). */
    data class NoMatch(val diagnostics: Map<String, String?> = emptyMap()) : ProviderResult
    data class Error(val kind: RecognitionError, val diagnostics: Map<String, String?> = emptyMap()) : ProviderResult
}

/** Why identifying a song failed, without technical details (the UI turns it into text). */
enum class RecognitionError {
    /** No access configured (no token yet). */
    NOT_CONFIGURED,
    PERMISSION_DENIED,
    MICROPHONE_UNAVAILABLE,
    NO_INTERNET,
    TIMEOUT,
    /** The service rejected the credentials (invalid token or account problem). */
    AUTHENTICATION,
    /** No requests left: nothing more is sent until the access is changed. */
    QUOTA_EXHAUSTED,
    RATE_LIMITED,
    /** The service could not use the clip (too short, too large or unsupported format). */
    AUDIO_REJECTED,
    /** The answer could not be understood. */
    INVALID_RESPONSE,
    /** The service failed or rejected the request for another reason. */
    SERVICE,
}

/** Whether the provider can be used right now. */
sealed interface ProviderAvailability {
    data object Ready : ProviderAvailability
    data object NotConfigured : ProviderAvailability
    data class Unavailable(val reason: RecognitionError) : ProviderAvailability
}

/** Progress of one identification, as shown by "Identificar canción". */
sealed interface RecognitionState {
    data object Preparing : RecognitionState
    /**
     * Recording the clip; [remainingMs] of [totalMs] until it is complete. [level] = how loud the
     * microphone hears it right now, 0–1 (only for the screen; the sound itself is not kept).
     */
    data class Listening(val remainingMs: Long, val totalMs: Long = remainingMs, val level: Float = 0f) : RecognitionState
    /** The clip has been sent and the answer is awaited. */
    data object Identifying : RecognitionState
    data class Found(val song: RecognizedSong, val spotify: SpotifyCheck) : RecognitionState
    data object NoMatch : RecognitionState
    data class Failed(val error: RecognitionError) : RecognitionState
}
