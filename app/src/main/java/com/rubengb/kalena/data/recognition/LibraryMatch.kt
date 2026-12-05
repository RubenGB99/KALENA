package com.rubengb.kalena.data.recognition

import com.rubengb.kalena.domain.model.Song
import kotlin.math.abs

/**
 * 3.6.12 (Jorge, 4-dic: «si identificas una canción y ya la tienes en la biblioteca te lo dice»):
 * the user's own copy of an identified song. The same rule as the Spotify link: the same title
 * (case, accents, «feat.» and remaster tags left aside, but «Live» or «Remix» kept apart) and at
 * least one artist in common. Never a song only alike.
 */
object LibraryMatch {

    /** What to ask Jellyfin for: the title without brackets or a « - …» tail, which the library may not have. */
    fun searchTerm(song: RecognizedSong): String =
        song.title
            .replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), " ")
            .substringBefore(" - ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { song.title.trim() }

    /**
     * The library's copy of [song] among [candidates], or null. Among several copies (an album and
     * a compilation, an edition and its deluxe), the one on the same album first, then the closest
     * in length.
     */
    fun best(song: RecognizedSong, candidates: List<Song>): Song? {
        val same = candidates.filter { c ->
            SpotifyLinks.sameTitleAndArtist(song, c.title, c.artistLine) ||
                (!c.albumArtist.isNullOrBlank() && SpotifyLinks.sameTitleAndArtist(song, c.title, c.albumArtist))
        }
        if (same.isEmpty()) return null
        val album = song.album?.takeIf { it.isNotBlank() }?.let(SpotifyLinks::normalizeTitle)
        return same.minWithOrNull(
            compareBy<Song>(
                { if (album != null && it.album?.let(SpotifyLinks::normalizeTitle) == album) 0 else 1 },
                { c -> song.durationMs?.takeIf { it > 0 && c.durationMs > 0 }?.let { abs(it - c.durationMs) } ?: Long.MAX_VALUE },
            ),
        )
    }
}
