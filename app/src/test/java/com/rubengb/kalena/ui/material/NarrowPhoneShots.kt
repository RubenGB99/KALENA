package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.Density
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Rubén's phone (11-nov, 00:17): 383 dp wide (Samsung, large display size) and large text. «Reproduci»
 * on a song's page; the artists' picker with a header over its own «Artistas».
 */
@Config(qualifiers = "w383dp-h830dp-xxhdpi")
class NarrowPhoneShots : MaterialShots() {
    private fun show(fontScale: Float, content: @androidx.compose.runtime.Composable () -> Unit) = setMaterial(0xFFB4635A.toInt()) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
    }

    private fun settle() { repeat(20) { compose.mainClock.advanceTimeBy(100); Thread.sleep(10) }; compose.waitForIdle() }

    private fun songPage(fontScale: Float, name: String) {
        val s = song("LA GRACIOSA", "Quevedo").copy(album = "EL BAIFO", year = 2026)
        show(fontScale) { MaterialSongScreen(s.id, PaddingValues(), shown = com.rubengb.kalena.data.repository.SongDetail(s, null, null, null)) }
        settle()
        val node = compose.onNodeWithText("Reproducir")
        node.assertIsDisplayed()
        // Whole: the text is laid out on one line and not cut (its width fits its button).
        val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(layout)
        val r = layout.single()
        println("$name: «Reproducir» ${r.size.width} px of ${r.multiParagraph.width} px, overflow ${r.hasVisualOverflow}, ${r.layoutInput.style.fontSize}")
        assertTrue("not cut", !r.hasVisualOverflow)
        // One row, «Reproducir» beside the three round buttons (Rubén, 00:21: not on a row of its own).
        val play = node.fetchSemanticsNode().boundsInRoot
        val fav = compose.onNodeWithContentDescription("Añadir a favoritos").fetchSemanticsNode().boundsInRoot
        assertTrue("same row: $play / $fav", kotlin.math.abs(play.center.y - fav.center.y) < 40f)
        println("$name: letters at ${r.layoutInput.style.fontSize}")
        shot(name)
    }

    @Test fun songAtNormalText() = songPage(1f, "narrow_song_1.0")

    @Test fun songAtLargeText() = songPage(1.15f, "narrow_song_1.15")

    @Test fun songAtLargestText() = songPage(1.3f, "narrow_song_1.3")

    @Test fun artistPicker() {
        show(1.15f) {
            com.rubengb.kalena.ui.components.ArtistPickerSheet(listOf(ArtistRef("a1", "Quevedo"), ArtistRef("a2", "Elvis Crespo")), onPick = {}, onDismiss = {})
        }
        settle()
        assertEquals("one «Artistas», no header over it", 1, compose.onAllNodesWithText("Artistas").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Elige a cuál ir").fetchSemanticsNodes().size)
    }
}
