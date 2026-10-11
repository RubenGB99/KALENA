package com.rubengb.kalena.domain

import com.rubengb.kalena.domain.mapper.withMainArtist
import com.rubengb.kalena.domain.model.ArtistRef
import org.junit.Assert.assertEquals
import org.junit.Test

/** 2.17.5: a song whose file left out the album's main artist shows it first (Rubén). */
class MainArtistTest {

    private val camila = ArtistRef("c", "Camila Cabello")
    private val thug = ArtistRef("t", "Young Thug")

    @Test
    fun theMainArtistGoesFirstWhenMissing() {
        assertEquals(listOf(camila, thug), withMainArtist(listOf(thug), listOf(camila)))
    }

    @Test
    fun nothingChangesWhenItIsThere() {
        assertEquals(listOf(camila, thug), withMainArtist(listOf(camila, thug), listOf(camila)))
        assertEquals(listOf(thug, camila), withMainArtist(listOf(thug, camila), listOf(camila)))
        // By name when Jellyfin gave no id, and inside a combined name.
        assertEquals(listOf(ArtistRef(null, "camila cabello")), withMainArtist(listOf(ArtistRef(null, "camila cabello")), listOf(camila)))
        val combined = listOf(ArtistRef(null, "Camila Cabello & Young Thug"))
        assertEquals(combined, withMainArtist(combined, listOf(camila)))
    }

    @Test
    fun compilationsAreLeftAlone() {
        assertEquals(listOf(thug), withMainArtist(listOf(thug), listOf(ArtistRef("v", "Various Artists"))))
        assertEquals(listOf(thug), withMainArtist(listOf(thug), listOf(ArtistRef(null, "Varios artistas"))))
    }

    @Test
    fun noAlbumArtistNoChange() {
        assertEquals(listOf(thug), withMainArtist(listOf(thug), emptyList()))
    }
}
