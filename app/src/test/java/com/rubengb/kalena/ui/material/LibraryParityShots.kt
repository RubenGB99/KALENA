package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.3.0 (Jorge, 18-nov: Galaxy and Material differ only in their look): Material's Biblioteca with
 * Galaxy's functions. Each section its own order (Galaxy's options and «Recientes»), Favoritos and
 * Año, Descargas, «Reproducir» in Canciones, and a word when a list cannot load (no server here).
 */
open class LibraryParityShots : MaterialShots() {
    private fun settle() = repeat(15) { Thread.sleep(80); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }

    @Test fun eachSectionItsOwnOrderAndFilters() {
        fakeServerCovers()
        setMaterial(0xFF3060C0.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                NavHost(nav, startDestination = HomeRoute) {
                    composable<HomeRoute> { AsTab { MaterialLibraryScreen(PaddingValues(bottom = 184.dp), navigator) } }
                }
            }
        }
        settle()
        // Descargas, as Galaxy's button.
        compose.onNodeWithContentDescription("Descargas").assertExists()
        shot("paridad_1_playlists")
        compose.onAllNodesWithText("Canciones").onFirst().performClick()
        settle()
        // Canciones: Reproducir and Aleatorio; Favoritos and Año; its own order.
        compose.onAllNodesWithText("Reproducir").onFirst().assertExists()
        compose.onAllNodesWithText("Año").onFirst().assertExists()
        shot("paridad_2_canciones")
        compose.onNodeWithContentDescription("Ordenar:", substring = true).performClick()
        settle()
        val menu = listOf("Título", "Artista", "Álbum", "Año", "Duración", "Más escuchadas", "Aleatorio", "Recientes")
        menu.forEach { assertTrue("menu: $it", compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()) }
        shot("paridad_3_ordenar_canciones")
        compose.onAllNodesWithText("Más escuchadas").onFirst().performClick()
        settle()
        compose.onAllNodesWithText("Artistas").onFirst().performClick()
        settle()
        // Artistas keep their own order: Canciones' «Más escuchadas» did not change them.
        assertTrue(compose.onAllNodesWithText("Más escuchadas").fetchSemanticsNodes().isEmpty())
        shot("paridad_4_artistas")
    }

    /** Favoritos, the section: Canciones, Álbumes and Artistas (as Galaxy's), only the favourites. */
    @Test fun favoritesSection() {
        fakeServerCovers()
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                NavHost(nav, startDestination = HomeRoute) {
                    composable<HomeRoute> { AsTab { MaterialLibraryScreen(PaddingValues(bottom = 184.dp), navigator, favorites = true) } }
                }
            }
        }
        settle()
        listOf("Favoritos", "Canciones", "Álbumes", "Artistas").forEach { assertTrue(it, compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()) }
        assertTrue(compose.onAllNodesWithText("Playlists").fetchSemanticsNodes().isEmpty())
        shot("paridad_5_favoritos")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LibraryParityShotsTablet : LibraryParityShots() {
    override val tablet = true
}
