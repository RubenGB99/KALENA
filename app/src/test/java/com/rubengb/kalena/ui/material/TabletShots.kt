package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.library.LibraryTab
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Rubén, 10-nov, 18:11: «¿en la tablet todos los cambios que hemos hecho hoy están bien adaptados?».
 * Today's screens on a tablet held sideways (1280 × 800), as Kalena lays them out there.
 */
@Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class TabletShots : MaterialShots() {
    private fun show(content: @Composable (AppNavigator) -> Unit) = setMaterial(0xFF3D7F7E.toInt()) {
        val nav = rememberNavController()
        val navigator = remember(nav) { AppNavigator(nav) {} }
        CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides LayoutClass.EXPANDED) { content(navigator) }
    }

    private fun settle() { repeat(30) { compose.mainClock.advanceTimeBy(100); Thread.sleep(10) }; compose.waitForIdle() }

    private fun seed() = kotlinx.coroutines.runBlocking {
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val names = listOf("Aitana" to "SUPERESTRELLA", "Quevedo" to "Columbia", "Ariana Grande" to "Into You", "Bad Bunny" to "DtMF", "ROSALÍA" to "Berghain")
        var d = today.minusDays(100)
        while (!d.isAfter(today)) {
            repeat((d.dayOfMonth % 6) + 1) { k ->
                val (a, t) = names[(k + d.dayOfYear) % names.size]
                container.listeningLog.record(com.rubengb.kalena.data.recap.ListeningLog.Play(
                    d.atTime(18, k * 4).atZone(zone).toInstant().toEpochMilli(), "id-$t", t, listOf(a), artistId = "ar-$a", album = "A-$t", albumId = "al-$t", ms = 200_000, dur = 200_000,
                ))
            }
            d = d.plusDays(1)
        }
    }

    @Test fun stats() { assumeTrue(System.getProperty("shots") != null); seed(); show { com.rubengb.kalena.ui.stats.StatsSummaryScreen(MaterialStatsLook, "WEEK", null, PaddingValues()) }; settle(); shot("tab_stats") }
    @Test fun statsChart() { assumeTrue(System.getProperty("shots") != null); seed(); show { com.rubengb.kalena.ui.stats.StatsListScreen(MaterialStatsLook, "MINUTES", "MONTH", java.time.LocalDate.now().withDayOfMonth(1).toString(), PaddingValues()) }; settle(); shot("tab_chart") }
    @Test fun statsArtists() { assumeTrue(System.getProperty("shots") != null); seed(); show { com.rubengb.kalena.ui.stats.StatsListScreen(MaterialStatsLook, "ARTISTS", "YEAR", java.time.LocalDate.now().withDayOfYear(1).toString(), PaddingValues()) }; settle(); shot("tab_artists")
        // (Its list is worked out away from the screen: real time for it, not only the clock's.)
        repeat(40) { Thread.sleep(100); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("tab_artists_later") }
    @Test fun profile() { assumeTrue(System.getProperty("shots") != null); show { MaterialProfileScreen(PaddingValues()) }; settle(); shot("tab_profile") }
    @Test fun offline() { assumeTrue(System.getProperty("shots") != null); show { MaterialOfflineScreen(PaddingValues()) }; settle(); shot("tab_offline") }
    @Test fun updates() { assumeTrue(System.getProperty("shots") != null); show { MaterialUpdatesScreen(PaddingValues()) }; settle(); shot("tab_updates") }
    @Test fun section() { assumeTrue(System.getProperty("shots") != null); show { MaterialLibraryScreen(PaddingValues(), it, only = LibraryTab.ALBUMS) }; settle(); shot("tab_section") }
    @Test fun identify() { assumeTrue(System.getProperty("shots") != null); show { com.rubengb.kalena.ui.identify.IdentifyScreen(PaddingValues()) }; settle(); shot("tab_identify") }
    @Test fun song() {
        assumeTrue(System.getProperty("shots") != null)
        val s = song("Shameless", "Camila Cabello").copy(artwork = art("al-romance", 20f), album = "Romance", playCount = 12)
        val file = com.rubengb.kalena.domain.model.FileAudioInfo("flac", "flac", null, 1_411_000, 24, 96_000, 2, "stereo", com.rubengb.kalena.domain.model.SpatialFormat.NONE, 48_000_000)
        fakeServerCovers()
        show { MaterialSongScreen(s.id, PaddingValues(), shown = com.rubengb.kalena.data.repository.SongDetail(s, file, null, null)) }
        settle(); shot("tab_song")
    }
}
