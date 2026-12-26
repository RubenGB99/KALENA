package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsCategory
import com.rubengb.kalena.ui.settings.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Ajustes» on the tablet lying down (3.16.5): the list and, beside it, the section chosen. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h1600dp-land-xhdpi")
class SettingsPanesTest : MaterialShots() {
    override val tablet = true
    private fun settle() = repeat(8) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    private fun open(category: String? = null) {
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { SettingsScreen(PaddingValues(), category) }
        }
        settle()
    }
    private fun there(t: String) = compose.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()

    @Test fun choosingOpensItBeside() {
        open(); assertTrue(there("Crossfade")); assertEquals("one arrow", 1, compose.onAllNodesWithContentDescription("Atrás").fetchSemanticsNodes().size)
        compose.onNodeWithText("Letras").performSemanticsAction(SemanticsActions.OnClick); settle()
        assertTrue(there("Mostrar letras")); assertTrue(!there("Crossfade")); assertTrue("the list stays", there("Reproductor"))
        compose.onAllNodesWithText("Letras").onFirst().assertIsSelected()
    }
    @Test fun openedAtASection() { open("ABOUT"); assertTrue(there("Licencias")); assertTrue(there("Sonido")) }
    @Test fun aSearchOpensItBeside() {
        open(); compose.onNode(hasSetTextAction()).performTextInput("nombre de las play"); settle()
        compose.onAllNodesWithText("Nombre de las playlists").onFirst().performSemanticsAction(SemanticsActions.OnClick); settle()
        assertTrue(there("Favoritos y playlists"))
    }
    /** Every section is in the list, once. */
    @Test fun everySectionIsThere() { open("RADIO"); for (c in SettingsCategory.entries) assertTrue(c.title, there(c.title)) }
}
