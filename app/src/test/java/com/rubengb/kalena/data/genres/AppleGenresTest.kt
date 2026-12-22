package com.rubengb.kalena.data.genres

import com.rubengb.kalena.data.artwork.AppleAlbumTracks
import com.rubengb.kalena.data.artwork.AppleTrack
import org.junit.Assert.assertEquals
import org.junit.Test

/** 3.12.0 (Rubén, 22-dic): «el primer género que asigne Apple Music a cada canción». */
class AppleGenresTest {
    private fun song(id: String, name: String, n: Int?, file: String? = "Pop") = GenreSong(id, name, 1, n, file)

    @Test fun eachSongTakesItsOwnFirstGenre() {
        val apple = AppleAlbumTracks("Pop", listOf(AppleTrack(1, 1, "Sports car", "Pop"), AppleTrack(1, 2, "Like I Do", "Electronic")))
        val got = AppleGenres.match(listOf(song("a", "sports car", 1, "Rock"), song("b", "Like I Do", 2, "Rock")), apple)
        assertEquals(mapOf("a" to "Pop", "b" to "Electrónica"), got)
    }

    @Test fun byNumberOnlyWhenTheAlbumHasAsManySongs_elseTheAlbumsGenre() {
        val apple = AppleAlbumTracks("Latin", listOf(AppleTrack(1, 1, "Uno", "Urbano latino"), AppleTrack(1, 2, "Dos", "Pop Latino")))
        // Same count: the song whose name differs takes the genre of its number.
        assertEquals(mapOf("x" to "Pop latino"), AppleGenres.match(listOf(song("x", "Dos (Remix)", 2), song("y", "Uno", 1)), apple).filterKeys { it == "x" })
        // Different count: the album's.
        assertEquals(mapOf("z" to "Música latina"), AppleGenres.match(listOf(song("z", "Otra", 2)), apple))
        // Same name but with «(feat. …)» in the file: still found by name.
        assertEquals("Urbano latino", AppleGenres.match(listOf(song("w", "Uno (feat. Alguien)", 9)), apple)["w"])
    }

    @Test fun anAlbumNotInAppleTakesItsArtistsMostCommonGenre_elseTheFiles() {
        val index = AppleGenres.Index(mapOf(
            "al1" to AppleGenres.Album(0, true, "tate mcrae", mapOf("s1" to "Pop", "s2" to "Pop", "s3" to "Electrónica")),
            "al2" to AppleGenres.Album(0, false, "tate mcrae", mapOf("s4" to "Rock")),
            "al3" to AppleGenres.Album(0, false, "nadie", mapOf("s5" to "Rock", "s6" to null)),
        ))
        assertEquals(mapOf("s1" to "Pop", "s2" to "Pop", "s3" to "Electrónica", "s4" to "Pop", "s5" to "Rock"), AppleGenres.resolve(index))
    }

    @Test fun applesNamesInSpanish() {
        assertEquals("Hip-hop/Rap", AppleGenres.spanish("Hip-Hop/Rap"))
        assertEquals("Alternativa", AppleGenres.spanish("Alternative"))
        assertEquals("Reggaeton", AppleGenres.spanish("Reggaeton"))
    }

    @Test fun compilationsDoNotTakeAGenreFromVariousArtists() {
        val index = AppleGenres.Index(mapOf(
            "a" to AppleGenres.Album(0, true, "varios artistas", mapOf("s1" to "Dance")),
            "b" to AppleGenres.Album(0, false, "varios artistas", mapOf("s2" to "Rock")),
        ))
        assertEquals("Rock", AppleGenres.resolve(index)["s2"])
    }

    @Test fun byNameOnTheSameDiscAndWithoutFeat() {
        val apple = AppleAlbumTracks("Pop", listOf(AppleTrack(1, 1, "Intro", "Pop"), AppleTrack(2, 1, "Intro", "Electronic"), AppleTrack(2, 2, "Song", "Dance")))
        val got = AppleGenres.match(listOf(GenreSong("x", "Intro", 2, 1, null), GenreSong("y", "Song feat. Alguien", 2, 7, null)), apple)
        assertEquals(mapOf("x" to "Electrónica", "y" to "Dance"), got)
    }

    @Test fun namesAsAppleSpainGivesThem() {
        assertEquals("Música latina", AppleGenres.spanish("latin"))
        assertEquals("K-Pop", AppleGenres.spanish("K-pop"))
        assertEquals("Urbano latino", AppleGenres.spanish("Urbano latino"))
    }
}
