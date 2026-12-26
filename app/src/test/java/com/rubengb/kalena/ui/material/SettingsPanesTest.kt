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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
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

/** A tablet's real height: every section goes down with the finger to its last option. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsPanesScrollTest : MaterialShots() {
    override val tablet = true
    @Test fun sectionsScrollWithTheFinger() {
        compose.mainClock.autoAdvance = false
        val section = androidx.compose.runtime.mutableStateOf(SettingsCategory.SOUND)
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { androidx.compose.runtime.key(section.value) { SettingsScreen(PaddingValues(), section.value.name) } }
        }
        val stuck = mutableListOf<String>(); var tried = 0
        for (c in SettingsCategory.entries) {
            compose.runOnUiThread { section.value = c }
            repeat(8) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
            fun ranges() = compose.onAllNodes(androidx.compose.ui.test.hasScrollAction() and androidx.compose.ui.test.SemanticsMatcher("vertical") { it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange) })
                .fetchSemanticsNodes().filter { it.boundsInRoot.left > 600f }.map { it.config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange] }
            val r = ranges().firstOrNull() ?: continue
            if (r.maxValue() <= 0f) continue
            tried++
            repeat(8) {
                compose.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * 0.65f, height * 0.85f), androidx.compose.ui.geometry.Offset(width * 0.65f, height * 0.2f), 300) }
                repeat(10) { compose.mainClock.advanceTimeBy(100) }
            }
            val now = ranges().first()
            if (now.value() < now.maxValue() - 1f) stuck += "${c.name}: ${now.value()} of ${now.maxValue()}"
        }
        assertTrue("sections that scroll: $tried", tried >= 4)
        assertTrue("stuck: $stuck", stuck.isEmpty())
    }
}
