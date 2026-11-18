package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.home.MaterialHomeExtras
import com.rubengb.kalena.ui.home.galaxyExtraSection
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.3.0, for Jorge: Material's own sections of Inicio (Tu semana, Un día como hoy, Artista del día, Tus emisoras) in Galaxy. */
open class GalaxyHomeShots : MaterialShots() {
    @Test fun extraSections() {
        fakeServerCovers()
        val week = listOf("Shameless" to "Camila Cabello", "Believer" to "Imagine Dragons", "Night Changes" to "One Direction", "Espresso" to "Sabrina Carpenter", "Safe and Sound" to "Capital Cities")
            .mapIndexed { i, (t, a) -> song(t, a).copy(id = "w$i", artwork = art("w$i", i * 60f)) }
        val extras = MaterialHomeExtras(week, com.rubengb.kalena.ui.material.HomeDay.OnThisDay("al1", "Midnight Memories", "One Direction", art("otd", 30f), 2024))
        val artists = listOf(com.rubengb.kalena.domain.model.Artist("ar1", "Imagine Dragons", art("ar1", 50f), null, null, false))
        val feed = com.rubengb.kalena.data.repository.HomeFeed(recentArtists = artists)
        val stations = container.radio.kalena.value.take(4)
        setGalaxy {
            LazyColumn(Modifier.statusBarsPadding()) {
                for (s in listOf(HomeSection.WEEK, HomeSection.ON_THIS_DAY, HomeSection.ARTIST_OF_DAY, HomeSection.STATIONS)) {
                    galaxyExtraSection(s, feed, extras, stations, onPlayWeek = {}, onSongMore = {}, onAlbum = {}, onArtist = {}, onStation = {}, playingId = "w1")
                }
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        assertTrue(compose.onAllNodesWithText("Tu semana").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Midnight Memories").fetchSemanticsNodes().isNotEmpty())
        if (System.getProperty("shots") != null) shot("galaxy_inicio_extra")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyHomeTabletShots : GalaxyHomeShots() {
    override val tablet = true
}
