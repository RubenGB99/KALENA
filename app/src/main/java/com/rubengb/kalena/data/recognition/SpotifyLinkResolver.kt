package com.rubengb.kalena.data.recognition

import java.text.Normalizer

/**
 * Finds the Spotify link of an identified song, only to copy it or open it with Android's
 * standard mechanism. No Spotify credentials, no playback and no downloads. The production
 * implementation (planned: a cross-platform link service such as Odesli/Songlink) is not added
 * yet; [SpotifyLinks] holds the checks any implementation must pass before offering a link.
 */
fun interface SpotifyLinkResolver {
    suspend fun resolve(song: RecognizedSong): SpotifyLinkResult
}

sealed interface SpotifyLinkResult {
    data class Found(val url: String, val trackId: String) : SpotifyLinkResult
    /** No Spotify track that is reliably the same song. */
    data object NotFound : SpotifyLinkResult
    data object NotConfigured : SpotifyLinkResult
    /** The link service failed or could not be reached. */
    data object Failed : SpotifyLinkResult
}

/** Placeholder until the link service is chosen and verified. */
object NotConfiguredSpotifyLinkResolver : SpotifyLinkResolver {
    override suspend fun resolve(song: RecognizedSong): SpotifyLinkResult = SpotifyLinkResult.NotConfigured
}

/**
 * Checks shared by any resolver: a link is only offered when it is a real Spotify *track* URL
 * and the track it points to is the same song (same ISRC when both are known; otherwise the
 * same title and artist).
 */
object SpotifyLinks {
    private val trackUrl = Regex("""^https://open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?track/([A-Za-z0-9]{22})(?:[?#].*)?$""")

    /** The track id of a valid Spotify track URL, or null for anything else. */
    fun trackId(url: String): String? = trackUrl.matchEntire(url.trim())?.groupValues?.get(1)

    /** Canonical form of a track link (no locale, no tracking parameters). */
    fun canonical(trackId: String): String = "https://open.spotify.com/track/$trackId"

    /**
     * Whether a candidate track (as described by the link service) is the identified song.
     * Different ISRCs always reject; equal ISRCs accept; otherwise title and main artist must
     * match after normalising case, accents, punctuation and version suffixes.
     */
    fun sameSong(song: RecognizedSong, title: String, artist: String, isrc: String? = null): Boolean {
        val a = song.isrc?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val b = isrc?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        if (a != null && b != null) return a == b
        return normalizeTitle(song.title) == normalizeTitle(title) && artistsOverlap(song.artist, artist)
    }

    /** "Ain't In LA (Remastered 2020) - Live" → "aint in la live"; keeps what tells versions apart. */
    fun normalizeTitle(title: String): String =
        normalize(title.replace(Regex("""\((?:[^)]*\b(?:remaster(?:ed)?|feat\.?|ft\.?|with)\b[^)]*)\)""", RegexOption.IGNORE_CASE), " "))

    private fun artistsOverlap(a: String, b: String): Boolean {
        fun split(s: String) = s.split(Regex("""\s*(?:,|&|\band\b|\by\b|\bfeat\.?|\bft\.?|\bx\b|\bwith\b)\s*""", RegexOption.IGNORE_CASE))
            .map(::normalize).filter { it.isNotEmpty() }.toSet()
        val left = split(a)
        val right = split(b)
        return left.isNotEmpty() && right.isNotEmpty() && left.intersect(right).isNotEmpty()
    }

    private fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .lowercase()
            .replace("'", "")
            .replace("’", "")
            // "L.A." = "LA"
            .replace(".", "")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
}
