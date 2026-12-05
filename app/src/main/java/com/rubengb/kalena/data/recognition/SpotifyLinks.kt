package com.rubengb.kalena.data.recognition

import java.text.Normalizer

/**
 * What Kalena makes of the Spotify track the provider attached to a result. The link is never
 * built or modified by Kalena: it is the provider's URL, offered only when it is a real Spotify
 * *track* link and the track is the identified song.
 */
sealed interface SpotifyCheck {
    /** The provider returned no Spotify track. */
    data object Absent : SpotifyCheck

    /** Not a valid Spotify track URL (or its id does not match the track's id): not offered. */
    data object InvalidUrl : SpotifyCheck

    /** The Spotify ISRC equals the music metadata's ISRC: the strongest check. */
    data class IsrcMatch(val url: String) : SpotifyCheck

    /** No ISRC to compare; title and artist match. Offered, but weaker than [IsrcMatch]. */
    data class TitleArtistMatch(val url: String) : SpotifyCheck

    /** The track does not look like the identified song (different ISRC, title or artist): not offered. */
    data class Mismatch(val reason: String) : SpotifyCheck

    /** The URL to offer, or null when nothing should be offered. */
    val offeredUrl: String?
        get() = when (this) {
            is IsrcMatch -> url
            is TitleArtistMatch -> url
            else -> null
        }
}

object SpotifyLinks {
    private val trackUrl = Regex("""^https://open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?track/([A-Za-z0-9]{22})(?:[?#].*)?$""")

    /** The track id of a valid Spotify track URL, or null for anything else. */
    fun trackId(url: String): String? = trackUrl.matchEntire(url.trim())?.groupValues?.get(1)

    /** Checks the Spotify track the provider returned for [song]. */
    fun check(song: RecognizedSong): SpotifyCheck {
        val track = song.spotify ?: return SpotifyCheck.Absent
        val url = track.url?.trim()?.takeIf { it.isNotEmpty() } ?: return SpotifyCheck.InvalidUrl
        val id = trackId(url) ?: return SpotifyCheck.InvalidUrl
        if (track.id != null && track.id != id) return SpotifyCheck.InvalidUrl
        val a = song.isrc?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val b = track.isrc?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        if (a != null && b != null) {
            return if (a == b) SpotifyCheck.IsrcMatch(url) else SpotifyCheck.Mismatch("isrc $a != $b")
        }
        val title = track.name.orEmpty()
        val artists = track.artists.joinToString(", ")
        return if (sameTitleAndArtist(song, title, artists)) {
            SpotifyCheck.TitleArtistMatch(url)
        } else {
            SpotifyCheck.Mismatch("title/artist")
        }
    }

    /**
     * Same title (after normalising case, accents, punctuation, "feat." and remaster tags) and at
     * least one artist in common. A different version ("- Live", "Remix") is not the same song.
     */
    fun sameTitleAndArtist(song: RecognizedSong, title: String, artist: String): Boolean =
        normalizeTitle(song.title) == normalizeTitle(title) && artistsOverlap(song.artist, artist)

    /**
     * "Ain't In LA (Remastered 2020)" → "aint in la"; keeps what tells versions apart.
     * 3.6.14 (Jorge, 5-dic: «Flower In A Hurricane [From GTAVI: Original Score]» no salía como suya):
     * square brackets count as round ones, and a tag opening with «From …» (the film or game a song comes from) is a
     * label, not another version, in brackets or as a « - From …» tail.
     */
    fun normalizeTitle(title: String): String =
        normalize(
            title
                .replace(Regex("""[(\[](?:[^)\]]*\b(?:remaster(?:ed)?|feat\.?|ft\.?|with)\b[^)\]]*)[)\]]""", RegexOption.IGNORE_CASE), " ")
                // «From» only opening the tag: «(Live from Wembley)» is still another version.
                .replace(Regex("""[(\[]\s*from\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+-\s+(?:[^-]*\b)?remaster(?:ed)?\b.*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+-\s+from\b.*$""", RegexOption.IGNORE_CASE), ""),
        )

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
