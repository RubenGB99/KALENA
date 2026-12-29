package com.rubengb.kalena.data.search

import com.rubengb.kalena.data.search.SearchIndex.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.19.20: Buscar forgives mistakes and puts the likeliest first. */
class SearchIndexTest {
    private val artists = SearchIndex(
        listOf("Rosalía", "Bad Bunny", "Beyoncé", "Taylor Swift", "C. Tangana", "Tangerine Dream", "Aitana", "AC/DC", "Rosario", "Guns N' Roses", "Quevedo", "Sen Senra", "La Oreja de Van Gogh", "Estopa", "El Canto del Loco")
            .map { Item(it, it) },
    )
    private val songs = SearchIndex(
        listOf(
            Item("m", "MALAMENTE", "Rosalía El mal querer", 40), Item("d", "DESPECHÁ", "Rosalía MOTOMAMI +", 90), Item("s", "SAOKO", "Rosalía MOTOMAMI", 10),
            Item("t", "Tití Me Preguntó", "Bad Bunny Un Verano Sin Ti", 60), Item("l1", "Love", "Keyshia Cole", 0), Item("l2", "Love", "Lana Del Rey", 12),
            Item("l3", "Love Story", "Taylor Swift", 80), Item("l4", "Lovely Day", "Bill Withers", 5), Item("v", "Vas a Quedarte", "Aitana", 3),
        ),
    )

    private fun artist(q: String) = artists.search(q, 12).firstOrNull()?.id
    private fun song(q: String) = songs.search(q, 12).map { it.id }

    @Test
    fun slipsAreForgiven() {
        mapOf(
            "roslia" to "Rosalía", "rosalia" to "Rosalía", "Rosalái" to "Rosalía", "bad buny" to "Bad Bunny", "badbunny" to "Bad Bunny", "beyonse" to "Beyoncé",
            "tailor swift" to "Taylor Swift", "taylor swfit" to "Taylor Swift", "ctangana" to "C. Tangana", "tangana" to "C. Tangana", "acdc" to "AC/DC", "ac dc" to "AC/DC",
            "guns and roses" to null, "guns n roses" to "Guns N' Roses", "quebedo" to "Quevedo", "sensenra" to "Sen Senra", "oreja de van gog" to "La Oreja de Van Gogh", "canto del loco" to "El Canto del Loco",
        ).forEach { (written, name) -> assertEquals(written, name, artist(written)) }
    }

    @Test
    fun whileItIsBeingWritten() {
        assertEquals("Rosalía", artist("rosal"))
        assertEquals("Taylor Swift", artist("taylor sw"))
        // Two short letters are no reason to guess.
        assertTrue(artists.search("zq", 12).isEmpty())
        assertTrue(artists.search("xyzzy", 12).isEmpty())
        assertTrue(artists.search("   ", 12).isEmpty())
    }

    @Test
    fun artistAndTitleTogetherAndTheArtistsSongsMostHeardFirst() {
        assertEquals("m", song("malamente rosalia").first())
        assertEquals("s", song("rosalia saoko").first())
        assertEquals(listOf("d", "m", "s"), song("rosalia"))
        assertEquals("t", song("titi me pregunto").first())
    }

    @Test
    fun theNameWholeBeforeItsBeginningAndTheMostHeardOfTwoAlike() {
        assertEquals(listOf("l2", "l1", "l3", "l4"), song("love"))
    }

    @Test
    fun guessesStayOutWhenThereIsEnoughOfWhatWasWritten() {
        assertTrue(songs.search("love", 12).none { it.guessed })
        assertTrue(songs.search("malamenti", 12).single().guessed)
        assertFalse(artists.search("rosalia", 12).first().guessed)
    }

    @Test
    fun aBigLibraryIsSearchedWhileTyping() {
        val rnd = kotlin.random.Random(3)
        fun word() = String(CharArray(3 + rnd.nextInt(8)) { 'a' + rnd.nextInt(26) })
        val vocabulary = List(30_000) { word() }
        val many = List(50_000) { i -> Item("$i", List(3) { vocabulary[rnd.nextInt(30_000)] }.joinToString(" "), List(4) { vocabulary[rnd.nextInt(30_000)] }.joinToString(" "), rnd.nextInt(50)) }
        val t0 = System.nanoTime()
        val index = SearchIndex(many)
        val t1 = System.nanoTime()
        repeat(5) { index.search("rosalia malamente", 12) }
        val each = (System.nanoTime() - t1) / 5_000_000
        println("BIG build=${(t1 - t0) / 1_000_000}ms search=${each}ms")
        assertTrue("$each ms", each < 1_500)
    }
}
