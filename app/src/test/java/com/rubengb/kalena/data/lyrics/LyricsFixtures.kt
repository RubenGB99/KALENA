package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song

/** Invented lyrics and versions for the lyrics tests. */
internal object LyricsFixtures {
    val song = Song(
        id = "s1", title = "Canción de Prueba", artists = listOf(ArtistRef("a1", "Artista Inventado")), albumArtist = null,
        album = null, albumId = null, durationMs = 200_000, trackNumber = null, discNumber = null, year = null, artwork = null,
        isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = false,
    )

    fun mine(vararg lines: String) = lines.map { LyricLine(it, null, emptyList()) }

    /**
     * A version whose lines start at [starts] and whose words are sung one after another with
     * uneven lengths (like real singing). [syllables]: words split in two pieces.
     */
    fun version(
        lines: List<String>,
        starts: List<Long> = lines.indices.map { 10_000L + it * 4_000L },
        origin: String = "amlyrics_kpoe/apple",
        withWords: Boolean = true,
        syllables: Boolean = false,
        durationMs: Long? = 200_000,
        title: String? = "Canción de Prueba",
        artist: String? = "Artista Inventado",
    ) = LyricsCandidate(
        provider = if ("lrclib" == origin) LyricsProvider.LRCLIB else LyricsProvider.LIRIQO,
        origin = LyricsOrigin.of(origin),
        originLabel = origin,
        declaredSync = if (withWords) "word" else "line",
        title = title,
        artist = artist,
        durationMs = durationMs,
        lines = lines.mapIndexed { i, text -> versionLine(text, starts[i], withWords, syllables) },
    )

    fun versionLine(text: String, start: Long, withWords: Boolean = true, syllables: Boolean = false): CandidateLine {
        val pieces = ArrayList<TimedPiece>()
        var t = start
        if (withWords) {
            text.split(" ").filter { it.isNotEmpty() }.forEachIndexed { k, w ->
                // Uneven: some words quick, some held.
                val d = 150L + (w.length * 37L + k * 113L) % 600L
                if (syllables && w.length >= 4) {
                    val half = w.length / 2
                    pieces += TimedPiece(w.substring(0, half), t, t + d / 2)
                    pieces += TimedPiece(w.substring(half) + " ", t + d / 2 + 10, t + d)
                } else {
                    pieces += TimedPiece("$w ", t, t + d)
                }
                t += d + 20
            }
        }
        return CandidateLine(text, start, if (withWords) t else null, pieces)
    }
}
