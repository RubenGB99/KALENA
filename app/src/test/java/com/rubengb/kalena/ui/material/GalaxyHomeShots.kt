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
import com.rubengb.kalena.ui.home.homeSection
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

    /** 22-dic, Inicio «tipo app de streaming»: the new sections in Galaxy's look (the same as Material's, Jorge 18-nov). */
    @Test fun forYouSections() {
        fakeServerCovers()
        val ar = { n: String -> listOf(ArtistRef("a" + n.hashCode(), n)) }
        fun album(id: String, t: String, a: String, h: Float) = com.rubengb.kalena.domain.model.Album(id, t, ar(a), 2024, 10, null, art(id, h), false, null)
        val feed = com.rubengb.kalena.data.repository.HomeFeed(
            smartMixes = listOf(
                com.rubengb.kalena.data.repository.SmartMix("m1", "Mezcla de Camila Cabello", "Con Aitana, Dua Lipa y Tate McRae", com.rubengb.kalena.data.repository.MixSource.Style(listOf("a")), List(4) { art("m1$it", it * 80f) }),
            ),
            discover = com.rubengb.kalena.data.repository.SmartMix("discover", "Descubre en tu biblioteca", "50 canciones sin escuchar, según tu estilo", com.rubengb.kalena.data.repository.MixSource.Songs(emptyList()), List(4) { art("dc$it", it * 90f + 45f) }),
            newForYou = listOf(album("cx", "C,XOXO", "Camila Cabello", 190f), album("su", "SUPERESTRELLA", "Aitana", 230f), album("ss", "So Close To What", "Tate McRae", 300f)),
            essentials = listOf("Camila Cabello", "Imagine Dragons", "Aitana").mapIndexed { i, n -> com.rubengb.kalena.domain.model.Artist("e$i", n, art("e$i", i * 70f), null, null, false) },
            radios = listOf(
                com.rubengb.kalena.data.repository.RadioPick("r1", "Radio de Tate McRae", "Artistas similares", art("r1", 300f), true),
                com.rubengb.kalena.data.repository.RadioPick("r2", "Radio de «Believer»", "Canciones similares", art("r2", 285f), false),
            ),
            forgottenFavorites = listOf("Señorita" to "Shawn Mendes", "Thunder" to "Imagine Dragons", "Mon Amour" to "Aitana").mapIndexed { i, (t, a) -> song(t, a).copy(id = "f$i", artwork = art("f$i", i * 50f + 90f)) },
        )
        setGalaxy {
            LazyColumn(Modifier.statusBarsPadding()) {
                for (s in listOf(HomeSection.SMART_MIXES, HomeSection.DISCOVER, HomeSection.NEW_FOR_YOU, HomeSection.ESSENTIALS, HomeSection.RADIOS, HomeSection.FORGOTTEN_FAVORITES)) {
                    homeSection(s, feed, favorites = true, onSongClick = { _, _, _ -> }, onSongMore = {}, navigatorAlbum = {}, navigatorArtist = {}, navigatorPlaylist = {},
                        onSeeAllPlaylists = {}, onPlayMix = {}, onQuick = {}, playingContextId = null, columns = if (tablet) 4 else 2)
                }
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        assertTrue(compose.onAllNodesWithText("Novedades para ti").fetchSemanticsNodes().isNotEmpty())
        if (System.getProperty("shots") != null) shot("galaxy_inicio_para_ti")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyHomeTabletShots : GalaxyHomeShots() {
    override val tablet = true
}
