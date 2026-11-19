package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.ui.home.materialHome
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.3.0 (Jorge, 18-nov): Material's Inicio with Galaxy's sections in its own look, and Ajustes →
 * Inicio's switches followed (a section switched off goes).
 */
open class HomeParityShots : MaterialShots() {
    private fun feed(): com.rubengb.kalena.data.repository.HomeFeed {
        val ar = { n: String -> listOf(com.rubengb.kalena.domain.model.ArtistRef("a" + n.hashCode(), n)) }
        fun album(id: String, t: String, a: String, h: Float) = com.rubengb.kalena.domain.model.Album(id, t, ar(a), 2019, 10, null, art(id, h), false, null)
        fun songs(p: String, h: Float) = listOf("Shameless" to "Camila Cabello", "Believer" to "Imagine Dragons", "Night Changes" to "One Direction", "Espresso" to "Sabrina Carpenter")
            .mapIndexed { i, (t, a) -> song(t, a).copy(id = "$p$i", artwork = art("$p$i", (h + i * 60f) % 360)) }
        val quick = (0 until 8).map { i -> QuickItem("q$i", ContextType.ALBUM, "Álbum $i", null, null, localCover = cover("q$i", i * 40f)) }
        return com.rubengb.kalena.data.repository.HomeFeed(
            quickAccess = quick,
            recentAlbums = listOf(album("q0", "En la rejilla", "X", 10f), album("ra1", "Midnights", "Taylor Swift", 220f), album("ra2", "SOUR", "Olivia Rodrigo", 280f)),
            recentlyAdded = listOf(album("cx", "C,XOXO", "Camila Cabello", 190f), album("su", "SUPERESTRELLA", "Aitana", 230f)),
            recentArtists = listOf("Imagine Dragons" to 50f, "Aitana" to 320f, "Dua Lipa" to 200f).map { (n, h) -> com.rubengb.kalena.domain.model.Artist("ar$n", n, art("ar$n", h), null, null, false) },
            mostPlayed = songs("mp", 30f),
            recentSongs = songs("rs", 150f),
            favoriteAlbums = listOf(album("fa1", "Short n' Sweet", "Sabrina Carpenter", 60f)),
            favoriteSongs = songs("fs", 300f),
            playlists = listOf("Verano 2025", "Para correr", "Noches tranquilas").mapIndexed { i, n -> com.rubengb.kalena.domain.model.Playlist("pl$i", n, 20 + i, null, art("pl$i", i * 90f)) },
            forgotten = listOf(album("fg1", "Red", "Taylor Swift", 0f), album("fg2", "Lover", "Taylor Swift", 330f)),
            decade = com.rubengb.kalena.data.repository.DecadePick(2010, listOf(album("dc1", "1989", "Taylor Swift", 200f))),
            rediscover = listOf(album("rd1", "FOUR", "One Direction", 40f)),
            undiscovered = listOf(album("ud1", "Smoke + Mirrors", "Imagine Dragons", 60f)),
        )
    }

    private fun render(sections: Set<HomeSection>, prefix: String?) {
        fakeServerCovers()
        val feed = feed()
        lateinit var st: androidx.compose.foundation.lazy.LazyListState
        setMaterial(0xFF6750A4.toInt()) {
            st = androidx.compose.foundation.lazy.rememberLazyListState()
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) {
                androidx.compose.foundation.lazy.LazyColumn(state = st) {
                    item { androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(64.dp)) }
                    materialHome(
                        feed, com.rubengb.kalena.ui.home.MaterialHomeExtras(), emptyList(), compact = !tablet, onQuick = {}, playingContextId = null,
                        onPlayMix = {}, onPlayWeek = {}, onAlbum = {}, onArtist = {}, onStation = {}, sections = sections,
                    )
                }
            }
        }
        compose.waitForIdle()
        for (i in 0 until 9) {
            if (i > 0) compose.runOnIdle { kotlinx.coroutines.runBlocking<Unit> { st.dispatchRawDelta(1500f) } }
            repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
            if (prefix != null) shot("${prefix}_$i")
        }
    }

    @Test fun allSections() {
        render(HomeSection.entries.toSet(), if (System.getProperty("shots") != null) "inicio_paridad" else null)
        // Scrolled to the end: the last sections are there.
        assertTrue(compose.onAllNodesWithText("Sin estrenar").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun switchedOffSectionsGo() {
        render(HomeSection.entries.toSet() - HomeSection.PLAYLISTS - HomeSection.QUICK_ACCESS, null)
        compose.runOnIdle { }
        assertTrue(compose.onAllNodesWithText("Tus playlists").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Álbum 0").fetchSemanticsNodes().isEmpty())
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class HomeParityTabletShots : HomeParityShots() {
    override val tablet = true
}
