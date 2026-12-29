package com.rubengb.kalena.ui.material

import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.19.30: «Seleccionar» on an album's page, over its cover, and what ends it. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class PickPlacesShots : LibraryListShots() {
    override val coverColours = true
    override val only: String? = "zplaces"
    protected open val name = "movil"
    private fun take(n: String) { if (System.getProperty("shots") != null) shot("lugar_${name}_$n") }
    private fun none(t: String) = compose.onAllNodesWithText(t).fetchSemanticsNodes().isEmpty()

    @Test fun zplacesAlbum() {
        app()
        compose.onAllNodesWithText("Radical Optimism").onFirst().performClick(); settle(40)
        take("album0")
        compose.onAllNodesWithText("2 hands").onFirst().performTouchInput { longClick() }; settle(15)
        tap("Seleccionar"); take("album1")
        // An album: nothing to take out of a playlist.
        compose.onAllNodesWithContentDescription("Más opciones").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        compose.onAllNodesWithContentDescription("Dejar de seleccionar").onFirst().performClick(); settle(25)
        assertTrue(none("1 seleccionada")); take("album2")
        // Leaving the page with some chosen: the bar is back.
        compose.onAllNodesWithText("2 hands").onFirst().performTouchInput { longClick() }; settle(15)
        tap("Seleccionar")
        compose.onAllNodesWithText("Añadir a playlist").onFirst().performClick(); settle(25); take("album3hoja")
    }
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-hdpi")
class PickPlacesTabletShots : PickPlacesShots() { override val tablet = true; override val name = "tablet" }
