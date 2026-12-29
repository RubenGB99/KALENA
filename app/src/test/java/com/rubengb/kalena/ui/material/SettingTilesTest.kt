package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.settings.LibrarySection
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tiles of «Ajustes» (27-dic): they toggle what they say, in the order of Biblioteca's tabs, and one tab always stays. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h1600dp-xhdpi")
open class SettingTilesTest : MaterialShots() {
    /** (The settings of one test stay for the next.) */
    @org.junit.Before @org.junit.After fun allOn() = runBlocking { container.settings.update { it.copy(librarySections = LibrarySection.entries.toSet()) } }
    private fun settle() = repeat(8) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    /** The settings are saved on another thread: up to 5 s for them. */
    private fun until(what: () -> Boolean) { var n = 0; while (!what() && n++ < 100) { Thread.sleep(50); settle() }; settle(); assertTrue(what()) }
    private fun open(c: String, focus: String? = null) {
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { SettingsScreen(PaddingValues(), c, focus) }
        }
        settle()
    }
    private fun sections() = container.settings.settings.value.librarySections
    private fun box(t: String) = compose.onNodeWithText(t).fetchSemanticsNode().boundsInRoot

    @Test fun aTileTogglesItsTab() {
        open("LIBRARY"); compose.onNodeWithText("Canciones").assertIsOn()
        compose.onNodeWithText("Canciones").performSemanticsAction(SemanticsActions.OnClick); until { LibrarySection.SONGS !in sections() }
        compose.onNodeWithText("Canciones").assertIsOff()
        compose.onNodeWithText("Canciones").performSemanticsAction(SemanticsActions.OnClick); until { LibrarySection.SONGS in sections() }
        compose.onNodeWithText("Canciones").assertIsOn()
    }

    @Test fun oneTabAlwaysStays() {
        runBlocking { container.settings.update { it.copy(librarySections = setOf(LibrarySection.ALBUMS, LibrarySection.PINNED)) } }
        // (Saved on another thread: GitHub's slower machine opened the screen before it was; 29-dic.)
        run { var n = 0; while (sections().size != 2 && n++ < 100) Thread.sleep(50) }
        open("LIBRARY"); compose.onNodeWithText("Álbumes").assertIsNotEnabled()
        assertEquals(1, compose.onAllNodesWithText("Tiene que quedar al menos un apartado.").fetchSemanticsNodes().size)
    }

    /** Todo | Artistas | Álbumes | Canciones | Playlists, as the tabs; nothing moves as they go on and off. */
    @Test fun inTheOrderOfTheTabs() {
        open("LIBRARY")
        val order = listOf("Fijados", "Todo", "Artistas", "Álbumes", "Canciones", "Playlists")
        assertEquals(order, order.sortedWith(compareBy({ box(it).top }, { box(it).left })))
        val before = order.map(::box)
        compose.onNodeWithText("Artistas").performSemanticsAction(SemanticsActions.OnClick); until { LibrarySection.ARTISTS !in sections() }
        assertEquals(before, order.map(::box))
    }

    /** The search leads to a tile too (its whole name, the short one on the tile). */
    @Test fun theSearchLeadsToATile() { open("PLAYER", "Botones aleatorio y repetir"); compose.onNodeWithText("Aleatorio y repetir").assertIsOn() }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h1500dp-land-xhdpi")
class SettingTilesTabletTest : SettingTilesTest() { override val tablet = true }
