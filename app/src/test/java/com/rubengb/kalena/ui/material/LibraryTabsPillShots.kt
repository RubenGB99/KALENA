package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performClick
import org.junit.Test

/**
 * 3.8.16 (Rubén, 21-dic, «optimizar la barra… queda fea», option A): the library's tabs are a pill
 * with the chosen tab filled; on the tablet as wide as its tabs and centred (it was a card from edge
 * to edge with the tabs at its left). At the top of the page and stuck under the status bar.
 */
open class LibraryTabsPillShots : MaterialShots() {
    @Test fun pill() {
        val portrait = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        val name = if (tablet && portrait) "pildora_vertical" else "pildora"
        run {
            fakeServerCovers()
            kotlinx.coroutines.runBlocking {
                listOf(Triple("album", "Romance", 350f), Triple("artist", "Imagine Dragons", 280f), Triple("album", "C,XOXO", 190f), Triple("artist", "Camila Cabello", 320f), Triple("album", "Short n' Sweet", 20f), Triple("artist", "Aitana", 40f))
                    .forEach { (k, t, h) -> val a = art("pin$t", h); container.libraryPins.toggle(LibraryPins.Pin(k, "id$t", t, a.itemId, a.tag)) }
            }
            setMaterial(0xFF26A69A.toInt()) {
                val nav = rememberNavController()
                val navigator = remember(nav) { AppNavigator(nav) {} }
                CompositionLocalProvider(LocalNavigator provides navigator) {
                    NavHost(nav, startDestination = HomeRoute) {
                        composable<HomeRoute> { AsTab { MaterialLibraryScreen(PaddingValues(bottom = 2400.dp), navigator) } }
                    }
                }
            }
            repeat(20) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
            shot("tabs_${name}_arriba")
            val w = compose.onRoot().fetchSemanticsNode().size.width / compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
            fun box(t: String) = compose.onNodeWithText(t).getBoundsInRoot()
            val first = box("Playlists"); val last = box("Canciones")
            // The four tabs in one row, centred on the page.
            assertTrue("one row", kotlin.math.abs(first.top.value - last.top.value) < 1f)
            val mid = (first.left.value + last.right.value) / 2
            assertTrue("centred: $mid of $w", kotlin.math.abs(mid - w / 2) < 12f)
            // In the tablet the pill keeps its tabs together, not spread over the screen.
            if (tablet) assertTrue("together in the tablet: ${last.right.value - first.left.value} of $w", last.right.value - first.left.value < 640f)
            // A tap on another tab chooses it.
            compose.onNodeWithText("Artistas").performClick()
            repeat(10) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle() }
            compose.onNode(androidx.compose.ui.test.hasContentDescription("Artistas, seleccionada")).assertExists()
            // Just stuck, with the list going under it (the pinned row and the order's row round the pill).
            compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.6f, endY = bottom * 0.45f, durationMillis = 600) }
            repeat(15) { Thread.sleep(80); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
            shot("tabs_${name}_entrando")
            compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.45f) }
            repeat(15) { Thread.sleep(80); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
            shot("tabs_${name}_pegada")
            val stuck = compose.onNodeWithText("Artistas").getBoundsInRoot()
            assertTrue("stuck at the top: ${stuck.top}", stuck.top.value < 60f)
        }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LibraryTabsPillShotsTablet : LibraryTabsPillShots() {
    override val tablet = true
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class LibraryTabsPillShotsTabletPortrait : LibraryTabsPillShots() {
    override val tablet = true
}

/** The light theme: the chosen tab's fill must show on the pill (review of 21-dic). */
class LibraryTabsPillShotsLight : LibraryTabsPillShots() {
    override val lightTheme = true
}

/** A narrow phone with big text: the names fit (smaller), never cut (review of 21-dic). */
@org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-xxhdpi", fontScale = 1.3f)
class LibraryTabsPillShotsBigText : LibraryTabsPillShots()
