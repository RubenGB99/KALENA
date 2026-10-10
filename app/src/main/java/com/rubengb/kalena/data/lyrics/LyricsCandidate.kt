package com.rubengb.kalena.data.lyrics

/**
 * Lyrics found for a song by an external provider («Buscar letra y tiempos» in the editor), as the
 * provider gave them: nothing here is trusted until [CandidateCheck] has looked at the data.
 * Times in milliseconds.
 */
data class LyricsCandidate(
    val provider: LyricsProvider,
    /** Where the lyrics really come from (Apple Music, KuGou…), always shown to the user. */
    val origin: LyricsOrigin,
    /** The provider's own name for that origin ("amlyrics_kpoe", "kugou"…), kept for the record. */
    val originLabel: String,
    /** The sync the provider claims ("word", "syllable"…); [CandidateCheck] measures the real one. */
    val declaredSync: String?,
    val title: String?,
    val artist: String?,
    val durationMs: Long?,
    val lines: List<CandidateLine>,
)

/** A line as the provider gave it, with its timed pieces (words, or syllables of a word). */
data class CandidateLine(
    val text: String,
    val startMs: Long?,
    val endMs: Long?,
    val pieces: List<TimedPiece>,
)

/** A timed piece of a line: a word, or a syllable when a word comes in several pieces. */
data class TimedPiece(val text: String, val startMs: Long, val endMs: Long?)

enum class LyricsProvider(val label: String) { LRCLIB("LRCLIB"), LIRIQO("LiriQo") }

/** The original source of a lyric (LiriQo gathers several; each has its own terms). */
enum class LyricsOrigin(val label: String) {
    APPLE_MUSIC("Apple Music"),
    KUGOU("KuGou"),
    QQ_MUSIC("QQ Music"),
    NETEASE("NetEase"),
    YOUTUBE_MUSIC("YouTube Music"),
    MUSIXMATCH("Musixmatch"),
    LRCLIB("LRCLIB"),
    OTHER("Otra fuente");

    companion object {
        /** From a provider's own label ("amlyrics_kpoe", "qq_music", "lrclib_wordsync"…). */
        fun of(label: String?): LyricsOrigin {
            val l = label.orEmpty().lowercase()
            return when {
                "apple" in l || "amlyrics" in l -> APPLE_MUSIC
                "kugou" in l -> KUGOU
                "qq" in l -> QQ_MUSIC
                "netease" in l -> NETEASE
                "youtube" in l || "ytm" in l -> YOUTUBE_MUSIC
                "musixmatch" in l -> MUSIXMATCH
                "lrclib" in l -> LRCLIB
                else -> OTHER
            }
        }
    }
}

/** What a provider answered. An error is never "no lyrics": it can be retried. */
sealed interface ProviderResult {
    data class Found(val candidates: List<LyricsCandidate>) : ProviderResult
    data object NotFound : ProviderResult

    /**
     * The provider could not be asked (no network, too many requests, server down, an answer
     * that could not be read). [httpCode] is null for network problems.
     */
    data class Failed(val reason: String, val httpCode: Int? = null, val retryable: Boolean = true) : ProviderResult
}
