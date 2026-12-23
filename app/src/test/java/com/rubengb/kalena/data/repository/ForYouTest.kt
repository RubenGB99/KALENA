package com.rubengb.kalena.data.repository

import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Inicio «tipo app de streaming» (22-dic): what each section picks from the user's own listening. */
class ForYouTest {
    private fun song(t: String, artist: String, plays: Int, id: String = "s$t") = Song(
        id = id, title = t, artists = listOf(ArtistRef("id_$artist", artist)), albumArtist = artist, album = "A", albumId = "al_$t",
        durationMs = 1, trackNumber = 1, discNumber = 1, year = 2020, artwork = null, isFavorite = false, playCount = plays,
        container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
    )
    private fun h(t: String, artist: String, plays: Int, genre: String?, last: Long? = null) =
        ForYou.Heard(song(t, artist, plays), listOfNotNull(genre), last)

    private val heard = listOf(
        h("a1", "Camila", 50, "Pop"), h("a2", "Camila", 30, "Pop"), h("b1", "Aitana", 40, "Pop"),
        h("c1", "Imagine Dragons", 35, "Rock"), h("d1", "Dua Lipa", 20, "Pop"), h("e1", "Linkin Park", 10, "Rock"),
        h("f1", "Bad Bunny", 15, "Reggaeton"), h("g1", "Various Artists", 99, "Pop"),
    )

    @Test fun artistsByPlaysWithoutVarious() {
        val r = ForYou.artists(heard)
        assertEquals(listOf("Camila", "Aitana", "Imagine Dragons", "Dua Lipa", "Bad Bunny", "Linkin Park"), r.map { it.name })
        assertEquals("Pop", r.first().genre)
    }

    @Test fun groupsBySameStyle() {
        val g = ForYou.styleGroups(ForYou.artists(heard), Random(1))
        assertEquals(listOf("Camila", "Aitana", "Dua Lipa"), g[0].map { it.name })
        assertEquals(listOf("Imagine Dragons", "Linkin Park"), g[1].map { it.name })
        assertEquals(listOf("Bad Bunny"), g[2].map { it.name })
        assertEquals("Mezcla de Camila" to "Con Aitana y Dua Lipa", ForYou.groupTitle(g[0]))
        assertEquals("Reggaeton · Bad Bunny y similares", ForYou.groupTitle(g[2]).second)
    }

    @Test fun newForYouPrefersTheirArtists() {
        fun al(t: String, a: String) = Album(t, t, listOf(ArtistRef("id_$a", a)), 2024, 1, null, null, false, null)
        val added = listOf(al("x", "Nadie"), al("y", "Camila"), al("z", "Aitana"), al("w", "Dua Lipa"), al("v", "Otro"))
        assertEquals(listOf("y", "z", "w"), ForYou.newForYou(added, ForYou.artists(heard)).map { it.id })
        // Fewer than three of theirs: topped up with the rest, theirs first.
        assertEquals(listOf("y", "x", "v"), ForYou.newForYou(listOf(added[0], added[1], added[4]), ForYou.artists(heard)).map { it.id })
    }

    @Test fun forgottenAreHeardALotAndLongAgo() {
        val now = 1_000L * 86_400_000L
        val old = now - 100L * 86_400_000L
        val list = listOf(h("old", "Camila", 20, "Pop", old), h("fresh", "Camila", 40, "Pop", now - 86_400_000L), h("rare", "Aitana", 1, "Pop", old))
        assertEquals(listOf("old"), ForYou.forgotten(list, now, Random(3)).map { it.title })
    }

    @Test fun discoverIsOfTheirStyleAndVaried() {
        val unheard = (1..10).map { h("p$it", "Nueva", 0, "Pop") } + (1..5).map { h("j$it", "Jazzman", 0, "Jazz") } +
            (1..4).map { h("q$it", "Otra", 0, "Pop") }
        val d = ForYou.discover(unheard, ForYou.artists(heard), Random(5), limit = 8)
        assertEquals(8, d.size)
        assertTrue(d.count { it.artistLine == "Nueva" } <= 3)
        // The Pop ones (their style) come before any jazz.
        assertFalse(d.take(6).any { it.artistLine == "Jazzman" })
    }

    /** 3.12.5: what Inicio shows does not change a moment after it opens. */
    @Test fun theDecadeAndTheRandomPicksStay() {
        fun album(i: Int, year: Int) = com.rubengb.kalena.domain.model.Album("a$i", "A$i", emptyList(), year, 10, null, null, false, null)
        val albums = List(12) { album(it, 1980 + (it / 3) * 10) }
        val first = ForYou.decade(albums, 7L)
        repeat(20) { org.junit.Assert.assertEquals(first, ForYou.decade(albums, 7L)) }
        org.junit.Assert.assertTrue((0L..40L).map { ForYou.decade(albums, it)?.startYear }.toSet().size > 1)
        fun dto(id: String) = com.rubengb.kalena.data.jellyfin.dto.BaseItemDto(id = id)
        val shown = HomeCache(undiscovered = listOf(dto("u1")), rediscover = listOf(dto("r1")), seed = 1)
        val fresh = HomeCache(recent = listOf(dto("new")), undiscovered = listOf(dto("u2")), rediscover = listOf(dto("r2")), seed = 2)
        val kept = fresh.keepingPicksOf(shown)
        org.junit.Assert.assertEquals(listOf("new", "u1", "r1"), listOf(kept.recent, kept.undiscovered, kept.rediscover).map { it.single().id })
        org.junit.Assert.assertEquals(1L, kept.seed)
    }
}
