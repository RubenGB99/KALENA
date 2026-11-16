package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Biblioteca in style Material (no server here: only what does not come from Jellyfin). */
open class LibraryShots : MaterialShots() {
    @Test fun library() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        kotlinx.coroutines.runBlocking {
            listOf(Triple("album", "Romance", 350f), Triple("artist", "Imagine Dragons", 280f), Triple("album", "C,XOXO", 190f), Triple("artist", "Camila Cabello", 320f))
                .forEach { (k, t, h) -> val a = art("pin$t", h); container.libraryPins.toggle(LibraryPins.Pin(k, "id$t", t, a.itemId, a.tag)) }
        }
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                NavHost(nav, startDestination = HomeRoute) {
                    composable<HomeRoute> { AsTab { MaterialLibraryScreen(PaddingValues(bottom = 184.dp), navigator) } }
                }
            }
        }
        compose.waitForIdle()
        repeat(20) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        shot("library")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LibraryShotsTablet : LibraryShots() {
    override val tablet = true
}
