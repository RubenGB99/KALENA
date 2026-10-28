package com.rubengb.kalena.data.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Albums' genres from Apple Music (Rubén, 27-oct): matching, fallbacks and Buscar's cards. */
class AppleGenresTest {
    private fun album(id: String, title: String, genres: List<String> = emptyList()) =
        LibraryAlbumRef(id, title, "artist", "Rosalía", genres)

    private val apple = listOf(AppleAlbum("MOTOMAMI", "Pop"), AppleAlbum("El Mal Querer", "Música latina"), AppleAlbum("Los Ángeles", "Flamenco"))

    @Test fun sameNameIgnoringCaseAccentsAndExtras() {
        val found = AppleGenres.matchAlbums(
            listOf(album("1", "Motomami (Deluxe Edition)"), album("2", "El mal querer"), album("3", "Los Angeles")),
            apple, artistGenre = null,
        )
        assertEquals("Pop", found["1"]!!.genre)
        assertEquals("Música latina", found["2"]!!.genre)
        assertEquals("Flamenco", found["3"]!!.genre)
        assertTrue(found.values.all { it.source == AlbumGenre.Source.APPLE_ALBUM })
    }

    @Test fun notInAppleTakesTheArtistsGenreOrNothing() {
        val mine = listOf(album("9", "Maqueta 2014"))
        assertEquals(AlbumGenre("Pop", AlbumGenre.Source.APPLE_ARTIST), AppleGenres.matchAlbums(mine, apple, artistGenre = "Pop")["9"])
        assertTrue(AppleGenres.matchAlbums(mine, apple, artistGenre = null).isEmpty())
    }

    @Test fun jellyfinOnlyWhenAppleHasNeither() {
        assertEquals(AlbumGenre("Indie", AlbumGenre.Source.JELLYFIN), AppleGenres.fallback(album("1", "x", listOf(" Indie ", "Pop"))))
        assertEquals("Otros", AppleGenres.fallback(album("1", "x")).genre)
    }

    @Test fun compilations() {
        assertTrue(AppleGenres.isCompilation("Various Artists"))
        assertTrue(AppleGenres.isCompilation(" Varios artistas "))
        assertFalse(AppleGenres.isCompilation("Varry Brava"))
    }

    @Test fun cardsMostAlbumsFirstAtLeastTwoNoOthers() {
        val g = { genre: String -> AlbumGenre(genre, AlbumGenre.Source.APPLE_ALBUM) }
        val index = GenreIndex(
            albums = mapOf("a" to g("Pop"), "b" to g("Pop"), "c" to g("Pop"), "d" to g("Rock"), "e" to g("Rock"), "f" to g("Jazz"), "h" to g("Otros"), "i" to g("Otros")),
        )
        val shelves = AppleGenres.shelves(index)
        assertEquals(listOf("Pop", "Rock"), shelves.map { it.genre })
        assertEquals(3, shelves[0].albumIds.size)
    }

    /** A genre chosen by hand shows in Buscar even with a single album (Rubén, 28-oct). */
    @org.junit.Test
    fun aGenreChosenByHandShowsAlone() {
        val index = GenreIndex(
            albums = mapOf(
                "a" to AlbumGenre("Pop", AlbumGenre.Source.APPLE_ALBUM),
                "b" to AlbumGenre("Pop", AlbumGenre.Source.APPLE_ALBUM),
                "c" to AlbumGenre("Rock", AlbumGenre.Source.APPLE_ALBUM),
                "d" to AlbumGenre("Bachata", AlbumGenre.Source.USER),
            ),
        )
        val genres = AppleGenres.shelves(index).map { it.genre }
        org.junit.Assert.assertEquals(listOf("Pop", "Bachata"), genres)
    }
}
