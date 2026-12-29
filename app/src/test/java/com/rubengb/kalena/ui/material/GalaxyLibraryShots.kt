package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.3.0, for Jorge: Galaxy's Biblioteca with Material's «Descargadas» (and the shots of it). */
open class GalaxyLibraryShots : MaterialShots() {
    @Test fun downloadedFilter() {
        // (Galaxy's page aurora never stops moving: the clock by hand, or the screen is never idle.)
        compose.mainClock.autoAdvance = false
        setGalaxy {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                com.rubengb.kalena.ui.library.LibraryScreen(androidx.compose.foundation.layout.PaddingValues(), null, onOpen = {}, initialTab = com.rubengb.kalena.ui.library.LibraryTab.SONGS)
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("Descargadas").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        assertTrue(compose.onAllNodesWithText("Nada descargado").fetchSemanticsNodes().isNotEmpty())
        if (System.getProperty("shots") != null) shot("galaxy_biblioteca_descargadas")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyLibraryTabletShots : GalaxyLibraryShots() {
    override val tablet = true
}
