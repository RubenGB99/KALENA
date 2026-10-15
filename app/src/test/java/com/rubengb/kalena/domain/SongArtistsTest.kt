package com.rubengb.kalena.domain

import com.rubengb.kalena.domain.mapper.songArtists
import com.rubengb.kalena.domain.model.ArtistRef
import org.junit.Assert.assertEquals
import org.junit.Test

/** A song's artists keep their names even before Jellyfin makes their pages (Rubén, 15-oct). */
class SongArtistsTest {
    @Test
    fun artistsWithoutAPageYetKeepTheirNames() {
        assertEquals(
            listOf(ArtistRef("k", "KAROL G"), ArtistRef(null, "Judeline"), ArtistRef(null, "rusowsky")),
            songArtists(listOf(ArtistRef("k", "KAROL G")), listOf("KAROL G", "Judeline", "rusowsky")),
        )
    }

    @Test
    fun withAllPagesNothingChanges() {
        val items = listOf(ArtistRef("k", "KAROL G"), ArtistRef("j", "Judeline"))
        assertEquals(items, songArtists(items, listOf("KAROL G", "Judeline")))
        assertEquals(items, songArtists(items, emptyList()))
    }

    @Test
    fun aPageWhoseNameIsNotAmongTheNamesStays() {
        assertEquals(
            listOf(ArtistRef(null, "Aitana"), ArtistRef("x", "Otro")),
            songArtists(listOf(ArtistRef("x", "Otro")), listOf("Aitana")),
        )
    }
}
